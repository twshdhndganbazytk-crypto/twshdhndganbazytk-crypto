package com.example.features.drawer

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.components.FormOutlinedInput
import com.example.components.SubScreenTopBar
import com.example.data.activation.Tak1ActivationState
import com.example.data.activation.Tak1FreeRequestStatus
import com.example.domain.activation.Tak1PhoneNormalizer
import com.example.features.activation.Tak1RedBankConfig
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkDivider
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.LocalAccentTheme
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningOrange
import kotlinx.coroutines.delay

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

    var selectedTab by remember(initialTab) { mutableStateOf(initialTab.coerceIn(0, 1)) }

    // Option 1: Report Issue Form State (preserved cleanly)
    var reportName by remember { mutableStateOf("") }
    var reportPhone by remember { mutableStateOf("") }
    var reportProblem by remember { mutableStateOf("") }
    var reportError by remember { mutableStateOf<String?>(null) }

    // Option 2: Free AI Activation Request Form State (strictly manual, never auto-read)
    var unlockName by remember { mutableStateOf("") }
    var unlockPhone by remember { mutableStateOf("") }
    var unlockError by remember { mutableStateOf<String?>(null) }
    var referralCopied by remember { mutableStateOf(false) }

    LaunchedEffect(referralCopied) {
        if (referralCopied) {
            delay(2000L)
            referralCopied = false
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
            SubScreenTopBar(title = "پشتیبانی همراه تک۱", onBack = onBack)

            // Tabs Toggle Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SupportTabButton(
                    title = "ثبت مشکل",
                    icon = Icons.Filled.BugReport,
                    isSelected = selectedTab == 0,
                    accentColor = accent.primary,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.weight(1f).testTag("tab_report_issue")
                )
                SupportTabButton(
                    title = "فعال‌سازی رایگان هوش مصنوعی",
                    icon = Icons.Filled.LockOpen,
                    isSelected = selectedTab == 1,
                    accentColor = accent.primary,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.weight(1f).testTag("tab_free_ai_unlock")
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (selectedTab == 0) {
                    // Option 1: Report Issue Form
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = DarkSurface,
                            border = BorderStroke(1.dp, DarkDivider),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Text(
                                    text = "گزارش مشکل یا خطای برنامه",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "لطفاً اطلاعات زیر را به‌صورت دستی وارد کنید تا ایمیل گزارش مشکل آماده شود.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )

                                FormOutlinedInput(
                                    value = reportName,
                                    onValueChange = { reportName = it },
                                    label = "نام و نام خانوادگی",
                                    testTag = "report_name_input"
                                )

                                FormOutlinedInput(
                                    value = reportPhone,
                                    onValueChange = { reportPhone = it },
                                    label = "شماره تماس",
                                    testTag = "report_phone_input"
                                )

                                FormOutlinedInput(
                                    value = reportProblem,
                                    onValueChange = { reportProblem = it },
                                    label = "شرح مشکل (چندخطی)",
                                    singleLine = false,
                                    minLines = 4,
                                    testTag = "report_problem_input"
                                )

                                if (reportError != null) {
                                    Text(
                                        text = reportError!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DangerRed
                                    )
                                }

                                Button(
                                    onClick = {
                                        if (reportName.isBlank() || reportPhone.isBlank() || reportProblem.isBlank()) {
                                            reportError = "لطفاً تمامی فیلدها را پر کنید."
                                        } else {
                                            reportError = null
                                            val subject = Uri.encode("گزارش مشکل کاربر همراه تک۱")
                                            val body = Uri.encode(
                                                "نام و نام خانوادگی: ${reportName.trim()}\n" +
                                                    "شماره تماس: ${reportPhone.trim()}\n\n" +
                                                    "شرح مشکل:\n${reportProblem.trim()}"
                                            )
                                            val intent = Intent(Intent.ACTION_SENDTO).apply {
                                                data = Uri.parse("mailto:${Tak1RedBankConfig.OWNER_EMAIL}?subject=$subject&body=$body")
                                            }
                                            try {
                                                context.startActivity(intent)
                                            } catch (_: Exception) {
                                                reportError = "برنامه ایمیلی روی دستگاه یافت نشد."
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accent.primary,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("report_submit_button")
                                ) {
                                    Text("ارسال", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    }
                } else {
                    // Option 2: Free AI Activation via RedBank Referral (Honest Status + Manual Form)
                    item {
                        val isWaitingOrBeyond = activationState.freeRequestStatus != Tak1FreeRequestStatus.NOT_SUBMITTED
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (activationState.isActivated) {
                                SuccessGreen.copy(alpha = 0.14f)
                            } else if (isWaitingOrBeyond) {
                                WarningOrange.copy(alpha = 0.12f)
                            } else {
                                DarkSurfaceElevated
                            },
                            border = BorderStroke(
                                1.dp,
                                if (activationState.isActivated) SuccessGreen.copy(alpha = 0.5f) else DarkDivider
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("free_request_status_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "وضعیت فعلی درخواست رایگان: ${activationState.freeRequestStatus.persianLabel}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (activationState.isActivated) SuccessGreen else TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                if (activationState.freeRequestStatus == Tak1FreeRequestStatus.EMAIL_READY) {
                                    Text(
                                        text = "اگر ایمیل را در برنامه ایمیل خود ارسال کرده‌اید، برای به‌روزرسانی وضعیت روی دکمه زیر بزنید:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                    OutlinedButton(
                                        onClick = { onUpdateFreeRequestStatus(Tak1FreeRequestStatus.WAITING_OWNER_REVIEW) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("confirm_email_sent_button")
                                    ) {
                                        Text("ایمیل را ارسال کردم (منتظر بررسی مالک)", color = accent.primary)
                                    }
                                }
                                if (activationState.freeRequestStatus == Tak1FreeRequestStatus.WAITING_OWNER_REVIEW) {
                                    Text(
                                        text = "پس از دریافت کد فعال‌سازی از مالک TAK1، وضعیت را ثبت کرده و کد را وارد نمایید.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { onUpdateFreeRequestStatus(Tak1FreeRequestStatus.CODE_RECEIVED) },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("mark_code_received_button")
                                        ) {
                                            Text("کد را دریافت کردم", color = accent.primary, maxLines = 1)
                                        }
                                        Button(
                                            onClick = onOpenActivationScreen,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = accent.primary,
                                                contentColor = Color.White
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("go_to_enter_code_button")
                                        ) {
                                            Text("وارد کردن کد", maxLines = 1)
                                        }
                                    }
                                }
                                if (activationState.freeRequestStatus == Tak1FreeRequestStatus.CODE_RECEIVED ||
                                    activationState.freeRequestStatus == Tak1FreeRequestStatus.APPROVED
                                ) {
                                    Button(
                                        onClick = onOpenActivationScreen,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = accent.primary,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("go_to_enter_code_button")
                                    ) {
                                        Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("ورود به صفحه وارد کردن کد فعال‌سازی")
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = DarkSurface,
                            border = BorderStroke(1.dp, DarkDivider),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "درخواست فعال‌سازی رایگان هوش مصنوعی TAK1",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "مراحل ردبانک: ابتدا ردبانک را از ${Tak1RedBankConfig.DOWNLOAD_URL} دانلود و با کد معرف ${Tak1RedBankConfig.REFERRAL_CODE} ثبت‌نام کنید، سپس نام و شماره موبایل ثبت‌نام‌شده را دستی وارد نمایید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(Tak1RedBankConfig.DOWNLOAD_URL))
                                                )
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("support_redbank_download_button")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "دانلود ردبانک", modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("دانلود ردبانک", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(Tak1RedBankConfig.REFERRAL_CODE))
                                            referralCopied = true
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("support_copy_referral_button")
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = "کپی کد معرف i2977", modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            if (referralCopied) "کپی شد!" else "معرف: ${Tak1RedBankConfig.REFERRAL_CODE}",
                                            maxLines = 1
                                        )
                                    }
                                }

                                Text(
                                    text = "لطفاً نام و شماره موبایلی را وارد کنید که با آن در برنامه ردبانک ثبت‌نام کرده‌اید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = accent.primary,
                                    fontWeight = FontWeight.Medium
                                )

                                FormOutlinedInput(
                                    value = unlockName,
                                    onValueChange = { unlockName = it },
                                    label = "نام و نام خانوادگی",
                                    testTag = "unlock_name_input"
                                )

                                FormOutlinedInput(
                                    value = unlockPhone,
                                    onValueChange = { unlockPhone = it },
                                    label = "شماره موبایل ثبت‌نام‌شده در ردبانک",
                                    placeholder = "09123456789",
                                    testTag = "unlock_phone_input"
                                )

                                // Live summary preview before preparing email
                                if (unlockName.isNotBlank() || unlockPhone.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = DarkSurfaceElevated,
                                        border = BorderStroke(1.dp, DarkDivider),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text("پیش‌نمایش درخواست:", style = MaterialTheme.typography.labelMedium, color = accent.primary)
                                            Text("نام: ${unlockName.trim()}", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                            Text("شماره ردبانک: ${unlockPhone.trim()}", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                            Text("کد معرف: ${Tak1RedBankConfig.REFERRAL_CODE}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                        }
                                    }
                                }

                                if (unlockError != null) {
                                    Text(
                                        text = unlockError!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DangerRed
                                    )
                                }

                                Button(
                                    onClick = {
                                        val cleanName = unlockName.trim()
                                        val normalizedPhone = Tak1PhoneNormalizer.normalize(unlockPhone)
                                        if (cleanName.isEmpty() || unlockPhone.isBlank()) {
                                            unlockError = "لطفاً نام و شماره موبایل را کامل وارد کنید."
                                        } else if (normalizedPhone == null) {
                                            unlockError = "شماره موبایل واردشده معتبر نیست (مثال: 09123456789)."
                                        } else {
                                            unlockError = null
                                            val displayPhone = Tak1PhoneNormalizer.formatLocalDisplay(normalizedPhone)
                                            onRecordFreeRequestPrepared(cleanName, displayPhone)

                                            val subject = Uri.encode("درخواست فعال‌سازی رایگان هوش مصنوعی TAK1")
                                            val body = Uri.encode(
                                                "سلام، درخواست فعال‌سازی رایگان هوش مصنوعی در برنامه همراه تک۱ / TAK1 را دارم.\n\n" +
                                                    "نام و نام خانوادگی: $cleanName\n" +
                                                    "شماره موبایل ثبت‌نام‌شده در ردبانک: $displayPhone\n" +
                                                    "کد معرف استفاده‌شده: ${Tak1RedBankConfig.REFERRAL_CODE}\n\n" +
                                                    "لطفاً ثبت‌نام من را بررسی و کد فعال‌سازی اختصاصی را ارسال فرمایید."
                                            )
                                            val intent = Intent(Intent.ACTION_SENDTO).apply {
                                                data = Uri.parse("mailto:${Tak1RedBankConfig.OWNER_EMAIL}?subject=$subject&body=$body")
                                            }
                                            try {
                                                context.startActivity(intent)
                                            } catch (_: Exception) {
                                                unlockError = "برنامه ایمیلی روی دستگاه یافت نشد. می‌توانید دستی به ${Tak1RedBankConfig.OWNER_EMAIL} ایمیل ارسال کنید."
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accent.primary,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("unlock_submit_button")
                                ) {
                                    Text("ارسال درخواست", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                                }

                                TextButton(
                                    onClick = onOpenActivationScreen,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("support_open_activation_button")
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = accent.primary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("کد فعال‌سازی دارم (ورود به صفحه فعال‌سازی)", color = accent.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SupportTabButton(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) accentColor.copy(alpha = 0.18f) else DarkSurfaceElevated,
        border = BorderStroke(1.dp, if (isSelected) accentColor else DarkDivider),
        modifier = modifier.height(64.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) accentColor else TextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isSelected) TextPrimary else TextSecondary,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 2
            )
        }
    }
}
