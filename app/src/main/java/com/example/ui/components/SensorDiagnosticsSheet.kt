package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AspectRatioOption
import com.example.data.SensorTier
import com.example.ui.HorizonUiState
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CarbonSurfaceVariant
import com.example.ui.theme.DividerHairline
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.HorizonMint
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SensorDiagnosticsSheet(
    state: HorizonUiState,
    cropFactor: Float,
    onDismiss: () -> Unit,
    onCalibrateZero: () -> Unit,
    onResetCalibration: () -> Unit,
    onSmoothingChange: (Float) -> Unit,
    onMaxCropChange: (Float) -> Unit,
    onAspectRatioSelected: (AspectRatioOption) -> Unit,
    onHapticToggle: (Boolean) -> Unit,
    onPitchLadderToggle: (Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CarbonSurface,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Sensors,
                        contentDescription = null,
                        tint = AmberSignal,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.sheet_title_controls),
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_diagnostics_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.close),
                        tint = TextSecondary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Active Sensor Card + Live Telemetry
            Surface(
                color = CarbonSurfaceVariant,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, GlassBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.section_active_sensor),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(tierFullNameRes(state.reading.activeTier)),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (state.reading.isHardwareLive) HorizonMint else AmberSignal,
                            )
                        }
                        Surface(
                            color = ObsidianBg,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, GlassBorder),
                        ) {
                            Text(
                                text = "${state.reading.sampleRateHz} Hz",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    TelemetryBarRow(
                        label = stringResource(R.string.label_roll),
                        valueText = String.format(Locale.US, "%+.1f°", state.calibratedRollDeg),
                        progress = ((state.calibratedRollDeg + 90f) / 180f).coerceIn(0f, 1f),
                        accent = if (state.isLevel) HorizonMint else AmberSignal,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    TelemetryBarRow(
                        label = stringResource(R.string.label_pitch),
                        valueText = String.format(Locale.US, "%+.1f°", state.reading.pitchDegrees),
                        progress = ((state.reading.pitchDegrees + 90f) / 180f).coerceIn(0f, 1f),
                        accent = TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    TelemetryBarRow(
                        label = stringResource(R.string.label_crop_factor),
                        valueText = String.format(Locale.US, "%.2fx", cropFactor),
                        progress = ((cropFactor - 1f) / (state.preferences.maxCropZoom - 1f).coerceAtLeast(0.1f)).coerceIn(0f, 1f),
                        accent = AmberSignal,
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Calibration section
            Text(
                text = stringResource(R.string.section_calibration),
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onCalibrateZero,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberSignal,
                        contentColor = ObsidianBg,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("calibrate_zero_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.MyLocation,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.btn_calibrate_zero),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                }
                OutlinedButton(
                    onClick = onResetCalibration,
                    enabled = abs(state.preferences.zeroOffsetDegrees) > 0.05f,
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("reset_calibration_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = stringResource(R.string.btn_reset_zero),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (abs(state.preferences.zeroOffsetDegrees) > 0.05f) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.calibrated_badge, state.preferences.zeroOffsetDegrees),
                    style = MaterialTheme.typography.labelMedium,
                    color = HorizonMint,
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = DividerHairline)
            Spacer(modifier = Modifier.height(16.dp))

            // Tuning sliders
            Text(
                text = stringResource(R.string.section_stabilization),
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(10.dp))

            LabeledSlider(
                label = stringResource(R.string.label_smoothing),
                valueText = "${(state.preferences.smoothing * 100).toInt()}%",
                value = state.preferences.smoothing,
                valueRange = 0.05f..0.85f,
                onValueChange = onSmoothingChange,
                testTag = "smoothing_slider",
            )
            Spacer(modifier = Modifier.height(8.dp))
            LabeledSlider(
                label = stringResource(R.string.label_max_crop),
                valueText = String.format(Locale.US, "%.1fx", state.preferences.maxCropZoom),
                value = state.preferences.maxCropZoom,
                valueRange = 1.1f..3.0f,
                onValueChange = onMaxCropChange,
                testTag = "max_crop_slider",
            )

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.label_aspect_ratio),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                AspectRatioOption.entries.forEach { option ->
                    val selected = state.preferences.aspectRatio == option
                    FilterChip(
                        selected = selected,
                        onClick = { onAspectRatioSelected(option) },
                        label = {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AmberSignal,
                            selectedLabelColor = ObsidianBg,
                            containerColor = CarbonSurfaceVariant,
                            labelColor = TextPrimary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = GlassBorder,
                            selectedBorderColor = AmberSignal,
                        ),
                        modifier = Modifier.testTag("aspect_chip_${option.name.lowercase()}"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            ToggleRow(
                label = stringResource(R.string.label_haptic),
                checked = state.preferences.hapticOnLevel,
                onCheckedChange = onHapticToggle,
                testTag = "haptic_switch",
            )
            ToggleRow(
                label = stringResource(R.string.label_pitch_ladder),
                checked = state.preferences.showPitchLadder,
                onCheckedChange = onPitchLadderToggle,
                testTag = "pitch_ladder_switch",
            )

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = DividerHairline)
            Spacer(modifier = Modifier.height(14.dp))

            // Hardware capability list
            Text(
                text = stringResource(R.string.section_hardware_list),
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            val hw = state.reading.hardwareInfo
            HardwareRow("Game Rotation Vector", hw.hasGameRotationVector)
            HardwareRow("Rotation Vector (9-Axis)", hw.hasRotationVector)
            HardwareRow("Gyroscope", hw.hasGyroscope)
            HardwareRow("Gravity Sensor", hw.hasGravity)
            HardwareRow("Accelerometer", hw.hasAccelerometer)
        }
    }
}

@Composable
private fun TelemetryBarRow(
    label: String,
    valueText: String,
    progress: Float,
    accent: androidx.compose.ui.graphics.Color,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = accent,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { progress },
            color = accent,
            trackColor = ObsidianBg,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = AmberSignal,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = AmberSignal,
                activeTrackColor = AmberSignal,
                inactiveTrackColor = CarbonSurfaceVariant,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBg,
                checkedTrackColor = AmberSignal,
                uncheckedTrackColor = CarbonSurfaceVariant,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun HardwareRow(name: String, available: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (available) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (available) HorizonMint else TextMuted,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.bodySmall,
                color = if (available) TextPrimary else TextMuted,
            )
        }
        Text(
            text = stringResource(if (available) R.string.available else R.string.missing),
            style = MaterialTheme.typography.labelSmall,
            color = if (available) HorizonMint else TextMuted,
        )
    }
}

fun tierFullNameRes(tier: SensorTier): Int = when (tier) {
    SensorTier.GAME_ROTATION_VECTOR -> R.string.sensor_tier_game_rv
    SensorTier.ROTATION_VECTOR -> R.string.sensor_tier_rv
    SensorTier.GYRO_ACCEL_FUSION -> R.string.sensor_tier_gyro_fusion
    SensorTier.GRAVITY_FALLBACK -> R.string.sensor_tier_gravity
    SensorTier.ACCEL_FALLBACK -> R.string.sensor_tier_accel
    SensorTier.NONE -> R.string.sensor_tier_none
}

fun tierShortNameRes(tier: SensorTier): Int = when (tier) {
    SensorTier.GAME_ROTATION_VECTOR -> R.string.sensor_tier_short_game_rv
    SensorTier.ROTATION_VECTOR -> R.string.sensor_tier_short_rv
    SensorTier.GYRO_ACCEL_FUSION -> R.string.sensor_tier_short_gyro_fusion
    SensorTier.GRAVITY_FALLBACK -> R.string.sensor_tier_short_gravity
    SensorTier.ACCEL_FALLBACK -> R.string.sensor_tier_short_accel
    SensorTier.NONE -> R.string.sensor_tier_short_none
}
