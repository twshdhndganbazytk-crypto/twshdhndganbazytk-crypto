package com.example.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.DarkDivider
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.LocalAccentTheme
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.Tak1LuxuryColors
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.utilities.PersianTextUtils

private val MyketCyanBlue = Color(0xFF0091EA)

@Composable
fun ReviewDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val accent = LocalAccentTheme.current
    val isDark = LocalIsDarkTheme.current

    var selectedStars by remember { mutableIntStateOf(0) }
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        visible = true
    }

    val entranceScale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.92f,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "review_dialog_scale"
    )
    val entranceAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "review_dialog_alpha"
    )

    val cardBg = if (isDark) Tak1LuxuryColors.ObsidianCard else DarkSurface
    val innerWellBg = if (isDark) Tak1LuxuryColors.ObsidianElevated else DarkSurfaceElevated
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            Tak1LuxuryColors.GoldPrimary.copy(alpha = if (isDark) 0.55f else 0.45f),
            accent.primary.copy(alpha = 0.45f),
            MyketCyanBlue.copy(alpha = 0.40f)
        )
    )

    val ratingFeedbackText = when (selectedStars) {
        1 -> "نیاز به بهبود دارد — دیدگاهتان را بنویسید"
        2 -> "می‌تواند بهتر شود — پیشنهادتان ارزشمند است"
        3 -> "تجربه خوب — نظرتان به ما کمک می‌کند"
        4 -> "عالی! خوشحالیم همراه تک۱ برایتان مفید بوده"
        5 -> "فوق‌العاده! ممنون از انرژی و همراهی شما ✨"
        else -> "به تجربه خود از ۱ تا ۵ ستاره امتیاز دهید"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = cardBg,
            border = BorderStroke(1.2.dp, borderBrush),
            tonalElevation = 8.dp,
            shadowElevation = 18.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .padding(horizontal = 20.dp)
                .scale(entranceScale)
                .alpha(entranceAlpha)
                .testTag("review_dialog")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Tak1LuxuryColors.GoldPrimary.copy(alpha = if (isDark) 0.22f else 0.14f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.5f, 54.dp.toPx()),
                                radius = 150.dp.toPx()
                            ),
                            radius = 150.dp.toPx(),
                            center = Offset(size.width * 0.5f, 54.dp.toPx())
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    MyketCyanBlue.copy(alpha = if (isDark) 0.12f else 0.08f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.18f, size.height * 0.85f),
                                radius = 130.dp.toPx()
                            ),
                            radius = 130.dp.toPx(),
                            center = Offset(size.width * 0.18f, size.height * 0.85f)
                        )
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Myket Exclusive Badge Pill
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MyketCyanBlue.copy(alpha = if (isDark) 0.18f else 0.11f),
                        border = BorderStroke(1.dp, MyketCyanBlue.copy(alpha = 0.42f)),
                        modifier = Modifier.testTag("review_myket_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = null,
                                tint = MyketCyanBlue,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "انتشار اختصاصی در مایکت",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isDark) Color(0xFF7AD3FF) else Color(0xFF006DB3),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Layered Hero Emblem
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Tak1LuxuryColors.GoldPrimary,
                                        accent.primary
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "ستاره امتیاز همراه تک۱",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "امتیاز و نظر در مایکت",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "نظر شما درباره همراه تک۱ به ما انگیزه و جهت می‌دهد. لطفاً تجربه خود را در صفحه مایکت برنامه به اشتراک بگذارید.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    // Interactive 5-Star Rating Strip
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = innerWellBg,
                        border = BorderStroke(
                            1.dp,
                            if (selectedStars > 0) {
                                Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.45f)
                            } else {
                                DarkDivider
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                (1..5).forEach { star ->
                                    val isFilled = star <= selectedStars
                                    val starScale by animateFloatAsState(
                                        targetValue = if (isFilled) 1.16f else 1f,
                                        animationSpec = spring(
                                            dampingRatio = 0.55f,
                                            stiffness = Spring.StiffnessMedium
                                        ),
                                        label = "star_scale_$star"
                                    )
                                    val starColor by animateColorAsState(
                                        targetValue = if (isFilled) {
                                            Tak1LuxuryColors.GoldBright
                                        } else {
                                            TextSecondary.copy(alpha = 0.55f)
                                        },
                                        animationSpec = tween(180),
                                        label = "star_color_$star"
                                    )
                                    val persianStar = PersianTextUtils.formatInt(star, usePersianDigits = true)
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .minimumInteractiveComponentSize()
                                            .clip(CircleShape)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                                role = Role.Button,
                                                onClick = { selectedStars = star }
                                            )
                                            .semantics {
                                                contentDescription = "امتیاز $persianStar ستاره"
                                            }
                                            .testTag("review_star_$star"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isFilled) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                            contentDescription = null,
                                            tint = starColor,
                                            modifier = Modifier
                                                .size(32.dp)
                                                .scale(starScale)
                                        )
                                    }
                                }
                            }

                            AnimatedContent(
                                targetState = ratingFeedbackText,
                                transitionSpec = {
                                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                                },
                                label = "rating_feedback_transition"
                            ) { label ->
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selectedStars > 0) {
                                        Tak1LuxuryColors.GoldPrimary
                                    } else {
                                        TextSecondary
                                    },
                                    fontWeight = if (selectedStars > 0) FontWeight.SemiBold else FontWeight.Normal,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.testTag("review_rating_label")
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Primary Myket Action Button
                    Button(
                        onClick = {
                            MyketReviewHelper.openMyketReview(context)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("review_submit_myket_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(MyketCyanBlue, accent.primary, accent.secondary)
                                    ),
                                    shape = RoundedCornerShape(16.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RateReview,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "ثبت نظر در مایکت",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.88f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("review_dismiss_button")
                    ) {
                        Text(
                            text = "فعلاً نه، بعداً",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}
