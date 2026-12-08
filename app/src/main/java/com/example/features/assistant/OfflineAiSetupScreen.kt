package com.example.features.assistant

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.components.ConfirmDeleteDialog
import com.example.domain.assistant.ModelDownloadManager
import com.example.domain.assistant.ModelDownloadSnapshot
import com.example.domain.assistant.OfflineAiSetupStatus
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkDivider
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.LocalAccentTheme
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningOrange
import java.util.Locale

@Composable
fun OfflineAiSetupScreen(
    snapshot: ModelDownloadSnapshot,
    onRefreshState: () -> Unit,
    onStartOrResumeDownload: () -> Unit,
    onPauseDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onPrepareEngine: () -> Unit,
    onDeleteModel: () -> Unit,
    onBack: () -> Unit,
    isTokenConfigured: Boolean = ModelDownloadManager.isPreconfiguredTokenConfigured()
) {
    val accent = LocalAccentTheme.current
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onRefreshState()
    }

    val statusColor = when (snapshot.status) {
        OfflineAiSetupStatus.READY -> SuccessGreen
        OfflineAiSetupStatus.FAILED -> DangerRed
        OfflineAiSetupStatus.PAUSED, OfflineAiSetupStatus.CANCELLED -> WarningOrange
        OfflineAiSetupStatus.DOWNLOADING,
        OfflineAiSetupStatus.CONNECTING,
        OfflineAiSetupStatus.VERIFYING,
        OfflineAiSetupStatus.PREPARING -> accent.primary
        OfflineAiSetupStatus.READY_TO_DOWNLOAD,
        OfflineAiSetupStatus.NOT_DOWNLOADED -> TextSecondary
    }

    // Show advisory only while model download/preparation is pending, active, or failed — hide once downloaded/ready.
    val showVpnGuidance = snapshot.status != OfflineAiSetupStatus.READY &&
        snapshot.status != OfflineAiSetupStatus.VERIFYING &&
        !(snapshot.status == OfflineAiSetupStatus.PREPARING && snapshot.progressPercent >= 100)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .navigationBarsPadding()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Modern Header with main title + delicate "آفلاین" subtitle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.pillBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Memory,
                    contentDescription = null,
                    tint = accent.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "هوش مصنوعی همراه تک۱",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("offline_ai_header_title")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (snapshot.status == OfflineAiSetupStatus.READY) SuccessGreen else accent.primary)
                    )
                    Text(
                        text = "آفلاین",
                        style = MaterialTheme.typography.labelMedium,
                        color = accent.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("offline_ai_header_subtitle")
                    )
                }
            }
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("subscreen_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "بازگشت",
                    tint = accent.primary
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .testTag("offline_ai_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Model Spec Card
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = DarkSurface,
                    border = BorderStroke(1.dp, DarkDivider.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Memory,
                                contentDescription = null,
                                tint = accent.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${ModelDownloadManager.MODEL_NAME} (LiteRT-LM)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = ModelDownloadManager.MODEL_SOURCE_FILE,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        Text(
                            text = "این مدل رسمی (~۲.۵۹ گیگابایت) فقط یک بار در حافظه خصوصی برنامه دانلود می‌شود و پس از نصب، تمامی گفتگوها و اجرای ابزارهای برنامه‌ریزی به‌صورت ۱۰۰٪ آفلاین روی گوشی انجام می‌شوند.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SpecBadge(
                                label = "حجم تقریبی / فضای آزاد",
                                value = "${formatBytes(snapshot.expectedSizeBytes)} • آزاد: ${formatBytes(snapshot.availableDiskBytes)}",
                                modifier = Modifier.weight(1f)
                            )
                            SpecBadge(
                                label = "حالت اجرایی",
                                value = snapshot.activeBackendLabel.ifBlank { "CPU-Safe (arm64)" },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Preparation & Download Status Card
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = DarkSurface,
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("offline_ai_status_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Card Title: آماده‌سازی هوش مصنوعی + Compact Status Chip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val icon = when (snapshot.status) {
                                OfflineAiSetupStatus.READY -> Icons.Filled.CheckCircle
                                OfflineAiSetupStatus.FAILED -> Icons.Filled.ErrorOutline
                                else -> Icons.Filled.CloudDownload
                            }
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "آماده‌سازی هوش مصنوعی",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("offline_ai_status_card_title")
                            )
                            if (snapshot.totalBytes > 0L || snapshot.downloadedBytes > 0L) {
                                Text(
                                    text = "${snapshot.progressPercent}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = statusColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Gently Animated Red VPN Advisory directly under the card title
                        AnimatedVisibility(
                            visible = showVpnGuidance,
                            enter = fadeIn(animationSpec = tween(250)),
                            exit = fadeOut(animationSpec = tween(250))
                        ) {
                            VpnAdvisoryBanner(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("offline_ai_vpn_warning")
                            )
                        }

                        // Current Detailed Status Pill + Message
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = statusColor.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = snapshot.status.persianTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = statusColor,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("offline_ai_status_title")
                                )
                                Text(
                                    text = snapshot.statusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary
                                )
                            }
                        }

                        if (BuildConfig.DEBUG &&
                            snapshot.status == OfflineAiSetupStatus.FAILED &&
                            !snapshot.debugDiagnostic.isNullOrBlank()
                        ) {
                            Surface(
                                color = DangerRed.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("offline_ai_debug_diagnostic")
                            ) {
                                Text(
                                    text = "Debug: ${snapshot.debugDiagnostic}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DangerRed,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        if (snapshot.isDownloadingOrActive || snapshot.downloadedBytes > 0L) {
                            if (snapshot.totalBytes > 0L) {
                                LinearProgressIndicator(
                                    progress = { (snapshot.progressPercent / 100f).coerceIn(0f, 1f) },
                                    color = statusColor,
                                    trackColor = DarkSurfaceElevated,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .testTag("offline_ai_progress_bar")
                                )
                            } else {
                                LinearProgressIndicator(
                                    color = statusColor,
                                    trackColor = DarkSurfaceElevated,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .testTag("offline_ai_progress_bar")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val sizeText = if (snapshot.totalBytes > 0L) {
                                    "${formatBytes(snapshot.downloadedBytes)} / ${formatBytes(snapshot.totalBytes)}"
                                } else {
                                    "دریافت‌شده: ${formatBytes(snapshot.downloadedBytes)}"
                                }
                                Text(
                                    text = sizeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                                if (snapshot.speedBytesPerSec > 0L && snapshot.status == OfflineAiSetupStatus.DOWNLOADING) {
                                    Text(
                                        text = "${formatBytes(snapshot.speedBytesPerSec)}/s",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent.primary
                                    )
                                }
                            }
                        }

                        if (!snapshot.sha256Hex.isNullOrBlank()) {
                            Text(
                                text = "SHA-256: ${snapshot.sha256Hex.take(16)}...",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }

                        // Primary Action Controls
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            when (snapshot.status) {
                                OfflineAiSetupStatus.NOT_DOWNLOADED,
                                OfflineAiSetupStatus.READY_TO_DOWNLOAD,
                                OfflineAiSetupStatus.PAUSED,
                                OfflineAiSetupStatus.CANCELLED,
                                OfflineAiSetupStatus.FAILED -> {
                                    Button(
                                        onClick = onStartOrResumeDownload,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = accent.primary,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("offline_ai_download_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CloudDownload,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (snapshot.canResume) "ادامه دانلود مدل" else "دانلود و نصب مدل آفلاین",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    if (snapshot.downloadedBytes > 0L) {
                                        OutlinedButton(
                                            onClick = onCancelDownload,
                                            border = BorderStroke(1.dp, WarningOrange.copy(alpha = 0.6f)),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("offline_ai_cancel_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Cancel,
                                                contentDescription = null,
                                                tint = WarningOrange,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("حذف فایل نیمه‌تمام و شروع مجدد", color = WarningOrange)
                                        }
                                    }
                                }

                                OfflineAiSetupStatus.CONNECTING,
                                OfflineAiSetupStatus.DOWNLOADING -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = onPauseDownload,
                                            border = BorderStroke(1.dp, accent.primary),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("offline_ai_pause_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Pause,
                                                contentDescription = null,
                                                tint = accent.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("توقف", color = accent.primary)
                                        }
                                        OutlinedButton(
                                            onClick = onCancelDownload,
                                            border = BorderStroke(1.dp, DangerRed),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("offline_ai_cancel_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Cancel,
                                                contentDescription = null,
                                                tint = DangerRed,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("لغو", color = DangerRed)
                                        }
                                    }
                                }

                                OfflineAiSetupStatus.VERIFYING,
                                OfflineAiSetupStatus.PREPARING -> {
                                    Button(
                                        onClick = onPrepareEngine,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = accent.pillBg,
                                            contentColor = accent.primary
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("offline_ai_prepare_button")
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            color = accent.primary,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("آماده‌سازی موتور LiteRT-LM", fontWeight = FontWeight.Bold)
                                    }
                                }

                                OfflineAiSetupStatus.READY -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = onPrepareEngine,
                                            border = BorderStroke(1.dp, DarkDivider),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("offline_ai_prepare_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Refresh,
                                                contentDescription = null,
                                                tint = TextPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("بررسی موتور", color = TextPrimary)
                                        }
                                        OutlinedButton(
                                            onClick = { showDeleteConfirm = true },
                                            border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.7f)),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("offline_ai_delete_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = null,
                                                tint = DangerRed,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("حذف مدل", color = DangerRed)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Read-Only Automatic Preconfigured Access Status (No manual input or exposed token)
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = DarkSurface,
                    border = BorderStroke(1.dp, DarkDivider.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("offline_ai_auto_token_status")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isTokenConfigured) SuccessGreen.copy(alpha = 0.14f)
                                    else accent.pillBg
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = if (isTokenConfigured) SuccessGreen else accent.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (isTokenConfigured) {
                                    "دسترسی امن مخزن به‌صورت خودکار فعال است"
                                } else {
                                    "دانلود خودکار بدون نیاز به تنظیمات دستی"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isTokenConfigured) {
                                    "احراز هویت مخزن به‌صورت مخفی و فقط‌خواندنی از پیکربندی برنامه انجام می‌شود."
                                } else {
                                    "دسترسی مدل به‌صورت خودکار انجام می‌شود و نیازی به وارد کردن توکن توسط کاربر نیست."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        ConfirmDeleteDialog(
            title = "حذف مدل آفلاین",
            message = "فایل مدل Gemma 4 E2B-it (~۲.۵۹ گیگابایت) از حافظه خصوصی برنامه حذف می‌شود و تا زمان دانلود مجدد، گفتگوی عمومی آفلاین غیرفعال خواهد شد. ادامه می‌دهید؟",
            onConfirm = {
                onDeleteModel()
                showDeleteConfirm = false
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

@Composable
private fun VpnAdvisoryBanner(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "vpn_advisory_pulse")
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.62f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "vpn_pulse_alpha"
    )

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = DangerRed.copy(alpha = 0.08f + (pulseAlpha * 0.07f)),
        border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.35f + (pulseAlpha * 0.35f))),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = "هشدار فیلترشکن",
                tint = DangerRed,
                modifier = Modifier
                    .size(18.dp)
                    .alpha(pulseAlpha)
            )
            Text(
                text = "⚠ برای دانلود مدل، فیلترشکن را روشن کنید.",
                style = MaterialTheme.typography.bodySmall,
                color = DangerRed,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SpecBadge(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = DarkSurfaceElevated,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "۰ مگابایت"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        val kb = bytes / 1024.0
        String.format(Locale.US, "%.0f KB", kb)
    }
}
