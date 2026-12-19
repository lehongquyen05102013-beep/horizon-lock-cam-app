package com.example.data

import android.net.Uri

enum class LockMode {
    LOCK_360,
    LOCK_45,
    GUIDE_ONLY,
}

enum class AspectRatioOption(val widthRatio: Float, val heightRatio: Float, val label: String) {
    RATIO_16_9(16f, 9f, "16:9"),
    RATIO_4_3(4f, 3f, "4:3"),
    RATIO_1_1(1f, 1f, "1:1"),
}

enum class SensorTier {
    GAME_ROTATION_VECTOR,
    ROTATION_VECTOR,
    GYRO_ACCEL_FUSION,
    GRAVITY_FALLBACK,
    ACCEL_FALLBACK,
    NONE,
}

data class HardwareSensorInfo(
    val hasGameRotationVector: Boolean = false,
    val hasRotationVector: Boolean = false,
    val hasGyroscope: Boolean = false,
    val hasGravity: Boolean = false,
    val hasAccelerometer: Boolean = false,
)

data class OrientationReading(
    val rollDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val yawRateDegPerSec: Float = 0f,
    val activeTier: SensorTier = SensorTier.NONE,
    val sampleRateHz: Int = 0,
    val hardwareInfo: HardwareSensorInfo = HardwareSensorInfo(),
    val isHardwareLive: Boolean = false,
)

data class HorizonPreferences(
    val lockMode: LockMode = LockMode.LOCK_360,
    val smoothing: Float = 0.22f,
    val maxCropZoom: Float = 2.1f,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val showGrid: Boolean = true,
    val showPitchLadder: Boolean = true,
    val hapticOnLevel: Boolean = true,
    val zeroOffsetDegrees: Float = 0f,
)

data class CapturedPhoto(
    val uri: Uri,
    val displayName: String,
    val dateAddedSec: Long,
)
