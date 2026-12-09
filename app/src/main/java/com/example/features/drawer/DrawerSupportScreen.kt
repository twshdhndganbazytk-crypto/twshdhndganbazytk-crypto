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
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.components.SubScreenTopBar
import com.example.data.activation.Tak1ActivationState
import com.example.data.activation.Tak1FreeRequestStatus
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
    onOpenActivationScreen: () -> Unit = {}
) {
    val context = LocalContext.current
    val accent = LocalAccentTheme.current

    BackHandler(onBack = onBack)

    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var isFeedbackWarning by remember { mutableStateOf(false) }

    LaunchedEffect(feedbackMessage) {
        if (feedbackMessage != null) {
            delay(3400L)
            feedbackMessage = null
            isFeedbackWarning = false
        }
    }

    var emailNotInstalledMessage by rememberSaveable { mutableStateOf<String?>(null) }
    val eitaaInstalled = remember(context) { Tak1SupportContactHelper.isEitaaInstalled(context) }

    fun buildBodyFor(category: Tak1ContactCategory): String =
        Tak1SupportContactHelper.buildCategoryMessageBody(
            category = category,
            applicantName = activationState.freeRequestName,
            applicantPhone = activationState.freeRequestPhone
        )

    fun triggerEmailForCategory(category: Tak1ContactCategory) {
        val subject = category.emailSubject
        val body = buildBodyFor(category)
        when (
            Tak1SupportContactHelper.launchEmailClient(
                context = context,
                email = Tak1ContactConfig.SUPPORT_EMAIL,
                subject = subject,
                body = body
            )
        ) {
            EmailLaunchOutcome.Opened -> {
                emailNotInstalledMessage = null
                isFeedbackWarning = false
                feedbackMessage = "ایمیل «${category.title}» آماده شد؛ لطفاً دکمه ارسال را بزنید."
            }
            EmailLaunchOutcome.NoEmailAppInstalled -> {
                Tak1SupportContactHelper.copyToClipboard(context, category.title, body)
                emailNotInstalledMessage =
                    "برنامه ایمیل روی گوشی نصب نیست. متن «${category.title}» کپی شد؛ می‌توانید از کارت ایتا استفاده کنید."
                isFeedbackWarning = true
                feedbackMessage = "برنامه ایمیلی یافت نشد؛ متن در کلیپ‌بورد کپی شد."
            }
        }
    }

    fun triggerEitaaForCategory(category: Tak1ContactCategory) {
        val body = buildBodyFor(category)
        Tak1SupportContactHelper.copyToClipboard(context, category.title, body)
        when (Tak1SupportContactHelper.launchEitaaSupport(context, Tak1ContactConfig.EITAA_URL)) {
            EitaaLaunchOutcome.OpenedInEitaa -> {
                isFeedbackWarning = false
                feedbackMessage = "متن «${category.title}» کپی شد؛ در گفت‌وگوی ایتا Paste و ارسال کنید."
            }
            EitaaLaunchOutcome.OpenedInBrowser -> {
                isFeedbackWarning = true
                feedbackMessage = "متن «${category.title}» کپی شد؛ برنامه ایتا نصب نیست و لینک در مرورگر باز شد."
            }
            EitaaLaunchOutcome.Failed -> {
                isFeedbackWarning = true
                feedbackMessage = "متن «${category.title}» کپی شد. لینک ${Tak1ContactConfig.EITAA_URL} را در ایتا باز کنید."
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
                title = if (initialTab == 1) "درخواست فعال‌سازی رایگان هوش مصنوعی" else "ارتباط با ما",
                onBack = onBack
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

            if (initialTab == 1) {
                FreeActivationRequestFlow(
                    activationState = activationState,
                    onRecordFreeRequestPrepared = onRecordFreeRequestPrepared,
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
                    // Card 1 (Primary): Email with 2 embedded request options
                    item {
                        EmailContactCard(
                            supportEmail = Tak1ContactConfig.SUPPORT_EMAIL,
                            emailNotInstalledMessage = emailNotInstalledMessage,
                            accentPrimary = accent.primary,
                            onCopyEmail = {
                                Tak1SupportContactHelper.copyToClipboard(
                                    context,
                                    "آدرس ایمیل پشتیبانی همراه تک۱",
                                    Tak1ContactConfig.SUPPORT_EMAIL
                                )
                                isFeedbackWarning = false
                                feedbackMessage = "آدرس ایمیل پشتیبانی در کلیپ‌بورد کپی شد ✓"
                            },
                            onSelectBugReport = { triggerEmailForCategory(Tak1ContactCategory.BUG_REPORT) },
                            onSelectFreeAiUnlock = { triggerEmailForCategory(Tak1ContactCategory.REOPEN_REQUEST) }
                        )
                    }

                    // Card 2 (Secondary / Alternative): Eitaa with 2 embedded request options
                    item {
                        EitaaContactCard(
                            eitaaId = Tak1ContactConfig.EITAA_ID,
                            destinationUrl = Tak1ContactConfig.EITAA_URL,
                            eitaaInstalled = eitaaInstalled,
                            accentPrimary = accent.primary,
                            accentSecondary = accent.secondary,
                            onSelectBugReport = { triggerEitaaForCategory(Tak1ContactCategory.BUG_REPORT) },
                            onSelectFreeAiUnlock = { triggerEitaaForCategory(Tak1ContactCategory.REOPEN_REQUEST) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmailContactCard(
    supportEmail: String,
    emailNotInstalledMessage: String?,
    accentPrimary: Color,
    onCopyEmail: () -> Unit,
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "گیرنده ایمیل پشتیبانی:",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Text(
                            text = supportEmail,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedButton(
                        onClick = onCopyEmail,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, DarkDivider),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("copy_email_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "کپی آدرس ایمیل",
                            tint = accentPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("کپی ایمیل", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                    }
                }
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
                    subtitle = "باز کردن ایمیل با موضوع و متن آماده گزارش خطا",
                    leadingIcon = Icons.Filled.BugReport,
                    trailingIcon = Icons.AutoMirrored.Filled.Send,
                    accentColor = accentPrimary,
                    testTag = "email_bug_report_option",
                    onClick = onSelectBugReport
                )
                ContactOptionActionTile(
                    title = "درخواست بازگشایی رایگان هوش مصنوعی",
                    subtitle = "باز کردن ایمیل اختصاصی درخواست فعال‌سازی رایگان",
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
    eitaaId: String,
    destinationUrl: String,
    eitaaInstalled: Boolean,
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
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "شناسه پشتیبانی ایتا: $eitaaId",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = destinationUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (!eitaaInstalled) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = DarkSurfaceElevated,
                    border = BorderStroke(1.dp, DarkDivider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "برنامه ایتا نصب نیست؛ لینک پشتیبانی در مرورگر باز می‌شود و متن آماده کپی خواهد شد.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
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
                    subtitle = "کپی متن گزارش مشکل و ورود به گفت‌وگوی ایتا",
                    leadingIcon = Icons.Filled.BugReport,
                    trailingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                    accentColor = accentSecondary.takeIf { it != Color.Unspecified } ?: accentPrimary,
                    testTag = "eitaa_bug_report_option",
                    onClick = onSelectBugReport
                )
                ContactOptionActionTile(
                    title = "درخواست بازگشایی رایگان هوش مصنوعی",
                    subtitle = "کپی متن درخواست بازگشایی رایگان و ورود به ایتا",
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
