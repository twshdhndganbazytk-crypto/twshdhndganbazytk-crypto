package com.example.features.activation

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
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
import com.example.ui.theme.Tak1LuxuryColors
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningOrange
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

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
    isPurchaseInProgress: Boolean = false,
    onSubmitCode: (phone: String, code: String) -> Unit,
    onAttemptPaidPurchase: () -> Unit,
    onRetryFetchProduct: () -> Unit = {},
    onOpenPurchaseHistory: () -> Unit = {},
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
    var showSandboxCheckoutDialog by remember { mutableStateOf(false) }
    var sandboxCancelledNotice by remember { mutableStateOf<String?>(null) }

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

    LaunchedEffect(selectedMethodTab) {
        if (selectedMethodTab == 1 &&
            billingAvailability.isConfigured &&
            !billingAvailability.isLoadingProduct &&
            billingAvailability.productDetails == null
        ) {
            onRetryFetchProduct()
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
                question = "کد فعال‌سازی ۱۲ رقمی چگونه بررسی می‌شود؟",
                answer = "بررسی کد کاملاً آفلاین روی دستگاه و به‌صورت خودکار انجام می‌شود. پس از هر بار بررسی، محدودیت انتظار ۶۰ ثانیه‌ای فعال می‌گردد."
            ),
            ActivationFaqItem(
                id = "faq_free",
                question = "چگونه اشتراک رایگان هوش مصنوعی را دریافت کنم؟",
                answer = "ردبانک را با کد معرف ${Tak1RedBankConfig.REFERRAL_CODE} نصب و ثبت‌نام کنید و نام و شماره موبایل را در پشتیبانی ثبت نمایید تا کد ۱۲ رقمی برایتان ارسال شود."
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

            // Centered Segmented Pill Tabs with animated icons & luxury highlights
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = DarkSurface,
                    border = BorderStroke(
                        1.dp,
                        if (selectedMethodTab == 1) {
                            Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.42f)
                        } else {
                            accent.primary.copy(alpha = 0.34f)
                        }
                    ),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SegmentedMethodPill(
                            title = "رایگان",
                            icon = Icons.Filled.CardGiftcard,
                            selected = selectedMethodTab == 0,
                            activeColor = SuccessGreen,
                            onClick = { selectedMethodTab = 0 },
                            modifier = Modifier.testTag("tab_free_activation")
                        )
                        SegmentedMethodPill(
                            title = "خرید دائمی",
                            icon = Icons.Filled.WorkspacePremium,
                            selected = selectedMethodTab == 1,
                            activeColor = Tak1LuxuryColors.GoldBright,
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
                        transitionSpec = {
                            (fadeIn(tween(260)) +
                                slideInVertically(tween(260)) { it / 16 } +
                                scaleIn(initialScale = 0.97f, animationSpec = tween(260))) togetherWith
                                (fadeOut(tween(170)) +
                                    slideOutVertically(tween(170)) { -it / 24 } +
                                    scaleOut(targetScale = 0.98f, animationSpec = tween(170)))
                        },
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
                                billingAvailability = billingAvailability,
                                isActivated = activationState.isActivated,
                                activationType = activationState.activationType,
                                isFeaturesExpanded = isPaidFeaturesExpanded,
                                onToggleFeatures = { isPaidFeaturesExpanded = !isPaidFeaturesExpanded },
                                onRetryFetchProduct = onRetryFetchProduct
                            )
                        }
                    }
                }

                if (selectedMethodTab == 1) {
                    item {
                        val effectiveFeedback = feedbackMessage ?: sandboxCancelledNotice
                        val effectiveIsError = if (feedbackMessage != null) isFeedbackError else sandboxCancelledNotice != null
                        PaidPermanentActionsCard(
                            billingAvailability = billingAvailability,
                            isActivated = activationState.isActivated,
                            activationType = activationState.activationType,
                            isPurchaseInProgress = isPurchaseInProgress,
                            feedbackMessage = effectiveFeedback,
                            isFeedbackError = effectiveIsError,
                            onAttemptPaidPurchase = {
                                if (billingAvailability.isTestMode) {
                                    sandboxCancelledNotice = null
                                    showSandboxCheckoutDialog = true
                                } else {
                                    onAttemptPaidPurchase()
                                }
                            },
                            onOpenDigitalReceipt = onOpenDigitalReceipt,
                            onOpenPurchaseHistory = onOpenPurchaseHistory
                        )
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
                                            contentDescription = "ورود کد ۱۲ رقمی",
                                            tint = accent.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "وارد کردن کد فعال‌سازی ۱۲ رقمی",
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
                                            placeholder = "09123456789",
                                            singleLine = true,
                                            testTag = "activation_phone_input"
                                        )

                                        FormOutlinedInput(
                                            value = codeInput,
                                            onValueChange = { codeInput = it },
                                            label = "کد فعال‌سازی (۱۲ رقم)",
                                            placeholder = "801357967898",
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
                                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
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

            if (showSandboxCheckoutDialog) {
                MyketSandboxCheckoutDialog(
                    productTitle = billingAvailability.productDetails?.title ?: "هوش مصنوعی همراه تک۱",
                    priceDisplay = billingAvailability.productDetails?.priceFormatted ?: "۲۴۵٬۰۰۰ تومان",
                    onConfirm = {
                        showSandboxCheckoutDialog = false
                        sandboxCancelledNotice = null
                        onAttemptPaidPurchase()
                    },
                    onCancel = {
                        showSandboxCheckoutDialog = false
                        sandboxCancelledNotice = "پرداخت آزمایشی توسط شما لغو شد."
                    }
                )
            }
        }
    }
}

@Composable
private fun SegmentedMethodPill(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) DarkSurfaceElevated else Color.Transparent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "pillBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) activeColor.copy(alpha = 0.55f) else Color.Transparent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "pillBorder"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) TextPrimary else TextSecondary,
        label = "pillText"
    )
    val iconColor by animateColorAsState(
        targetValue = if (selected) activeColor else TextMuted,
        label = "pillIcon"
    )
    val pillScale by animateFloatAsState(
        targetValue = if (selected) 1.02f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "pillScale"
    )

    Surface(
        shape = RoundedCornerShape(15.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .scale(pillScale)
            .height(42.dp)
            .clip(RoundedCornerShape(15.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(16.dp)
            )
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
    val motionEnabled = rememberActivationMotionEnabled()
    val phaseState = rememberActivationLoopPhaseState(
        enabled = motionEnabled,
        durationMillis = 5600,
        label = "freeCardPhase"
    )
    val stepsChevron by animateFloatAsState(
        targetValue = if (isStepsExpanded) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "freeStepsChevron"
    )

    val ctaInteractionSource = remember { MutableInteractionSource() }
    val isCtaPressed by ctaInteractionSource.collectIsPressedAsState()
    val ctaScale by animateFloatAsState(
        targetValue = if (isCtaPressed) 0.97f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "freeCtaScale"
    )

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = DarkSurface,
        shadowElevation = 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .animatedShimmerBorder(
                colors = listOf(
                    SuccessGreen.copy(alpha = 0.65f),
                    accent.primary.copy(alpha = 0.55f),
                    accent.secondary.copy(alpha = 0.45f),
                    SuccessGreen.copy(alpha = 0.65f)
                ),
                cornerRadius = 26.dp,
                strokeWidth = 1.3.dp,
                phaseProvider = phaseState::value
            )
            .testTag("free_redbank_activation_card")
    ) {
        Column {
            // Animated Emerald & Aurora Hero Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                accent.pillBg,
                                DarkSurfaceElevated,
                                SuccessGreen.copy(alpha = 0.14f)
                            )
                        )
                    )
            ) {
                AuroraMeshCardBackground(
                    primaryColor = accent.primary,
                    secondaryColor = accent.secondary,
                    highlightColor = SuccessGreen,
                    phaseProvider = phaseState::value,
                    modifier = Modifier.matchParentSize()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        OrbitalHaloIconBadge(
                            primaryColor = SuccessGreen,
                            secondaryColor = accent.primary,
                            phaseProvider = phaseState::value,
                            size = 46.dp
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(accent.primary, SuccessGreen)
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CardGiftcard,
                                    contentDescription = "فعال‌سازی رایگان",
                                    tint = Color.White,
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "فعال‌سازی رایگان TAK1",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = SuccessGreen,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "با معرف ردبانک ${Tak1RedBankConfig.REFERRAL_CODE}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = SuccessGreen.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .graphicsLayer {
                                        val s = if (motionEnabled) {
                                            0.88f + 0.24f * ((sin(phaseState.value * 4f * PI.toFloat()) + 1f) * 0.5f)
                                        } else {
                                            1f
                                        }
                                        scaleX = s
                                        scaleY = s
                                    }
                                    .clip(CircleShape)
                                    .background(SuccessGreen)
                            )
                            Text(
                                text = "۱۰۰٪ رایگان",
                                style = MaterialTheme.typography.labelSmall,
                                color = SuccessGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                color = SuccessGreen.copy(alpha = 0.24f),
                thickness = 1.dp
            )

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!isActivated && freeRequestStatus != Tak1FreeRequestStatus.NOT_SUBMITTED) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = DarkSurfaceElevated,
                        border = BorderStroke(1.dp, accent.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = accent.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "وضعیت درخواست: ${freeRequestStatus.persianLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // Quick action row (Download + Copy Referral with interactive copied feedback)
                val copyBorderColor by animateColorAsState(
                    targetValue = if (referralCopied) SuccessGreen else accent.primary.copy(alpha = 0.35f),
                    label = "copyBorderColor"
                )
                val copyBgColor by animateColorAsState(
                    targetValue = if (referralCopied) SuccessGreen.copy(alpha = 0.14f) else DarkSurfaceElevated.copy(alpha = 0.7f),
                    label = "copyBgColor"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenDownload,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, DarkDivider),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = DarkSurfaceElevated.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("open_redbank_download_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "دانلود ردبانک",
                            tint = accent.primary,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "دانلود ردبانک",
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    OutlinedButton(
                        onClick = onCopyReferral,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.1.dp, copyBorderColor),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = copyBgColor
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("copy_referral_code_button")
                    ) {
                        AnimatedContent(
                            targetState = referralCopied,
                            label = "copyReferralIcon"
                        ) { copied ->
                            Icon(
                                imageVector = if (copied) Icons.Filled.CheckCircle else Icons.Filled.ContentCopy,
                                contentDescription = "کپی کد معرف i2977",
                                tint = if (copied) SuccessGreen else accent.secondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (referralCopied) "کپی شد!" else "کد معرف: ${Tak1RedBankConfig.REFERRAL_CODE}",
                            color = if (referralCopied) SuccessGreen else TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                // Collapsible 4-Step Interactive Timeline inside Free Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = DarkSurfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (isStepsExpanded) accent.primary.copy(alpha = 0.42f) else DarkDivider
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .clickable(onClick = onToggleSteps)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("free_steps_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(accent.primary.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.WorkspacePremium,
                                        contentDescription = null,
                                        tint = accent.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                Text(
                                    text = "مراحل دریافت کد رایگان",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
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
                            enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(
                                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                            ) {
                                HorizontalDivider(
                                    color = DarkDivider,
                                    thickness = 0.8.dp,
                                    modifier = Modifier.padding(bottom = 10.dp)
                                )
                                FreeTimelineStepRow(
                                    stepNumber = "۱",
                                    text = "۱. دانلود و نصب برنامه ردبانک",
                                    accentColor = accent.primary,
                                    showConnector = true
                                )
                                FreeTimelineStepRow(
                                    stepNumber = "۲",
                                    text = "۲. ثبت‌نام با کد معرف ${Tak1RedBankConfig.REFERRAL_CODE}",
                                    accentColor = accent.secondary,
                                    showConnector = true
                                )
                                FreeTimelineStepRow(
                                    stepNumber = "۳",
                                    text = "۳. ارسال نام و شماره در پشتیبانی برنامه",
                                    accentColor = SuccessGreen,
                                    showConnector = true
                                )
                                FreeTimelineStepRow(
                                    stepNumber = "۴",
                                    text = "۴. دریافت و وارد کردن کد ۱۲ رقمی زیر",
                                    accentColor = accent.primary,
                                    showConnector = false
                                )
                            }
                        }
                    }
                }

                // Shimmering Gradient Primary CTA
                Button(
                    onClick = onOpenFreeActivationSupport,
                    interactionSource = ctaInteractionSource,
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .scale(ctaScale)
                        .height(52.dp)
                        .testTag("open_free_support_button")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        accent.primary,
                                        accent.secondary,
                                        SuccessGreen.copy(alpha = 0.88f)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        ShimmerSheenOverlay(
                            phaseProvider = phaseState::value,
                            sheenColor = Color.White,
                            cornerRadius = 22.dp,
                            modifier = Modifier.matchParentSize()
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "ثبت درخواست فعال‌سازی رایگان",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaidPermanentShowcaseCard(
    billingAvailability: Tak1BillingAvailability,
    isActivated: Boolean,
    activationType: com.example.data.activation.Tak1ActivationType,
    isFeaturesExpanded: Boolean,
    onToggleFeatures: () -> Unit,
    onRetryFetchProduct: () -> Unit
) {
    val motionEnabled = rememberActivationMotionEnabled()
    val phaseState = rememberActivationLoopPhaseState(
        enabled = motionEnabled,
        durationMillis = 6200,
        label = "paidLuxuryPhase"
    )
    val featuresChevron by animateFloatAsState(
        targetValue = if (isFeaturesExpanded) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "paidFeaturesChevron"
    )
    val product = billingAvailability.productDetails

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = Tak1LuxuryColors.DeepObsidian,
        shadowElevation = 14.dp,
        modifier = Modifier
            .fillMaxWidth()
            .animatedShimmerBorder(
                colors = listOf(
                    Tak1LuxuryColors.GoldBright.copy(alpha = 0.82f),
                    Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.55f),
                    Tak1LuxuryColors.GoldDeep.copy(alpha = 0.50f),
                    Tak1LuxuryColors.SilverPrimary.copy(alpha = 0.45f),
                    Tak1LuxuryColors.GoldBright.copy(alpha = 0.78f)
                ),
                cornerRadius = 26.dp,
                strokeWidth = 1.4.dp,
                phaseProvider = phaseState::value
            )
            .testTag("paid_activation_card")
    ) {
        Column {
            // Luxury Obsidian + Animated Liquid Gold Top Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Tak1LuxuryColors.ObsidianElevated,
                                Tak1LuxuryColors.ObsidianCard,
                                Tak1LuxuryColors.DeepObsidian
                            )
                        )
                    )
            ) {
                GoldLuxuryCardCanvas(
                    phaseProvider = phaseState::value,
                    modifier = Modifier.matchParentSize()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        OrbitalHaloIconBadge(
                            primaryColor = Tak1LuxuryColors.GoldBright,
                            secondaryColor = Tak1LuxuryColors.GoldPrimary,
                            phaseProvider = phaseState::value,
                            size = 50.dp
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Tak1LuxuryColors.DeepObsidian,
                                border = BorderStroke(1.5.dp, Tak1LuxuryColors.GoldBright)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_planyar_foreground_1795788398189),
                                    contentDescription = "لوگوی همراه تک۱",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "هوش مصنوعی همراه تک۱",
                                style = MaterialTheme.typography.titleSmall,
                                color = Tak1LuxuryColors.GoldBright,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "یک‌بار خرید، دسترسی دائمی",
                                style = MaterialTheme.typography.bodySmall,
                                color = Tak1LuxuryColors.SilverPrimary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, Tak1LuxuryColors.GoldBright.copy(alpha = 0.58f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Verified,
                                contentDescription = null,
                                tint = Tak1LuxuryColors.GoldBright,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (billingAvailability.isTestMode) "مایکت • آزمایشی" else "مایکت",
                                style = MaterialTheme.typography.labelSmall,
                                color = Tak1LuxuryColors.GoldBright,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                color = Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.34f),
                thickness = 1.dp
            )

            Column(
                modifier = Modifier
                    .background(Tak1LuxuryColors.ObsidianCard)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "با خرید دائمی، قابلیت‌های ویژه هوش مصنوعی همراه تک۱ را برای همیشه فعال کنید.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Tak1LuxuryColors.SilverPrimary,
                    fontWeight = FontWeight.Medium
                )

                // Kinetic Obsidian Price Plaque (never shows hardcoded/fake prices)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Tak1LuxuryColors.ObsidianElevated,
                    border = BorderStroke(
                        1.dp,
                        Brush.linearGradient(
                            colors = listOf(
                                Tak1LuxuryColors.GoldBright.copy(alpha = 0.45f),
                                Tak1LuxuryColors.HairlineBorder,
                                Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.30f)
                            )
                        )
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paid_price_box")
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        ShimmerSheenOverlay(
                            phaseProvider = phaseState::value,
                            sheenColor = Tak1LuxuryColors.GoldBright,
                            cornerRadius = 18.dp,
                            modifier = Modifier.matchParentSize()
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.45f)),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Diamond,
                                        contentDescription = null,
                                        tint = Tak1LuxuryColors.GoldBright,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "قیمت رسمی محصول در مایکت",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Tak1LuxuryColors.SilverMuted
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                when {
                                    billingAvailability.isLoadingProduct -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                color = Tak1LuxuryColors.GoldBright,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "در حال دریافت قیمت از مایکت...",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Tak1LuxuryColors.SilverPrimary
                                            )
                                        }
                                    }

                                    product?.priceFormatted != null -> {
                                        Text(
                                            text = buildString {
                                                append(product.priceFormatted)
                                                if (!product.currencyCode.isNullOrBlank() &&
                                                    !product.priceFormatted.contains(product.currencyCode)
                                                ) {
                                                    append(" ${product.currencyCode}")
                                                }
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Tak1LuxuryColors.GoldBright,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    else -> {
                                        Text(
                                            text = "قیمت پس از اتصال به مایکت نمایش داده می‌شود",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Tak1LuxuryColors.SilverMuted
                                        )
                                    }
                                }
                            }

                            if (!billingAvailability.isLoadingProduct && billingAvailability.isConfigured && product == null) {
                                TextButton(
                                    onClick = onRetryFetchProduct,
                                    modifier = Modifier.testTag("paid_retry_fetch_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = "تلاش مجدد",
                                        tint = Tak1LuxuryColors.GoldBright,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("تلاش مجدد", color = Tak1LuxuryColors.GoldBright)
                                }
                            } else if (product?.priceFormatted != null) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = SuccessGreen.copy(alpha = 0.14f),
                                    border = BorderStroke(0.8.dp, SuccessGreen.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = "همیشگی",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SuccessGreen,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Collapsible Luxury Features Drawer inside Paid Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Tak1LuxuryColors.ObsidianElevated,
                    border = BorderStroke(
                        1.dp,
                        if (isFeaturesExpanded) Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.45f) else Tak1LuxuryColors.HairlineBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .clickable(onClick = onToggleFeatures)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("paid_features_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = Tak1LuxuryColors.GoldBright,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                Text(
                                    text = "امکانات خرید دائمی",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Tak1LuxuryColors.SilverPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = if (isFeaturesExpanded) "بستن امکانات" else "نمایش امکانات",
                                tint = Tak1LuxuryColors.SilverMuted,
                                modifier = Modifier
                                    .size(20.dp)
                                    .rotate(featuresChevron)
                            )
                        }

                        AnimatedVisibility(
                            visible = isFeaturesExpanded,
                            enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(
                                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                HorizontalDivider(
                                    color = Tak1LuxuryColors.HairlineBorder,
                                    thickness = 0.8.dp,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                                LuxuryFeatureRow(
                                    icon = Icons.Filled.AutoAwesome,
                                    text = "برنامه‌ریزی و پاسخ‌گویی هوشمند دستیار TAK1",
                                    accentColor = Tak1LuxuryColors.GoldBright
                                )
                                LuxuryFeatureRow(
                                    icon = Icons.Filled.VerifiedUser,
                                    text = "پرداخت یک‌باره و غیرمصرفی با تأیید رسمی مایکت",
                                    accentColor = Tak1LuxuryColors.GoldBright
                                )
                                LuxuryFeatureRow(
                                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                                    text = "رسید دیجیتال اختصاصی و دسترسی دائمی",
                                    accentColor = Tak1LuxuryColors.GoldBright
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaidPermanentActionsCard(
    billingAvailability: Tak1BillingAvailability,
    isActivated: Boolean,
    activationType: com.example.data.activation.Tak1ActivationType,
    isPurchaseInProgress: Boolean,
    feedbackMessage: String?,
    isFeedbackError: Boolean,
    onAttemptPaidPurchase: () -> Unit,
    onOpenDigitalReceipt: () -> Unit,
    onOpenPurchaseHistory: () -> Unit
) {
    val motionEnabled = rememberActivationMotionEnabled()
    val phaseState = rememberActivationLoopPhaseState(
        enabled = motionEnabled,
        durationMillis = 4800,
        label = "paidActionsPhase"
    )
    val purchaseInteractionSource = remember { MutableInteractionSource() }
    val isPurchasePressed by purchaseInteractionSource.collectIsPressedAsState()
    val purchaseScale by animateFloatAsState(
        targetValue = if (isPurchasePressed) 0.97f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "paidPurchaseScale"
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Tak1LuxuryColors.ObsidianCard,
        border = BorderStroke(
            1.1.dp,
            Brush.linearGradient(
                colors = listOf(
                    Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.48f),
                    Tak1LuxuryColors.HairlineBorder,
                    Tak1LuxuryColors.GoldBright.copy(alpha = 0.36f)
                )
            )
        ),
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("paid_actions_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (billingAvailability.isTestMode) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.48f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paid_test_mode_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = Tak1LuxuryColors.GoldBright,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(18.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "حالت پرداخت آزمایشی مایکت فعال است",
                                style = MaterialTheme.typography.labelLarge,
                                color = Tak1LuxuryColors.GoldBright,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "بدون کسر وجه واقعی؛ پس از تأیید پرداخت آزمایشی، رسید دیجیتال نهایی به‌طور کامل نمایش داده می‌شود.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Tak1LuxuryColors.SilverPrimary
                            )
                        }
                    }
                }
            }

            if (isActivated && activationType == com.example.data.activation.Tak1ActivationType.PAID_PERMANENT) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SuccessGreen.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paid_activated_success_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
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
                            text = "تراکنش شما توسط مایکت تأیید شده و نیازی به خرید مجدد نیست.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Tak1LuxuryColors.SilverPrimary,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Button(
                    onClick = onOpenDigitalReceipt,
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = Tak1LuxuryColors.DeepObsidian
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("view_digital_receipt_button")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Tak1LuxuryColors.GoldBright,
                                        Tak1LuxuryColors.GoldPrimary
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        ShimmerSheenOverlay(
                            phaseProvider = phaseState::value,
                            sheenColor = Color.White,
                            cornerRadius = 18.dp,
                            modifier = Modifier.matchParentSize()
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.Description,
                                contentDescription = null,
                                tint = Tak1LuxuryColors.DeepObsidian,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "مشاهده رسید دیجیتال",
                                color = Tak1LuxuryColors.DeepObsidian,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (billingAvailability.isTestMode) {
                    OutlinedButton(
                        onClick = onAttemptPaidPurchase,
                        enabled = !isPurchaseInProgress,
                        border = BorderStroke(1.dp, Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("retest_paid_purchase_button")
                    ) {
                        Text(
                            text = if (isPurchaseInProgress) "در حال اتصال به درگاه آزمایشی..." else "تست مجدد پرداخت و نمایش رسید",
                            color = Tak1LuxuryColors.GoldBright,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                if (!billingAvailability.isTestMode &&
                    (!billingAvailability.isReady || billingAvailability.configurationIssues.isNotEmpty())
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Tak1LuxuryColors.ObsidianElevated,
                        border = BorderStroke(1.dp, Tak1LuxuryColors.HairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("billing_unavailable_badge")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = billingAvailability.statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (billingAvailability.isConfigured) Tak1LuxuryColors.SilverPrimary else WarningOrange,
                                fontWeight = FontWeight.Medium
                            )
                            billingAvailability.configurationIssues.forEach { issue ->
                                Text(
                                    text = "• $issue",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Tak1LuxuryColors.SilverMuted
                                )
                            }
                        }
                    }
                }

                if (!feedbackMessage.isNullOrBlank()) {
                    Text(
                        text = feedbackMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isFeedbackError) DangerRed else SuccessGreen,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.testTag("paid_feedback_text")
                    )
                }

                val isPurchaseButtonEnabled = billingAvailability.isReady && !isPurchaseInProgress
                Button(
                    onClick = onAttemptPaidPurchase,
                    enabled = isPurchaseButtonEnabled,
                    interactionSource = purchaseInteractionSource,
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = Tak1LuxuryColors.DeepObsidian,
                        disabledContainerColor = Tak1LuxuryColors.ObsidianElevated,
                        disabledContentColor = Tak1LuxuryColors.SilverMuted
                    ),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .scale(purchaseScale)
                        .height(54.dp)
                        .testTag("paid_purchase_button")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                if (isPurchaseButtonEnabled) {
                                    Brush.linearGradient(
                                        colors = listOf(
                                            Tak1LuxuryColors.GoldBright,
                                            Tak1LuxuryColors.GoldPrimary,
                                            Tak1LuxuryColors.GoldBright.copy(alpha = 0.9f)
                                        )
                                    )
                                } else {
                                    Brush.linearGradient(
                                        colors = listOf(
                                            Tak1LuxuryColors.ObsidianElevated,
                                            Tak1LuxuryColors.ObsidianElevated
                                        )
                                    )
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isPurchaseButtonEnabled) {
                            ShimmerSheenOverlay(
                                phaseProvider = phaseState::value,
                                sheenColor = Color.White,
                                cornerRadius = 20.dp,
                                modifier = Modifier.matchParentSize()
                            )
                        }
                        if (isPurchaseInProgress) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = Tak1LuxuryColors.GoldBright,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "در حال اتصال به مایکت...",
                                    color = Tak1LuxuryColors.SilverPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WorkspacePremium,
                                    contentDescription = null,
                                    tint = if (isPurchaseButtonEnabled) Tak1LuxuryColors.DeepObsidian else Tak1LuxuryColors.SilverMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = if (billingAvailability.isTestMode) "خرید دائمی (آزمایشی)" else "خرید دائمی",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (isPurchaseButtonEnabled) Tak1LuxuryColors.DeepObsidian else Tak1LuxuryColors.SilverMuted,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenPurchaseHistory,
                border = BorderStroke(1.dp, Tak1LuxuryColors.HairlineBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Tak1LuxuryColors.ObsidianElevated.copy(alpha = 0.55f)
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("paid_purchase_history_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                    contentDescription = null,
                    tint = Tak1LuxuryColors.GoldPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "سوابق خرید",
                    color = Tak1LuxuryColors.SilverPrimary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun MyketSandboxCheckoutDialog(
    productTitle: String,
    priceDisplay: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        AlertDialog(
            onDismissRequest = onCancel,
            containerColor = Tak1LuxuryColors.ObsidianCard,
            titleContentColor = Tak1LuxuryColors.GoldBright,
            textContentColor = Tak1LuxuryColors.SilverPrimary,
            modifier = Modifier.testTag("myket_test_checkout_dialog"),
            title = {
                Text(
                    text = "شبیه‌ساز درگاه پرداخت مایکت",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "این یک پرداخت آزمایشی است و هیچ مبلغ واقعی از حساب شما کسر نمی‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Tak1LuxuryColors.SilverMuted
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Tak1LuxuryColors.ObsidianElevated,
                        border = BorderStroke(1.dp, Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("محصول:", style = MaterialTheme.typography.bodySmall, color = Tak1LuxuryColors.SilverMuted)
                                Text(productTitle, style = MaterialTheme.typography.bodySmall, color = Tak1LuxuryColors.SilverPrimary, fontWeight = FontWeight.Bold)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("مبلغ آزمایشی:", style = MaterialTheme.typography.bodySmall, color = Tak1LuxuryColors.SilverMuted)
                                Text(priceDisplay, style = MaterialTheme.typography.bodySmall, color = Tak1LuxuryColors.GoldBright, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Tak1LuxuryColors.GoldPrimary,
                        contentColor = Tak1LuxuryColors.DeepObsidian
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("test_checkout_confirm_button")
                ) {
                    Text("تأیید و نمایش رسید", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = onCancel,
                    border = BorderStroke(1.dp, Tak1LuxuryColors.HairlineBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("test_checkout_cancel_button")
                ) {
                    Text("انصراف", color = Tak1LuxuryColors.SilverPrimary)
                }
            }
        )
    }
}
