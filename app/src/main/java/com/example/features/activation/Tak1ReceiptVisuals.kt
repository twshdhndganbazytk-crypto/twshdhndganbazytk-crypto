package com.example.features.activation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.Tak1LuxuryColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun Tak1StudioBrandHeader(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(48.dp)
                .testTag("receipt_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "بازگشت",
                tint = Tak1LuxuryColors.SilverPrimary
            )
        }

        // Persian App Brand (RTL start/center-right)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = "همراه تک۱",
                style = MaterialTheme.typography.titleLarge,
                color = Tak1LuxuryColors.SilverPrimary,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "هوش مصنوعی، همیشه همراه شما",
                style = MaterialTheme.typography.labelSmall,
                color = Tak1LuxuryColors.SilverMuted
            )
        }

        Box(
            modifier = Modifier
                .width(1.dp)
                .height(34.dp)
                .background(Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.5f))
        )

        // TAK1 Game Studio Wordmark
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(horizontal = 10.dp)
                .testTag("receipt_studio_header")
        ) {
            Text(
                text = "TAK1",
                style = MaterialTheme.typography.titleLarge.copy(fontStyle = FontStyle.Italic),
                color = Tak1LuxuryColors.GoldBright,
                fontWeight = FontWeight.Black
            )
            Text(
                text = "Game Studio",
                style = MaterialTheme.typography.labelSmall,
                color = Tak1LuxuryColors.GoldPrimary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
internal fun Tak1SuccessCelebrationHero(
    centerGlowAlpha: Float,
    ringSweepProgress: Float,
    checkPathProgress: Float,
    particlesAlpha: Float,
    shimmerPulse: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(168.dp)
            .testTag("receipt_hero_celebration"),
        contentAlignment = Alignment.Center
    ) {
        // Stage 2 & 5: Golden radial glow + fine golden particles
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val glowRadius = size.minDimension * 0.48f

            if (centerGlowAlpha > 0f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Tak1LuxuryColors.GoldBright.copy(alpha = 0.36f * centerGlowAlpha),
                            Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.14f * centerGlowAlpha),
                            Color.Transparent
                        ),
                        center = center,
                        radius = glowRadius
                    ),
                    radius = glowRadius,
                    center = center
                )
            }

            // Diagonal golden orbit arc
            if (ringSweepProgress > 0.2f) {
                rotate(degrees = -18f, pivot = center) {
                    drawOval(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Tak1LuxuryColors.GoldBright.copy(alpha = 0.72f * ringSweepProgress),
                                Color.Transparent
                            )
                        ),
                        topLeft = Offset(center.x - 74.dp.toPx(), center.y - 24.dp.toPx()),
                        size = Size(148.dp.toPx(), 48.dp.toPx()),
                        style = Stroke(width = 1.8.dp.toPx())
                    )
                }
            }

            // Fine golden particles around the success symbol
            if (particlesAlpha > 0f) {
                val particleAngles = listOf(12f, 46f, 84f, 132f, 168f, 210f, 255f, 298f, 336f)
                particleAngles.forEachIndexed { idx, deg ->
                    val rad = (deg * PI / 180.0).toFloat()
                    val dist = (58 + (idx % 3) * 9).dp.toPx()
                    val px = center.x + cos(rad) * dist
                    val py = center.y + sin(rad) * dist
                    val radius = if (idx % 2 == 0) 2.8.dp.toPx() else 1.8.dp.toPx()
                    val twinkle = (0.55f + 0.45f * sin(shimmerPulse + idx)).coerceIn(0.3f, 1f)
                    drawCircle(
                        color = Tak1LuxuryColors.GoldBright.copy(alpha = particlesAlpha * twinkle),
                        radius = radius,
                        center = Offset(px, py)
                    )
                }
            }
        }

        // Stage 3: Glowing metallic gold circular ring forming cleanly
        Canvas(modifier = Modifier.size(104.dp)) {
            drawCircle(
                color = Color(0xFF0A0C12),
                radius = size.minDimension / 2f - 4.dp.toPx()
            )
            if (ringSweepProgress > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Tak1LuxuryColors.GoldBright,
                            Tak1LuxuryColors.GoldPrimary,
                            Tak1LuxuryColors.GoldDeep,
                            Tak1LuxuryColors.GoldBright
                        )
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * ringSweepProgress,
                    useCenter = false,
                    style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        // Stage 4: Animated green checkmark inside the dark golden circle
        Canvas(
            modifier = Modifier
                .size(52.dp)
                .testTag("receipt_green_checkmark")
        ) {
            if (checkPathProgress > 0f) {
                val fullPath = Path().apply {
                    moveTo(size.width * 0.16f, size.height * 0.54f)
                    lineTo(size.width * 0.42f, size.height * 0.78f)
                    lineTo(size.width * 0.86f, size.height * 0.24f)
                }
                val segment = Path()
                val measure = PathMeasure()
                measure.setPath(fullPath, false)
                measure.getSegment(0f, measure.length * checkPathProgress, segment, true)
                drawPath(
                    path = segment,
                    color = SuccessGreen,
                    style = Stroke(
                        width = 6.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }
    }
}

@Composable
internal fun Tak1SuccessBannerPill(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("receipt_success_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DoubleGoldHairline(modifier = Modifier.weight(0.14f))

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Tak1LuxuryColors.ObsidianCard.copy(alpha = 0.94f),
            border = BorderStroke(
                1.2.dp,
                Brush.linearGradient(
                    colors = listOf(
                        Tak1LuxuryColors.GoldBright,
                        Tak1LuxuryColors.GoldPrimary,
                        Tak1LuxuryColors.GoldDeep
                    )
                )
            ),
            shadowElevation = 6.dp,
            modifier = Modifier.weight(0.72f)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "پرداخت با موفقیت انجام شد",
                    style = MaterialTheme.typography.titleMedium,
                    color = Tak1LuxuryColors.SilverPrimary,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "خرید دائمی شما با موفقیت تأیید شد",
                    style = MaterialTheme.typography.bodySmall,
                    color = Tak1LuxuryColors.GoldBright,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }
        }

        DoubleGoldHairline(modifier = Modifier.weight(0.14f))
    }
}

@Composable
private fun DoubleGoldHairline(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.7f))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.45f))
        )
    }
}

@Composable
internal fun Tak1GoldenLaurelSeal(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(width = 104.dp, height = 88.dp)
            .testTag("receipt_stamp_badge"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h * 0.56f
            val wreathStroke = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
            val goldBrush = Brush.linearGradient(
                colors = listOf(Tak1LuxuryColors.GoldBright, Tak1LuxuryColors.GoldPrimary, Tak1LuxuryColors.GoldDeep)
            )
            // Left and right golden laurel arcs
            drawArc(
                brush = goldBrush,
                startAngle = 115f,
                sweepAngle = 120f,
                useCenter = false,
                topLeft = Offset(cx - 42.dp.toPx(), cy - 32.dp.toPx()),
                size = Size(84.dp.toPx(), 64.dp.toPx()),
                style = wreathStroke
            )
            drawArc(
                brush = goldBrush,
                startAngle = -55f,
                sweepAngle = 120f,
                useCenter = false,
                topLeft = Offset(cx - 42.dp.toPx(), cy - 32.dp.toPx()),
                size = Size(84.dp.toPx(), 64.dp.toPx()),
                style = wreathStroke
            )
            // Small crown silhouette at top center
            val crown = Path().apply {
                moveTo(cx - 10.dp.toPx(), 16.dp.toPx())
                lineTo(cx - 12.dp.toPx(), 7.dp.toPx())
                lineTo(cx - 4.dp.toPx(), 12.dp.toPx())
                lineTo(cx, 5.dp.toPx())
                lineTo(cx + 4.dp.toPx(), 12.dp.toPx())
                lineTo(cx + 12.dp.toPx(), 7.dp.toPx())
                lineTo(cx + 10.dp.toPx(), 16.dp.toPx())
                close()
            }
            drawPath(crown, color = Tak1LuxuryColors.GoldBright)
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 8.dp)
        ) {
            Text(
                text = "خرید دائمی",
                style = MaterialTheme.typography.labelSmall,
                color = Tak1LuxuryColors.GoldBright,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "تأیید شد",
                style = MaterialTheme.typography.labelSmall,
                color = Tak1LuxuryColors.GoldBright,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
internal fun Tak1ReceiptInfoRowItem(
    row: ReceiptDisplayRow,
    modifier: Modifier = Modifier
) {
    val iconVector = iconForKind(row.iconKind)
    val iconTint = if (row.valueTone == ReceiptValueTone.GREEN) {
        SuccessGreen
    } else {
        Tak1LuxuryColors.GoldPrimary
    }
    val valueColor = when (row.valueTone) {
        ReceiptValueTone.GREEN -> SuccessGreen
        ReceiptValueTone.GOLD -> Tak1LuxuryColors.GoldBright
        ReceiptValueTone.NORMAL -> Tak1LuxuryColors.SilverPrimary
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = row.label,
                style = MaterialTheme.typography.bodySmall,
                color = Tak1LuxuryColors.SilverMuted
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Text(
            text = row.value,
            style = MaterialTheme.typography.bodySmall,
            color = valueColor,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun iconForKind(kind: ReceiptRowIconKind): ImageVector = when (kind) {
    ReceiptRowIconKind.STATUS_CHECK -> Icons.Filled.CheckCircle
    ReceiptRowIconKind.PRODUCT -> Icons.Filled.Inventory2
    ReceiptRowIconKind.PURCHASE_TYPE -> Icons.Filled.ShoppingCart
    ReceiptRowIconKind.AMOUNT -> Icons.Filled.MonetizationOn
    ReceiptRowIconKind.CURRENCY -> Icons.Filled.Payments
    ReceiptRowIconKind.STORE -> Icons.Filled.Storefront
    ReceiptRowIconKind.DATE -> Icons.Filled.CalendarMonth
    ReceiptRowIconKind.TIME -> Icons.Filled.AccessTime
    ReceiptRowIconKind.PRODUCT_ID -> Icons.Filled.QrCode2
    ReceiptRowIconKind.RECEIPT_ID -> Icons.Filled.ReceiptLong
    ReceiptRowIconKind.ORDER_ID -> Icons.Filled.ConfirmationNumber
    ReceiptRowIconKind.TRANSACTION_ID -> Icons.Filled.ConfirmationNumber
    ReceiptRowIconKind.ACCESS_SHIELD -> Icons.Filled.VerifiedUser
}
