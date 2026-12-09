package com.example.features.drawer

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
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
            delay(3200L)
            feedbackMessage = null
            isFeedbackWarning = false
        }
    }

    var selectedCategory by rememberSaveable { mutableStateOf(Tak1ContactCategory.GENERAL_SUPPORT) }
    var editableMessageText by rememberSaveable {
        mutableStateOf(
            Tak1SupportContactHelper.buildCategoryMessageBody(Tak1ContactCategory.GENERAL_SUPPORT)
        )
    }
    var emailNotInstalledMessage by rememberSaveable { mutableStateOf<String?>(null) }
    val eitaaInstalled = remember(context) { Tak1SupportContactHelper.isEitaaInstalled(context) }

    fun triggerEmailFor(subject: String, body: String) {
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
                feedbackMessage = "برنامه ایمیل باز شد. لطفاً پس از بررسی دکمه ارسال را بزنید."
            }
            EmailLaunchOutcome.NoEmailAppInstalled -> {
                Tak1SupportContactHelper.copyToClipboard(context, "متن پشتیبانی همراه تک۱", body)
                emailNotInstalledMessage =
                    "برنامه ایمیل روی گوشی نصب نیست. متن پیام در کلیپ‌بورد کپی شد؛ می‌توانید برنامه ایمیل نصب کنید یا از طریق ایتا ارسال نمایید."
                isFeedbackWarning = true
                feedbackMessage = "برنامه ایمیلی یافت نشد؛ متن پیام در کلیپ‌بورد کپی شد."
            }
        }
    }

    fun triggerEitaaFor(body: String) {
        Tak1SupportContactHelper.copyToClipboard(context, "متن پشتیبانی همراه تک۱", body)
        when (Tak1SupportContactHelper.launchEitaaSupport(context, Tak1ContactConfig.EITAA_URL)) {
            EitaaLaunchOutcome.OpenedInEitaa -> {
                isFeedbackWarning = false
                feedbackMessage = "متن کپی شد؛ پس از ورود به گفت‌وگوی ایتا، متن را Paste و ارسال کنید."
            }
            EitaaLaunchOutcome.OpenedInBrowser -> {
                isFeedbackWarning = true
                feedbackMessage = "برنامه ایتا نصب نیست؛ لینک پشتیبانی در مرورگر باز می‌شود (متن کپی شد)."
            }
            EitaaLaunchOutcome.Failed -> {
                isFeedbackWarning = true
                feedbackMessage = "متن کپی شد. لطفاً لینک ${Tak1ContactConfig.EITAA_URL} را در ایتا یا مرورگر باز کنید."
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
                .testTag("drawer_support_screen")
        ) {
            SubScreenTopBar(
                title = if (initialTab == 1) "درخواست فعال‌سازی رایگان هوش مصنوعی" else "ارتباط با ما",
                onBack = onBack
            )

            // Feedback Banner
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
                        .weight(1f)
                        .testTag("contact_lazy_column"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Method 1 (Primary): Email Card
                    item {
                        EmailContactCard(
                            supportEmail = Tak1ContactConfig.SUPPORT_EMAIL,
                            emailSubject = selectedCategory.emailSubject,
                            messageBody = editableMessageText,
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
                            onOpenEmail = {
                                triggerEmailFor(
                                    subject = selectedCategory.emailSubject,
                                    body = editableMessageText
                                )
                            }
                        )
                    }

                    // Method 2 (Secondary / Alternative): Eitaa Card
                    item {
                        EitaaContactCard(
                            eitaaId = Tak1ContactConfig.EITAA_ID,
                            destinationUrl = Tak1ContactConfig.EITAA_URL,
                            eitaaInstalled = eitaaInstalled,
                            messageBody = editableMessageText,
                            accentPrimary = accent.primary,
                            accentSecondary = accent.secondary,
                            onCopyText = {
                                Tak1SupportContactHelper.copyToClipboard(
                                    context,
                                    "متن پیام پشتیبانی همراه تک۱",
                                    editableMessageText
                                )
                                isFeedbackWarning = false
                                feedbackMessage = "متن پیام در کلیپ‌بورد کپی شد ✓"
                            },
                            onOpenEitaa = {
                                triggerEitaaFor(editableMessageText)
                            },
                            onShareMessage = {
                                Tak1SupportContactHelper.sharePlainText(
                                    context = context,
                                    subject = selectedCategory.emailSubject,
                                    text = editableMessageText
                                )
                            }
                        )
                    }

                    // Two preserved Contact Us options: 1. گزارش مشکلات  2. درخواست بازگشایی
                    item {
                        PreservedContactOptionsSection(
                            selectedCategory = selectedCategory,
                            accentPrimary = accent.primary,
                            accentSecondary = accent.secondary,
                            onSelectCategoryForEmail = { category ->
                                selectedCategory = category
                                val body = Tak1SupportContactHelper.buildCategoryMessageBody(category)
                                editableMessageText = body
                                triggerEmailFor(subject = category.emailSubject, body = body)
                            },
                            onSelectCategoryForEitaa = { category ->
                                selectedCategory = category
                                val body = Tak1SupportContactHelper.buildCategoryMessageBody(category)
                                editableMessageText = body
                                triggerEitaaFor(body)
                            },
                            onSelectCategoryDraft = { category ->
                                selectedCategory = category
                                editableMessageText = Tak1SupportContactHelper.buildCategoryMessageBody(category)
                                isFeedbackWarning = false
                                feedbackMessage = "متن پیش‌نویس «${category.title}» آماده شد."
                            }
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
    emailSubject: String,
    messageBody: String,
    emailNotInstalledMessage: String?,
    accentPrimary: Color,
    onCopyEmail: () -> Unit,
    onOpenEmail: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = DarkSurface,
        border = BorderStroke(1.5.dp, accentPrimary.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contact_email_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header with Primary Method Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(accentPrimary.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Email,
                        contentDescription = "ارتباط از طریق ایمیل",
                        tint = accentPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }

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
                        text = "روش اولویت‌دار و مستقیم برای ارتباط با تیم پشتیبانی همراه تک۱",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            HorizontalDivider(color = DarkDivider, thickness = 1.dp)

            // Support Email Badge Row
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
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "آدرس ایمیل پشتیبانی:",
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

            // Subject Info Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "موضوع ایمیل:",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Text(
                    text = emailSubject,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }

            // Message Body Preview
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = DarkSurfaceElevated,
                border = BorderStroke(1.dp, DarkDivider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "پیش‌نویس پیام:",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Text(
                        text = messageBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.fillMaxWidth()
                    )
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

            // Primary Action Button
            Button(
                onClick = onOpenEmail,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentPrimary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("open_email_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Email,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "باز کردن برنامه ایمیل",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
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
    messageBody: String,
    accentPrimary: Color,
    accentSecondary: Color,
    onCopyText: () -> Unit,
    onOpenEitaa: () -> Unit,
    onShareMessage: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = DarkSurface,
        border = BorderStroke(1.dp, DarkDivider),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contact_eitaa_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header with Secondary / Alternative Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(accentSecondary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = "ارتباط از طریق ایتا",
                        tint = accentSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }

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
                        text = "روش فرعی گفتگو با پشتیبانی در پیام‌رسان ایتا یا مرورگر",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            HorizontalDivider(color = DarkDivider, thickness = 1.dp)

            // Support ID & Link info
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

                    OutlinedButton(
                        onClick = onCopyText,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, DarkDivider),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("copy_eitaa_text_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "کپی متن پیام",
                            tint = accentSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("کپی متن", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                    }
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
                        text = "برنامه ایتا نصب نیست؛ لینک پشتیبانی در مرورگر باز می‌شود.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Message Body Preview
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = DarkSurfaceElevated,
                border = BorderStroke(1.dp, DarkDivider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "متن آماده پیام:",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Text(
                        text = messageBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Action Buttons (Open Eitaa + Share via Android)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenEitaa,
                    border = BorderStroke(1.dp, accentSecondary.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("open_eitaa_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        tint = accentSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "ورود به گفت‌وگوی ایتا",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onShareMessage,
                    border = BorderStroke(1.dp, DarkDivider),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("share_eitaa_text_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        tint = accentPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "اشتراک‌گذاری متن",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun PreservedContactOptionsSection(
    selectedCategory: Tak1ContactCategory,
    accentPrimary: Color,
    accentSecondary: Color,
    onSelectCategoryForEmail: (Tak1ContactCategory) -> Unit,
    onSelectCategoryForEitaa: (Tak1ContactCategory) -> Unit,
    onSelectCategoryDraft: (Tak1ContactCategory) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contact_preserved_options_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "گزینه‌های اختصاصی ارتباط با ما",
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        // Option 1: گزارش مشکلات
        PreservedContactOptionCard(
            category = Tak1ContactCategory.BUG_REPORT,
            icon = Icons.Filled.BugReport,
            isSelected = selectedCategory == Tak1ContactCategory.BUG_REPORT,
            accentPrimary = accentPrimary,
            accentSecondary = accentSecondary,
            cardTag = "contact_option_bug_report",
            emailButtonTag = "bug_report_email_button",
            eitaaButtonTag = "bug_report_eitaa_button",
            onSelectDraft = { onSelectCategoryDraft(Tak1ContactCategory.BUG_REPORT) },
            onSendViaEmail = { onSelectCategoryForEmail(Tak1ContactCategory.BUG_REPORT) },
            onSendViaEitaa = { onSelectCategoryForEitaa(Tak1ContactCategory.BUG_REPORT) }
        )

        // Option 2: درخواست بازگشایی
        PreservedContactOptionCard(
            category = Tak1ContactCategory.REOPEN_REQUEST,
            icon = Icons.Filled.LockOpen,
            isSelected = selectedCategory == Tak1ContactCategory.REOPEN_REQUEST,
            accentPrimary = accentPrimary,
            accentSecondary = accentSecondary,
            cardTag = "contact_option_reopen_request",
            emailButtonTag = "reopen_request_email_button",
            eitaaButtonTag = "reopen_request_eitaa_button",
            onSelectDraft = { onSelectCategoryDraft(Tak1ContactCategory.REOPEN_REQUEST) },
            onSendViaEmail = { onSelectCategoryForEmail(Tak1ContactCategory.REOPEN_REQUEST) },
            onSendViaEitaa = { onSelectCategoryForEitaa(Tak1ContactCategory.REOPEN_REQUEST) }
        )
    }
}

@Composable
private fun PreservedContactOptionCard(
    category: Tak1ContactCategory,
    icon: ImageVector,
    isSelected: Boolean,
    accentPrimary: Color,
    accentSecondary: Color,
    cardTag: String,
    emailButtonTag: String,
    eitaaButtonTag: String,
    onSelectDraft: () -> Unit,
    onSendViaEmail: () -> Unit,
    onSendViaEitaa: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = DarkSurface,
        border = BorderStroke(
            1.dp,
            if (isSelected) accentPrimary.copy(alpha = 0.65f) else DarkDivider
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onSelectDraft)
            .testTag(cardTag)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentPrimary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = category.title,
                        tint = accentPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = category.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = category.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSendViaEmail,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentPrimary,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(emailButtonTag)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Email,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ارسال با ایمیل", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onSendViaEitaa,
                    border = BorderStroke(1.dp, accentSecondary.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(eitaaButtonTag)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = null,
                        tint = accentSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ارسال با ایتا", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                }
            }
        }
    }
}
