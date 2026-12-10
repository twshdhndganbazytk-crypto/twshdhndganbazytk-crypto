package com.example.features.drawer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.R
import com.example.components.SubScreenTopBar
import com.example.data.activation.Tak1ActivationState
import com.example.data.activation.Tak1FreeRequestStatus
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
import kotlinx.coroutines.delay

object Tak1ContactConfig {
    const val SUPPORT_EMAIL = Tak1SupportContactHelper.SUPPORT_EMAIL
    const val EMAIL_SUBJECT = Tak1SupportContactHelper.GENERAL_EMAIL_SUBJECT
    const val EITAA_ID = Tak1SupportContactHelper.EITAA_ID
    const val EITAA_URL = Tak1SupportContactHelper.EITAA_URL

    fun buildInitialMessageBody(versionName: String = BuildConfig.VERSION_NAME): String =
        Tak1SupportContactHelper.buildCategoryMessageBody(
            category = Tak1ContactCategory.GENERAL_SUPPORT,
            versionName = versionName
        )
}

@Composable
fun DrawerSupportScreen(
    onBack: () -> Unit,
    initialTab: Int = 0,
    activationState: Tak1ActivationState = Tak1ActivationState(),
    onRecordFreeRequestPrepared: (fullName: String, phone: String) -> Unit = { _, _ -> },
    onUpdateFreeRequestStatus: (Tak1FreeRequestStatus) -> Unit = {},
    onConfirmFreeRequestSent: () -> Unit = {
        onUpdateFreeRequestStatus(Tak1FreeRequestStatus.WAITING_OWNER_REVIEW)
    },
    onOpenActivationScreen: () -> Unit = {}
) {
    val context = LocalContext.current
    val accent = LocalAccentTheme.current

    var activeTab by rememberSaveable(initialTab) { mutableIntStateOf(initialTab) }
    var preferredFreeChannel by rememberSaveable { mutableStateOf<FreeActivationChannel?>(null) }
    var bugReportChannel by rememberSaveable { mutableStateOf<FreeActivationChannel?>(null) }

    val handleBack: () -> Unit = {
        if (activeTab == 1 && initialTab == 0) {
            preferredFreeChannel = null
            activeTab = 0
        } else {
            onBack()
        }
    }

    BackHandler(onBack = handleBack)

    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var isFeedbackWarning by remember { mutableStateOf(false) }

    LaunchedEffect(feedbackMessage) {
        if (feedbackMessage != null) {
            delay(3800L)
            feedbackMessage = null
            isFeedbackWarning = false
        }
    }

    var emailNotInstalledMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var eitaaBugGuideMessage by rememberSaveable { mutableStateOf<String?>(null) }
    val eitaaInstalled = remember(context) { Tak1SupportContactHelper.isEitaaInstalled(context) }

    fun sendValidatedBugReportViaEmail(
        fullName: String,
        phone11: String,
        description: String
    ) {
        val body = Tak1SupportContactHelper.buildBugReportMessageBody(
            fullName = fullName,
            phone11Digits = phone11,
            problemDescription = description
        )
        when (
            Tak1SupportContactHelper.launchEmailClient(
                context = context,
                email = Tak1ContactConfig.SUPPORT_EMAIL,
                subject = Tak1ContactCategory.BUG_REPORT.emailSubject,
                body = body
            )
        ) {
            EmailLaunchOutcome.Opened -> {
                emailNotInstalledMessage = null
                isFeedbackWarning = false
                feedbackMessage = "برنامه ایمیل با متن کامل گزارش مشکل باز شد؛ لطفاً دکمه ارسال را بزنید."
            }
            EmailLaunchOutcome.NoEmailAppInstalled -> {
                Tak1SupportContactHelper.copyToClipboard(context, "گزارش مشکل همراه تک۱", body)
                emailNotInstalledMessage =
                    "برنامه ایمیل روی گوشی نصب نیست. متن گزارش مشکل کپی شد؛ می‌توانید از کارت ایتا استفاده کنید."
                isFeedbackWarning = true
                feedbackMessage = "برنامه ایمیلی یافت نشد؛ متن گزارش در کلیپ‌بورد کپی شد."
            }
        }
    }

    fun sendValidatedBugReportViaEitaa(
        fullName: String,
        phone11: String,
        description: String
    ) {
        val body = Tak1SupportContactHelper.buildBugReportMessageBody(
            fullName = fullName,
            phone11Digits = phone11,
            problemDescription = description
        )
        Tak1SupportContactHelper.copyToClipboard(context, "گزارش مشکل همراه تک۱", body)
        when (Tak1SupportContactHelper.launchEitaaSupport(context, Tak1ContactConfig.EITAA_URL)) {
            EitaaLaunchOutcome.OpenedInEitaa -> {
                eitaaBugGuideMessage =
                    "متن گزارش مشکل کپی شد و برنامه ایتا باز گردید. توجه: پیام هنوز ارسال نشده است؛ داخل گفت‌وگوی پشتیبانی Paste و دکمه ارسال را بزنید."
                isFeedbackWarning = false
                feedbackMessage = "متن گزارش کپی شد؛ در ایتا Paste و ارسال کنید."
            }
            EitaaLaunchOutcome.OpenedInBrowser -> {
                eitaaBugGuideMessage =
                    "متن گزارش مشکل کپی شد؛ چون ایتا نصب نیست صفحه پشتیبانی در مرورگر باز شد. متن را Paste و ارسال کنید."
                isFeedbackWarning = true
                feedbackMessage = "متن کپی شد؛ مرورگر برای ارسال پیام در ایتا باز شد."
            }
            EitaaLaunchOutcome.Failed -> {
                eitaaBugGuideMessage =
                    "متن گزارش کپی شد، اما برنامه ایتا یا مرورگر روی دستگاه یافت نشد."
                isFeedbackWarning = true
                feedbackMessage = "متن گزارش کپی شد؛ امکان باز کردن خودکار ایتا وجود نداشت."
            }
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DarkBackground)
                .navigationBarsPadding()
                .imePadding()
                .testTag("drawer_support_screen"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SubScreenTopBar(
                title = if (activeTab == 1) "درخواست فعال‌سازی رایگان هوش مصنوعی" else "ارتباط با ما",
                onBack = handleBack
            )

            AnimatedVisibility(
                visible = feedbackMessage != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                feedbackMessage?.let { msg ->
                    val bannerColor = if (isFeedbackWarning) WarningOrange else SuccessGreen
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = bannerColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("contact_feedback_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isFeedbackWarning) Icons.Filled.Info else Icons.Filled.Check,
                                contentDescription = null,
                                tint = bannerColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = bannerColor,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            if (activeTab == 1) {
                FreeActivationRequestFlow(
                    activationState = activationState,
                    preferredChannel = preferredFreeChannel,
                    onRecordFreeRequestPrepared = onRecordFreeRequestPrepared,
                    onConfirmFreeRequestSent = onConfirmFreeRequestSent,
                    onOpenActivationScreen = onOpenActivationScreen,
                    onFeedbackBanner = { msg ->
                        isFeedbackWarning = false
                        feedbackMessage = msg
                    },
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .weight(1f)
                        .testTag("contact_lazy_column"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // Card 1 (Primary): Email with official Gmail logo & 2 embedded options
                    item {
                        EmailContactCard(
                            emailNotInstalledMessage = emailNotInstalledMessage,
                            accentPrimary = accent.primary,
                            onSelectBugReport = { bugReportChannel = FreeActivationChannel.EMAIL },
                            onSelectFreeAiUnlock = {
                                preferredFreeChannel = FreeActivationChannel.EMAIL
                                activeTab = 1
                            }
                        )
                    }

                    // Card 2 (Secondary / Alternative): Eitaa with official Eitaa logo & 2 embedded options
                    item {
                        EitaaContactCard(
                            eitaaInstalled = eitaaInstalled,
                            eitaaBugGuideMessage = eitaaBugGuideMessage,
                            accentPrimary = accent.primary,
                            accentSecondary = accent.secondary,
                            onSelectBugReport = { bugReportChannel = FreeActivationChannel.EITAA },
                            onSelectFreeAiUnlock = {
                                preferredFreeChannel = FreeActivationChannel.EITAA
                                activeTab = 1
                            }
                        )
                    }
                }
            }
        }

        bugReportChannel?.let { channel ->
            BugReportFormDialog(
                channel = channel,
                initialName = activationState.freeRequestName,
                initialPhone = activationState.freeRequestPhone,
                accentPrimary = accent.primary,
                accentSecondary = accent.secondary,
                onSubmitValidated = { validName, validPhone, validDesc ->
                    bugReportChannel = null
                    when (channel) {
                        FreeActivationChannel.EMAIL ->
                            sendValidatedBugReportViaEmail(validName, validPhone, validDesc)
                        FreeActivationChannel.EITAA ->
                            sendValidatedBugReportViaEitaa(validName, validPhone, validDesc)
                    }
                },
                onDismiss = { bugReportChannel = null }
            )
        }
    }
}

@Composable
private fun EmailContactCard(
    emailNotInstalledMessage: String?,
    accentPrimary: Color,
    onSelectBugReport: () -> Unit,
    onSelectFreeAiUnlock: () -> Unit
) {
    var hasEntered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { hasEntered = true }

    val revealAlpha by animateFloatAsState(
        targetValue = if (hasEntered) 1f else 0.88f,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "email_card_alpha"
    )
    val revealOffsetY by animateFloatAsState(
        targetValue = if (hasEntered) 0f else 14f,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "email_card_offset"
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = DarkSurface,
        tonalElevation = 2.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.5.dp, accentPrimary.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = revealAlpha
                translationY = revealOffsetY
            }
            .testTag("contact_email_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ContactChannelLogoBadge(
                    drawableResId = R.drawable.logo_contact_gmail,
                    contentDescription = "لوگوی رسمی جیمیل برای ارتباط از طریق ایمیل",
                    borderColor = accentPrimary.copy(alpha = 0.35f),
                    logoTestTag = "contact_gmail_logo"
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(accentPrimary.copy(alpha = 0.2f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                            .testTag("email_primary_badge")
                    ) {
                        Text(
                            text = "روش اصلی",
                            style = MaterialTheme.typography.labelSmall,
                            color = accentPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "ارتباط از طریق ایمیل",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "روش اصلی ارتباط با پشتیبانی",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = DarkSurfaceElevated,
                border = BorderStroke(1.dp, DarkDivider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "ارسال مستقیم درخواست به پشتیبانی رسمی همراه تک۱ از طریق برنامه ایمیل گوشی",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }

            if (!emailNotInstalledMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = WarningOrange.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, WarningOrange.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("email_missing_guide_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = WarningOrange,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = emailNotInstalledMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = WarningOrange
                        )
                    }
                }
            }

            HorizontalDivider(color = DarkDivider, thickness = 1.dp)

            Text(
                text = "موضوع درخواست خود را انتخاب کنید:",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                fontWeight = FontWeight.SemiBold
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ContactOptionActionTile(
                    title = "گزارش مشکل",
                    subtitle = "ثبت مشخصات، شرح خطا و باز کردن ایمیل با متن کامل",
                    leadingIcon = Icons.Filled.BugReport,
                    trailingIcon = Icons.AutoMirrored.Filled.Send,
                    accentColor = accentPrimary,
                    testTag = "email_bug_report_option",
                    onClick = onSelectBugReport
                )
                ContactOptionActionTile(
                    title = "درخواست بازگشایی رایگان هوش مصنوعی",
                    subtitle = "تکمیل فرم معتبر درخواست و ارسال اختصاصی با ایمیل",
                    leadingIcon = Icons.Filled.LockOpen,
                    trailingIcon = Icons.AutoMirrored.Filled.Send,
                    accentColor = accentPrimary,
                    testTag = "email_free_ai_unlock_option",
                    onClick = onSelectFreeAiUnlock
                )
            }
        }
    }
}

@Composable
private fun EitaaContactCard(
    eitaaInstalled: Boolean,
    eitaaBugGuideMessage: String?,
    accentPrimary: Color,
    accentSecondary: Color,
    onSelectBugReport: () -> Unit,
    onSelectFreeAiUnlock: () -> Unit
) {
    var hasEntered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(60L)
        hasEntered = true
    }

    val revealAlpha by animateFloatAsState(
        targetValue = if (hasEntered) 1f else 0.88f,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "eitaa_card_alpha"
    )
    val revealOffsetY by animateFloatAsState(
        targetValue = if (hasEntered) 0f else 14f,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "eitaa_card_offset"
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = DarkSurface,
        tonalElevation = 1.dp,
        shadowElevation = 5.dp,
        border = BorderStroke(1.dp, DarkDivider),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = revealAlpha
                translationY = revealOffsetY
            }
            .testTag("contact_eitaa_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ContactChannelLogoBadge(
                    drawableResId = R.drawable.logo_contact_eitaa,
                    contentDescription = "لوگوی رسمی ایتا برای ارتباط از طریق ایتا",
                    borderColor = DarkDivider.copy(alpha = 0.8f),
                    logoTestTag = "contact_eitaa_logo"
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(DarkSurfaceElevated)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                            .testTag("eitaa_secondary_badge")
                    ) {
                        Text(
                            text = "روش جایگزین",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Text(
                        text = "ارتباط از طریق ایتا",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "روش جایگزین ارتباط با پشتیبانی",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = DarkSurfaceElevated,
                border = BorderStroke(1.dp, DarkDivider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "ارسال پیام به کانال رسمی پشتیبانی همراه تک۱ در پیام‌رسان ایتا",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }

            if (!eitaaInstalled) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = DarkSurfaceElevated,
                    border = BorderStroke(1.dp, DarkDivider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "برنامه ایتا نصب نیست؛ صفحه پشتیبانی در مرورگر باز می‌شود و متن آماده کپی خواهد شد.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            if (!eitaaBugGuideMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = WarningOrange.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, WarningOrange.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("eitaa_bug_report_guide_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = WarningOrange,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = eitaaBugGuideMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
            }

            HorizontalDivider(color = DarkDivider, thickness = 1.dp)

            Text(
                text = "موضوع درخواست خود را انتخاب کنید:",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                fontWeight = FontWeight.SemiBold
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ContactOptionActionTile(
                    title = "گزارش مشکل",
                    subtitle = "ثبت مشخصات، شرح خطا، کپی متن و ورود به ایتا",
                    leadingIcon = Icons.Filled.BugReport,
                    trailingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                    accentColor = accentSecondary.takeIf { it != Color.Unspecified } ?: accentPrimary,
                    testTag = "eitaa_bug_report_option",
                    onClick = onSelectBugReport
                )
                ContactOptionActionTile(
                    title = "درخواست بازگشایی رایگان هوش مصنوعی",
                    subtitle = "تکمیل فرم معتبر درخواست و ارسال راهنما در ایتا",
                    leadingIcon = Icons.Filled.LockOpen,
                    trailingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                    accentColor = accentSecondary.takeIf { it != Color.Unspecified } ?: accentPrimary,
                    testTag = "eitaa_free_ai_unlock_option",
                    onClick = onSelectFreeAiUnlock
                )
            }
        }
    }
}

@Composable
private fun BugReportFormDialog(
    channel: FreeActivationChannel,
    initialName: String,
    initialPhone: String,
    accentPrimary: Color,
    accentSecondary: Color,
    onSubmitValidated: (name: String, phone: String, description: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var phone by rememberSaveable { mutableStateOf(initialPhone) }
    var description by rememberSaveable { mutableStateOf("") }
    var nameError by remember { mutableStateOf<String?>(null) }
    var phoneError by remember { mutableStateOf<String?>(null) }
    var descriptionError by remember { mutableStateOf<String?>(null) }

    val channelColor = if (channel == FreeActivationChannel.EMAIL) accentPrimary else accentSecondary
    val channelTitle = if (channel == FreeActivationChannel.EMAIL) "ایمیل" else "ایتا"

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = channelColor,
        unfocusedBorderColor = DarkDivider,
        focusedLabelColor = channelColor,
        unfocusedLabelColor = TextSecondary,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        cursorColor = channelColor,
        errorBorderColor = DangerRed,
        errorLabelColor = DangerRed
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = DarkSurface,
            border = BorderStroke(1.dp, channelColor.copy(alpha = 0.45f)),
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .widthIn(max = 520.dp)
                .testTag("bug_report_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BugReport,
                            contentDescription = null,
                            tint = channelColor,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "گزارش مشکل ($channelTitle)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("bug_report_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "بستن",
                            tint = TextSecondary
                        )
                    }
                }

                Text(
                    text = "نام فارسی، شماره موبایل ۱۱ رقمی و شرح دقیق مشکل را وارد کنید تا گزارش با اطلاعات کامل آماده شود.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = null
                    },
                    label = { Text("نام و نام خانوادگی") },
                    placeholder = { Text("مثال: علی رضایی") },
                    singleLine = true,
                    isError = nameError != null,
                    supportingText = nameError?.let { err ->
                        {
                            Text(
                                text = err,
                                color = DangerRed,
                                modifier = Modifier.testTag("bug_report_name_error")
                            )
                        }
                    },
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bug_report_name_input")
                )

                OutlinedTextField(
                    value = phone,
                    onValueChange = {
                        if (it.length <= 15) {
                            phone = it
                            phoneError = null
                        }
                    },
                    label = { Text("شماره تماس ۱۱ رقمی") },
                    placeholder = { Text("مثال: ۰۹۱۲۳۴۵۶۷۸۹") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    isError = phoneError != null,
                    supportingText = phoneError?.let { err ->
                        {
                            Text(
                                text = err,
                                color = DangerRed,
                                modifier = Modifier.testTag("bug_report_phone_error")
                            )
                        }
                    },
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bug_report_phone_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = {
                        if (it.length <= 500) {
                            description = it
                            descriptionError = null
                        }
                    },
                    label = { Text("شرح مشکل") },
                    placeholder = { Text("در کدام صفحه و هنگام چه کاری خطا رخ داد؟") },
                    minLines = 3,
                    maxLines = 5,
                    isError = descriptionError != null,
                    supportingText = descriptionError?.let { err ->
                        {
                            Text(
                                text = err,
                                color = DangerRed,
                                modifier = Modifier.testTag("bug_report_description_error")
                            )
                        }
                    },
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bug_report_description_input")
                )

                Button(
                    onClick = {
                        val res = Tak1SupportContactHelper.validateBugReportInput(
                            rawName = name,
                            rawPhone = phone,
                            rawDescription = description
                        )
                        nameError = res.nameError
                        phoneError = res.phoneError
                        descriptionError = res.descriptionError
                        if (res.isValid) {
                            onSubmitValidated(
                                res.normalizedName,
                                res.normalizedPhone,
                                res.normalizedDescription
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = channelColor,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("bug_report_submit_button")
                ) {
                    Text(
                        text = if (channel == FreeActivationChannel.EMAIL) {
                            "آماده‌سازی و باز کردن ایمیل"
                        } else {
                            "کپی گزارش و ورود به ایتا"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactOptionActionTile(
    title: String,
    subtitle: String,
    leadingIcon: ImageVector,
    trailingIcon: ImageVector,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.98f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "option_tile_scale"
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(16.dp),
        color = DarkSurfaceElevated,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }

            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ContactChannelLogoBadge(
    drawableResId: Int,
    contentDescription: String,
    borderColor: Color,
    logoTestTag: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .size(64.dp)
            .aspectRatio(1f)
    ) {
        Image(
            painter = painterResource(id = drawableResId),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(5.dp)
                .aspectRatio(1f)
                .testTag(logoTestTag)
        )
    }
}
