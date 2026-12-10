package com.example.features.drawer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.activation.Tak1ActivationRepository
import com.example.data.activation.Tak1ActivationState
import com.example.data.activation.Tak1FreeRequestStatus
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkDivider
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.LocalAccentTheme
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningOrange

enum class FreeActivationChannel {
    EMAIL,
    EITAA
}

enum class FreeActivationFlowStep {
    FORM,
    EMAIL_GUIDE,
    EITAA_GUIDE
}

@Composable
fun FreeActivationRequestFlow(
    activationState: Tak1ActivationState,
    preferredChannel: FreeActivationChannel? = null,
    onRecordFreeRequestPrepared: (fullName: String, phone: String) -> Unit,
    onConfirmFreeRequestSent: () -> Unit = {},
    onOpenActivationScreen: () -> Unit,
    onFeedbackBanner: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accent = LocalAccentTheme.current

    val isDuplicateBlocked = activationState.isActivated ||
        activationState.freeRequestStatus in Tak1ActivationRepository.LOCKED_FREE_REQUEST_STATUSES

    var unlockName by rememberSaveable(activationState.freeRequestName) {
        mutableStateOf(activationState.freeRequestName)
    }
    var unlockPhone by rememberSaveable(activationState.freeRequestPhone) {
        mutableStateOf(activationState.freeRequestPhone)
    }
    var nameError by remember { mutableStateOf<String?>(null) }
    var phoneError by remember { mutableStateOf<String?>(null) }

    var preparedMessage by rememberSaveable {
        mutableStateOf(
            if (activationState.freeRequestName.isNotBlank() &&
                activationState.freeRequestPhone.isNotBlank() &&
                activationState.freeRequestStatus == Tak1FreeRequestStatus.EMAIL_READY
            ) {
                Tak1SupportContactHelper.buildFreeActivationRequestMessage(
                    fullName = activationState.freeRequestName,
                    phone11Digits = activationState.freeRequestPhone
                )
            } else {
                ""
            }
        )
    }

    var showMethodChooser by rememberSaveable { mutableStateOf(false) }
    var currentStep by rememberSaveable { mutableStateOf(FreeActivationFlowStep.FORM) }

    // Email state
    var emailAppMissing by rememberSaveable { mutableStateOf(false) }
    var emailLaunchedOnce by rememberSaveable { mutableStateOf(false) }

    // Eitaa state
    var isRequestTextCopied by rememberSaveable { mutableStateOf(false) }
    var eitaaLaunchNotice by rememberSaveable { mutableStateOf<String?>(null) }
    val eitaaInstalled = remember(context, currentStep) {
        Tak1SupportContactHelper.isEitaaInstalled(context)
    }

    val pendingUserSendStatus = "در انتظار ارسال توسط کاربر"

    fun openEmailStep() {
        val outcome = Tak1SupportContactHelper.launchEmailClient(
            context = context,
            email = Tak1SupportContactHelper.SUPPORT_EMAIL,
            subject = Tak1SupportContactHelper.FREE_ACTIVATION_EMAIL_SUBJECT,
            body = preparedMessage
        )
        when (outcome) {
            EmailLaunchOutcome.Opened -> {
                emailAppMissing = false
                emailLaunchedOnce = true
            }
            EmailLaunchOutcome.NoEmailAppInstalled -> {
                emailAppMissing = true
                emailLaunchedOnce = false
            }
        }
        currentStep = FreeActivationFlowStep.EMAIL_GUIDE
    }

    fun openEitaaStep() {
        isRequestTextCopied = false
        eitaaLaunchNotice = null
        currentStep = FreeActivationFlowStep.EITAA_GUIDE
    }

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .testTag("contact_lazy_column"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        when (currentStep) {
            FreeActivationFlowStep.FORM -> {
                item(key = "free_form") {
                    FreeActivationFormCard(
                        activationState = activationState,
                        isDuplicateBlocked = isDuplicateBlocked,
                        preferredChannel = preferredChannel,
                        unlockName = unlockName,
                        unlockPhone = unlockPhone,
                        nameError = nameError,
                        phoneError = phoneError,
                        preparedMessage = preparedMessage,
                        accentPrimary = accent.primary,
                        accentGradient = accent.gradient,
                        onNameChange = {
                            unlockName = it
                            nameError = null
                        },
                        onPhoneChange = {
                            if (it.length <= 15) {
                                unlockPhone = it
                                phoneError = null
                            }
                        },
                        onSubmit = {
                            if (isDuplicateBlocked) {
                                onFeedbackBanner("درخواست فعال‌سازی رایگان قبلاً برای شما ثبت شده است.")
                                return@FreeActivationFormCard
                            }
                            val validation = Tak1SupportContactHelper.validateFreeActivationInput(
                                rawName = unlockName,
                                rawPhone = unlockPhone
                            )
                            nameError = validation.nameError
                            phoneError = validation.phoneError
                            if (validation.isValid) {
                                preparedMessage = Tak1SupportContactHelper.buildFreeActivationRequestMessage(
                                    fullName = validation.normalizedName,
                                    phone11Digits = validation.normalizedPhone
                                )
                                isRequestTextCopied = false
                                emailAppMissing = false
                                emailLaunchedOnce = false
                                eitaaLaunchNotice = null
                                onRecordFreeRequestPrepared(validation.normalizedName, validation.normalizedPhone)
                                when (preferredChannel) {
                                    FreeActivationChannel.EMAIL -> openEmailStep()
                                    FreeActivationChannel.EITAA -> openEitaaStep()
                                    null -> showMethodChooser = true
                                }
                            }
                        },
                        onReopenMethodChooser = {
                            if (!isDuplicateBlocked && preparedMessage.isNotBlank()) {
                                showMethodChooser = true
                            }
                        },
                        onConfirmSent = {
                            onConfirmFreeRequestSent()
                            onFeedbackBanner("ارسال درخواست ثبت شد و در وضعیت بررسی پشتیبانی قرار گرفت.")
                        },
                        onOpenActivationScreen = onOpenActivationScreen
                    )
                }
            }

            FreeActivationFlowStep.EMAIL_GUIDE -> {
                item(key = "free_email_guide") {
                    FreeActivationEmailGuideCard(
                        subject = Tak1SupportContactHelper.FREE_ACTIVATION_EMAIL_SUBJECT,
                        requestText = preparedMessage,
                        statusText = pendingUserSendStatus,
                        emailAppMissing = emailAppMissing,
                        emailLaunchedOnce = emailLaunchedOnce,
                        accentPrimary = accent.primary,
                        onRetryOpenEmail = { openEmailStep() },
                        onCopyRequestText = {
                            if (Tak1SupportContactHelper.copyToClipboard(
                                    context,
                                    "متن درخواست فعال‌سازی رایگان",
                                    preparedMessage
                                )
                            ) {
                                onFeedbackBanner("متن با موفقیت کپی شد.")
                            }
                        },
                        onConfirmSent = {
                            onConfirmFreeRequestSent()
                            currentStep = FreeActivationFlowStep.FORM
                            onFeedbackBanner("وضعیت درخواست به «ارسال‌شده / در انتظار بررسی» تغییر یافت.")
                        },
                        onSwitchToEitaa = { openEitaaStep() },
                        onBackToForm = {
                            currentStep = FreeActivationFlowStep.FORM
                        }
                    )
                }
            }

            FreeActivationFlowStep.EITAA_GUIDE -> {
                item(key = "eitaa_status_banner") {
                    EitaaStatusBannerCard(statusText = pendingUserSendStatus)
                }
                item(key = "eitaa_step_1_card") {
                    EitaaStep1CopyCard(
                        requestText = preparedMessage,
                        isCopied = isRequestTextCopied,
                        accentPrimary = accent.primary,
                        onCopyRequestText = {
                            val copied = Tak1SupportContactHelper.copyToClipboard(
                                context,
                                "متن درخواست فعال‌سازی رایگان همراه تک۱",
                                preparedMessage
                            )
                            if (copied) {
                                isRequestTextCopied = true
                            }
                        }
                    )
                }
                item(key = "eitaa_step_2_card") {
                    EitaaStep2OpenSupportCard(
                        eitaaInstalled = eitaaInstalled,
                        launchNotice = eitaaLaunchNotice,
                        accentSecondary = accent.secondary,
                        onOpenEitaaSupport = {
                            val outcome = Tak1SupportContactHelper.launchEitaaSupport(
                                context = context,
                                url = Tak1SupportContactHelper.EITAA_URL
                            )
                            eitaaLaunchNotice = when (outcome) {
                                EitaaLaunchOutcome.OpenedInEitaa ->
                                    "برنامه ایتا باز شد. پس از ورود به گفت‌وگوی پشتیبانی، متن را Paste و ارسال کنید."
                                EitaaLaunchOutcome.OpenedInBrowser ->
                                    "برنامه ایتا نصب نیست؛ صفحه پشتیبانی در مرورگر باز می‌شود. پس از ورود به گفت‌وگو، متن را Paste و ارسال کنید."
                                EitaaLaunchOutcome.Failed ->
                                    "امکان باز کردن خودکار مرورگر یا ایتا فراهم نشد. لطفاً وضعیت برنامه ایتا یا مرورگر گوشی را بررسی کنید."
                            }
                        }
                    )
                }
                item(key = "eitaa_step_3_card") {
                    EitaaStep3PasteGuideCard(
                        accentPrimary = accent.primary,
                        onConfirmSent = {
                            onConfirmFreeRequestSent()
                            currentStep = FreeActivationFlowStep.FORM
                            onFeedbackBanner("وضعیت درخواست به «ارسال‌شده / در انتظار بررسی» تغییر یافت.")
                        }
                    )
                }
                item(key = "eitaa_actions_row") {
                    EitaaBottomActionsRow(
                        onSwitchToMethodChooser = { showMethodChooser = true },
                        onBackToForm = { currentStep = FreeActivationFlowStep.FORM }
                    )
                }
            }
        }
    }

    if (showMethodChooser) {
        SendMethodChooserDialog(
            statusText = pendingUserSendStatus,
            accentPrimary = accent.primary,
            accentSecondary = accent.secondary,
            onChooseEmail = {
                showMethodChooser = false
                openEmailStep()
            },
            onChooseEitaa = {
                showMethodChooser = false
                openEitaaStep()
            },
            onDismiss = {
                showMethodChooser = false
            }
        )
    }
}

@Composable
private fun FreeActivationFormCard(
    activationState: Tak1ActivationState,
    isDuplicateBlocked: Boolean,
    preferredChannel: FreeActivationChannel?,
    unlockName: String,
    unlockPhone: String,
    nameError: String?,
    phoneError: String?,
    preparedMessage: String,
    accentPrimary: Color,
    accentGradient: Brush,
    onNameChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onReopenMethodChooser: () -> Unit,
    onConfirmSent: () -> Unit,
    onOpenActivationScreen: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (isDuplicateBlocked) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SuccessGreen.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("free_request_locked_banner")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = SuccessGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = if (activationState.isActivated) {
                                "اشتراک هوش مصنوعی همراه تک۱ فعال است"
                            } else {
                                "وضعیت درخواست: ${activationState.freeRequestStatus.persianLabel}"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = SuccessGreen,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "برای هر کاربر تنها یک درخواست فعال‌سازی رایگان قابل ثبت است و امکان ارسال درخواست تکراری وجود ندارد.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else if (preparedMessage.isNotBlank() ||
            activationState.freeRequestStatus == Tak1FreeRequestStatus.EMAIL_READY
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = WarningOrange.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, WarningOrange.copy(alpha = 0.42f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("free_request_pending_status_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = WarningOrange,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "وضعیت درخواست: در انتظار ارسال توسط کاربر",
                                style = MaterialTheme.typography.labelLarge,
                                color = WarningOrange,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "لطفاً روش ارسال درخواست را انتخاب کنید و پس از ارسال پیام در ایمیل یا ایتا، دکمه تأیید زیر را بزنید.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        if (preparedMessage.isNotBlank()) {
                            TextButton(
                                onClick = onReopenMethodChooser,
                                modifier = Modifier.testTag("reopen_method_chooser_button")
                            ) {
                                Text("انتخاب روش", color = accentPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onConfirmSent,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("confirm_free_request_sent_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = SuccessGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ارسال را انجام دادم",
                            color = SuccessGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = DarkSurface,
            border = BorderStroke(1.dp, DarkDivider),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("free_activation_form_card")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(accentGradient),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WorkspacePremium,
                            contentDescription = "درخواست فعال‌سازی رایگان",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "ثبت درخواست فعال‌سازی رایگان",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when (preferredChannel) {
                                FreeActivationChannel.EMAIL ->
                                    "نام فارسی و شماره ۱۱ رقمی خود را وارد کنید تا ایمیل آماده شود."
                                FreeActivationChannel.EITAA ->
                                    "نام فارسی و شماره ۱۱ رقمی خود را وارد کنید تا متن پیام ایتا آماده شود."
                                null ->
                                    "نام فارسی و شماره تماس ۱۱ رقمی خود را وارد کنید تا متن درخواست آماده شود."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                HorizontalDivider(color = DarkDivider, thickness = 1.dp)

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accentPrimary,
                    unfocusedBorderColor = DarkDivider,
                    focusedLabelColor = accentPrimary,
                    unfocusedLabelColor = TextSecondary,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = accentPrimary,
                    errorBorderColor = DangerRed,
                    errorLabelColor = DangerRed
                )

                OutlinedTextField(
                    value = unlockName,
                    onValueChange = onNameChange,
                    enabled = !isDuplicateBlocked,
                    label = { Text("نام و نام خانوادگی") },
                    placeholder = { Text("مثال: علی رضایی") },
                    singleLine = true,
                    isError = nameError != null,
                    supportingText = nameError?.let { err ->
                        {
                            Text(
                                text = err,
                                color = DangerRed,
                                modifier = Modifier.testTag("unlock_name_error")
                            )
                        }
                    },
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unlock_name_input")
                )

                OutlinedTextField(
                    value = unlockPhone,
                    onValueChange = onPhoneChange,
                    enabled = !isDuplicateBlocked,
                    label = { Text("شماره تماس ۱۱ رقمی") },
                    placeholder = { Text("مثال: ۰۹۱۲۳۴۵۶۷۸۹") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    isError = phoneError != null,
                    supportingText = {
                        if (phoneError != null) {
                            Text(
                                text = phoneError,
                                color = DangerRed,
                                modifier = Modifier.testTag("unlock_phone_error")
                            )
                        } else {
                            Text(
                                text = "شماره باید دقیقاً ۱۱ رقم و با ۰۹ شروع شود.",
                                color = TextMuted
                            )
                        }
                    },
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unlock_phone_input")
                )

                Button(
                    onClick = onSubmit,
                    enabled = !isDuplicateBlocked,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentPrimary,
                        contentColor = Color.White,
                        disabledContainerColor = DarkSurfaceElevated,
                        disabledContentColor = TextMuted
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("unlock_submit_button")
                ) {
                    Text(
                        text = if (isDuplicateBlocked) "درخواست قبلاً ثبت شده است" else "ثبت درخواست",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (activationState.isActivated) {
                    OutlinedButton(
                        onClick = onOpenActivationScreen,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("ورود به صفحه اشتراک")
                    }
                }
            }
        }
    }
}

@Composable
private fun SendMethodChooserDialog(
    statusText: String,
    accentPrimary: Color,
    accentSecondary: Color,
    onChooseEmail: () -> Unit,
    onChooseEitaa: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = DarkSurface,
            border = BorderStroke(1.dp, DarkDivider),
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 500.dp)
                .testTag("send_method_chooser_dialog")
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "روش ارسال درخواست را انتخاب کنید",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("close_method_chooser_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "بستن",
                            tint = TextSecondary
                        )
                    }
                }

                Text(
                    text = "لطفاً روش ارسال درخواست را انتخاب کنید.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = WarningOrange.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, WarningOrange.copy(alpha = 0.36f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = WarningOrange,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "وضعیت: $statusText",
                            style = MaterialTheme.typography.labelMedium,
                            color = WarningOrange,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Option 1: Email
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = accentPrimary.copy(alpha = 0.14f),
                    border = BorderStroke(1.5.dp, accentPrimary.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onChooseEmail)
                        .testTag("choose_email_method_button")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            shadowElevation = 2.dp,
                            border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .size(46.dp)
                                .aspectRatio(1f)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.logo_contact_gmail),
                                contentDescription = "لوگوی رسمی جیمیل",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(4.dp)
                                    .testTag("chooser_gmail_logo")
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "۱. ارسال از طریق ایمیل (پیشنهادی)",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "تکمیل خودکار گیرنده، موضوع و متن درخواست در برنامه ایمیل",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                // Option 2: Eitaa
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = DarkSurfaceElevated,
                    border = BorderStroke(1.dp, DarkDivider),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onChooseEitaa)
                        .testTag("choose_eitaa_method_button")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            shadowElevation = 2.dp,
                            border = BorderStroke(1.dp, DarkDivider),
                            modifier = Modifier
                                .size(46.dp)
                                .aspectRatio(1f)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.logo_contact_eitaa),
                                contentDescription = "لوگوی رسمی ایتا",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(4.dp)
                                    .testTag("chooser_eitaa_logo")
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "۲. ارسال از طریق ایتا",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = DarkSurface
                                ) {
                                    Text(
                                        text = "روش جایگزین",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "کپی متن درخواست و راهنمای مرحله‌ای ارسال در پشتیبانی ایتا",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FreeActivationEmailGuideCard(
    subject: String,
    requestText: String,
    statusText: String,
    emailAppMissing: Boolean,
    emailLaunchedOnce: Boolean,
    accentPrimary: Color,
    onRetryOpenEmail: () -> Unit,
    onCopyRequestText: () -> Unit,
    onConfirmSent: () -> Unit,
    onSwitchToEitaa: () -> Unit,
    onBackToForm: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = WarningOrange.copy(alpha = 0.13f),
            border = BorderStroke(1.dp, WarningOrange.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("email_status_banner")
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = null,
                    tint = WarningOrange,
                    modifier = Modifier.size(20.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "وضعیت درخواست: $statusText",
                        style = MaterialTheme.typography.labelLarge,
                        color = WarningOrange,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (emailLaunchedOnce) {
                            "ارسال نهایی زمانی کامل می‌شود که در برنامه ایمیل دکمه «ارسال» را بزنید و سپس گزینه «ارسال را انجام دادم» را تایید کنید."
                        } else {
                            "تا زمانی که ایمیل را ارسال نکرده‌اید، درخواست در انتظار ارسال شما می‌ماند."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        if (emailAppMissing) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = DangerRed.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("email_not_installed_guide")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = DangerRed,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "برنامه ایمیل روی گوشی یافت نشد",
                            style = MaterialTheme.typography.titleSmall,
                            color = DangerRed,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "روی این دستگاه برنامه ایمیل فعال (مانند Gmail) نصب یا پیکربندی نشده است. می‌توانید متن زیر را کپی کرده و از طریق روش ایتا به پشتیبانی همراه تک۱ ارسال کنید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        lineHeight = 20.sp
                    )
                    OutlinedButton(
                        onClick = onCopyRequestText,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("email_missing_copy_text_button")
                    ) {
                        Text("کپی متن درخواست", color = TextPrimary)
                    }
                    Button(
                        onClick = onSwitchToEitaa,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("email_missing_switch_eitaa_button")
                    ) {
                        Text("ارسال از طریق ایتا (روش جایگزین)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else if (emailLaunchedOnce) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = DarkSurface,
                border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("email_launched_guide_card")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Email,
                            contentDescription = null,
                            tint = accentPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "برنامه ایمیل آماده ارسال است",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "گیرنده، موضوع و متن کامل درخواست شما با نام و شماره تماس در ایمیل تکمیل شده است. لطفاً دکمه «ارسال» را در برنامه ایمیل بزنید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        lineHeight = 20.sp
                    )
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
                            Text("گیرنده: پشتیبانی رسمی همراه تک۱", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                            Text("موضوع: $subject", style = MaterialTheme.typography.labelMedium, color = accentPrimary)
                            HorizontalDivider(color = DarkDivider)
                            Text(requestText, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                    Button(
                        onClick = onRetryOpenEmail,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("reopen_email_app_button")
                    ) {
                        Text("باز کردن مجدد برنامه ایمیل", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onConfirmSent,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("confirm_free_request_sent_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = SuccessGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ارسال را انجام دادم", color = SuccessGreen, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onSwitchToEitaa,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, DarkDivider),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("switch_to_eitaa_from_email_button")
            ) {
                Text("ارسال با ایتا", color = TextPrimary)
            }
            OutlinedButton(
                onClick = onBackToForm,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, DarkDivider),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("back_to_free_form_button")
            ) {
                Text("ویرایش اطلاعات", color = TextSecondary)
            }
        }
    }
}

@Composable
private fun EitaaStatusBannerCard(statusText: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = WarningOrange.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, WarningOrange.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("eitaa_request_status_banner")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Schedule,
                contentDescription = null,
                tint = WarningOrange,
                modifier = Modifier.size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "وضعیت درخواست: $statusText",
                    style = MaterialTheme.typography.labelLarge,
                    color = WarningOrange,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "توجه: کپی شدن متن و باز شدن ایتا به معنی ارسال درخواست نیست. ارسال نهایی فقط با زدن دکمه ارسال توسط خود شما در ایتا و سپس تایید ارسال انجام می‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    lineHeight = 19.sp
                )
            }
        }
    }
}

@Composable
private fun EitaaStep1CopyCard(
    requestText: String,
    isCopied: Boolean,
    accentPrimary: Color,
    onCopyRequestText: () -> Unit
) {
    val copyButtonScale by animateFloatAsState(
        targetValue = if (isCopied) 1.02f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "copyButtonScale"
    )

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = DarkSurface,
        border = BorderStroke(
            1.dp,
            if (isCopied) SuccessGreen.copy(alpha = 0.6f) else accentPrimary.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("eitaa_step_1_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            EitaaStepHeader(
                stepNumber = "۱",
                title = "مرحله ۱: کپی متن درخواست",
                subtitle = "ابتدا متن آماده درخواست زیر را کپی کنید",
                badgeColor = if (isCopied) SuccessGreen else accentPrimary
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = DarkSurfaceElevated,
                border = BorderStroke(1.dp, DarkDivider),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("eitaa_request_preview_box")
            ) {
                Text(
                    text = requestText,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                    lineHeight = 21.sp,
                    modifier = Modifier.padding(14.dp)
                )
            }

            Button(
                onClick = onCopyRequestText,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isCopied) SuccessGreen else accentPrimary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .scale(copyButtonScale)
                    .testTag("eitaa_copy_request_button")
            ) {
                Icon(
                    imageVector = if (isCopied) Icons.Filled.CheckCircle else Icons.Filled.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "کپی متن درخواست",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            AnimatedVisibility(
                visible = isCopied,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SuccessGreen.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("eitaa_copy_success_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = SuccessGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "متن با موفقیت کپی شد.",
                                style = MaterialTheme.typography.labelLarge,
                                color = SuccessGreen,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "متن درخواست کپی شد. حالا روی دکمه رفتن به ایتا بزنید.",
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

@Composable
private fun EitaaStep2OpenSupportCard(
    eitaaInstalled: Boolean,
    launchNotice: String?,
    accentSecondary: Color,
    onOpenEitaaSupport: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = DarkSurface,
        border = BorderStroke(1.dp, DarkDivider),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("eitaa_step_2_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            EitaaStepHeader(
                stepNumber = "۲",
                title = "مرحله ۲: رفتن به پشتیبانی ایتا",
                subtitle = "کانال پشتیبانی رسمی همراه تک۱",
                badgeColor = accentSecondary
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = DarkSurfaceElevated,
                border = BorderStroke(1.dp, DarkDivider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "برای ارسال پیام به پشتیبانی رسمی همراه تک۱، دکمه زیر را لمس کنید و پس از باز شدن گفت‌وگو متن را Paste و ارسال نمایید.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(12.dp)
                )
            }

            if (!eitaaInstalled) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = WarningOrange.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, WarningOrange.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("eitaa_not_installed_notice")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = WarningOrange,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "برنامه ایتا نصب نیست؛ صفحه پشتیبانی در مرورگر باز می‌شود.",
                            style = MaterialTheme.typography.bodySmall,
                            color = WarningOrange,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Button(
                onClick = onOpenEitaaSupport,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentSecondary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .testTag("eitaa_open_support_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "رفتن به پشتیبانی ایتا",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            AnimatedVisibility(visible = !launchNotice.isNullOrBlank()) {
                launchNotice?.let { note ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = DarkSurfaceElevated,
                        border = BorderStroke(1.dp, accentSecondary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("eitaa_launch_notice_banner")
                    ) {
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EitaaStep3PasteGuideCard(
    accentPrimary: Color,
    onConfirmSent: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = DarkSurface,
        border = BorderStroke(1.dp, DarkDivider),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("eitaa_step_3_card")
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .testTag("eitaa_paste_send_guide"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            EitaaStepHeader(
                stepNumber = "۳",
                title = "مرحله ۳: چسباندن و ارسال پیام",
                subtitle = "راهنمای ساده ارسال پیام پس از بازشدن ایتا",
                badgeColor = accentPrimary
            )

            val guideSteps = listOf(
                Triple("۱", "وارد گفت‌وگوی پشتیبانی همراه تک۱ شوید.", Icons.Filled.SupportAgent),
                Triple("۲", "داخل کادر نوشتن پیام لمس کنید.", Icons.Filled.TouchApp),
                Triple("۳", "گزینه «چسباندن» یا Paste را بزنید.", Icons.Filled.ContentPaste),
                Triple("۴", "متن درخواست کپی‌شده ظاهر می‌شود.", Icons.Filled.Description),
                Triple("۵", "دکمه ارسال ایتا را بزنید.", Icons.AutoMirrored.Filled.Send)
            )

            guideSteps.forEach { (num, text, icon) ->
                EitaaVisualInstructionRow(
                    number = num,
                    instruction = text,
                    icon = icon,
                    accentColor = accentPrimary
                )
            }

            OutlinedButton(
                onClick = onConfirmSent,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("confirm_free_request_sent_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = SuccessGreen,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("ارسال را انجام دادم", color = SuccessGreen, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun EitaaBottomActionsRow(
    onSwitchToMethodChooser: () -> Unit,
    onBackToForm: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = onSwitchToMethodChooser,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, DarkDivider),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("eitaa_change_method_button")
        ) {
            Text("تغییر روش ارسال", color = TextPrimary)
        }
        OutlinedButton(
            onClick = onBackToForm,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, DarkDivider),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("eitaa_edit_info_button")
        ) {
            Text("ویرایش اطلاعات", color = TextSecondary)
        }
    }
}

@Composable
private fun EitaaStepHeader(
    stepNumber: String,
    title: String,
    subtitle: String,
    badgeColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(badgeColor),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stepNumber,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
        Column(modifier = Modifier.weight(1f)) {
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
    }
}

@Composable
private fun EitaaVisualInstructionRow(
    number: String,
    instruction: String,
    icon: ImageVector,
    accentColor: Color
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = DarkSurfaceElevated,
        border = BorderStroke(1.dp, DarkDivider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "$number. $instruction",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(DarkSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
