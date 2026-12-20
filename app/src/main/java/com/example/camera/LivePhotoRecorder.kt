package com.example.camera

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import androidx.camera.core.ImageProxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicBoolean

data class CapturedLiveClip(
    val mp4Bytes: ByteArray,
    val presentationTimestampUs: Long
)

/**
 * Continuous circular-buffer Live Photo recorder (iPhone / Vivo Motion Photo style).
 * Keeps ~1.5s of H.264 video (and optional AAC audio) encoded in RAM so when the shutter
 * is pressed, it continues recording ~1.0s post-shutter and muxes a smooth ~2.5s MP4 clip
 * anchored around the exact shutter moment.
 */
class LivePhotoRecorder(private val appContext: Context) {

    private data class EncodedSample(
        val data: ByteArray,
        val ptsUs: Long,
        val flags: Int
    )

    private val running = AtomicBoolean(false)
    private var encoderThread: HandlerThread? = null
    private var encoderHandler: Handler? = null

    private var videoCodec: MediaCodec? = null
    private var videoWidth = 0
    private var videoHeight = 0

    @Volatile
    private var lastRotationDegrees = 0

    @Volatile
    private var videoFormat: MediaFormat? = null

    private val videoLock = Any()
    private val videoSamples = ArrayDeque<EncodedSample>()
    private var lastEncodedFrameNs = 0L

    // Audio ring buffer state
    private val audioRunning = AtomicBoolean(false)
    private var audioThread: Thread? = null

    @Volatile
    private var audioFormat: MediaFormat? = null
    private val audioLock = Any()
    private val audioSamples = ArrayDeque<EncodedSample>()

    fun start(enableAudio: Boolean) {
        if (running.getAndSet(true)) return
        val thread = HandlerThread("NimzzLiveVideoEnc").apply { start() }
        encoderThread = thread
        encoderHandler = Handler(thread.looper)

        if (enableAudio) {
            startAudioLoop()
        }
    }

    fun stop() {
        if (!running.getAndSet(false)) return
        stopAudioLoop()

        val handler = encoderHandler
        val thread = encoderThread
        encoderHandler = null
        encoderThread = null

        handler?.post {
            releaseVideoCodec()
            thread?.quitSafely()
        } ?: thread?.quitSafely()

        synchronized(videoLock) { videoSamples.clear() }
        synchronized(audioLock) { audioSamples.clear() }
        videoFormat = null
        audioFormat = null
    }

    /**
     * Feeds a live YUV_420_888 frame from CameraX ImageAnalysis into the rolling H.264 ring buffer.
     * Note: Caller retains ownership and closes [imageProxy] after this method returns.
     */
    fun offerFrame(imageProxy: ImageProxy, mirrorHorizontally: Boolean) {
        if (!running.get()) return
        val nowNs = System.nanoTime()
        // Cap at ~28 fps to keep thermal and memory overhead minimal
        if (nowNs - lastEncodedFrameNs < MIN_FRAME_INTERVAL_NS) return
        lastEncodedFrameNs = nowNs

        val w = imageProxy.width
        val h = imageProxy.height
        if (w < 64 || h < 64) return
        val rotation = imageProxy.imageInfo.rotationDegrees
        lastRotationDegrees = rotation

        // Copy YUV planes quickly so ImageProxy can be closed immediately on the analyzer thread
        val yuvSnapshot = copyYuvSnapshot(imageProxy, mirrorHorizontally) ?: return
        val ptsUs = nowNs / 1000L

        encoderHandler?.post {
            if (!running.get()) return@post
            encodeYuvFrame(yuvSnapshot, w, h, ptsUs)
        }
    }

    private data class YuvFrame(
        val y: ByteArray,
        val u: ByteArray,
        val v: ByteArray,
        val width: Int,
        val height: Int
    )

    private fun copyYuvSnapshot(imageProxy: ImageProxy, mirror: Boolean): YuvFrame? {
        return try {
            val planes = imageProxy.planes
            if (planes.size < 3) return null
            val w = imageProxy.width and 0xFFFE
            val h = imageProxy.height and 0xFFFE
            val yOut = ByteArray(w * h)
            val cw = w / 2
            val ch = h / 2
            val uOut = ByteArray(cw * ch)
            val vOut = ByteArray(cw * ch)

            extractPlane(planes[0].buffer, planes[0].rowStride, planes[0].pixelStride, w, h, yOut, mirror)
            extractPlane(planes[1].buffer, planes[1].rowStride, planes[1].pixelStride, cw, ch, uOut, mirror)
            extractPlane(planes[2].buffer, planes[2].rowStride, planes[2].pixelStride, cw, ch, vOut, mirror)
            YuvFrame(yOut, uOut, vOut, w, h)
        } catch (e: Exception) {
            Log.w(TAG, "YUV snapshot failed: ${e.message}")
            null
        }
    }

    private fun extractPlane(
        buffer: ByteBuffer,
        rowStride: Int,
        pixelStride: Int,
        width: Int,
        height: Int,
        dest: ByteArray,
        mirror: Boolean
    ) {
        val dup = buffer.duplicate()
        val limit = dup.limit()
        var destRowOffset = 0
        for (row in 0 until height) {
            val srcRowOffset = row * rowStride
            if (!mirror && pixelStride == 1 && srcRowOffset + width <= limit) {
                dup.position(srcRowOffset)
                dup.get(dest, destRowOffset, width)
            } else {
                for (col in 0 until width) {
                    val srcIdx = srcRowOffset + col * pixelStride
                    val dstCol = if (mirror) (width - 1 - col) else col
                    if (srcIdx < limit) {
                        dest[destRowOffset + dstCol] = dup.get(srcIdx)
                    }
                }
            }
            destRowOffset += width
        }
    }

    private fun encodeYuvFrame(frame: YuvFrame, rawW: Int, rawH: Int, ptsUs: Long) {
        val targetW = frame.width
        val targetH = frame.height
        if (videoCodec == null || videoWidth != targetW || videoHeight != targetH) {
            releaseVideoCodec()
            initVideoCodec(targetW, targetH)
        }
        val codec = videoCodec ?: return

        try {
            val inputIdx = codec.dequeueInputBuffer(5_000L)
            if (inputIdx >= 0) {
                val inputImage = codec.getInputImage(inputIdx)
                if (inputImage != null) {
                    writeYuvToCodecImage(frame, inputImage)
                    val byteCount = frame.y.size + frame.u.size + frame.v.size
                    codec.queueInputBuffer(inputIdx, 0, byteCount, ptsUs, 0)
                } else {
                    val buf = codec.getInputBuffer(inputIdx)
                    if (buf != null) {
                        buf.clear()
                        // Fallback NV12 packing
                        buf.put(frame.y)
                        val uvCount = minOf(frame.u.size, frame.v.size)
                        for (i in 0 until uvCount) {
                            if (buf.remaining() >= 2) {
                                buf.put(frame.u[i])
                                buf.put(frame.v[i])
                            }
                        }
                        codec.queueInputBuffer(inputIdx, 0, buf.position(), ptsUs, 0)
                    }
                }
            }

            drainVideoCodec(codec)
        } catch (e: Exception) {
            Log.w(TAG, "Live video encode step error: ${e.message}")
            releaseVideoCodec()
        }
    }

    private fun writeYuvToCodecImage(frame: YuvFrame, dstImage: Image) {
        val planes = dstImage.planes
        if (planes.size < 3) return
        writePlane(frame.y, frame.width, frame.height, planes[0])
        writePlane(frame.u, frame.width / 2, frame.height / 2, planes[1])
        writePlane(frame.v, frame.width / 2, frame.height / 2, planes[2])
    }

    private fun writePlane(src: ByteArray, width: Int, height: Int, dstPlane: Image.Plane) {
        val buf = dstPlane.buffer
        val rowStride = dstPlane.rowStride
        val pixelStride = dstPlane.pixelStride
        val limit = buf.capacity()
        var srcOffset = 0
        for (row in 0 until height) {
            val dstRowOffset = row * rowStride
            if (pixelStride == 1 && dstRowOffset + width <= limit) {
                buf.position(dstRowOffset)
                buf.put(src, srcOffset, width)
            } else {
                for (col in 0 until width) {
                    val dstIdx = dstRowOffset + col * pixelStride
                    if (dstIdx < limit) {
                        buf.put(dstIdx, src[srcOffset + col])
                    }
                }
            }
            srcOffset += width
        }
    }

    private fun initVideoCodec(width: Int, height: Int) {
        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, 3_500_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, 25)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            videoCodec = codec
            videoWidth = width
            videoHeight = height
            synchronized(videoLock) { videoSamples.clear() }
            videoFormat = null
        } catch (e: Exception) {
            Log.e(TAG, "Unable to init H.264 Live Photo encoder (${width}x${height}): ${e.message}")
            releaseVideoCodec()
        }
    }

    private fun drainVideoCodec(codec: MediaCodec) {
        val info = MediaCodec.BufferInfo()
        while (true) {
            val outIdx = codec.dequeueOutputBuffer(info, 0L)
            when {
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    videoFormat = codec.outputFormat
                }
                outIdx >= 0 -> {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val bytes = ByteArray(info.size)
                        outBuf.get(bytes)
                        synchronized(videoLock) {
                            videoSamples.addLast(EncodedSample(bytes, info.presentationTimeUs, info.flags))
                            trimRingBuffer(videoSamples, info.presentationTimeUs - RING_WINDOW_US, keepLeadingKeyframe = true)
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                }
                else -> break
            }
        }
    }

    private fun releaseVideoCodec() {
        val codec = videoCodec ?: return
        videoCodec = null
        videoWidth = 0
        videoHeight = 0
        runCatching { codec.stop() }
        runCatching { codec.release() }
    }

    @SuppressLint("MissingPermission")
    private fun startAudioLoop() {
        if (audioRunning.getAndSet(true)) return
        val thread = Thread({
            var recorder: AudioRecord? = null
            var aacCodec: MediaCodec? = null
            try {
                val sampleRate = 44100
                val minBuf = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuf <= 0) return@Thread
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.CAMCORDER,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) return@Thread

                val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, 64_000)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, minBuf * 2)
                }
                aacCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                    configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    start()
                }
                recorder.startRecording()

                val pcmBuf = ByteArray(2048)
                val info = MediaCodec.BufferInfo()

                while (audioRunning.get() && running.get()) {
                    val read = recorder.read(pcmBuf, 0, pcmBuf.size)
                    if (read <= 0) continue
                    val ptsUs = System.nanoTime() / 1000L

                    val inIdx = aacCodec.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inBuf = aacCodec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            inBuf.put(pcmBuf, 0, minOf(read, inBuf.remaining()))
                            aacCodec.queueInputBuffer(inIdx, 0, read, ptsUs, 0)
                        }
                    }

                    while (true) {
                        val outIdx = aacCodec.dequeueOutputBuffer(info, 0L)
                        when {
                            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                audioFormat = aacCodec.outputFormat
                            }
                            outIdx >= 0 -> {
                                val outBuf = aacCodec.getOutputBuffer(outIdx)
                                if (outBuf != null && info.size > 0 &&
                                    (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                                ) {
                                    outBuf.position(info.offset)
                                    outBuf.limit(info.offset + info.size)
                                    val bytes = ByteArray(info.size)
                                    outBuf.get(bytes)
                                    synchronized(audioLock) {
                                        audioSamples.addLast(EncodedSample(bytes, info.presentationTimeUs, info.flags))
                                        trimRingBuffer(audioSamples, info.presentationTimeUs - RING_WINDOW_US, keepLeadingKeyframe = false)
                                    }
                                }
                                aacCodec.releaseOutputBuffer(outIdx, false)
                            }
                            else -> break
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Live audio ring buffer stopped: ${e.message}")
            } finally {
                runCatching { recorder?.stop() }
                runCatching { recorder?.release() }
                runCatching { aacCodec?.stop() }
                runCatching { aacCodec?.release() }
            }
        }, "NimzzLiveAudioEnc")
        audioThread = thread
        thread.start()
    }

    private fun stopAudioLoop() {
        audioRunning.set(false)
        audioThread?.interrupt()
        audioThread = null
    }

    private fun trimRingBuffer(
        queue: ArrayDeque<EncodedSample>,
        cutoffPtsUs: Long,
        keepLeadingKeyframe: Boolean
    ) {
        if (!keepLeadingKeyframe) {
            while (queue.size > 1 && queue.first.ptsUs < cutoffPtsUs) {
                queue.removeFirst()
            }
            return
        }
        // Keep enough samples so we always have a keyframe covering the pre-shutter window
        while (queue.size > 60 && queue.first.ptsUs < cutoffPtsUs) {
            val iter = queue.iterator()
            iter.next()
            var hasLaterKeyframeBeforeCutoff = false
            while (iter.hasNext()) {
                val s = iter.next()
                if ((s.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0 && s.ptsUs <= cutoffPtsUs + 500_000L) {
                    hasLaterKeyframeBeforeCutoff = true
                    break
                }
            }
            if (!hasLaterKeyframeBeforeCutoff) break
            queue.removeFirst()
        }
    }

    /**
     * Captures the ~2.5s Live Photo clip centered around [shutterPtsUs] (~1.5s pre + ~1.0s post).
     * Suspends during the post-shutter window, then muxes into a compact MP4 byte array.
     */
    suspend fun captureClipAroundShutter(
        shutterPtsUs: Long = System.nanoTime() / 1000L,
        preDurationMs: Long = PRE_SHUTTER_MS,
        postDurationMs: Long = POST_SHUTTER_MS
    ): CapturedLiveClip? = withContext(Dispatchers.IO) {
        if (!running.get()) return@withContext null

        // Continue recording post-shutter motion
        delay(postDurationMs)

        val vFormat = videoFormat ?: return@withContext null
        val aFormat = audioFormat
        val targetStartUs = shutterPtsUs - (preDurationMs * 1000L)
        val targetEndUs = shutterPtsUs + (postDurationMs * 1000L)

        val vSnapshot = synchronized(videoLock) { videoSamples.toList() }
        if (vSnapshot.size < 6) return@withContext null

        // Find the best starting keyframe at or before shutter
        val keyIndices = vSnapshot.indices.filter {
            (vSnapshot[it].flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0
        }
        val startIdx = keyIndices.lastOrNull { vSnapshot[it].ptsUs <= targetStartUs }
            ?: keyIndices.firstOrNull { vSnapshot[it].ptsUs <= shutterPtsUs }
            ?: keyIndices.firstOrNull()
            ?: return@withContext null

        val selectedVideo = vSnapshot.subList(startIdx, vSnapshot.size)
            .filter { it.ptsUs <= targetEndUs }
        if (selectedVideo.size < 4) return@withContext null

        val clipStartUs = selectedVideo.first().ptsUs
        val clipEndUs = selectedVideo.last().ptsUs

        val selectedAudio = if (aFormat != null) {
            synchronized(audioLock) {
                audioSamples.filter { it.ptsUs in clipStartUs..clipEndUs }
            }
        } else {
            emptyList()
        }

        val tempFile = File(appContext.cacheDir, "nimzz_live_tmp_${System.nanoTime()}.mp4")
        var muxer: MediaMuxer? = null
        try {
            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer.setOrientationHint(lastRotationDegrees)

            val videoTrack = muxer.addTrack(vFormat)
            val audioTrack = if (aFormat != null && selectedAudio.isNotEmpty()) {
                runCatching { muxer.addTrack(aFormat) }.getOrDefault(-1)
            } else {
                -1
            }

            muxer.start()

            val bufInfo = MediaCodec.BufferInfo()
            var lastVideoPts = -1L
            for (sample in selectedVideo) {
                val normPts = (sample.ptsUs - clipStartUs).coerceAtLeast(lastVideoPts + 1L)
                lastVideoPts = normPts
                bufInfo.set(0, sample.data.size, normPts, sample.flags)
                muxer.writeSampleData(videoTrack, ByteBuffer.wrap(sample.data), bufInfo)
            }

            if (audioTrack >= 0) {
                var lastAudioPts = -1L
                for (sample in selectedAudio) {
                    val normPts = (sample.ptsUs - clipStartUs).coerceAtLeast(lastAudioPts + 1L)
                    lastAudioPts = normPts
                    bufInfo.set(0, sample.data.size, normPts, sample.flags)
                    muxer.writeSampleData(audioTrack, ByteBuffer.wrap(sample.data), bufInfo)
                }
            }

            muxer.stop()
            muxer.release()
            muxer = null

            val mp4Bytes = tempFile.readBytes()
            if (mp4Bytes.size < 1024) return@withContext null
            val presentationTsUs = (shutterPtsUs - clipStartUs).coerceIn(0L, (clipEndUs - clipStartUs).coerceAtLeast(0L))
            CapturedLiveClip(mp4Bytes = mp4Bytes, presentationTimestampUs = presentationTsUs)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to mux Live Photo clip: ${e.message}", e)
            null
        } finally {
            runCatching { muxer?.release() }
            runCatching { tempFile.delete() }
        }
    }

    companion object {
        private const val TAG = "LivePhotoRecorder"
        private const val MIN_FRAME_INTERVAL_NS = 35_000_000L // ~28 fps
        private const val RING_WINDOW_US = 3_200_000L
        const val PRE_SHUTTER_MS = 1_500L
        const val POST_SHUTTER_MS = 1_000L
    }
}
