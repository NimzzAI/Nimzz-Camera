package com.example.camera

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

/**
 * Encodes and decodes standard Android / Google / Vivo / Samsung compatible Motion Photos
 * (JPEG + XMP Container:Directory / MicroVideo metadata + appended MP4 payload).
 */
object MotionPhotoCodec {

    private const val XMP_NAMESPACE_HEADER = "http://ns.adobe.com/xap/1.0/\u0000"
    private const val MARKER_PREFIX = 0xFF
    private const val MARKER_SOI = 0xD8
    private const val MARKER_EOI = 0xD9
    private const val MARKER_SOS = 0xDA
    private const val MARKER_APP0 = 0xE0
    private const val MARKER_APP1 = 0xE1

    data class ExtractedMotionPhoto(
        val videoFile: File,
        val presentationTimestampUs: Long
    )

    /**
     * Packages a JPEG image and an MP4 video clip into a single standards-compliant Motion Photo JPEG.
     * Preserves original EXIF APP1 headers while injecting both Motion Photo V2 (Container:Directory)
     * and MicroVideo V1 XMP metadata for maximum compatibility across iPhone-style viewers,
     * Google Photos, Vivo Gallery, and Samsung Gallery.
     */
    fun packMotionPhoto(
        jpegBytes: ByteArray,
        mp4Bytes: ByteArray,
        presentationTimestampUs: Long = 0L
    ): ByteArray {
        if (jpegBytes.size < 4 || mp4Bytes.isEmpty()) return jpegBytes
        if ((jpegBytes[0].toInt() and 0xFF) != MARKER_PREFIX ||
            (jpegBytes[1].toInt() and 0xFF) != MARKER_SOI
        ) {
            return jpegBytes
        }

        val xmpXml = buildMotionPhotoXmp(
            videoLengthBytes = mp4Bytes.size,
            presentationTimestampUs = presentationTimestampUs.coerceAtLeast(0L)
        )
        val xmpPayload = (XMP_NAMESPACE_HEADER + xmpXml).toByteArray(StandardCharsets.UTF_8)
        val segmentLength = xmpPayload.size + 2
        if (segmentLength > 0xFFFF) return jpegBytes

        // Find insertion point immediately after SOI and any leading APP0 / EXIF APP1 segments
        val insertPos = findXmpInsertOffset(jpegBytes)

        val out = ByteArrayOutputStream(jpegBytes.size + segmentLength + 2 + mp4Bytes.size)
        out.write(jpegBytes, 0, insertPos)
        // Write APP1 XMP marker
        out.write(MARKER_PREFIX)
        out.write(MARKER_APP1)
        out.write((segmentLength shr 8) and 0xFF)
        out.write(segmentLength and 0xFF)
        out.write(xmpPayload)
        // Write rest of JPEG (including EOI)
        out.write(jpegBytes, insertPos, jpegBytes.size - insertPos)
        // Append raw MP4 container directly after JPEG EOI
        out.write(mp4Bytes)
        return out.toByteArray()
    }

    internal fun buildMotionPhotoXmp(
        videoLengthBytes: Int,
        presentationTimestampUs: Long
    ): String {
        return """
            <x:xmpmeta xmlns:x="adobe:ns:meta/" x:xmptk="Nimzz Camera">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description rdf:about=""
                  xmlns:GCamera="http://ns.google.com/photos/1.0/camera/"
                  xmlns:Container="http://ns.google.com/photos/1.0/container/"
                  xmlns:Item="http://ns.google.com/photos/1.0/container/item/"
                  GCamera:MotionPhoto="1"
                  GCamera:MotionPhotoVersion="1"
                  GCamera:MotionPhotoPresentationTimestampUs="$presentationTimestampUs"
                  GCamera:MicroVideo="1"
                  GCamera:MicroVideoVersion="1"
                  GCamera:MicroVideoOffset="$videoLengthBytes"
                  GCamera:MicroVideoPresentationTimestampUs="$presentationTimestampUs">
                  <Container:Directory>
                    <rdf:Seq>
                      <rdf:li rdf:parseType="Resource">
                        <Container:Item
                          Item:Mime="image/jpeg"
                          Item:Semantic="Primary"
                          Item:Length="0"
                          Item:Padding="0"/>
                      </rdf:li>
                      <rdf:li rdf:parseType="Resource">
                        <Container:Item
                          Item:Mime="video/mp4"
                          Item:Semantic="MotionPhoto"
                          Item:Length="$videoLengthBytes"
                          Item:Padding="0"/>
                      </rdf:li>
                    </rdf:Seq>
                  </Container:Directory>
                </rdf:Description>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent()
    }

    private fun findXmpInsertOffset(jpeg: ByteArray): Int {
        var pos = 2
        while (pos + 4 <= jpeg.size) {
            if ((jpeg[pos].toInt() and 0xFF) != MARKER_PREFIX) break
            val marker = jpeg[pos + 1].toInt() and 0xFF
            if (marker == MARKER_SOS || marker == MARKER_EOI) break
            val segLen = ((jpeg[pos + 2].toInt() and 0xFF) shl 8) or (jpeg[pos + 3].toInt() and 0xFF)
            if (segLen < 2 || pos + 2 + segLen > jpeg.size) break
            if (marker == MARKER_APP0 || marker == MARKER_APP1) {
                // Keep EXIF/JFIF ahead of XMP
                pos += 2 + segLen
            } else {
                break
            }
        }
        return pos.coerceIn(2, jpeg.size)
    }

    /**
     * Parses embedded MP4 start offset and presentation timestamp from raw Motion Photo bytes.
     * Supports Motion Photo V2 (Container:Directory), MicroVideo V1 (MicroVideoOffset),
     * and generic JPEG+MP4 appended files (Vivo/Samsung/Xiaomi).
     */
    fun findEmbeddedMp4Info(data: ByteArray): Pair<Int, Long>? {
        if (data.size < 64) return null
        if ((data[0].toInt() and 0xFF) != MARKER_PREFIX ||
            (data[1].toInt() and 0xFF) != MARKER_SOI
        ) {
            return null
        }

        // 1. Inspect XMP header (first 128 KB is more than enough for APP1 XMP metadata)
        val headerLimit = minOf(data.size, 128 * 1024)
        val headerStr = String(data, 0, headerLimit, StandardCharsets.ISO_8859_1)
        val presentationTs = Regex("(?:MotionPhoto|MicroVideo)PresentationTimestampUs=\"(\\d+)\"")
            .find(headerStr)?.groupValues?.get(1)?.toLongOrNull() ?: 0L

        // Try Motion Photo V2 Item:Length on video/mp4 item
        val v2Match = Regex(
            "video/mp4[^>]*?Item:Length=\"(\\d+)\"|Item:Length=\"(\\d+)\"[^>]*?video/mp4",
            setOf(RegexOption.DOT_MATCHES_ALL)
        ).find(headerStr)
        val v2Length = (v2Match?.groupValues?.get(1)?.takeIf { it.isNotEmpty() }
            ?: v2Match?.groupValues?.get(2)?.takeIf { it.isNotEmpty() })?.toIntOrNull()
        if (v2Length != null && v2Length in 1024 until data.size) {
            val offset = data.size - v2Length
            if (isMp4BoxAt(data, offset)) {
                return offset to presentationTs
            }
        }

        // Try MicroVideo V1 offset (bytes from end of file)
        val v1Length = Regex("MicroVideoOffset=\"(\\d+)\"")
            .find(headerStr)?.groupValues?.get(1)?.toIntOrNull()
        if (v1Length != null && v1Length in 1024 until data.size) {
            val offset = data.size - v1Length
            if (isMp4BoxAt(data, offset)) {
                return offset to presentationTs
            }
        }

        // 2. Fallback: scan for ISO BMFF 'ftyp' box after JPEG image data
        val fallbackOffset = scanForTrailingMp4(data)
        if (fallbackOffset != null) {
            return fallbackOffset to presentationTs
        }

        return null
    }

    private fun isMp4BoxAt(data: ByteArray, offset: Int): Boolean {
        if (offset < 0 || offset + 8 > data.size) return false
        return data[offset + 4] == 'f'.code.toByte() &&
            data[offset + 5] == 't'.code.toByte() &&
            data[offset + 6] == 'y'.code.toByte() &&
            data[offset + 7] == 'p'.code.toByte()
    }

    private fun scanForTrailingMp4(data: ByteArray): Int? {
        // Look for 'ftyp' box preceded by a plausible box size (8..128 bytes)
        var i = 16
        val limit = data.size - 12
        while (i < limit) {
            if (data[i] == 'f'.code.toByte() &&
                data[i + 1] == 't'.code.toByte() &&
                data[i + 2] == 'y'.code.toByte() &&
                data[i + 3] == 'p'.code.toByte()
            ) {
                val boxStart = i - 4
                val boxSize = ((data[boxStart].toInt() and 0xFF) shl 24) or
                    ((data[boxStart + 1].toInt() and 0xFF) shl 16) or
                    ((data[boxStart + 2].toInt() and 0xFF) shl 8) or
                    (data[boxStart + 3].toInt() and 0xFF)
                if (boxSize in 16..128 && boxStart + boxSize <= data.size) {
                    // Verify brand looks ASCII printable (e.g. mp42, isom, M4V, qt)
                    val b0 = data[i + 4].toInt() and 0xFF
                    val b1 = data[i + 5].toInt() and 0xFF
                    if (b0 in 0x20..0x7E && b1 in 0x20..0x7E) {
                        return boxStart
                    }
                }
            }
            i++
        }
        return null
    }

    /**
     * Quick filename heuristic for showing the LIVE badge in gallery grids without blocking I/O.
     */
    fun isLikelyLivePhotoName(displayName: String): Boolean {
        val upper = displayName.uppercase()
        return upper.startsWith("NIMZZ_LIVE_") ||
            upper.startsWith("MVIMG_") ||
            upper.contains(".MP.") ||
            upper.contains("_MP.") ||
            upper.contains("LIVE_")
    }

    /**
     * Extracts the embedded MP4 video from a Motion Photo URI into a cached temp file for playback,
     * frame picking, or video export. Returns null if the URI is not a Motion Photo.
     */
    suspend fun extractVideoToCache(context: Context, uri: Uri): ExtractedMotionPhoto? =
        withContext(Dispatchers.IO) {
            runCatching {
                val cacheDir = File(context.cacheDir, "live_photos").apply { mkdirs() }
                val key = uri.toString().hashCode().toUInt().toString(16)
                val cachedFile = File(cacheDir, "live_$key.mp4")

                val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                    // Guard against unexpectedly huge files (>40 MB)
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val read = stream.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > 40 * 1024 * 1024) return@runCatching null
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                } ?: return@runCatching null

                val (offset, ts) = findEmbeddedMp4Info(bytes) ?: return@runCatching null
                val mp4Len = bytes.size - offset
                if (mp4Len < 1024) return@runCatching null

                if (!cachedFile.exists() || cachedFile.length() != mp4Len.toLong()) {
                    FileOutputStream(cachedFile).use { fos ->
                        fos.write(bytes, offset, mp4Len)
                    }
                }
                ExtractedMotionPhoto(videoFile = cachedFile, presentationTimestampUs = ts)
            }.getOrNull()
        }

    fun clearCache(context: Context) {
        runCatching {
            File(context.cacheDir, "live_photos").deleteRecursively()
        }
    }
}
