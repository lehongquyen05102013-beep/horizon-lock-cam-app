package com.example.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface
import android.view.WindowManager
import com.example.data.HardwareSensorInfo
import com.example.data.OrientationReading
import com.example.data.SensorTier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Universal Android Horizon Lock sensor engine.
 * Automatically selects the highest-precision sensor stack available on the device,
 * gracefully falling back all the way to accelerometer tilt on budget devices without a gyro.
 */
class HorizonSensorEngine(context: Context) : SensorEventListener {

    private val appContext = context.applicationContext
    private val sensorManager =
        appContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val gameRotationVector = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    private val rotationVector = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val gravity = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    val hardwareInfo = HardwareSensorInfo(
        hasGameRotationVector = gameRotationVector != null,
        hasRotationVector = rotationVector != null,
        hasGyroscope = gyroscope != null,
        hasGravity = gravity != null,
        hasAccelerometer = accelerometer != null,
    )

    val activeTier: SensorTier = when {
        gameRotationVector != null -> SensorTier.GAME_ROTATION_VECTOR
        rotationVector != null -> SensorTier.ROTATION_VECTOR
        gyroscope != null && accelerometer != null -> SensorTier.GYRO_ACCEL_FUSION
        gravity != null -> SensorTier.GRAVITY_FALLBACK
        accelerometer != null -> SensorTier.ACCEL_FALLBACK
        else -> SensorTier.NONE
    }

    private val _readings = MutableStateFlow(
        OrientationReading(
            activeTier = activeTier,
            hardwareInfo = hardwareInfo,
            isHardwareLive = activeTier != SensorTier.NONE,
        ),
    )
    val readings: StateFlow<OrientationReading> = _readings.asStateFlow()

    private val rotationMatrix = FloatArray(9)
    private val filteredAccel = FloatArray(3)
    private var hasAccelSample = false

    private var smoothedRollDeg = 0f
    private var smoothedPitchDeg = 0f
    private var fusedRollDeg = 0f
    private var fusedInitialized = false
    private var lastGyroTimestampNs = 0L
    private var lastRollRateDegPerSec = 0f

    // Configurable smoothing alpha (smaller = smoother / slower response, larger = snappier)
    @Volatile
    var smoothingFactor: Float = 0.22f

    // Sample rate tracking
    private var eventCount = 0
    private var rateWindowStartNs = 0L
    private var currentSampleRateHz = 0
    private var isRegistered = false

    fun start() {
        if (isRegistered) return
        rateWindowStartNs = 0L
        eventCount = 0
        lastGyroTimestampNs = 0L
        fusedInitialized = false
        hasAccelSample = false

        val delay = SensorManager.SENSOR_DELAY_GAME
        when (activeTier) {
            SensorTier.GAME_ROTATION_VECTOR -> {
                sensorManager.registerListener(this, gameRotationVector, delay)
                if (gyroscope != null) {
                    sensorManager.registerListener(this, gyroscope, delay)
                }
            }

            SensorTier.ROTATION_VECTOR -> {
                sensorManager.registerListener(this, rotationVector, delay)
                if (gyroscope != null) {
                    sensorManager.registerListener(this, gyroscope, delay)
                }
            }

            SensorTier.GYRO_ACCEL_FUSION -> {
                sensorManager.registerListener(this, gyroscope, delay)
                sensorManager.registerListener(this, accelerometer, delay)
            }

            SensorTier.GRAVITY_FALLBACK -> {
                sensorManager.registerListener(this, gravity, delay)
            }

            SensorTier.ACCEL_FALLBACK -> {
                sensorManager.registerListener(this, accelerometer, delay)
            }

            SensorTier.NONE -> Unit
        }
        isRegistered = true
    }

    fun stop() {
        if (!isRegistered) return
        sensorManager.unregisterListener(this)
        isRegistered = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_GAME_ROTATION_VECTOR,
            Sensor.TYPE_ROTATION_VECTOR,
            -> handleRotationVector(event)

            Sensor.TYPE_GYROSCOPE -> handleGyroscope(event)

            Sensor.TYPE_GRAVITY -> {
                updateSampleRate(event.timestamp)
                handleUpVector(event.values[0], event.values[1], event.values[2], useFilter = false)
            }

            Sensor.TYPE_ACCELEROMETER -> {
                if (activeTier == SensorTier.ACCEL_FALLBACK) {
                    updateSampleRate(event.timestamp)
                }
                val alpha = if (hasAccelSample) 0.16f else 1f
                filteredAccel[0] += (event.values[0] - filteredAccel[0]) * alpha
                filteredAccel[1] += (event.values[1] - filteredAccel[1]) * alpha
                filteredAccel[2] += (event.values[2] - filteredAccel[2]) * alpha
                hasAccelSample = true

                if (activeTier == SensorTier.ACCEL_FALLBACK) {
                    handleUpVector(filteredAccel[0], filteredAccel[1], filteredAccel[2], useFilter = false)
                } else if (activeTier == SensorTier.GYRO_ACCEL_FUSION && !fusedInitialized) {
                    val (upX, upY) = mapToDisplayAxes(filteredAccel[0], filteredAccel[1])
                    if (hypot(upX, upY) > 1.8f) {
                        fusedRollDeg = -HorizonMath.radToDeg(atan2(upX, upY))
                        smoothedRollDeg = fusedRollDeg
                        fusedInitialized = true
                    }
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun handleRotationVector(event: SensorEvent) {
        updateSampleRate(event.timestamp)
        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        // Row 2 of R is world UP (Z) expressed in device coordinates (X, Y, Z)
        val upX = rotationMatrix[6]
        val upY = rotationMatrix[7]
        val upZ = rotationMatrix[8]
        handleUpVector(upX, upY, upZ, useFilter = false)
    }

    private fun handleGyroscope(event: SensorEvent) {
        // Right-hand rule around +Z (out of screen): CW tilt is negative omegaZ
        val omegaZDegPerSec = HorizonMath.radToDeg(event.values[2])
        lastRollRateDegPerSec = -omegaZDegPerSec

        if (activeTier != SensorTier.GYRO_ACCEL_FUSION) return
        updateSampleRate(event.timestamp)

        val prevNs = lastGyroTimestampNs
        lastGyroTimestampNs = event.timestamp
        if (prevNs == 0L || !hasAccelSample) return

        val dtSec = ((event.timestamp - prevNs) * 1e-9f).coerceIn(0f, 0.2f)
        val (upX, upY) = mapToDisplayAxes(filteredAccel[0], filteredAccel[1])
        val mag = hypot(filteredAccel[0], hypot(filteredAccel[1], filteredAccel[2])).coerceAtLeast(0.01f)
        val pitchDeg = HorizonMath.radToDeg(asin((-filteredAccel[2] / mag).coerceIn(-1f, 1f)))

        val targetRollDeg = if (hypot(upX, upY) > 1.8f) {
            val accelRollDeg = -HorizonMath.radToDeg(atan2(upX, upY))
            if (!fusedInitialized) {
                fusedInitialized = true
                accelRollDeg
            } else {
                HorizonMath.complementaryFilterDeg(
                    currentAngleDeg = fusedRollDeg,
                    gyroRateDegPerSec = lastRollRateDegPerSec,
                    accelAngleDeg = accelRollDeg,
                    dtSec = dtSec,
                    gyroWeight = 0.94f,
                )
            }
        } else {
            HorizonMath.normalizeAngleDeg(fusedRollDeg + lastRollRateDegPerSec * dtSec)
        }

        fusedRollDeg = targetRollDeg
        smoothedRollDeg = HorizonMath.smoothAngleDeg(smoothedRollDeg, fusedRollDeg, smoothingFactor)
        smoothedPitchDeg += (pitchDeg - smoothedPitchDeg) * smoothingFactor.coerceIn(0.08f, 0.6f)
        emitReading()
    }

    private fun handleUpVector(rawUpX: Float, rawUpY: Float, rawUpZ: Float, useFilter: Boolean) {
        val mag = hypot(rawUpX, hypot(rawUpY, rawUpZ))
        if (mag < 0.01f) return

        val nx = rawUpX / mag
        val ny = rawUpY / mag
        val nz = rawUpZ / mag

        val (displayUpX, displayUpY) = mapToDisplayAxes(nx, ny)
        val planarMag = hypot(displayUpX, displayUpY)
        val pitchDeg = HorizonMath.radToDeg(asin((-nz).coerceIn(-1f, 1f)))

        // Avoid wild spinning when the phone lies flat on a table (pointing straight up/down)
        if (planarMag > 0.18f) {
            val targetRollDeg = -HorizonMath.radToDeg(atan2(displayUpX, displayUpY))
            val alpha = if (useFilter) smoothingFactor * 0.7f else smoothingFactor
            smoothedRollDeg = HorizonMath.smoothAngleDeg(smoothedRollDeg, targetRollDeg, alpha)
        }
        smoothedPitchDeg += (pitchDeg - smoothedPitchDeg) * smoothingFactor.coerceIn(0.08f, 0.6f)
        emitReading()
    }

    private fun emitReading() {
        _readings.value = OrientationReading(
            rollDegrees = smoothedRollDeg,
            pitchDegrees = smoothedPitchDeg,
            yawRateDegPerSec = lastRollRateDegPerSec,
            activeTier = activeTier,
            sampleRateHz = currentSampleRateHz,
            hardwareInfo = hardwareInfo,
            isHardwareLive = true,
        )
    }

    private fun updateSampleRate(timestampNs: Long) {
        if (rateWindowStartNs == 0L) {
            rateWindowStartNs = timestampNs
            eventCount = 1
            return
        }
        eventCount++
        val elapsedNs = timestampNs - rateWindowStartNs
        if (elapsedNs >= 500_000_000L) {
            currentSampleRateHz = ((eventCount * 1_000_000_000L) / elapsedNs).toInt().coerceIn(1, 500)
            rateWindowStartNs = timestampNs
            eventCount = 0
        }
    }

    @Suppress("DEPRECATION")
    private fun mapToDisplayAxes(devX: Float, devY: Float): Pair<Float, Float> {
        val rotation = try {
            val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                appContext.display?.rotation ?: wm.defaultDisplay.rotation
            } else {
                wm.defaultDisplay.rotation
            }
        } catch (_: Exception) {
            Surface.ROTATION_0
        }
        return when (rotation) {
            Surface.ROTATION_90 -> Pair(-devY, devX)
            Surface.ROTATION_180 -> Pair(-devX, -devY)
            Surface.ROTATION_270 -> Pair(devY, -devX)
            else -> Pair(devX, devY)
        }
    }
}
