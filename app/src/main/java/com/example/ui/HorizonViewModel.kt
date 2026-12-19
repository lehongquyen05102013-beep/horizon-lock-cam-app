package com.example.ui

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.camera.core.ImageProxy
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AspectRatioOption
import com.example.data.CapturedPhoto
import com.example.data.HorizonPreferences
import com.example.data.HorizonPreferencesRepository
import com.example.data.LockMode
import com.example.data.OrientationReading
import com.example.data.SensorTier
import com.example.media.HorizonMediaStore
import com.example.sensor.HorizonMath
import com.example.sensor.HorizonSensorEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

data class HorizonUiState(
    val reading: OrientationReading = OrientationReading(),
    val preferences: HorizonPreferences = HorizonPreferences(),
    val calibratedRollDeg: Float = 0f,
    val previewRotationDeg: Float = 0f,
    val effectiveLockRollDeg: Float = 0f,
    val isLevel: Boolean = true,
    val isFrontCamera: Boolean = false,
    val isFlashOn: Boolean = false,
    val isCapturing: Boolean = false,
    val showDiagnosticsSheet: Boolean = false,
    val showGalleryOverlay: Boolean = false,
    val recentPhotos: List<CapturedPhoto> = emptyList(),
    val latestPhoto: CapturedPhoto? = null,
    val simulatedRollDeg: Float = 0f,
    val feedbackMessage: String? = null,
    val captureFlashTrigger: Int = 0,
)

class HorizonViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    private val preferencesRepo = HorizonPreferencesRepository(appContext)
    private val sensorEngine = HorizonSensorEngine(appContext)

    private val _uiState = MutableStateFlow(
        HorizonUiState(reading = sensorEngine.readings.value),
    )
    val uiState: StateFlow<HorizonUiState> = _uiState.asStateFlow()

    private var wasLevel = true
    private var latestRawRollDeg = 0f

    init {
        viewModelScope.launch {
            preferencesRepo.preferencesFlow.collect { prefs ->
                sensorEngine.smoothingFactor = prefs.smoothing
                _uiState.update { state ->
                    recomputeDerived(state.copy(preferences = prefs))
                }
            }
        }

        viewModelScope.launch {
            sensorEngine.readings.collect { reading ->
                latestRawRollDeg = reading.rollDegrees
                _uiState.update { state ->
                    recomputeDerived(state.copy(reading = reading))
                }
            }
        }

        refreshGallery()
    }

    fun startSensors() {
        sensorEngine.start()
    }

    fun stopSensors() {
        sensorEngine.stop()
    }

    override fun onCleared() {
        sensorEngine.stop()
        super.onCleared()
    }

    private fun recomputeDerived(state: HorizonUiState): HorizonUiState {
        val rawRoll = if (state.reading.activeTier == SensorTier.NONE) {
            state.simulatedRollDeg
        } else {
            state.reading.rollDegrees
        }
        val calibratedRoll = HorizonMath.normalizeAngleDeg(
            rawRoll - state.preferences.zeroOffsetDegrees,
        )
        val effectiveRoll = HorizonMath.computeEffectiveRollDeg(
            rawRollDeg = calibratedRoll,
            lockMode = state.preferences.lockMode,
        )
        // Rear camera: phone tilts CW (+roll) -> horizon slopes CCW -> rotate preview CW (+effectiveRoll).
        // Front camera: PreviewView is horizontally mirrored -> negate rotation.
        val previewRotation = if (state.isFrontCamera) -effectiveRoll else effectiveRoll
        val nowLevel = abs(calibratedRoll) < 1.0f

        if (nowLevel && !wasLevel && state.preferences.hapticOnLevel) {
            triggerLevelHaptic()
        }
        wasLevel = nowLevel

        return state.copy(
            calibratedRollDeg = calibratedRoll,
            effectiveLockRollDeg = effectiveRoll,
            previewRotationDeg = previewRotation,
            isLevel = nowLevel,
        )
    }

    fun setSimulatedRoll(degrees: Float) {
        _uiState.update { state ->
            recomputeDerived(state.copy(simulatedRollDeg = degrees.coerceIn(-180f, 180f)))
        }
    }

    fun setLockMode(mode: LockMode) {
        viewModelScope.launch {
            preferencesRepo.setLockMode(mode)
        }
    }

    fun setSmoothing(value: Float) {
        viewModelScope.launch {
            preferencesRepo.setSmoothing(value)
        }
    }

    fun setMaxCropZoom(value: Float) {
        viewModelScope.launch {
            preferencesRepo.setMaxCropZoom(value)
        }
    }

    fun setAspectRatio(option: AspectRatioOption) {
        viewModelScope.launch {
            preferencesRepo.setAspectRatio(option)
        }
    }

    fun toggleGrid() {
        val next = !_uiState.value.preferences.showGrid
        viewModelScope.launch {
            preferencesRepo.setShowGrid(next)
        }
    }

    fun setShowPitchLadder(show: Boolean) {
        viewModelScope.launch {
            preferencesRepo.setShowPitchLadder(show)
        }
    }

    fun setHapticOnLevel(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepo.setHapticOnLevel(enabled)
        }
    }

    fun calibrateZero() {
        val currentRaw = if (_uiState.value.reading.activeTier == SensorTier.NONE) {
            _uiState.value.simulatedRollDeg
        } else {
            latestRawRollDeg
        }
        viewModelScope.launch {
            preferencesRepo.setZeroOffsetDegrees(currentRaw)
        }
    }

    fun resetCalibration() {
        viewModelScope.launch {
            preferencesRepo.setZeroOffsetDegrees(0f)
        }
    }

    fun toggleFlash() {
        _uiState.update { it.copy(isFlashOn = !it.isFlashOn) }
    }

    fun flipCamera() {
        _uiState.update { state ->
            val nextFront = !state.isFrontCamera
            recomputeDerived(
                state.copy(
                    isFrontCamera = nextFront,
                    isFlashOn = if (nextFront) false else state.isFlashOn,
                ),
            )
        }
    }

    fun setDiagnosticsSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showDiagnosticsSheet = visible) }
    }

    fun setGalleryOverlayVisible(visible: Boolean) {
        _uiState.update { it.copy(showGalleryOverlay = visible) }
        if (visible) {
            refreshGallery()
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    fun onPhotoCaptured(imageProxy: ImageProxy, successMessage: String, errorMessage: String) {
        val snapshot = _uiState.value
        _uiState.update {
            it.copy(
                isCapturing = true,
                captureFlashTrigger = it.captureFlashTrigger + 1,
            )
        }
        viewModelScope.launch {
            val result = HorizonMediaStore.saveLevelledPhoto(
                context = appContext,
                imageProxy = imageProxy,
                horizonCompensationDeg = snapshot.previewRotationDeg,
                aspectRatio = snapshot.preferences.aspectRatio,
                isFrontCamera = snapshot.isFrontCamera,
                maxCropZoom = snapshot.preferences.maxCropZoom,
            )
            result.fold(
                onSuccess = { photo ->
                    _uiState.update { state ->
                        val updated = listOf(photo) + state.recentPhotos
                        state.copy(
                            isCapturing = false,
                            latestPhoto = photo,
                            recentPhotos = updated,
                            feedbackMessage = successMessage,
                        )
                    }
                },
                onFailure = {
                    _uiState.update { state ->
                        state.copy(
                            isCapturing = false,
                            feedbackMessage = errorMessage,
                        )
                    }
                },
            )
        }
    }

    fun onCaptureFailed(errorMessage: String) {
        _uiState.update { it.copy(isCapturing = false, feedbackMessage = errorMessage) }
    }

    fun refreshGallery() {
        viewModelScope.launch {
            val photos = HorizonMediaStore.loadRecentPhotos(appContext)
            _uiState.update { state ->
                state.copy(
                    recentPhotos = photos,
                    latestPhoto = photos.firstOrNull(),
                )
            }
        }
    }

    fun deletePhoto(photo: CapturedPhoto) {
        viewModelScope.launch {
            val deleted = HorizonMediaStore.deletePhoto(appContext, photo.uri)
            if (deleted) {
                refreshGallery()
            }
        }
    }

    private fun triggerLevelHaptic() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager =
                    appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                manager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(18L, 100))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(18L)
            }
        } catch (_: Exception) {
            // Device may lack vibrator hardware
        }
    }
}
