package com.example.features.activation

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.rotate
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
import com.example.components.FormOutlinedInput
import com.example.data.activation.Tak1ActivationState
import com.example.data.activation.Tak1FreeRequestStatus
import com.example.domain.activation.Tak1BillingAvailability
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

object Tak1RedBankConfig {
    const val DOWNLOAD_URL = "https://red-bank.ir/download/"
    const val REFERRAL_CODE = "i2977"
    const val OWNER_EMAIL = "twshdhndganbazytk@gmail.com"
}

private data class ActivationFaqItem(
    val id: String,
    val question: String,
    val answer: String
)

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
    onOpenDigitalReceipt: () -> Unit = {},
    onBack: () -> Unit,
    isSheetMode: Boolean = false
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val accent = LocalAccentTheme.current

    BackHandler(onBack = onBack)

    var selectedMethodTab by rememberSaveable { mutableIntStateOf(0) } // 0 = رایگان, 1 = خرید دائمی
    var phoneInput by rememberSaveable { mutableStateOf(activationState.freeRequestPhone) }
    var codeInput by rememberSaveable { mutableStateOf("") }
    var referralCopied by remember { mutableStateOf(false) }

    // Collapsible drawer states (حالت کشویی برای خلوت و منظم ماندن صفحه)
    var isFreeStepsExpanded by rememberSaveable { mutableStateOf(false) }
    var isPaidFeaturesExpanded by rememberSaveable { mutableStateOf(false) }
    var isCodeEntryExpanded by rememberSaveable {
        mutableStateOf(activationState.cooldownRemainingSeconds > 0 || !feedbackMessage.isNullOrBlank())
    }
    var isFaqGroupExpanded by rememberSaveable { mutableStateOf(false) }
    var expandedFaqId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(activationState.cooldownRemainingSeconds, feedbackMessage) {
        if (activationState.cooldownRemainingSeconds > 0 || !feedbackMessage.isNullOrBlank()) {
            isCodeEntryExpanded = true
        }
    }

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

    val faqItems = remember {
        listOf(
            ActivationFaqItem(
                id = "faq_offline",
                question = "کد فعال‌سازی ۱۰ رقمی چگونه بررسی می‌شود؟",
                answer = "بررسی کد کاملاً آفلاین روی دستگاه و به‌صورت خودکار انجام می‌شود. پس از هر بار بررسی، محدودیت انتظار ۶۰ ثانیه‌ای فعال می‌گردد."
            ),
            ActivationFaqItem(
                id = "faq_free",
                question = "چگونه اشتراک رایگان هوش مصنوعی را دریافت کنم؟",
                answer = "ردبانک را با کد معرف ${Tak1RedBankConfig.REFERRAL_CODE} نصب و ثبت‌نام کنید و نام و شماره موبایل را در پشتیبانی ثبت نمایید تا کد ۱۰ رقمی برایتان ارسال شود."
            ),
            ActivationFaqItem(
                id = "faq_persist",
                question = "آیا پس از بستن برنامه، اشتراک باقی می‌ماند؟",
                answer = "بله، پس از وارد کردن کد معتبر، فعال‌سازی در حافظه برنامه ذخیره می‌شود و با بستن یا باز کردن مجدد از بین نمی‌رود."
            )
        )
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DarkBackground)
                .then(if (isSheetMode) Modifier else Modifier.statusBarsPadding())
                .navigationBarsPadding()
                .imePadding()
                .testTag("tak1_activation_screen"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Compact Top Bar with Inline Status Pill (no bulky extra banner)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (activationState.isActivated) {
                            Icons.Filled.VerifiedUser
                        } else {
                            Icons.Filled.WorkspacePremium
                        },
                        contentDescription = "فعال‌سازی اشتراک TAK1",
                        tint = if (activationState.isActivated) SuccessGreen else accent.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = "اشتراک هوش مصنوعی",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (activationState.isActivated) {
                            SuccessGreen.copy(alpha = 0.18f)
                        } else {
                            WarningOrange.copy(alpha = 0.16f)
                        },
                        modifier = Modifier.testTag("activation_status_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (activationState.isActivated) Icons.Filled.CheckCircle else Icons.Filled.Lock,
                                contentDescription = null,
                                tint = if (activationState.isActivated) SuccessGreen else WarningOrange,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = if (activationState.isActivated) "فعال" else "غیرفعال",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (activationState.isActivated) SuccessGreen else WarningOrange,
                                fontWeight = FontWeight.Bold
                            )
                        }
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
                        tint = TextPrimary
                    )
                }
            }

            // Centered Segmented Pill Tabs
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = DarkSurface,
                    border = BorderStroke(1.dp, DarkDivider)
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SegmentedMethodPill(
                            title = "رایگان",
                            selected = selectedMethodTab == 0,
                            onClick = { selectedMethodTab = 0 },
                            modifier = Modifier.testTag("tab_free_activation")
                        )
                        SegmentedMethodPill(
                            title = "خرید دائمی",
                            selected = selectedMethodTab == 1,
                            onClick = { selectedMethodTab = 1 },
                            modifier = Modifier.testTag("tab_paid_activation")
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .weight(1f)
                    .testTag("activation_lazy_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Category 1: Active Plan Card (Free vs Paid)
                item {
                    AnimatedContent(
                        targetState = selectedMethodTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "activationMethodCard"
                    ) { tab ->
                        if (tab == 0) {
                            FreeReferralShowcaseCard(
                                accent = accent,
                                freeRequestStatus = activationState.freeRequestStatus,
                                isActivated = activationState.isActivated,
                                referralCopied = referralCopied,
                                isStepsExpanded = isFreeStepsExpanded,
                                onToggleSteps = { isFreeStepsExpanded = !isFreeStepsExpanded },
                                onOpenDownload = {
                                    val intent = Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse(Tak1RedBankConfig.DOWNLOAD_URL)
                                    )
                                    runCatching { context.startActivity(intent) }
                                },
                                onCopyReferral = {
                                    clipboard.setText(AnnotatedString(Tak1RedBankConfig.REFERRAL_CODE))
                                    referralCopied = true
                                },
                                onOpenFreeActivationSupport = onOpenFreeActivationSupport
                            )
                        } else {
                            PaidPermanentShowcaseCard(
                                accent = accent,
                                billingAvailability = billingAvailability,
                                isActivated = activationState.isActivated,
                                activationType = activationState.activationType,
                                isFeaturesExpanded = isPaidFeaturesExpanded,
                                onToggleFeatures = { isPaidFeaturesExpanded = !isPaidFeaturesExpanded },
                                onAttemptPaidPurchase = onAttemptPaidPurchase,
                                onOpenDigitalReceipt = onOpenDigitalReceipt
                            )
                        }
                    }
                }

                // Category 2 (ONLY in Free Tab, Collapsible Drawer): 10-Digit Activation Code
                if (selectedMethodTab == 0) {
                    item {
                        val chevronRotation by animateFloatAsState(
                            targetValue = if (isCodeEntryExpanded) 180f else 0f,
                            label = "codeDrawerChevron"
                        )
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = DarkSurface,
                            border = BorderStroke(
                                1.dp,
                                if (isCodeEntryExpanded) accent.primary.copy(alpha = 0.45f) else DarkDivider
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("activation_code_accordion_card")
                        ) {
                            Column {
                                // Clickable Collapsible Category Header
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 58.dp)
                                        .clickable { isCodeEntryExpanded = !isCodeEntryExpanded }
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                        .testTag("activation_code_accordion_header"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(accent.pillBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.VpnKey,
                                            contentDescription = "ورود کد ۱۰ رقمی",
                                            tint = accent.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "وارد کردن کد فعال‌سازی ۱۰ رقمی",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (isCodeEntryExpanded) {
                                                "شماره و کد را بدون فاصله وارد کنید"
                                            } else {
                                                "کد را دریافت کرده‌اید؟ برای وارد کردن لمس کنید"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = if (isCodeEntryExpanded) "بستن" else "باز کردن",
                                        tint = TextSecondary,
                                        modifier = Modifier
                                            .size(22.dp)
                                            .rotate(chevronRotation)
                                    )
                                }

                                AnimatedVisibility(
                                    visible = isCodeEntryExpanded,
                                    enter = expandVertically() + fadeIn(),
                                    exit = shrinkVertically() + fadeOut()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                                            .testTag("activation_code_form_card"),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        HorizontalDivider(color = DarkDivider, thickness = 1.dp)

                                        FormOutlinedInput(
                                            value = phoneInput,
                                            onValueChange = { phoneInput = it },
                                            label = "شماره موبایل (۱۱ رقم)",
                                            placeholder = "09339509691",
                                            singleLine = true,
                                            testTag = "activation_phone_input"
                                        )

                                        FormOutlinedInput(
                                            value = codeInput,
                                            onValueChange = { codeInput = it },
                                            label = "کد فعال‌سازی (۱۰ رقم)",
                                            placeholder = "0390619691",
                                            singleLine = true,
                                            testTag = "activation_code_input"
                                        )

                                        if (activationState.cooldownRemainingSeconds > 0) {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = WarningOrange.copy(alpha = 0.14f),
                                                border = BorderStroke(1.dp, WarningOrange.copy(alpha = 0.45f)),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("activation_cooldown_banner")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Timer,
                                                        contentDescription = "تایمر محدودیت تلاش مجدد",
                                                        tint = WarningOrange,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Text(
                                                        text = "تا تلاش مجدد: ${activationState.cooldownRemainingSeconds} ثانیه",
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
                                            onClick = { onSubmitCode(phoneInput, codeInput) },
                                            enabled = activationState.cooldownRemainingSeconds <= 0,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = accent.primary,
                                                contentColor = Color.White,
                                                disabledContainerColor = DarkSurfaceElevated,
                                                disabledContentColor = TextMuted
                                            ),
                                            shape = RoundedCornerShape(24.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("activate_submit_button")
                                        ) {
                                            Text(
                                                text = if (activationState.cooldownRemainingSeconds > 0) {
                                                    "فعال‌سازی (${activationState.cooldownRemainingSeconds} ثانیه)"
                                                } else {
                                                    "فعال‌سازی اشتراک"
                                                },
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Category 3: Collapsible FAQ Group Drawer ("سوالات پرتکرار" کشویی)
                item {
                    val faqGroupChevron by animateFloatAsState(
                        targetValue = if (isFaqGroupExpanded) 180f else 0f,
                        label = "faqGroupChevron"
                    )
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = DarkSurface,
                        border = BorderStroke(1.dp, DarkDivider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("activation_faq_section")
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clickable { isFaqGroupExpanded = !isFaqGroupExpanded }
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                    .testTag("activation_faq_header"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.HelpOutline,
                                    contentDescription = "سوالات پرتکرار",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "سوالات پرتکرار",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = if (isFaqGroupExpanded) "بستن" else "باز کردن",
                                    tint = TextSecondary,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .rotate(faqGroupChevron)
                                )
                            }

                            AnimatedVisibility(
                                visible = isFaqGroupExpanded,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Column {
                                    HorizontalDivider(color = DarkDivider, thickness = 1.dp)
                                    faqItems.forEachIndexed { index, faq ->
                                        val isItemExpanded = expandedFaqId == faq.id
                                        val itemChevron by animateFloatAsState(
                                            targetValue = if (isItemExpanded) 180f else 0f,
                                            label = "faqChevron_${faq.id}"
                                        )
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .clickable {
                                                    expandedFaqId = if (isItemExpanded) null else faq.id
                                                }
                                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                                .testTag("faq_item_${faq.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = faq.question,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextPrimary,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Icon(
                                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                                    contentDescription = null,
                                                    tint = TextSecondary,
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .rotate(itemChevron)
                                                )
                                            }
                                            AnimatedVisibility(visible = isItemExpanded) {
                                                Text(
                                                    text = faq.answer,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary,
                                                    modifier = Modifier.padding(top = 8.dp)
                                                )
                                            }
                                        }
                                        if (index < faqItems.lastIndex) {
                                            HorizontalDivider(color = DarkDivider, thickness = 1.dp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Support Link
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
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
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SegmentedMethodPill(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) DarkSurfaceElevated else Color.Transparent,
        label = "pillBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) TextPrimary else TextSecondary,
        label = "pillText"
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = textColor,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun FreeReferralShowcaseCard(
    accent: com.example.ui.theme.AccentThemeTokens,
    freeRequestStatus: Tak1FreeRequestStatus,
    isActivated: Boolean,
    referralCopied: Boolean,
    isStepsExpanded: Boolean,
    onToggleSteps: () -> Unit,
    onOpenDownload: () -> Unit,
    onCopyReferral: () -> Unit,
    onOpenFreeActivationSupport: () -> Unit
) {
    val stepsChevron by animateFloatAsState(
        targetValue = if (isStepsExpanded) 180f else 0f,
        label = "freeStepsChevron"
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = DarkSurface,
        border = BorderStroke(1.dp, accent.primary.copy(alpha = 0.36f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("free_redbank_activation_card")
    ) {
        Column {
            // Gradient Top Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                accent.pillBg,
                                accent.primary.copy(alpha = 0.22f)
                            )
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(accent.gradient),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WorkspacePremium,
                                contentDescription = "فعال‌سازی رایگان",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "فعال‌سازی رایگان TAK1",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "با معرف ردبانک ${Tak1RedBankConfig.REFERRAL_CODE}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = SuccessGreen.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = "۱۰۰٪ رایگان",
                            style = MaterialTheme.typography.labelSmall,
                            color = SuccessGreen,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = accent.primary.copy(alpha = 0.18f), thickness = 1.dp)

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isActivated && freeRequestStatus != Tak1FreeRequestStatus.NOT_SUBMITTED) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DarkSurfaceElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "وضعیت درخواست: ${freeRequestStatus.persianLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                // Quick action row (Download + Copy Referral)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenDownload,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, DarkDivider),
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
                        Text("دانلود ردبانک", color = TextPrimary, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = onCopyReferral,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, DarkDivider),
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
                            color = TextPrimary,
                            maxLines = 1
                        )
                    }
                }

                // Collapsible 4-Step Guide inside Free Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = DarkSurfaceElevated,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(onClick = onToggleSteps)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("free_steps_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "مراحل دریافت کد رایگان",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium
                            )
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = if (isStepsExpanded) "بستن مراحل" else "نمایش مراحل",
                                tint = TextSecondary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .rotate(stepsChevron)
                            )
                        }

                        AnimatedVisibility(
                            visible = isStepsExpanded,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(
                                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                ActivationCheckRow(
                                    text = "۱. دانلود و نصب برنامه ردبانک",
                                    accentColor = accent.primary
                                )
                                ActivationCheckRow(
                                    text = "۲. ثبت‌نام با کد معرف ${Tak1RedBankConfig.REFERRAL_CODE}",
                                    accentColor = accent.primary
                                )
                                ActivationCheckRow(
                                    text = "۳. ارسال نام و شماره در پشتیبانی برنامه",
                                    accentColor = accent.primary
                                )
                                ActivationCheckRow(
                                    text = "۴. دریافت و وارد کردن کد ۱۰ رقمی زیر",
                                    accentColor = accent.primary
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onOpenFreeActivationSupport,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent.primary,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("open_free_support_button")
                ) {
                    Text(
                        text = "ثبت درخواست فعال‌سازی رایگان",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun PaidPermanentShowcaseCard(
    accent: com.example.ui.theme.AccentThemeTokens,
    billingAvailability: Tak1BillingAvailability,
    isActivated: Boolean,
    activationType: com.example.data.activation.Tak1ActivationType,
    isFeaturesExpanded: Boolean,
    onToggleFeatures: () -> Unit,
    onAttemptPaidPurchase: () -> Unit,
    onOpenDigitalReceipt: () -> Unit
) {
    val featuresChevron by animateFloatAsState(
        targetValue = if (isFeaturesExpanded) 180f else 0f,
        label = "paidFeaturesChevron"
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = DarkSurface,
        border = BorderStroke(1.dp, accent.primary.copy(alpha = 0.36f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("paid_activation_card")
    ) {
        Column {
            // Gradient Top Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                accent.pillBg,
                                accent.primary.copy(alpha = 0.24f)
                            )
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(accent.gradient),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WorkspacePremium,
                                contentDescription = "خرید اشتراک دائمی",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "اشتراک دائمی TAK1",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "پرداخت یک‌باره و همیشگی",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Surface(
                            shape = CircleShape,
                            color = accent.primary.copy(alpha = 0.22f)
                        ) {
                            Text(
                                text = "دائمی",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = billingAvailability.formattedPricePersian,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            HorizontalDivider(color = accent.primary.copy(alpha = 0.18f), thickness = 1.dp)

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(accent.pillBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = accent.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = "دسترسی دائمی به دستیار هوشمند و تحلیل عملکرد",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Collapsible Features Drawer inside Paid Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = DarkSurfaceElevated,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(onClick = onToggleFeatures)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("paid_features_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "مشاهده امکانات اشتراک دائمی",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium
                            )
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = if (isFeaturesExpanded) "بستن امکانات" else "نمایش امکانات",
                                tint = TextSecondary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .rotate(featuresChevron)
                            )
                        }

                        AnimatedVisibility(
                            visible = isFeaturesExpanded,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(
                                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                ActivationCheckRow(
                                    text = "برنامه‌ریزی و پاسخ‌گویی هوشمند دستیار TAK1",
                                    accentColor = accent.primary
                                )
                                ActivationCheckRow(
                                    text = "تحلیل عملکرد اهداف، عادت‌ها و روتین‌ها",
                                    accentColor = accent.primary
                                )
                                ActivationCheckRow(
                                    text = "حفظ دائمی دسترسی پس از بستن برنامه",
                                    accentColor = accent.primary
                                )
                            }
                        }
                    }
                }

                if (isActivated && activationType == com.example.data.activation.Tak1ActivationType.PAID_PERMANENT) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SuccessGreen.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paid_activated_success_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "خرید دائمی همراه تک۱ فعال است ✓",
                                style = MaterialTheme.typography.titleSmall,
                                color = SuccessGreen,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "دسترسی دائمی شما تأیید شده و نیازی به پرداخت مجدد نیست.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Button(
                        onClick = onOpenDigitalReceipt,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent.primary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("view_digital_receipt_button")
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("مشاهده رسید رسمی خرید", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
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
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }

                    Button(
                        onClick = onAttemptPaidPurchase,
                        enabled = billingAvailability.isReady,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent.primary,
                            contentColor = Color.White,
                            disabledContainerColor = DarkSurfaceElevated,
                            disabledContentColor = TextMuted
                        ),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("paid_purchase_button")
                    ) {
                        Text(
                            text = if (billingAvailability.isReady) {
                                "پرداخت ${billingAvailability.formattedPricePersian} و فعال‌سازی دائمی"
                            } else {
                                "درگاه پرداخت هنوز راه‌اندازی نشده است"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivationCheckRow(
    text: String,
    accentColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}
