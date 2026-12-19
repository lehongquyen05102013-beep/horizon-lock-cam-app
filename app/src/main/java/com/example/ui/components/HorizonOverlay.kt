package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.example.data.LockMode
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.HorizonMint
import com.example.ui.theme.TextPrimary
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Precision cinema artificial horizon reticle, protractor ring, pitch ladder,
 * rule-of-thirds grid, and corner framing brackets.
 */
@Composable
fun HorizonOverlay(
    calibratedRollDeg: Float,
    pitchDeg: Float,
    lockMode: LockMode,
    isLevel: Boolean,
    showGrid: Boolean,
    showPitchLadder: Boolean,
    drawBackdrop: Boolean,
    modifier: Modifier = Modifier,
) {
    val activeAccent by animateColorAsState(
        targetValue = when {
            isLevel -> HorizonMint
            lockMode == LockMode.GUIDE_ONLY -> TextPrimary.copy(alpha = 0.85f)
            else -> AmberSignal
        },
        animationSpec = tween(durationMillis = 120),
        label = "horizon_accent",
    )

    val bgPrimary = MaterialTheme.colorScheme.background

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val minDim = min(w, h)

        // When no camera feed is active, render an instrument-grade horizon backdrop
        if (drawBackdrop) {
            val horizonRotation = if (lockMode == LockMode.GUIDE_ONLY) -calibratedRollDeg else 0f
            rotate(degrees = horizonRotation, pivot = Offset(cx, cy)) {
                val skyBottom = (cy + pitchDeg * 4.5.dp.toPx()).coerceIn(h * -0.5f, h * 1.5f)
                // Subtle sky-to-ground gradient
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0E1D2F),
                            Color(0xFF19324A),
                            Color(0xFF284359),
                        ),
                        startY = -h,
                        endY = skyBottom,
                    ),
                    topLeft = Offset(-w, -h),
                    size = androidx.compose.ui.geometry.Size(w * 3f, skyBottom + h),
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF1C201B),
                            Color(0xFF101314),
                            bgPrimary,
                        ),
                        startY = skyBottom,
                        endY = h * 2f,
                    ),
                    topLeft = Offset(-w, skyBottom),
                    size = androidx.compose.ui.geometry.Size(w * 3f, h * 2f - skyBottom + h),
                )
                // Subtle artificial horizon glow line
                drawLine(
                    color = activeAccent.copy(alpha = 0.45f),
                    start = Offset(-w, skyBottom),
                    end = Offset(w * 2f, skyBottom),
                    strokeWidth = 1.5.dp.toPx(),
                )
            }
        }

        // Rule-of-thirds composition grid
        if (showGrid) {
            val gridColor = Color.White.copy(alpha = 0.14f)
            val stroke = 0.8.dp.toPx()
            drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), strokeWidth = stroke)
            drawLine(gridColor, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), strokeWidth = stroke)
            drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), strokeWidth = stroke)
            drawLine(gridColor, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), strokeWidth = stroke)
        }

        // Protractor ring around center
        val ringRadius = minDim * 0.34f
        drawCircle(
            color = Color.White.copy(alpha = 0.12f),
            radius = ringRadius,
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx()),
        )

        // Rotating tick marks show real device tilt relative to true vertical
        rotate(degrees = -calibratedRollDeg, pivot = Offset(cx, cy)) {
            for (deg in -60..60 step 15) {
                val angleRad = Math.toRadians(deg.toDouble() - 90.0)
                val isMajor = deg % 30 == 0
                val inner = ringRadius - (if (isMajor) 10.dp.toPx() else 5.dp.toPx())
                val outer = ringRadius
                val tickColor = when {
                    deg == 0 -> activeAccent
                    isMajor -> Color.White.copy(alpha = 0.55f)
                    else -> Color.White.copy(alpha = 0.28f)
                }
                val start = Offset(
                    cx + (cos(angleRad) * inner).toFloat(),
                    cy + (sin(angleRad) * inner).toFloat(),
                )
                val end = Offset(
                    cx + (cos(angleRad) * outer).toFloat(),
                    cy + (sin(angleRad) * outer).toFloat(),
                )
                drawLine(
                    color = tickColor,
                    start = start,
                    end = end,
                    strokeWidth = if (deg == 0) 2.5.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }

        // Fixed top zenith triangle marker on protractor ring
        val markerTipY = cy - ringRadius - 2.dp.toPx()
        val markerHalfW = 4.dp.toPx()
        val markerH = 6.dp.toPx()
        val markerPath = androidx.compose.ui.graphics.Path().apply {
            moveTo(cx, markerTipY)
            lineTo(cx - markerHalfW, markerTipY - markerH)
            lineTo(cx + markerHalfW, markerTipY - markerH)
            close()
        }
        drawPath(markerPath, color = activeAccent)

        // Fixed center reference wings
        val wingInner = 20.dp.toPx()
        val wingOuter = 54.dp.toPx()
        val wingStroke = 2.dp.toPx()
        drawLine(
            color = Color.White.copy(alpha = 0.85f),
            start = Offset(cx - wingOuter, cy),
            end = Offset(cx - wingInner, cy),
            strokeWidth = wingStroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color.White.copy(alpha = 0.85f),
            start = Offset(cx + wingInner, cy),
            end = Offset(cx + wingOuter, cy),
            strokeWidth = wingStroke,
            cap = StrokeCap.Round,
        )
        // Center dot
        drawCircle(
            color = activeAccent,
            radius = if (isLevel) 3.5.dp.toPx() else 2.5.dp.toPx(),
            center = Offset(cx, cy),
        )

        // Moving horizon bar (tilts in GUIDE_ONLY, stays flat in LOCK modes to confirm lock)
        val barRotation = if (lockMode == LockMode.GUIDE_ONLY) -calibratedRollDeg else 0f
        rotate(degrees = barRotation, pivot = Offset(cx, cy)) {
            val barHalf = minDim * 0.28f
            val gap = 22.dp.toPx()
            drawLine(
                color = activeAccent,
                start = Offset(cx - barHalf, cy),
                end = Offset(cx - gap, cy),
                strokeWidth = 2.2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = activeAccent,
                start = Offset(cx + gap, cy),
                end = Offset(cx + barHalf, cy),
                strokeWidth = 2.2.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Optional pitch ladder ticks
            if (showPitchLadder) {
                val ladderSpacing = 28.dp.toPx()
                val ladderHalfW = 20.dp.toPx()
                val pitchShiftPx = (pitchDeg * 1.4f).coerceIn(-36f, 36f).dp.toPx()
                for (step in listOf(-2, -1, 1, 2)) {
                    val y = cy + step * ladderSpacing + pitchShiftPx
                    if (y > cy - ringRadius + 16.dp.toPx() && y < cy + ringRadius - 16.dp.toPx()) {
                        val half = if (kotlin.math.abs(step) == 2) ladderHalfW * 0.7f else ladderHalfW
                        drawLine(
                            color = activeAccent.copy(alpha = 0.42f),
                            start = Offset(cx - half, y),
                            end = Offset(cx + half, y),
                            strokeWidth = 1.2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }

        // Outer cinema corner brackets indicating stabilized safe frame
        val inset = 16.dp.toPx()
        val cornerLen = 22.dp.toPx()
        val bracketColor = if (lockMode != LockMode.GUIDE_ONLY) {
            activeAccent.copy(alpha = 0.7f)
        } else {
            Color.White.copy(alpha = 0.35f)
        }
        val bStroke = 2.dp.toPx()

        // Top-left
        drawLine(bracketColor, Offset(inset, inset), Offset(inset + cornerLen, inset), bStroke, StrokeCap.Round)
        drawLine(bracketColor, Offset(inset, inset), Offset(inset, inset + cornerLen), bStroke, StrokeCap.Round)
        // Top-right
        drawLine(bracketColor, Offset(w - inset, inset), Offset(w - inset - cornerLen, inset), bStroke, StrokeCap.Round)
        drawLine(bracketColor, Offset(w - inset, inset), Offset(w - inset, inset + cornerLen), bStroke, StrokeCap.Round)
        // Bottom-left
        drawLine(bracketColor, Offset(inset, h - inset), Offset(inset + cornerLen, h - inset), bStroke, StrokeCap.Round)
        drawLine(bracketColor, Offset(inset, h - inset), Offset(inset, h - inset - cornerLen), bStroke, StrokeCap.Round)
        // Bottom-right
        drawLine(bracketColor, Offset(w - inset, h - inset), Offset(w - inset - cornerLen, h - inset), bStroke, StrokeCap.Round)
        drawLine(bracketColor, Offset(w - inset, h - inset), Offset(w - inset, h - inset - cornerLen), bStroke, StrokeCap.Round)
    }
}
