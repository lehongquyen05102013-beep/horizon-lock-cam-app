package com.example.sensor

import com.example.data.LockMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

object HorizonMath {

    fun normalizeAngleDeg(angle: Float): Float {
        var result = angle % 360f
        if (result >= 180f) result -= 360f
        if (result < -180f) result += 360f
        return result
    }

    fun shortestAngleDeltaDeg(from: Float, to: Float): Float {
        return normalizeAngleDeg(to - from)
    }

    fun smoothAngleDeg(current: Float, target: Float, alpha: Float): Float {
        val clampedAlpha = alpha.coerceIn(0.02f, 1f)
        val delta = shortestAngleDeltaDeg(current, target)
        return normalizeAngleDeg(current + delta * clampedAlpha)
    }

    fun computeEffectiveRollDeg(rawRollDeg: Float, lockMode: LockMode): Float {
        return when (lockMode) {
            LockMode.LOCK_360 -> rawRollDeg
            LockMode.LOCK_45 -> rawRollDeg.coerceIn(-45f, 45f)
            LockMode.GUIDE_ONLY -> 0f
        }
    }

    /**
     * Exact dynamic crop multiplier to rotate a frame of size (frameWidth x frameHeight)
     * by [angleDeg] without exposing black corners.
     */
    fun computeHorizonScale(
        frameWidth: Float,
        frameHeight: Float,
        angleDeg: Float,
        maxZoom: Float = 2.5f,
    ): Float {
        if (frameWidth <= 0f || frameHeight <= 0f) return 1f
        val rad = angleDeg * (PI / 180.0)
        val c = abs(cos(rad)).toFloat()
        val s = abs(sin(rad)).toFloat()
        val scaleW = c + (frameHeight / frameWidth) * s
        val scaleH = (frameWidth / frameHeight) * s + c
        return max(scaleW, scaleH).coerceIn(1f, maxZoom.coerceAtLeast(1f))
    }

    fun radToDeg(rad: Float): Float = (rad * (180.0 / PI)).toFloat()

    /**
     * Smooth complementary filter step fusing gyroscope roll delta with gravity/accel reference.
     */
    fun complementaryFilterDeg(
        currentAngleDeg: Float,
        gyroRateDegPerSec: Float,
        accelAngleDeg: Float,
        dtSec: Float,
        gyroWeight: Float = 0.94f,
    ): Float {
        val predicted = normalizeAngleDeg(currentAngleDeg + gyroRateDegPerSec * dtSec)
        val correction = shortestAngleDeltaDeg(predicted, accelAngleDeg)
        return normalizeAngleDeg(predicted + correction * (1f - gyroWeight))
    }
}
