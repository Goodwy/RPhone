package dev.goodwy.core.view.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun WavySlider(
    value: Float, // 0.0f..1.0f
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
    handleColor: Color = MaterialTheme.colorScheme.primary,
    sliderHeight: Dp = 32.dp,
    waveCount: Float = 14f,
    ambientStrength: Float = 0.3f
) {
    val infiniteTransition = rememberInfiniteTransition(label = "WavyAmbient")
    val ambientTarget = if (ambientStrength > 0f) (2 * PI).toFloat() / ambientStrength else 0f
    val ambientPhase by infiniteTransition.animateFloat(
        initialValue  = 0f,
        targetValue   = ambientTarget,
        animationSpec = infiniteRepeatable(
            animation  = tween(durationMillis = 3000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "AmbientPhase"
    )
    val breath by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue  = 1.08f,
        animationSpec = infiniteRepeatable(
            animation  = tween(durationMillis = 800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "Breath"
    )

    val density = LocalDensity.current
    val handleWidthPx   = with(density) { 4.dp.toPx() }
    val handleHeightPx  = with(density) { 18.dp.toPx() }
    val trackPaddingPx  = with(density) { 12.dp.toPx() }
    val wavelengthPx    = with(density) { 24.dp.toPx() }
    val strokeWidthPx   = with(density) { 3.dp.toPx() }
    val stepPx          = with(density) { 1.2.dp.toPx() }
    val baseAmplitudePx = with(density) { 4.dp.toPx() }

    val animatedAmp by animateFloatAsState(
        targetValue   = if (isPlaying) baseAmplitudePx else 0f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label         = "Amp"
    )
    val effectiveAmplitude = animatedAmp * breath

    var isDragging by remember { mutableStateOf(false) }
    var isPressing by remember { mutableStateOf(false) }
    val handleScale by animateFloatAsState(
        targetValue = when {
            isDragging -> 1.2f
            isPressing -> 1.1f
            else       -> 1f
        },
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "HandleScale"
    )

    fun computeFraction(x: Float, boxWidth: Float): Float {
        val trackEnd   = boxWidth - trackPaddingPx
        val trackWidth = (trackEnd - trackPaddingPx).coerceAtLeast(1f)
        return ((x - trackPaddingPx) / trackWidth).coerceIn(0f, 1f)
    }

    Box(
        modifier = modifier
            .height(sliderHeight)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onValueChange(computeFraction(offset.x, size.width.toFloat()))
                    onValueChangeFinished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        onValueChange(computeFraction(offset.x, size.width.toFloat()))
                    },
                    onDragEnd = {
                        isDragging = false
                        onValueChangeFinished()
                    },
                    onDragCancel = {
                        isDragging = false
                        onValueChangeFinished()
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        onValueChange(computeFraction(change.position.x, size.width.toFloat()))
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width      = size.width
            val centerY    = size.height / 2f
            val trackEnd   = width - trackPaddingPx
            val trackWidth = (trackEnd - trackPaddingPx).coerceAtLeast(1f)
            val currentX   = trackPaddingPx + value.coerceIn(0f, 1f) * trackWidth

            val twoPi = (2 * PI).toFloat()

            val phaseFromPlayback = value.coerceIn(0f, 1f) * waveCount * twoPi
            val totalPhase        = phaseFromPlayback + ambientPhase * ambientStrength

            val taperLen = (wavelengthPx * 0.6f).coerceAtMost(trackWidth * 0.15f)
            val path     = Path()
            var started  = false
            var x = trackPaddingPx
            while (x < trackEnd) {
                val distStart = x - trackPaddingPx
                val distEnd   = trackEnd - x
                val edgeDist  = minOf(distStart, distEnd).coerceAtLeast(0f)
                val taperF    = if (taperLen > 0f) (edgeDist / taperLen).coerceIn(0f, 1f) else 1f
                val smooth    = taperF * taperF * (3f - 2f * taperF)
                val waveY     = centerY + effectiveAmplitude * smooth *
                        sin((x - trackPaddingPx) / wavelengthPx * twoPi - totalPhase)
                if (!started) { path.moveTo(x, waveY); started = true }
                else          { path.lineTo(x, waveY) }
                x += stepPx
            }
            path.lineTo(trackEnd, centerY)

            drawPath(
                path  = path,
                color = inactiveColor,
                style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
            )
            clipRect(left = 0f, top = 0f, right = currentX, bottom = size.height) {
                drawPath(
                    path  = path,
                    color = activeColor,
                    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
                )
            }

            val hs      = handleScale
            val scaledW = handleWidthPx * hs
            val scaledH = handleHeightPx * hs

            drawRoundRect(
                color        = handleColor,
                topLeft      = Offset(currentX - scaledW / 2f, centerY - scaledH / 2f),
                size         = Size(scaledW, scaledH),
                cornerRadius = CornerRadius(scaledW / 2f, scaledW / 2f)
            )
        }
    }
}