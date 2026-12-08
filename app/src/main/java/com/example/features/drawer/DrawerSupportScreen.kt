package com.example.features.drawer

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SupportAgent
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.components.FormOutlinedInput
import com.example.components.SubScreenTopBar
import com.example.data.activation.Tak1ActivationState
import com.example.data.activation.Tak1FreeRequestStatus
import com.example.features.activation.Tak1RedBankConfig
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
import com.example.utilities.PersianTextUtils
import kotlinx.coroutines.delay

object Tak1ContactConfig {
    const val SUPPORT_EMAIL = Tak1RedBankConfig.OWNER_EMAIL
    const val EMAIL_SUBJECT = "درخواست پشتیبانی همراه تک۱"
    const val EITAA_URL = "https://eitaa.com/Tosedahndeantk1"

    fun buildInitialMessageBody(versionName: String = BuildConfig.VERSION_NAME): String {
        val persianVersion = PersianTextUtils.toPersianDigits(versionName)
        return """
سلام، وقت بخیر

من از کاربران برنامه همراه تک۱ هستم و برای دریافت پشتیبانی پیام می‌دهم.

موضوع درخواست:
توضیحات:

نسخه برنامه: $persianVersion

با تشکر
""".trimIndent()
    }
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
    val clipboard = LocalClipboardManager.current
    val accent = LocalAccentTheme.current

    BackHandler(onBack = onBack)

    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(feedbackMessage) {
        if (feedbackMessage != null) {
            delay(2800L)
            feedbackMessage = null
        }
    }

    // Option 2: Free AI Activation Request Form State (preserved when initialTab == 1)
    var unlockName by remember { mutableStateOf("") }
    var unlockPhone by remember { mutableStateOf("") }
    var unlockError by remember { mutableStateOf<String?>(null) }

    val preparedTemplateText = remember { Tak1ContactConfig.buildInitialMessageBody() }
    var editableMessageText by remember { mutableStateOf(preparedTemplateText) }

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

            // Feedback Banner (e.g. copied to clipboard)
            AnimatedVisibility(
                visible = feedbackMessage != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                feedbackMessage?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SuccessGreen.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.45f)),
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
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = SuccessGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = SuccessGreen,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("contact_lazy_column"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (initialTab == 1) {
                    // Backward-compatible free activation request form (when navigated via initialTab = 1)
                    item {
                        FreeAiRequestSection(
                            activationState = activationState,
                            unlockName = unlockName,
                            unlockPhone = unlockPhone,
                            unlockError = unlockError,
                            accentColor = accent.primary,
                            onNameChange = { unlockName = it },
                            onPhoneChange = { unlockPhone = it },
                            onSubmit = {
                                if (unlockName.isBlank() || unlockPhone.isBlank()) {
                                    unlockError = "لطفاً نام و شماره موبایل را وارد نمایید."
                                } else {
                                    unlockError = null
                                    onRecordFreeRequestPrepared(unlockName.trim(), unlockPhone.trim())
                                    feedbackMessage = "درخواست شما با موفقیت ثبت شد."
                                }
                            },
                            onOpenActivationScreen = onOpenActivationScreen
                        )
                    }
                } else {
                    // Method 1: Email Card
                    item {
                        EmailContactCard(
                            supportEmail = Tak1ContactConfig.SUPPORT_EMAIL,
                            emailSubject = Tak1ContactConfig.EMAIL_SUBJECT,
                            messageBody = editableMessageText,
                            onMessageChange = { editableMessageText = it },
                            accentPrimary = accent.primary,
                            onCopyEmail = {
                                clipboard.setText(AnnotatedString(Tak1ContactConfig.SUPPORT_EMAIL))
                                feedbackMessage = "آدرس ایمیل پشتیبانی در کلیپ‌بورد کپی شد ✓"
                            },
                            onOpenEmail = {
                                val success = launchEmailApp(
                                    context = context,
                                    email = Tak1ContactConfig.SUPPORT_EMAIL,
                                    subject = Tak1ContactConfig.EMAIL_SUBJECT,
                                    body = editableMessageText
                                )
                                if (!success) {
                                    clipboard.setText(AnnotatedString(editableMessageText))
                                    feedbackMessage = "برنامه ایمیلی یافت نشد؛ متن پیام در کلیپ‌بورد کپی شد."
                                }
                            }
                        )
                    }

                    // Method 2: Eitaa Card
                    item {
                        EitaaContactCard(
                            destinationUrl = Tak1ContactConfig.EITAA_URL,
                            messageBody = editableMessageText,
                            accentPrimary = accent.primary,
                            accentSecondary = accent.secondary,
                            onCopyText = {
                                clipboard.setText(AnnotatedString(editableMessageText))
                                feedbackMessage = "متن پیام در کلیپ‌بورد کپی شد ✓"
                            },
                            onOpenEitaa = {
                                clipboard.setText(AnnotatedString(editableMessageText))
                                feedbackMessage = "متن کپی شد؛ در حال انتقال به پیام‌رسان ایتا..."
                                launchUrl(context, Tak1ContactConfig.EITAA_URL)
                            },
                            onShareMessage = {
                                shareTextViaAndroid(context, editableMessageText)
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
    onMessageChange: (String) -> Unit,
    accentPrimary: Color,
    onCopyEmail: () -> Unit,
    onOpenEmail: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = DarkSurface,
        border = BorderStroke(1.dp, DarkDivider),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onOpenEmail)
            .testTag("contact_email_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(accentPrimary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Email,
                        contentDescription = "ارتباط از طریق ایمیل",
                        tint = accentPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ارتباط از طریق ایمیل",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "ارسال مستقیم ایمیل به تیم پشتیبانی همراه تک۱",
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
                        modifier = Modifier.height(36.dp).testTag("copy_email_button")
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

            // Action Button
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
    destinationUrl: String,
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
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onOpenEitaa)
            .testTag("contact_eitaa_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(accentSecondary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = "ارتباط از طریق ایتا",
                        tint = accentSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ارتباط از طریق ایتا",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "گفتگو با پشتیبانی در پیام‌رسان ایتا یا مرورگر",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            HorizontalDivider(color = DarkDivider, thickness = 1.dp)

            // Link info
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
                            text = "لینک مقصد پشتیبانی:",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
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
                        modifier = Modifier.height(36.dp).testTag("copy_eitaa_text_button")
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
                Button(
                    onClick = onOpenEitaa,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentPrimary,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("open_eitaa_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "ورود به گفت‌وگوی ایتا",
                        style = MaterialTheme.typography.bodySmall,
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
                        tint = accentSecondary,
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
private fun FreeAiRequestSection(
    activationState: Tak1ActivationState,
    unlockName: String,
    unlockPhone: String,
    unlockError: String?,
    accentColor: Color,
    onNameChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onOpenActivationScreen: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = DarkSurface,
        border = BorderStroke(1.dp, DarkDivider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "ثبت اطلاعات فعال‌سازی رایگان",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "نام و شماره موبایل ثبت‌نام‌شده در ردبانک را وارد نمایید.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            FormOutlinedInput(
                value = unlockName,
                onValueChange = onNameChange,
                label = "نام و نام خانوادگی",
                testTag = "unlock_name_input"
            )

            FormOutlinedInput(
                value = unlockPhone,
                onValueChange = onPhoneChange,
                label = "شماره موبایل",
                testTag = "unlock_phone_input"
            )

            if (!unlockError.isNullOrBlank()) {
                Text(
                    text = unlockError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = onSubmit,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("unlock_submit_button")
            ) {
                Text("ثبت درخواست", fontWeight = FontWeight.Bold)
            }

            if (activationState.isActivated) {
                OutlinedButton(
                    onClick = onOpenActivationScreen,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("ورود به صفحه اشتراک")
                }
            }
        }
    }
}

private fun launchEmailApp(
    context: Context,
    email: String,
    subject: String,
    body: String
): Boolean {
    val mailtoUri = Uri.parse(
        "mailto:$email" +
            "?subject=" + Uri.encode(subject) +
            "&body=" + Uri.encode(body)
    )
    val intent = Intent(Intent.ACTION_SENDTO, mailtoUri)
    return runCatching {
        context.startActivity(intent)
        true
    }.getOrElse {
        // Fallback with chooser
        runCatching {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "message/rfc822"
                putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
            }
            context.startActivity(Intent.createChooser(fallback, "ارسال ایمیل پشتیبانی"))
            true
        }.getOrDefault(false)
    }
}

private fun launchUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }
}

private fun shareTextViaAndroid(context: Context, text: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, Tak1ContactConfig.EMAIL_SUBJECT)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(intent, "ارسال پیام پشتیبانی همراه تک۱").apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(chooser)
    }
}
