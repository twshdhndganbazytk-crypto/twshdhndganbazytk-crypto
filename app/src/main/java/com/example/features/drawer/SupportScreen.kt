package com.example.features.drawer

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.components.SubScreenTopBar
import com.example.data.local.entity.SupportConversationEntity
import com.example.data.local.entity.SupportMessageEntity
import com.example.domain.support.SupportBackendStatus
import com.example.domain.support.SupportConversationStatus
import com.example.domain.support.SupportDeliveryStatus
import com.example.domain.support.SupportInputValidator
import com.example.domain.support.SupportRealtimeState
import com.example.presentation.SupportScreenMode
import com.example.presentation.SupportUiState
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkDivider
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.LocalAccentTheme
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningOrange
import com.example.utilities.JalaliCalendar
import com.example.utilities.PersianTextUtils
import java.util.Calendar

private val Tak1NavyDeep = Color(0xFF070B14)
private val Tak1NavyCard = Color(0xFF0E1526)
private val Tak1NavyElevated = Color(0xFF15223C)
private val Tak1Blue = Color(0xFF3B82F6)
private val Tak1Purple = Color(0xFF8C7AE6)
private val Tak1Gold = Color(0xFFF5B942)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportScreen(
    supportState: SupportUiState,
    usePersianDigits: Boolean = true,
    onStartConversation: (fullName: String, contactPhone: String, shortProblem: String) -> Unit,
    onSendMessage: (String) -> Unit,
    onRetryMessage: (Long) -> Unit,
    onRefreshReplies: () -> Unit,
    onSelectConversation: (Long) -> Unit,
    onOpenNewForm: () -> Unit,
    onResumeChat: () -> Unit,
    onDismissError: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val isDark = LocalIsDarkTheme.current
    val screenBg = if (isDark) Tak1NavyDeep else DarkBackground
    var showHistorySheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBg)
            .navigationBarsPadding()
            .testTag("support_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SubScreenTopBar(
            title = if (supportState.screenMode == SupportScreenMode.CHAT) {
                "گفتگوی پشتیبانی"
            } else {
                "پشتیبانی"
            },
            onBack = onBack,
            trailingContent = {
                if (supportState.screenMode == SupportScreenMode.CHAT) {
                    IconButton(
                        onClick = onRefreshReplies,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("support_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "به‌روزرسانی پیام‌های پشتیبانی",
                            tint = TextSecondary
                        )
                    }
                    if (supportState.conversations.isNotEmpty()) {
                        IconButton(
                            onClick = { showHistorySheet = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("support_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = "تاریخچه گفتگوهای پشتیبانی",
                                tint = TextSecondary
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenNewForm,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("support_new_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddComment,
                            contentDescription = "شروع گفتگوی جدید",
                            tint = Tak1Blue
                        )
                    }
                }
            }
        )

        when {
            supportState.isLoading -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = Tak1Blue,
                        modifier = Modifier.testTag("support_loading_indicator")
                    )
                }
            }

            supportState.screenMode == SupportScreenMode.CHAT &&
                supportState.activeConversation != null -> {
                SupportChatView(
                    conversation = supportState.activeConversation,
                    messages = supportState.messages,
                    backendStatus = supportState.backendStatus,
                    realtimeState = supportState.realtimeState,
                    isSubmitting = supportState.isSubmitting,
                    errorMessage = supportState.errorMessage,
                    usePersianDigits = usePersianDigits,
                    onSendMessage = onSendMessage,
                    onRetryMessage = onRetryMessage,
                    onOpenNewForm = onOpenNewForm,
                    onDismissError = onDismissError,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }

            else -> {
                SupportInitialFormView(
                    hasExistingConversations = supportState.conversations.isNotEmpty(),
                    backendStatus = supportState.backendStatus,
                    isSubmitting = supportState.isSubmitting,
                    errorMessage = supportState.errorMessage,
                    usePersianDigits = usePersianDigits,
                    onSubmitForm = onStartConversation,
                    onResumeExistingChat = onResumeChat,
                    onDismissError = onDismissError,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }
    }

    if (showHistorySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            sheetState = sheetState,
            containerColor = if (isDark) Tak1NavyCard else DarkSurface,
            modifier = Modifier.testTag("support_history_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "تاریخچه گفتگوهای پشتیبانی",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = {
                            showHistorySheet = false
                            onOpenNewForm()
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("support_history_new_button")
                    ) {
                        Text("گفتگوی جدید", color = Tak1Blue, fontWeight = FontWeight.Bold)
                    }
                }
                HorizontalDivider(color = DarkDivider)
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    items(supportState.conversations, key = { it.id }) { conv ->
                        val isActive = conv.id == supportState.activeConversationId
                        Surface(
                            onClick = {
                                showHistorySheet = false
                                onSelectConversation(conv.id)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isActive) {
                                if (isDark) Tak1NavyElevated else DarkSurfaceElevated
                            } else {
                                if (isDark) Tak1NavyDeep else DarkBackground
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isActive) Tak1Blue.copy(alpha = 0.7f) else DarkDivider
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .testTag("support_history_item_${conv.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = conv.fullName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = formatJalaliDateTime(conv.updatedAt, usePersianDigits),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }
                                Text(
                                    text = conv.initialProblem,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = SupportInputValidator.maskPhoneForDisplay(
                                            conv.contactPhone,
                                            usePersianDigits
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Tak1Gold
                                    )
                                    ConversationStatusBadge(
                                        status = SupportConversationStatus.fromCode(conv.status)
                                    )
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
private fun SupportInitialFormView(
    hasExistingConversations: Boolean,
    backendStatus: SupportBackendStatus,
    isSubmitting: Boolean,
    errorMessage: String?,
    usePersianDigits: Boolean,
    onSubmitForm: (fullName: String, contactPhone: String, shortProblem: String) -> Unit,
    onResumeExistingChat: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val accent = LocalAccentTheme.current
    val cardColor = if (isDark) Tak1NavyCard else DarkSurface
    val cardBorder = if (isDark) Color(0xFF1F2B47) else DarkDivider

    var fullName by rememberSaveable { mutableStateOf("") }
    var contactPhone by rememberSaveable { mutableStateOf("") }
    var shortProblem by rememberSaveable { mutableStateOf("") }

    var nameError by remember { mutableStateOf<String?>(null) }
    var phoneError by remember { mutableStateOf<String?>(null) }
    var problemError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("support_initial_form"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (hasExistingConversations) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isDark) Tak1NavyElevated else DarkSurfaceElevated,
                    border = BorderStroke(1.dp, Tak1Blue.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "گفتگوی پشتیبانی قبلی موجود است",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "می‌توانید گفتگوی قبلی را ادامه دهید یا درخواست جدید ثبت کنید.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onResumeExistingChat,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("support_resume_chat_button")
                        ) {
                            Text("ادامه گفتگو", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = cardColor,
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.linearGradient(listOf(Tak1Gold, Tak1Blue))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SupportAgent,
                                contentDescription = "پشتیبانی همراه تک۱",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "گفتگو با پشتیبانی همراه تک۱",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            BackendStatusBadge(status = backendStatus)
                        }
                    }

                    Text(
                        text = "برای ارتباط با پشتیبانی، لطفاً اطلاعات زیر را وارد کنید.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        lineHeight = 24.sp
                    )
                }
            }

            if (errorMessage != null) {
                SupportErrorBanner(
                    message = errorMessage,
                    onDismiss = onDismissError
                )
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = cardColor,
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Tak1Blue,
                        unfocusedBorderColor = cardBorder,
                        focusedLabelColor = Tak1Blue,
                        unfocusedLabelColor = TextSecondary,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = Tak1Blue,
                        errorBorderColor = DangerRed,
                        errorLabelColor = DangerRed
                    )

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = {
                            if (it.length <= SupportInputValidator.MAX_NAME_LENGTH) {
                                fullName = it
                                nameError = null
                            }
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
                                    modifier = Modifier.testTag("support_name_error")
                                )
                            }
                        },
                        colors = fieldColors,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("support_name_input")
                    )

                    OutlinedTextField(
                        value = contactPhone,
                        onValueChange = {
                            if (it.length <= 20) {
                                contactPhone = it
                                phoneError = null
                            }
                        },
                        label = { Text("شماره تماس") },
                        placeholder = { Text("مثال: ۰۹۱۲۳۴۵۶۷۸۹") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        isError = phoneError != null,
                        supportingText = phoneError?.let { err ->
                            {
                                Text(
                                    text = err,
                                    color = DangerRed,
                                    modifier = Modifier.testTag("support_phone_error")
                                )
                            }
                        },
                        colors = fieldColors,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("support_phone_input")
                    )

                    OutlinedTextField(
                        value = shortProblem,
                        onValueChange = {
                            if (it.length <= SupportInputValidator.MAX_PROBLEM_LENGTH) {
                                shortProblem = it
                                problemError = null
                            }
                        },
                        label = { Text("شرح کوتاه مشکل") },
                        placeholder = { Text("توضیح مختصری درباره مشکل یا سوال خود بنویسید...") },
                        minLines = 3,
                        maxLines = 5,
                        isError = problemError != null,
                        supportingText = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (problemError != null) {
                                    Text(
                                        text = problemError!!,
                                        color = DangerRed,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("support_problem_error")
                                    )
                                } else {
                                    Text(
                                        text = "حداکثر ۲۴۰ کاراکتر",
                                        color = TextMuted,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Text(
                                    text = PersianTextUtils.toPersianDigits(
                                        "${shortProblem.length}/${SupportInputValidator.MAX_PROBLEM_LENGTH}",
                                        usePersianDigits
                                    ),
                                    color = TextMuted
                                )
                            }
                        },
                        colors = fieldColors,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("support_problem_input")
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = {
                            val validation = SupportInputValidator.validateStartForm(
                                fullName = fullName,
                                contactPhone = contactPhone,
                                shortProblem = shortProblem
                            )
                            nameError = validation.nameError
                            phoneError = validation.phoneError
                            problemError = validation.problemError
                            if (validation.isValid) {
                                onSubmitForm(
                                    validation.normalizedName,
                                    validation.normalizedPhone,
                                    validation.normalizedProblem
                                )
                            }
                        },
                        enabled = !isSubmitting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isDark) Tak1Blue else accent.primary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("support_start_chat_button")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = "شروع گفتگو با پشتیبانی",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupportChatView(
    conversation: SupportConversationEntity,
    messages: List<SupportMessageEntity>,
    backendStatus: SupportBackendStatus,
    realtimeState: SupportRealtimeState,
    isSubmitting: Boolean,
    errorMessage: String?,
    usePersianDigits: Boolean,
    onSendMessage: (String) -> Unit,
    onRetryMessage: (Long) -> Unit,
    onOpenNewForm: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val cardColor = if (isDark) Tak1NavyCard else DarkSurface
    val cardBorder = if (isDark) Color(0xFF1F2B47) else DarkDivider
    var composerText by rememberSaveable(conversation.id) { mutableStateOf("") }
    val listState = rememberLazyListState()
    val conversationStatus = SupportConversationStatus.fromCode(conversation.status)

    LaunchedEffect(messages.size, conversation.id) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = modifier.testTag("support_chat_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 680.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cardColor,
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("support_chat_header_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = conversation.initialProblem,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = formatJalaliDateTime(conversation.createdAt, usePersianDigits),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${conversation.fullName} · ${
                                SupportInputValidator.maskPhoneForDisplay(
                                    conversation.contactPhone,
                                    usePersianDigits
                                )
                            }",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ConversationStatusBadge(status = conversationStatus)
                        BackendStatusBadge(
                            status = backendStatus,
                            realtimeState = realtimeState
                        )
                    }
                }
            }

            if (errorMessage != null) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    SupportErrorBanner(
                        message = errorMessage,
                        onDismiss = onDismissError
                    )
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("support_messages_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    SupportMessageBubble(
                        message = msg,
                        usePersianDigits = usePersianDigits,
                        onRetry = { onRetryMessage(msg.id) }
                    )
                }

                if (backendStatus == SupportBackendStatus.NO_BACKEND_CONFIGURED && messages.isNotEmpty()) {
                    item(key = "local_notice") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isDark) Tak1NavyElevated.copy(alpha = 0.7f) else DarkSurfaceElevated,
                            border = BorderStroke(1.dp, WarningOrange.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "پیام‌های شما با موفقیت در حافظه امن دستگاه ذخیره شده‌اند. این نسخه به سرور پشتیبانی آنلاین متصل نیست و به‌محض پیکربندی سرور پشتیبانی، امکان دریافت پاسخ از تیم پشتیبانی فعال خواهد شد.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                lineHeight = 20.sp,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }

        Surface(
            color = if (isDark) Tak1NavyCard else DarkSurface,
            border = BorderStroke(1.dp, cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
        ) {
            if (conversationStatus.isClosed) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("support_closed_banner"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = Tak1Gold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "این گفتگو توسط پشتیبانی بسته شده است. تاریخچه پیام‌ها برای شما محفوظ است.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenNewForm,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("support_closed_new_chat_button")
                    ) {
                        Text(
                            text = "شروع گفتگوی جدید",
                            color = Tak1Blue,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = composerText,
                        onValueChange = {
                            if (it.length <= SupportInputValidator.MAX_CHAT_MESSAGE_LENGTH) {
                                composerText = it
                            }
                        },
                        placeholder = { Text("پیام خود را بنویسید...") },
                        maxLines = 4,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Tak1Blue,
                            unfocusedBorderColor = cardBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            cursorColor = Tak1Blue
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("support_message_input")
                    )

                    val canSend = composerText.isNotBlank() && !isSubmitting
                    Surface(
                        onClick = {
                            val outgoing = composerText.trim()
                            if (outgoing.isNotEmpty() && !isSubmitting) {
                                composerText = ""
                                onSendMessage(outgoing)
                            }
                        },
                        enabled = canSend,
                        shape = CircleShape,
                        color = if (canSend) Tak1Blue else cardBorder,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("support_send_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "ارسال پیام پشتیبانی",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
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
private fun SupportMessageBubble(
    message: SupportMessageEntity,
    usePersianDigits: Boolean,
    onRetry: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val deliveryStatus = SupportDeliveryStatus.fromCode(message.deliveryStatus)
    val timeLabel = remember(message.timestamp, usePersianDigits) {
        formatBubbleTime(message.timestamp, usePersianDigits)
    }

    val bubbleBg = if (message.isFromUser) {
        if (isDark) Tak1NavyElevated else Color(0xFFE3EEFF)
    } else {
        if (isDark) Tak1NavyCard else DarkSurface
    }
    val bubbleBorder = if (message.isFromUser) {
        Tak1Blue.copy(alpha = if (isDark) 0.5f else 0.35f)
    } else {
        Tak1Purple.copy(alpha = 0.45f)
    }
    val bubbleShape = if (message.isFromUser) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 6.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    } else {
        RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isFromUser) Arrangement.Start else Arrangement.End
    ) {
        Surface(
            shape = bubbleShape,
            color = bubbleBg,
            border = BorderStroke(1.dp, bubbleBorder),
            modifier = Modifier
                .widthIn(min = 120.dp, max = 310.dp)
                .testTag("support_message_bubble_${message.id}")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (message.isFromUser) "شما" else "تیم پشتیبانی همراه تک۱",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (message.isFromUser) Tak1Blue else Tak1Gold,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }

                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        textDirection = TextDirection.Content
                    ),
                    color = TextPrimary,
                    lineHeight = 22.sp,
                    modifier = Modifier.testTag("support_message_text_${message.id}")
                )

                if (message.isFromUser) {
                    val (statusColor, statusIcon) = when (deliveryStatus) {
                        SupportDeliveryStatus.READ -> Tak1Blue to Icons.Filled.DoneAll
                        SupportDeliveryStatus.DELIVERED -> SuccessGreen to Icons.Filled.DoneAll
                        SupportDeliveryStatus.SENT -> SuccessGreen to Icons.Filled.Done
                        SupportDeliveryStatus.PENDING_DELIVERY -> Tak1Blue to Icons.Filled.Schedule
                        SupportDeliveryStatus.FAILED -> DangerRed to Icons.Filled.ErrorOutline
                        SupportDeliveryStatus.LOCAL_SAVED -> WarningOrange to Icons.Filled.Save
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = deliveryStatus.persianLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            modifier = Modifier.testTag("support_message_status_${message.id}")
                        )
                    }

                    if (deliveryStatus == SupportDeliveryStatus.FAILED) {
                        message.errorMessage?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.labelSmall,
                                color = DangerRed
                            )
                        }
                        TextButton(
                            onClick = onRetry,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("support_retry_button_${message.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                tint = Tak1Blue,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "تلاش مجدد",
                                color = Tak1Blue,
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
private fun ConversationStatusBadge(status: SupportConversationStatus) {
    val isDark = LocalIsDarkTheme.current
    val tint = when (status) {
        SupportConversationStatus.NEW -> Tak1Blue
        SupportConversationStatus.IN_PROGRESS -> Tak1Gold
        SupportConversationStatus.WAITING_FOR_CUSTOMER -> WarningOrange
        SupportConversationStatus.ANSWERED -> SuccessGreen
        SupportConversationStatus.CLOSED -> TextSecondary
        SupportConversationStatus.LOCAL_ONLY -> Tak1Purple
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = tint.copy(alpha = if (isDark) 0.14f else 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.4f)),
        modifier = Modifier.testTag("support_conversation_status_badge")
    ) {
        Text(
            text = status.persianLabel,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun BackendStatusBadge(
    status: SupportBackendStatus,
    realtimeState: SupportRealtimeState = SupportRealtimeState.UNCONFIGURED
) {
    val isDark = LocalIsDarkTheme.current
    val (dotColor, label) = if (status == SupportBackendStatus.CONNECTED) {
        when (realtimeState) {
            SupportRealtimeState.CONNECTED -> SuccessGreen to realtimeState.persianLabel
            SupportRealtimeState.CONNECTING, SupportRealtimeState.RECONNECTING -> Tak1Gold to realtimeState.persianLabel
            SupportRealtimeState.OFFLINE -> DangerRed to realtimeState.persianLabel
            SupportRealtimeState.DISCONNECTED -> Tak1Blue to status.persianLabel
            SupportRealtimeState.UNCONFIGURED -> SuccessGreen to status.persianLabel
        }
    } else {
        when (status) {
            SupportBackendStatus.CONNECTED -> SuccessGreen to status.persianLabel
            SupportBackendStatus.UNAVAILABLE -> DangerRed to status.persianLabel
            SupportBackendStatus.NO_BACKEND_CONFIGURED -> WarningOrange to status.persianLabel
        }
    }
    val bgColor = dotColor.copy(alpha = if (isDark) 0.14f else 0.12f)

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.4f)),
        modifier = Modifier.testTag("support_backend_status_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = dotColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun SupportErrorBanner(
    message: String,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = DangerRed.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("support_error_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = DangerRed,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = DangerRed,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("support_dismiss_error_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "بستن خطا",
                    tint = DangerRed
                )
            }
        }
    }
}

private fun formatJalaliDateTime(timestamp: Long, usePersianDigits: Boolean): String {
    val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val jalali = JalaliCalendar.gregorianToJalali(
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.DAY_OF_MONTH)
    )
    val time = PersianTextUtils.formatTime(
        cal.get(Calendar.HOUR_OF_DAY),
        cal.get(Calendar.MINUTE),
        usePersianDigits
    )
    return "${jalali.formatShort(usePersianDigits)} · $time"
}

private fun formatBubbleTime(timestamp: Long, usePersianDigits: Boolean): String {
    val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
    return PersianTextUtils.formatTime(
        cal.get(Calendar.HOUR_OF_DAY),
        cal.get(Calendar.MINUTE),
        usePersianDigits
    )
}
