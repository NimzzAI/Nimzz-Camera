package com.example.filter

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

class StabilizerFrame(
    val m00: Float,
    val m01: Float,
    val m10: Float,
    val m11: Float,
    val offsetS: Float,
    val offsetT: Float
)

class GyroStabilizer(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gyroscope: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private val lock = Any()
    private val times = LongArray(HISTORY)
    private val angleX = FloatArray(HISTORY)
    private val angleY = FloatArray(HISTORY)
    private val angleZ = FloatArray(HISTORY)
    private var head = 0
    private var count = 0
    private var lastEventNs = 0L
    private var accX = 0f
    private var accY = 0f
    private var accZ = 0f

    @Volatile
    private var speed = 0f

    private var thread: HandlerThread? = null
    private var running = false

    private var smoothX = 0f
    private var smoothY = 0f
    private var smoothZ = 0f
    private var prevX = 0f
    private var prevY = 0f
    private var prevZ = 0f
    private var prevFrameNs = 0L
    private var panLevel = 0f
    private var primed = false

    @Volatile
    var zoomRatio: Float = 1f

    @Volatile
    var flipDirection: Boolean = false

    @Volatile
    var focalLengthMm: Float = 0f

    @Volatile
    var sensorWidthMm: Float = 0f

    @Volatile
    var sensorOrientation: Int = 90

    val isAvailable: Boolean
        get() = gyroscope != null

    val angularSpeed: Float
        get() = speed

    fun start() {
        val manager = sensorManager ?: return
        val sensor = gyroscope ?: return
        synchronized(lock) {
            if (running) return
            val handlerThread = HandlerThread("NimzzGyro").also { it.start() }
            thread = handlerThread
            resetState()
            val ok = runCatching {
                manager.registerListener(
                    this,
                    sensor,
                    SAMPLING_PERIOD_US,
                    Handler(handlerThread.looper)
                )
            }.getOrDefault(false)
            if (ok) {
                running = true
            } else {
                handlerThread.quitSafely()
                thread = null
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            if (!running) return
            running = false
            runCatching { sensorManager?.unregisterListener(this) }
            thread?.quitSafely()
            thread = null
            speed = 0f
        }
    }

    private fun resetState() {
        head = 0
        count = 0
        lastEventNs = 0L
        accX = 0f
        accY = 0f
        accZ = 0f
        smoothX = 0f
        smoothY = 0f
        smoothZ = 0f
        prevX = 0f
        prevY = 0f
        prevZ = 0f
        prevFrameNs = 0L
        panLevel = 0f
        primed = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        val wx = event.values[0]
        val wy = event.values[1]
        val wz = event.values[2]
        speed = hypot(wx, hypot(wy, wz))
        synchronized(lock) {
            val t = event.timestamp
            if (lastEventNs != 0L) {
                val dt = (t - lastEventNs) / 1e9f
                if (dt in 0f..0.1f) {
                    accX += wx * dt
                    accY += wy * dt
                    accZ += wz * dt
                }
            }
            lastEventNs = t
            times[head] = t
            angleX[head] = accX
            angleY[head] = accY
            angleZ[head] = accZ
            head = (head + 1) % HISTORY
            if (count < HISTORY) count++
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun anglesAt(timestampNs: Long, out: FloatArray) {
        synchronized(lock) {
            if (count == 0) {
                out[0] = 0f
                out[1] = 0f
                out[2] = 0f
                return
            }
            val newest = (head - 1 + HISTORY) % HISTORY
            val oldest = (head - count + HISTORY) % HISTORY
            if (timestampNs >= times[newest] || timestampNs <= 0L) {
                out[0] = angleX[newest]
                out[1] = angleY[newest]
                out[2] = angleZ[newest]
                return
            }
            if (timestampNs <= times[oldest]) {
                val source = if (times[oldest] - timestampNs > CLOCK_MISMATCH_NS) newest else oldest
                out[0] = angleX[source]
                out[1] = angleY[source]
                out[2] = angleZ[source]
                return
            }
            var hi = newest
            var steps = 0
            while (steps < count) {
                val lo = (hi - 1 + HISTORY) % HISTORY
                if (times[lo] <= timestampNs) {
                    val span = (times[hi] - times[lo]).coerceAtLeast(1L).toFloat()
                    val f = (timestampNs - times[lo]) / span
                    out[0] = angleX[lo] + (angleX[hi] - angleX[lo]) * f
                    out[1] = angleY[lo] + (angleY[hi] - angleY[lo]) * f
                    out[2] = angleZ[lo] + (angleZ[hi] - angleZ[lo]) * f
                    return
                }
                hi = lo
                steps++
            }
            out[0] = angleX[oldest]
            out[1] = angleY[oldest]
            out[2] = angleZ[oldest]
        }
    }

    private val scratch = FloatArray(3)

    fun frameFor(frameTimestampNs: Long, bufferWidth: Int, bufferHeight: Int): StabilizerFrame? {
        val focal = focalLengthMm
        val sensorW = sensorWidthMm
        if (!running || focal <= 0f || sensorW <= 0f || bufferWidth <= 0 || bufferHeight <= 0) {
            return null
        }

        anglesAt(frameTimestampNs, scratch)
        val ax = scratch[0]
        val ay = scratch[1]
        val az = scratch[2]

        if (!primed) {
            smoothX = ax
            smoothY = ay
            smoothZ = az
            prevX = ax
            prevY = ay
            prevZ = az
            prevFrameNs = frameTimestampNs
            primed = true
        }

        val dt = ((frameTimestampNs - prevFrameNs) / 1e9f).coerceIn(0.001f, 0.1f)
        prevFrameNs = frameTimestampNs

        val omega = hypot((ax - prevX) / dt, hypot((ay - prevY) / dt, (az - prevZ) / dt))
        prevX = ax
        prevY = ay
        prevZ = az
        panLevel += (omega - panLevel) * (1f - exp(-dt / PAN_TRACK_SECONDS))
        val pan = (panLevel / PAN_FULL_RAD_PER_S).coerceIn(0f, 1f)
        val tau = TAU_SLOW + (TAU_FAST - TAU_SLOW) * pan
        val alpha = 1f - exp(-dt / tau)
        smoothX += (ax - smoothX) * alpha
        smoothY += (ay - smoothY) * alpha
        smoothZ += (az - smoothZ) * alpha

        val sign = if (flipDirection) -1f else 1f
        val dPitch = (ax - smoothX) * sign
        val dYaw = (ay - smoothY) * sign
        val dRoll = (az - smoothZ) * sign

        val zoom = zoomRatio.coerceAtLeast(1f)
        val extX = (sensorW / focal) / zoom
        val extY = extX * bufferHeight.toFloat() / bufferWidth.toFloat()

        val o = Math.toRadians(sensorOrientation.toDouble())
        val c = cos(o).toFloat()
        val s = sin(o).toFloat()
        val bx = c * dYaw + s * dPitch
        val by = -s * dYaw + c * dPitch

        val shiftS = (bx / extX).coerceIn(-MAX_SHIFT, MAX_SHIFT)
        val shiftT = (by / extY).coerceIn(-MAX_SHIFT, MAX_SHIFT)
        val roll = (-dRoll).coerceIn(-MAX_ROLL_RAD, MAX_ROLL_RAD)

        val cr = cos(roll)
        val sr = sin(roll)
        val aspect = bufferHeight.toFloat() / bufferWidth.toFloat()
        val inv = 1f / CROP_ZOOM
        return StabilizerFrame(
            m00 = cr * inv,
            m01 = sr * aspect * inv,
            m10 = -sr / aspect * inv,
            m11 = cr * inv,
            offsetS = shiftS,
            offsetT = shiftT
        )
    }

    fun isSteady(thresholdRadPerS: Float): Boolean = abs(speed) < thresholdRadPerS

    companion object {
        private const val HISTORY = 600
        private const val CLOCK_MISMATCH_NS = 100_000_000L
        private const val SAMPLING_PERIOD_US = 5000
        private const val TAU_SLOW = 0.5f
        private const val TAU_FAST = 0.08f
        private const val PAN_TRACK_SECONDS = 0.25f
        private const val PAN_FULL_RAD_PER_S = 0.6f
        const val CROP_ZOOM = 1.12f
        private const val MAX_SHIFT = 0.035f
        private const val MAX_ROLL_RAD = 0.0436f
    }
}
