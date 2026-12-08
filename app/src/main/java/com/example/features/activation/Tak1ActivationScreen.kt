package com.example.features.activation

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.components.FormOutlinedInput
import com.example.components.SubScreenTopBar
import com.example.data.activation.Tak1ActivationState
import com.example.data.activation.Tak1FreeRequestStatus
import com.example.domain.activation.Tak1BillingAvailability
import com.example.domain.activation.Tak1BillingGateway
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
import kotlinx.coroutines.isActive

object Tak1RedBankConfig {
    const val DOWNLOAD_URL = "https://red-bank.ir/download/"
    const val REFERRAL_CODE = "i2977"
    const val OWNER_EMAIL = "twshdhndganbazytk@gmail.com"
}

@Composable
fun Tak1ActivationScreen(
    activationState: Tak1ActivationState,
    billingAvailability: Tak1BillingAvailability,
    feedbackMessage: String?,
    isFeedbackError: Boolean,
    onSubmitCode: (phone: String, code: String) -> Unit,
    onAttemptPaidPurchase: () -> Unit,
    onRefreshCooldown: () -> Unit,
    onOpenFreeActivationSupport: () -> Unit,
    onOpenSupport: () -> Unit,
    onBack: () -> Unit,
    isSheetMode: Boolean = false
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val accent = LocalAccentTheme.current

    BackHandler(onBack = onBack)

    var phoneInput by rememberSaveable {
        mutableStateOf(activationState.freeRequestPhone)
    }
    var codeInput by rememberSaveable { mutableStateOf("") }
    var referralCopied by remember { mutableStateOf(false) }

    LaunchedEffect(activationState.cooldownRemainingSeconds) {
        if (activationState.cooldownRemainingSeconds > 0) {
            delay(1050L)
            onRefreshCooldown()
        }
    }

    LaunchedEffect(referralCopied) {
        if (referralCopied) {
            delay(2200L)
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
                .testTag("tak1_activation_screen"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SubScreenTopBar(
                title = "فعال‌سازی هوش مصنوعی TAK1",
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .weight(1f)
                    .testTag("activation_lazy_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Hero header & current license status
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = DarkSurface,
                        border = BorderStroke(1.dp, accent.primary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(accent.pillBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (activationState.isActivated) {
                                            Icons.Filled.VerifiedUser
                                        } else {
                                            Icons.Filled.AutoAwesome
                                        },
                                        contentDescription = "وضعیت فعال‌سازی هوش مصنوعی TAK1",
                                        tint = if (activationState.isActivated) SuccessGreen else accent.primary
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "فعال‌سازی هوش مصنوعی TAK1",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "برای دسترسی به چت و ابزارهای هوشمند TAK1، یکی از دو روش زیر را انتخاب کنید یا کد فعال‌سازی خود را وارد نمایید.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (activationState.isActivated) {
                                    SuccessGreen.copy(alpha = 0.14f)
                                } else {
                                    WarningOrange.copy(alpha = 0.12f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (activationState.isActivated) SuccessGreen.copy(alpha = 0.5f) else WarningOrange.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("activation_status_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (activationState.isActivated) Icons.Filled.CheckCircle else Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = if (activationState.isActivated) SuccessGreen else WarningOrange,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (activationState.isActivated) {
                                                "وضعیت فعلی: فعال (دائمی)"
                                            } else {
                                                "وضعیت فعلی: غیرفعال"
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (activationState.isActivated) SuccessGreen else WarningOrange,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (!activationState.isActivated &&
                                            activationState.freeRequestStatus != Tak1FreeRequestStatus.NOT_SUBMITTED
                                        ) {
                                            Text(
                                                text = "وضعیت درخواست رایگان: ${activationState.freeRequestStatus.persianLabel}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Method 1: Permanent paid access (150,000 Toman, strictly honest when gateway unavailable)
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = DarkSurface,
                        border = BorderStroke(1.dp, DarkDivider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paid_activation_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "روش اول: خرید دسترسی دائمی",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = accent.pillBg
                                ) {
                                    Text(
                                        text = billingAvailability.formattedPricePersian,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = accent.primary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Text(
                                text = "پرداخت یک‌باره برای دسترسی همیشگی به هوش مصنوعی TAK1 (حتی پس از بستن برنامه یا راه‌اندازی مجدد گوشی).",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = DarkSurfaceElevated,
                                border = BorderStroke(1.dp, DarkDivider),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("billing_unavailable_badge")
                            ) {
                                Text(
                                    text = billingAvailability.statusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }

                            OutlinedButton(
                                onClick = onAttemptPaidPurchase,
                                enabled = billingAvailability.isReady,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (billingAvailability.isReady) accent.primary else DarkDivider
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("paid_purchase_button")
                            ) {
                                Text(
                                    text = if (billingAvailability.isReady) {
                                        "پرداخت ${billingAvailability.formattedPricePersian} و فعال‌سازی دائمی"
                                    } else {
                                        "درگاه پرداخت هنوز راه‌اندازی نشده است"
                                    },
                                    color = if (billingAvailability.isReady) accent.primary else TextMuted
                                )
                            }
                        }
                    }
                }

                // Method 2: Free RedBank Referral Activation
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = DarkSurface,
                        border = BorderStroke(1.dp, DarkDivider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("free_redbank_activation_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "روش دوم: دریافت فعال‌سازی رایگان",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = SuccessGreen.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "رایگان",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SuccessGreen,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            val steps = listOf(
                                "۱. دانلود و نصب برنامه ردبانک از نشانی رسمی ${Tak1RedBankConfig.DOWNLOAD_URL}",
                                "۲. ثبت‌نام در ردبانک با کد معرف اختصاصی ${Tak1RedBankConfig.REFERRAL_CODE}",
                                "۳. بازگشت به برنامه همراه تک۱",
                                "۴. ورود به بخش «پشتیبانی ← فعال‌سازی رایگان هوش مصنوعی»",
                                "۵. وارد کردن نام و نام خانوادگی و شماره تلفن ثبت‌نام‌شده در ردبانک و آماده کردن ایمیل برای مالک TAK1",
                                "۶. دریافت کد فعال‌سازی امضاشده پس از بررسی و وارد کردن آن در بخش زیر"
                            )
                            steps.forEach { step ->
                                Text(
                                    text = step,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse(Tak1RedBankConfig.DOWNLOAD_URL)
                                        )
                                        runCatching { context.startActivity(intent) }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, accent.primary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("open_redbank_download_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = "دانلود ردبانک",
                                        tint = accent.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("دانلود ردبانک", color = accent.primary, maxLines = 1)
                                }

                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(Tak1RedBankConfig.REFERRAL_CODE))
                                        referralCopied = true
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, accent.secondary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("copy_referral_code_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = "کپی کد معرف i2977",
                                        tint = accent.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (referralCopied) "کپی شد!" else "کد معرف: ${Tak1RedBankConfig.REFERRAL_CODE}",
                                        color = accent.secondary,
                                        maxLines = 1
                                    )
                                }
                            }

                            Button(
                                onClick = onOpenFreeActivationSupport,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent.pillBg,
                                    contentColor = accent.primary
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("open_free_support_button")
                            ) {
                                Text(
                                    text = "ثبت درخواست فعال‌سازی رایگان در پشتیبانی",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Code Verification & Activation Form
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = DarkSurface,
                        border = BorderStroke(1.dp, accent.primary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("activation_code_form_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "وارد کردن کد فعال‌سازی اختصاصی",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "کد فعال‌سازی به‌صورت آفلاین روی دستگاه بررسی می‌شود و فقط برای شماره تلفن ثبت‌شده معتبر است.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )

                            FormOutlinedInput(
                                value = phoneInput,
                                onValueChange = { phoneInput = it },
                                label = "شماره تلفن (مثال: 09123456789)",
                                placeholder = "09123456789",
                                singleLine = true,
                                testTag = "activation_phone_input"
                            )

                            FormOutlinedInput(
                                value = codeInput,
                                onValueChange = { codeInput = it },
                                label = "کد فعال‌سازی امضاشده",
                                placeholder = "TAK1-XXXXX-XXXXX-...",
                                singleLine = false,
                                minLines = 2,
                                testTag = "activation_code_input"
                            )

                            if (activationState.cooldownRemainingSeconds > 0) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = WarningOrange.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, WarningOrange.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("activation_cooldown_banner")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Timer,
                                            contentDescription = "تایمر محدودیت تلاش مجدد",
                                            tint = WarningOrange,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "زمان باقی‌مانده تا تلاش مجدد: ${activationState.cooldownRemainingSeconds} ثانیه",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = WarningOrange,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            if (!feedbackMessage.isNullOrBlank()) {
                                Text(
                                    text = feedbackMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isFeedbackError) DangerRed else SuccessGreen,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.testTag("activation_feedback_text")
                                )
                            }

                            Button(
                                onClick = {
                                    onSubmitCode(phoneInput, codeInput)
                                },
                                enabled = activationState.cooldownRemainingSeconds <= 0,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent.primary,
                                    contentColor = Color.White,
                                    disabledContainerColor = DarkSurfaceElevated,
                                    disabledContentColor = TextMuted
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("activate_submit_button")
                            ) {
                                Text(
                                    text = if (activationState.cooldownRemainingSeconds > 0) {
                                        "فعال‌سازی (${activationState.cooldownRemainingSeconds} ثانیه)"
                                    } else {
                                        "فعال‌سازی"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                }

                // Bottom Support Link & Short Usage Guide
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "نکته: بررسی کد بدون نیاز به اینترنت و با امضای دیجیتال انجام می‌شود. پس از هر بار بررسی کد، محدودیت ۶۰ ثانیه‌ای فعال می‌گردد.",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            textAlign = TextAlign.Center
                        )
                        TextButton(
                            onClick = onOpenSupport,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("activation_support_link")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SupportAgent,
                                contentDescription = "پشتیبانی",
                                tint = accent.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "نیاز به راهنمایی دارید؟ ورود به پشتیبانی",
                                color = accent.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}
