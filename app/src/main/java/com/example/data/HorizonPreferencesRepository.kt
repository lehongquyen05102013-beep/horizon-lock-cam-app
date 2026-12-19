package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.horizonDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "horizon_lock_prefs",
)

class HorizonPreferencesRepository(private val context: Context) {

    private object Keys {
        val LOCK_MODE = stringPreferencesKey("lock_mode")
        val SMOOTHING = floatPreferencesKey("smoothing")
        val MAX_CROP_ZOOM = floatPreferencesKey("max_crop_zoom")
        val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        val SHOW_GRID = booleanPreferencesKey("show_grid")
        val SHOW_PITCH_LADDER = booleanPreferencesKey("show_pitch_ladder")
        val HAPTIC_ON_LEVEL = booleanPreferencesKey("haptic_on_level")
        val ZERO_OFFSET = floatPreferencesKey("zero_offset_deg")
    }

    val preferencesFlow: Flow<HorizonPreferences> = context.horizonDataStore.data.map { prefs ->
        HorizonPreferences(
            lockMode = prefs[Keys.LOCK_MODE]?.let { name ->
                LockMode.entries.firstOrNull { it.name == name }
            } ?: LockMode.LOCK_360,
            smoothing = (prefs[Keys.SMOOTHING] ?: 0.22f).coerceIn(0.05f, 0.85f),
            maxCropZoom = (prefs[Keys.MAX_CROP_ZOOM] ?: 2.1f).coerceIn(1.1f, 3.0f),
            aspectRatio = prefs[Keys.ASPECT_RATIO]?.let { name ->
                AspectRatioOption.entries.firstOrNull { it.name == name }
            } ?: AspectRatioOption.RATIO_4_3,
            showGrid = prefs[Keys.SHOW_GRID] ?: true,
            showPitchLadder = prefs[Keys.SHOW_PITCH_LADDER] ?: true,
            hapticOnLevel = prefs[Keys.HAPTIC_ON_LEVEL] ?: true,
            zeroOffsetDegrees = prefs[Keys.ZERO_OFFSET] ?: 0f,
        )
    }

    suspend fun setLockMode(mode: LockMode) {
        context.horizonDataStore.edit { it[Keys.LOCK_MODE] = mode.name }
    }

    suspend fun setSmoothing(value: Float) {
        context.horizonDataStore.edit { it[Keys.SMOOTHING] = value.coerceIn(0.05f, 0.85f) }
    }

    suspend fun setMaxCropZoom(value: Float) {
        context.horizonDataStore.edit { it[Keys.MAX_CROP_ZOOM] = value.coerceIn(1.1f, 3.0f) }
    }

    suspend fun setAspectRatio(option: AspectRatioOption) {
        context.horizonDataStore.edit { it[Keys.ASPECT_RATIO] = option.name }
    }

    suspend fun setShowGrid(show: Boolean) {
        context.horizonDataStore.edit { it[Keys.SHOW_GRID] = show }
    }

    suspend fun setShowPitchLadder(show: Boolean) {
        context.horizonDataStore.edit { it[Keys.SHOW_PITCH_LADDER] = show }
    }

    suspend fun setHapticOnLevel(enabled: Boolean) {
        context.horizonDataStore.edit { it[Keys.HAPTIC_ON_LEVEL] = enabled }
    }

    suspend fun setZeroOffsetDegrees(offset: Float) {
        context.horizonDataStore.edit { it[Keys.ZERO_OFFSET] = offset }
    }
}
