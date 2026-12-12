package com.example.features.activation

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.Tak1LuxuryColors
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun rememberActivationMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) > 0f
        }.getOrDefault(true)
    }
}

@Composable
internal fun rememberActivationLoopPhaseState(
    enabled: Boolean,
    durationMillis: Int = 5200,
    label: String = "activationLoopPhase"
): State<Float> {
    if (!enabled) {
        return remember { mutableFloatStateOf(0.28f) }
    }
    val transition = rememberInfiniteTransition(label = label)
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "${label}_float"
    )
}

internal fun Modifier.animatedShimmerBorder(
    colors: List<Color>,
    cornerRadius: Dp,
    strokeWidth: Dp,
    phaseProvider: () -> Float
): Modifier = drawWithContent {
    drawContent()
    val phase = phaseProvider()
    val strokePx = strokeWidth.toPx()
    val radiusPx = cornerRadius.toPx()
    val w = size.width
    val h = size.height
    if (w > 0f && h > 0f) {
        val shift = (phase * 2f - 0.5f) * w
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = colors,
                start = Offset(shift, 0f),
                end = Offset(shift + w * 0.85f, h)
            ),
            topLeft = Offset(strokePx / 2f, strokePx / 2f),
            size = Size(w - strokePx, h - strokePx),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = Stroke(width = strokePx)
        )
    }
}

@Composable
internal fun AuroraMeshCardBackground(
    primaryColor: Color,
    secondaryColor: Color,
    highlightColor: Color,
    phaseProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val phase = phaseProvider()

        val angleRad = phase * 2f * PI.toFloat()
        val orb1Center = Offset(
            x = w * (0.22f + 0.12f * cos(angleRad)),
            y = h * (0.28f + 0.14f * sin(angleRad))
        )
        val orb2Center = Offset(
            x = w * (0.78f + 0.10f * sin(angleRad + 1.2f)),
            y = h * (0.70f + 0.14f * cos(angleRad + 0.8f))
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryColor.copy(alpha = 0.28f),
                    primaryColor.copy(alpha = 0.08f),
                    Color.Transparent
                ),
                center = orb1Center,
                radius = w * 0.62f
            ),
            radius = w * 0.62f,
            center = orb1Center
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    highlightColor.copy(alpha = 0.24f),
                    secondaryColor.copy(alpha = 0.09f),
                    Color.Transparent
                ),
                center = orb2Center,
                radius = w * 0.56f
            ),
            radius = w * 0.56f,
            center = orb2Center
        )

        drawArc(
            color = primaryColor.copy(alpha = 0.14f),
            startAngle = 195f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(w * 0.58f, -h * 0.38f),
            size = Size(w * 0.65f, w * 0.65f),
            style = Stroke(width = 1.2.dp.toPx())
        )
        drawArc(
            color = highlightColor.copy(alpha = 0.12f),
            startAngle = 200f,
            sweepAngle = 95f,
            useCenter = false,
            topLeft = Offset(w * 0.66f, -h * 0.24f),
            size = Size(w * 0.48f, w * 0.48f),
            style = Stroke(width = 1.dp.toPx())
        )

        val particles = listOf(
            Triple(0.14f, 0.32f, 0.0f),
            Triple(0.36f, 0.72f, 1.4f),
            Triple(0.64f, 0.25f, 2.7f),
            Triple(0.84f, 0.62f, 4.1f),
            Triple(0.50f, 0.50f, 5.2f)
        )
        particles.forEach { (px, py, offset) ->
            val twinkle = 0.35f + 0.65f * ((sin(angleRad * 2f + offset) + 1f) * 0.5f)
            val driftY = 6.dp.toPx() * cos(angleRad + offset)
            val center = Offset(w * px, h * py + driftY)
            drawCircle(
                color = highlightColor.copy(alpha = 0.34f * twinkle),
                radius = 2.2.dp.toPx(),
                center = center
            )
        }

        val sweepX = (phase * 1.8f - 0.4f) * w
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.10f),
                    Color.Transparent
                ),
                start = Offset(sweepX - w * 0.18f, 0f),
                end = Offset(sweepX + w * 0.18f, h)
            ),
            start = Offset(sweepX, 0f),
            end = Offset(sweepX - w * 0.24f, h),
            strokeWidth = w * 0.22f
        )
    }
}

@Composable
internal fun GoldLuxuryCardCanvas(
    phaseProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val phase = phaseProvider()

        val angleRad = phase * 2f * PI.toFloat()
        val spotlightCenter = Offset(
            x = w * (0.24f + 0.09f * cos(angleRad)),
            y = h * (0.38f + 0.12f * sin(angleRad))
        )
        val secondaryGlowCenter = Offset(
            x = w * (0.86f + 0.06f * sin(angleRad)),
            y = h * (0.22f + 0.10f * cos(angleRad))
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Tak1LuxuryColors.GoldBright.copy(alpha = 0.22f),
                    Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.08f),
                    Color.Transparent
                ),
                center = spotlightCenter,
                radius = w * 0.58f
            ),
            radius = w * 0.58f,
            center = spotlightCenter
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.16f),
                    Color.Transparent
                ),
                center = secondaryGlowCenter,
                radius = w * 0.42f
            ),
            radius = w * 0.42f,
            center = secondaryGlowCenter
        )

        drawArc(
            color = Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.18f),
            startAngle = 155f,
            sweepAngle = 120f,
            useCenter = false,
            topLeft = Offset(-w * 0.14f, -h * 0.42f),
            size = Size(w * 0.62f, w * 0.62f),
            style = Stroke(width = 1.dp.toPx())
        )
        drawArc(
            color = Tak1LuxuryColors.GoldBright.copy(alpha = 0.12f),
            startAngle = 165f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = Offset(-w * 0.07f, -h * 0.28f),
            size = Size(w * 0.46f, w * 0.46f),
            style = Stroke(width = 0.9.dp.toPx())
        )

        val motes = listOf(
            Triple(0.18f, 0.26f, 0.3f),
            Triple(0.39f, 0.78f, 1.7f),
            Triple(0.58f, 0.34f, 3.1f),
            Triple(0.74f, 0.68f, 4.4f),
            Triple(0.90f, 0.42f, 5.5f)
        )
        motes.forEach { (mx, my, offset) ->
            val pulse = 0.25f + 0.75f * ((sin(angleRad * 2f + offset) + 1f) * 0.5f)
            val dy = 5.dp.toPx() * sin(angleRad + offset)
            drawCircle(
                color = Tak1LuxuryColors.GoldBright.copy(alpha = 0.45f * pulse),
                radius = 1.9.dp.toPx(),
                center = Offset(w * mx, h * my + dy)
            )
        }

        val sweep = (phase * 1.9f - 0.45f) * w
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Tak1LuxuryColors.GoldBright.copy(alpha = 0.12f),
                    Color.Transparent
                ),
                start = Offset(sweep - w * 0.16f, 0f),
                end = Offset(sweep + w * 0.16f, h)
            ),
            start = Offset(sweep, 0f),
            end = Offset(sweep - w * 0.22f, h),
            strokeWidth = w * 0.20f
        )
    }
}

@Composable
internal fun OrbitalHaloIconBadge(
    primaryColor: Color,
    secondaryColor: Color,
    phaseProvider: () -> Float,
    size: Dp = 54.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = Modifier.size(size + 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val phase = phaseProvider()
            val breath = 1f + 0.045f * sin(phase * 2f * PI.toFloat())
            val radius = (this.size.minDimension / 2f) * breath
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.28f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius * 1.15f
                ),
                radius = radius * 1.15f,
                center = center
            )

            rotate(degrees = phase * 360f, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            primaryColor.copy(alpha = 0.85f),
                            secondaryColor.copy(alpha = 0.9f),
                            Color.Transparent
                        )
                    ),
                    startAngle = 0f,
                    sweepAngle = 250f,
                    useCenter = false,
                    topLeft = Offset(center.x - radius + 2.dp.toPx(), center.y - radius + 2.dp.toPx()),
                    size = Size((radius - 2.dp.toPx()) * 2f, (radius - 2.dp.toPx()) * 2f),
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            rotate(degrees = -phase * 360f + 120f, pivot = center) {
                drawArc(
                    color = secondaryColor.copy(alpha = 0.45f),
                    startAngle = 20f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(center.x - radius + 5.dp.toPx(), center.y - radius + 5.dp.toPx()),
                    size = Size((radius - 5.dp.toPx()) * 2f, (radius - 5.dp.toPx()) * 2f),
                    style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        Box(
            modifier = Modifier.size(size),
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

@Composable
internal fun ShimmerSheenOverlay(
    phaseProvider: () -> Float,
    sheenColor: Color = Color.White,
    cornerRadius: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val phase = phaseProvider()
        val sweepCenter = (phase * 2.1f - 0.55f) * w
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    sheenColor.copy(alpha = 0.18f),
                    Color.Transparent
                ),
                start = Offset(sweepCenter - w * 0.14f, 0f),
                end = Offset(sweepCenter + w * 0.14f, h)
            ),
            start = Offset(sweepCenter, 0f),
            end = Offset(sweepCenter - w * 0.18f, h),
            strokeWidth = w * 0.18f
        )
    }
}

@Composable
internal fun FreeTimelineStepRow(
    stepNumber: String,
    text: String,
    accentColor: Color,
    showConnector: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxHeight()
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.18f))
                    .border(1.dp, accentColor.copy(alpha = 0.65f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stepNumber,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                )
            }
            if (showConnector) {
                Box(
                    modifier = Modifier
                        .width(1.5.dp)
                        .weight(1f)
                        .padding(vertical = 2.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.55f),
                                    accentColor.copy(alpha = 0.12f)
                                )
                            )
                        )
                )
            }
        }

        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary.copy(alpha = 0.92f),
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .weight(1f)
                .padding(top = 2.dp, bottom = if (showConnector) 8.dp else 0.dp)
        )
    }
}

@Composable
internal fun LuxuryFeatureRow(
    icon: ImageVector,
    text: String,
    accentColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = accentColor.copy(alpha = 0.14f),
            border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.42f)),
            modifier = Modifier.size(26.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
    }
}
