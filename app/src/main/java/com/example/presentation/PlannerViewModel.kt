package com.example.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.PlanYarApplication
import com.example.data.local.entity.ActivityTaskEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DailyReviewEntity
import com.example.data.local.entity.GoalEntity
import com.example.data.local.entity.HabitEntity
import com.example.data.local.entity.HabitLogEntity
import com.example.data.local.entity.ReminderEntity
import com.example.data.local.entity.RoutineEntity
import com.example.data.local.entity.RoutineStepEntity
import com.example.data.local.entity.UserMemoryEntity
import com.example.data.local.entity.WeeklyReviewEntity
import com.example.data.preferences.AssistantPersonality
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.activation.Tak1ActivationAttemptResult
import com.example.data.activation.Tak1ActivationRepository
import com.example.data.activation.Tak1ActivationState
import com.example.data.activation.Tak1FreeRequestStatus
import com.example.data.repository.PlannerRepository
import com.example.domain.activation.Tak1BillingAvailability
import com.example.domain.activation.Tak1BillingGateway
import com.example.domain.activation.Tak1ProductFetchOutcome
import com.example.domain.activation.Tak1PurchaseOutcome
import com.example.domain.activation.Tak1VerifiedPurchaseReceipt
import com.example.domain.activation.UnconfiguredTak1BillingGateway
import com.example.domain.assistant.AiAvailabilitySnapshot
import com.example.domain.assistant.AiInferenceResult
import com.example.domain.assistant.AssistantSystemStatus
import com.example.domain.assistant.ConversationEngine
import com.example.domain.assistant.ConversationManager
import com.example.domain.assistant.EngineBackendMode
import com.example.domain.assistant.LocalLLMEngine
import com.example.domain.assistant.MemorySearchHit
import com.example.domain.assistant.ModelDownloadManager
import com.example.domain.assistant.ModelDownloadSnapshot
import com.example.domain.assistant.OfflineAiSetupStatus
import com.example.domain.assistant.ReviewEnergyLevel
import com.example.domain.assistant.ReviewObstacle
import android.content.Context
import android.content.Intent
import com.example.domain.support.HttpSupportMessagingGateway
import com.example.domain.support.SupabaseRealtimeClient
import com.example.domain.support.SupportBackendStatus
import com.example.domain.support.SupportConversationStatus
import com.example.domain.support.SupportCustomerIdentity
import com.example.domain.support.SupportDeliveryStatus
import com.example.domain.support.SupportFetchRepliesOutcome
import com.example.domain.support.SupportInputValidator
import com.example.domain.support.SupportMessagingGateway
import com.example.domain.support.SupportRealtimeEvent
import com.example.domain.support.SupportRealtimeState
import com.example.domain.support.SupportSendOutcome
import com.example.domain.support.SupportSessionRefreshOutcome
import com.example.notifications.AlarmPermissionStatus
import com.example.notifications.AlarmSoundService
import com.example.notifications.NotificationHelper
import com.example.notifications.ReminderScheduler
import com.example.notifications.Tak1AlarmCoordinator
import com.example.utilities.JalaliCalendar
import com.example.utilities.PersianTextUtils
import com.example.utilities.ServiceAvailabilityProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

data class AlarmNavigationTarget(
    val targetType: String,
    val targetId: Long,
    val reminderId: Long,
    val epochDay: Long,
    val notificationId: Int,
    val triggerInstanceId: String?
)

@OptIn(ExperimentalCoroutinesApi::class)
class PlannerViewModel(
    private val repository: PlannerRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val reminderScheduler: ReminderScheduler,
    private val conversationEngine: ConversationEngine,
    private val availabilityProvider: ServiceAvailabilityProvider,
    private val conversationManager: ConversationManager? = null,
    private val aiGatewayClient: com.example.domain.assistant.AiGatewayClient = com.example.domain.assistant.AiGatewayClient(),
    private val onSessionTokenChanged: ((String) -> Unit)? = null,
    initialSessionToken: String = "",
    private val defaultBackendUrl: String = com.example.BuildConfig.TAK1_BACKEND_URL,
    private val localLLMEngine: LocalLLMEngine? = null,
    private val modelDownloadManager: ModelDownloadManager? = null,
    private val networkMonitor: ServiceAvailabilityProvider? = null,
    private val supportGateway: SupportMessagingGateway = HttpSupportMessagingGateway(defaultBackendUrl),
    private val supabaseRealtimeClient: SupabaseRealtimeClient? = null,
    private val appContext: Context? = null,
    private val activationRepository: Tak1ActivationRepository? = null,
    private val billingGateway: Tak1BillingGateway = UnconfiguredTak1BillingGateway(),
    private val alarmCoordinator: Tak1AlarmCoordinator? = appContext?.let {
        Tak1AlarmCoordinator(it, repository, reminderScheduler, preferencesRepository)
    }
) : ViewModel() {

    private val pageSize = 20
    private val selectedEpochDayFlow = MutableStateFlow(JalaliCalendar.todayEpochDay())
    private val _isAssistantThinking = MutableStateFlow(false)
    private val _isFetchingHistory = MutableStateFlow(false)
    private val _activeSessionId = MutableStateFlow(1L)
    private val _currentPageNumber = MutableStateFlow(0)
    private val _assistantError = MutableStateFlow<String?>(null)
    private val _lastFailedInput = MutableStateFlow<String?>(null)
    private val _lastFailedClientMessageId = MutableStateFlow<String?>(null)
    private val _memorySearchResults = MutableStateFlow<List<MemorySearchHit>>(emptyList())
    private val _apiTestResult = MutableStateFlow<com.example.domain.assistant.ConnectionTestResult?>(null)
    private val _isTestingApi = MutableStateFlow(false)
    private val _runtimeSessionToken = MutableStateFlow(initialSessionToken)
    private var assistantSendJob: Job? = null

    private val _supportScreenMode = MutableStateFlow(SupportScreenMode.INITIAL_FORM)
    private val _activeSupportConversationId = MutableStateFlow<Long?>(null)
    private val _supportBackendStatus = MutableStateFlow(supportGateway.inspectBackendStatus())
    private val _isSupportLoading = MutableStateFlow(true)
    private val _isSupportSubmitting = MutableStateFlow(false)
    private val _supportErrorMessage = MutableStateFlow<String?>(null)
    private val _isSupportScreenVisible = MutableStateFlow(false)

    private val realtimeConnectionStateFlow: StateFlow<SupportRealtimeState> =
        supabaseRealtimeClient?.connectionState ?: MutableStateFlow(
            if (supportGateway.inspectBackendStatus() == SupportBackendStatus.CONNECTED) {
                SupportRealtimeState.DISCONNECTED
            } else {
                SupportRealtimeState.UNCONFIGURED
            }
        )

    val modelDownloadState: StateFlow<ModelDownloadSnapshot> =
        modelDownloadManager?.state ?: MutableStateFlow(ModelDownloadSnapshot())

    private val _feedback = MutableSharedFlow<ActionFeedback>(extraBufferCapacity = 16)
    val feedback: SharedFlow<ActionFeedback> = _feedback.asSharedFlow()

    private val _showReviewDialog = MutableStateFlow(false)
    val showReviewDialog: StateFlow<Boolean> = _showReviewDialog.asStateFlow()

    val activationState: StateFlow<Tak1ActivationState> = (
        activationRepository?.activationStateFlow
            ?: flowOf(Tak1ActivationState(isActivated = true))
        ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = Tak1ActivationState(isActivated = activationRepository == null)
    )

    private val _activationFeedbackMessage = MutableStateFlow<String?>(null)
    val activationFeedbackMessage: StateFlow<String?> = _activationFeedbackMessage.asStateFlow()

    private val _isActivationFeedbackError = MutableStateFlow(false)
    val isActivationFeedbackError: StateFlow<Boolean> = _isActivationFeedbackError.asStateFlow()

    private val _billingUiState = MutableStateFlow(billingGateway.inspectAvailability())
    val billingUiState: StateFlow<Tak1BillingAvailability> = _billingUiState.asStateFlow()

    val billingAvailability: Tak1BillingAvailability
        get() = _billingUiState.value

    private val _isPurchaseInProgress = MutableStateFlow(false)
    val isPurchaseInProgress: StateFlow<Boolean> = _isPurchaseInProgress.asStateFlow()

    val purchaseReceipts: StateFlow<List<Tak1VerifiedPurchaseReceipt>> = repository.purchaseReceipts
        .map { entities ->
            entities.map { entity ->
                with(repository) { entity.toDomainReceipt() }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    private val _selectedReceipt = MutableStateFlow<Tak1VerifiedPurchaseReceipt?>(null)
    val selectedReceipt: StateFlow<Tak1VerifiedPurchaseReceipt?> = _selectedReceipt.asStateFlow()

    private val _navigateToReceiptEvent = MutableSharedFlow<Tak1VerifiedPurchaseReceipt>(extraBufferCapacity = 1)
    val navigateToReceiptEvent: SharedFlow<Tak1VerifiedPurchaseReceipt> = _navigateToReceiptEvent.asSharedFlow()

    private val _pendingAlarmNavigation = MutableStateFlow<AlarmNavigationTarget?>(null)
    val pendingAlarmNavigation: StateFlow<AlarmNavigationTarget?> = _pendingAlarmNavigation.asStateFlow()
    private var lastHandledAlarmTriggerInstanceId: String? = null

    init {
        viewModelScope.launch {
            restoreOrFetchBillingState(silentStartup = true)
        }
        viewModelScope.launch {
            val firstLaunch = preferencesRepository.recordFirstLaunchIfNeeded()
            val prefs = preferencesRepository.preferencesFlow.first()
            val now = System.currentTimeMillis()
            val elapsed = now - firstLaunch
            val oneHour = 60 * 60 * 1000L

            if (!prefs.reviewReminderScheduled && !prefs.reviewDialogShown) {
                val remaining = (oneHour - elapsed).coerceAtLeast(1_000L)
                reminderScheduler.scheduleReviewReminder(remaining)
                preferencesRepository.setReviewReminderScheduled(true)
            }

            // Restore most recent active conversation session on app reopen
            val sessions = conversationManager?.listConversations() ?: repository.getConversationSessionsOnce()
            if (sessions.isNotEmpty()) {
                _activeSessionId.value = sessions.first().id
            } else {
                _activeSessionId.value = conversationManager?.ensureDefaultConversation()
                    ?: repository.ensureDefaultSession()
            }
            conversationManager?.refreshAvailability()
        }
        viewModelScope.launch {
            try {
                val supportConversations = repository.getSupportConversationsOnce()
                val first = supportConversations.firstOrNull()
                if (first != null) {
                    _activeSupportConversationId.value = first.id
                    _supportScreenMode.value = SupportScreenMode.CHAT
                } else {
                    _activeSupportConversationId.value = null
                    _supportScreenMode.value = SupportScreenMode.INITIAL_FORM
                }
                val backend = supportGateway.inspectBackendStatus()
                _supportBackendStatus.value = backend
                if (backend == SupportBackendStatus.CONNECTED) {
                    syncSupportSessionFromServer(first?.remoteConversationId ?: first?.backendTicketId)
                }
            } finally {
                _isSupportLoading.value = false
            }
        }
        if (supabaseRealtimeClient != null) {
            viewModelScope.launch {
                supabaseRealtimeClient.events.collect { event ->
                    handleSupportRealtimeEvent(event)
                }
            }
        }
        if (networkMonitor != null) {
            viewModelScope.launch {
                var wasAvailable = networkMonitor.isAvailable.value
                networkMonitor.isAvailable.collect { available ->
                    if (!available) {
                        if (wasAvailable && supportGateway.inspectBackendStatus() == SupportBackendStatus.CONNECTED) {
                            supabaseRealtimeClient?.notifyNetworkOffline()
                        }
                    } else if (!wasAvailable) {
                        val activeId = _activeSupportConversationId.value
                        val conv = activeId?.let { repository.getSupportConversationByIdOnce(it) }
                        val remoteId = conv?.remoteConversationId ?: conv?.backendTicketId
                        if (!remoteId.isNullOrBlank()) {
                            supabaseRealtimeClient?.connect(remoteId, supportGateway.currentRealtimeJwt())
                            refreshSupportReplies()
                        } else if (supportGateway.inspectBackendStatus() == SupportBackendStatus.CONNECTED) {
                            syncSupportSessionFromServer(null)
                        }
                    }
                    wasAvailable = available
                }
            }
        }
        if (localLLMEngine != null) {
            viewModelScope.launch {
                localLLMEngine.statusState.collect {
                    availabilityProvider.refresh()
                    conversationManager?.refreshAvailability()
                }
            }
        }
    }

    private val activeSessionMessagesFlow = combine(_activeSessionId, _currentPageNumber) { sId, page ->
        sId to ((page + 1) * pageSize)
    }.flatMapLatest { (sId, limit) ->
        conversationManager?.observeMessagesWindow(sId, limit)
            ?: repository.observeSessionMessagesWindow(sId, limit)
    }

    private val activeSessionCountFlow = _activeSessionId.flatMapLatest { sId ->
        conversationManager?.observeMessageCount(sId)
            ?: repository.observeSessionMessageCount(sId)
    }

    private val managerStatusFlow: StateFlow<AssistantSystemStatus> =
        conversationManager?.systemStatus ?: MutableStateFlow(AssistantSystemStatus.IDLE)

    private val availabilitySnapshotFlow: StateFlow<AiAvailabilitySnapshot> =
        conversationManager?.availabilityState ?: MutableStateFlow(
            AiAvailabilitySnapshot(
                status = if (availabilityProvider.isAvailable.value) {
                    com.example.domain.assistant.AiAvailabilityStatus.AVAILABLE
                } else {
                    com.example.domain.assistant.AiAvailabilityStatus.OFFLINE
                },
                isAvailable = availabilityProvider.isAvailable.value
            )
        )

    private val sessionsFlow =
        conversationManager?.observeConversations() ?: repository.conversationSessions

    private val streamingTextFlow: StateFlow<String?> =
        conversationManager?.streamingText ?: MutableStateFlow(null)

    val assistantUiState: StateFlow<AssistantUiState> = combine(
        sessionsFlow,
        _activeSessionId,
        activeSessionMessagesFlow,
        activeSessionCountFlow,
        _currentPageNumber,
        _isAssistantThinking,
        _isFetchingHistory,
        managerStatusFlow,
        availabilitySnapshotFlow,
        availabilityProvider.isAvailable,
        _assistantError,
        _lastFailedInput,
        repository.userMemories,
        preferencesRepository.preferencesFlow,
        repository.dailyReviews,
        repository.weeklyReviews,
        _memorySearchResults,
        streamingTextFlow,
        modelDownloadState
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val sessions = values[0] as List<com.example.data.local.entity.ConversationSessionEntity>
        val activeId = values[1] as Long
        val msgs = values[2] as List<com.example.data.local.entity.AssistantMessageEntity>
        val totalCount = values[3] as Int
        val pageNum = values[4] as Int
        val thinking = values[5] as Boolean
        val fetching = values[6] as Boolean
        val mgrStatus = values[7] as AssistantSystemStatus
        val availSnap = values[8] as AiAvailabilitySnapshot
        val netAvailable = values[9] as Boolean
        val errorMsg = values[10] as String?
        val failedInput = values[11] as String?
        val memories = values[12] as List<UserMemoryEntity>
        val prefs = values[13] as com.example.data.preferences.UserPreferences
        val dailyReviews = values[14] as List<DailyReviewEntity>
        val weeklyReviews = values[15] as List<WeeklyReviewEntity>
        val searchHits = values[16] as List<MemorySearchHit>
        val streamText = values[17] as String?
        val downloadSnap = values[18] as ModelDownloadSnapshot

        val effectiveAvailable = if (conversationManager != null) availSnap.isAvailable else netAvailable
        val effectiveStatus = when {
            fetching -> AssistantSystemStatus.FETCHING
            thinking -> mgrStatus.takeIf { it == AssistantSystemStatus.FETCHING || it == AssistantSystemStatus.LOADING }
                ?: AssistantSystemStatus.LOADING
            !effectiveAvailable -> AssistantSystemStatus.UNAVAILABLE
            errorMsg != null -> AssistantSystemStatus.ERROR
            else -> mgrStatus
        }

        val today = JalaliCalendar.todayEpochDay()
        AssistantUiState(
            sessions = sessions,
            activeSessionId = activeId,
            messages = msgs,
            totalMessagesInSession = totalCount,
            currentPageNumber = pageNum,
            pageSize = pageSize,
            hasMoreMessages = totalCount > msgs.size,
            systemStatus = effectiveStatus,
            isThinking = thinking,
            isFetchingHistory = fetching,
            availabilityStatus = availSnap.status,
            isServiceAvailable = effectiveAvailable,
            availabilityMessage = availSnap.reasonMessage,
            canSendMessage = !thinking && effectiveAvailable,
            streamingText = streamText,
            errorMessage = errorMsg,
            lastFailedInput = failedInput,
            userMemories = memories,
            selectedPersonality = AssistantPersonality.fromKey(prefs.assistantPersonalityKey),
            todayMorningReview = dailyReviews.firstOrNull { it.epochDay == today && it.reviewPhase == "MORNING" },
            todayEveningReview = dailyReviews.firstOrNull { it.epochDay == today && it.reviewPhase == "EVENING" },
            latestWeeklyReview = weeklyReviews.firstOrNull(),
            memorySearchResults = searchHits,
            modelSetupStatus = downloadSnap.status,
            modelDownloadProgress = downloadSnap.progressPercent,
            modelDownloadedBytes = downloadSnap.downloadedBytes,
            modelTotalBytes = downloadSnap.totalBytes,
            activeBackendLabel = downloadSnap.activeBackendLabel
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AssistantUiState()
    )

    private val activeSupportMessagesFlow = _activeSupportConversationId.flatMapLatest { convId ->
        if (convId == null) {
            flowOf(emptyList())
        } else {
            repository.observeSupportMessages(convId)
        }
    }

    val supportUiState: StateFlow<SupportUiState> = combine(
        _supportScreenMode,
        repository.supportConversations,
        _activeSupportConversationId,
        activeSupportMessagesFlow,
        _supportBackendStatus,
        realtimeConnectionStateFlow,
        _isSupportLoading,
        _isSupportSubmitting,
        _supportErrorMessage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val mode = values[0] as SupportScreenMode
        val conversations = values[1] as List<com.example.data.local.entity.SupportConversationEntity>
        val activeId = values[2] as Long?
        val msgs = values[3] as List<com.example.data.local.entity.SupportMessageEntity>
        val backendStatus = values[4] as SupportBackendStatus
        val realtimeState = values[5] as SupportRealtimeState
        val loading = values[6] as Boolean
        val submitting = values[7] as Boolean
        val errMsg = values[8] as String?

        val resolvedActiveId = activeId ?: conversations.firstOrNull()?.id
        val resolvedActiveConversation = conversations.firstOrNull { it.id == resolvedActiveId }

        SupportUiState(
            screenMode = if (mode == SupportScreenMode.CHAT && resolvedActiveConversation != null) {
                SupportScreenMode.CHAT
            } else {
                SupportScreenMode.INITIAL_FORM
            },
            conversations = conversations,
            activeConversationId = resolvedActiveId,
            activeConversation = resolvedActiveConversation,
            messages = msgs,
            backendStatus = backendStatus,
            realtimeState = realtimeState,
            isLoading = loading,
            isSubmitting = submitting,
            errorMessage = errMsg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SupportUiState(isLoading = true)
    )

    fun setShowReviewDialog(show: Boolean) {
        _showReviewDialog.value = show
        if (!show) {
            viewModelScope.launch {
                preferencesRepository.setReviewDialogShown(true)
            }
        }
    }

    fun markReviewPromptHandled() {
        _showReviewDialog.value = false
        viewModelScope.launch {
            preferencesRepository.setReviewDialogShown(true)
        }
    }

    val uiState: StateFlow<PlannerUiState> = combine(
        preferencesRepository.preferencesFlow,
        selectedEpochDayFlow,
        repository.categories,
        repository.goals,
        repository.habits,
        repository.habitLogs,
        repository.activities,
        repository.routines,
        repository.routineSteps,
        repository.reminders,
        repository.assistantMessages,
        _isAssistantThinking,
        _apiTestResult,
        _isTestingApi,
        _runtimeSessionToken
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        PlannerUiState(
            isLoading = false,
            isAssistantThinking = values[11] as Boolean,
            preferences = values[0] as com.example.data.preferences.UserPreferences,
            selectedEpochDay = values[1] as Long,
            categories = values[2] as List<CategoryEntity>,
            goals = values[3] as List<GoalEntity>,
            habits = values[4] as List<HabitEntity>,
            habitLogs = values[5] as List<HabitLogEntity>,
            activities = values[6] as List<ActivityTaskEntity>,
            routines = values[7] as List<RoutineEntity>,
            routineSteps = values[8] as List<RoutineStepEntity>,
            reminders = values[9] as List<ReminderEntity>,
            assistantMessages = values[10] as List<com.example.data.local.entity.AssistantMessageEntity>,
            apiTestResult = values[12] as com.example.domain.assistant.ConnectionTestResult?,
            isTestingApi = values[13] as Boolean,
            runtimeSessionToken = values[14] as String
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PlannerUiState()
    )

    fun selectDay(epochDay: Long) {
        selectedEpochDayFlow.value = epochDay
    }

    // Onboarding & Coach Tour
    fun completeOnboarding() {
        viewModelScope.launch {
            preferencesRepository.setOnboardingCompleted(true)
        }
    }

    fun reopenOnboarding() {
        viewModelScope.launch {
            preferencesRepository.setOnboardingCompleted(false)
        }
    }

    fun advanceCoachStep(totalSteps: Int) {
        viewModelScope.launch {
            val current = uiState.value.preferences.coachStepIndex
            if (current + 1 >= totalSteps) {
                preferencesRepository.setCoachTourDismissed(true)
            } else {
                preferencesRepository.setCoachStepIndex(current + 1)
            }
        }
    }

    fun dismissCoachTour() {
        viewModelScope.launch {
            preferencesRepository.setCoachTourDismissed(true)
        }
    }

    fun resetCoachTour() {
        viewModelScope.launch {
            preferencesRepository.setCoachStepIndex(0)
            preferencesRepository.setCoachTourDismissed(false)
        }
    }

    // Profile & Theme & Personality & Settings
    fun updateProfile(name: String, bio: String) {
        viewModelScope.launch {
            preferencesRepository.updateProfile(name, bio)
            _feedback.emit(ActionFeedback.Success("پروفایل با موفقیت به‌روزرسانی شد."))
        }
    }

    fun selectAccentTheme(key: String) {
        viewModelScope.launch {
            preferencesRepository.setAccentTheme(key)
        }
    }

    fun selectThemeMode(key: String) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(key)
        }
    }

    fun setAssistantPersonality(personalityKey: String) {
        viewModelScope.launch {
            val p = AssistantPersonality.fromKey(personalityKey)
            preferencesRepository.setAssistantPersonality(p.key)
            _feedback.emit(ActionFeedback.Success("شخصیت دستیار به «${p.persianLabel}» تغییر کرد."))
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotificationsEnabled(enabled)
        }
    }

    private fun inspectAlarmPermissions(): AlarmPermissionStatus =
        alarmCoordinator?.inspectPermissions() ?: reminderScheduler.inspectPermissions()

    private suspend fun emitReminderSaveFeedback(
        savedMessage: String,
        reminderRequested: Boolean,
        exactScheduled: Boolean,
        permissionStatus: AlarmPermissionStatus = inspectAlarmPermissions()
    ) {
        if (reminderRequested && (permissionStatus.hasCriticalIssue || !exactScheduled)) {
            val missingCritical = buildList {
                if (!permissionStatus.notificationsAllowed) add("مجوز نمایش اعلان (POST_NOTIFICATIONS)")
                if (!permissionStatus.exactAlarmAllowed || !exactScheduled) add("مجوز آلارم دقیق سر ساعت (SCHEDULE_EXACT_ALARM)")
            }
            _feedback.emit(
                ActionFeedback.Error(
                    "$savedMessage، اما زمان‌بندی زنگ دقیق در سیستم انجام نشد. " +
                        "این مورد در حافظه برنامه (Room) ذخیره شد، ولی برای به‌صدا درآمدن زنگ لازم است " +
                        "${missingCritical.joinToString(" و ")} را در تنظیمات گوشی فعال کنید."
                )
            )
        } else {
            val batteryHint = if (reminderRequested && !permissionStatus.batteryOptimizationIgnored) {
                " (توصیه: برای اطمینان بیشتر هنگام قفل بودن صفحه، برنامه را از بهینه‌سازی باتری مستثنی کنید.)"
            } else {
                ""
            }
            _feedback.emit(ActionFeedback.Success("$savedMessage$batteryHint"))
        }
    }

    fun setDailySummaryReminder(
        enabled: Boolean,
        hour: Int,
        minute: Int,
        second: Int = 0,
        soundKey: String = uiState.value.preferences.dailySummarySoundKey,
        soundUri: String? = uiState.value.preferences.dailySummarySoundUri
    ) {
        viewModelScope.launch {
            val coordinator = alarmCoordinator
            var exactScheduled = false
            var permStatus = inspectAlarmPermissions()
            if (coordinator != null) {
                val outcome = coordinator.scheduleDailySummaryReminder(
                    enabled = enabled,
                    hour = hour,
                    minute = minute,
                    second = second,
                    soundKey = soundKey,
                    soundUri = soundUri
                )
                if (outcome != null) {
                    exactScheduled = outcome.usedExactAlarm
                    permStatus = outcome.permissionStatus
                }
            } else {
                preferencesRepository.setDailySummaryReminder(enabled, hour, minute, second, soundKey, soundUri)
                if (enabled) {
                    val dispatch = reminderScheduler.scheduleDailyReminderWithStatus(
                        uniqueTag = Tak1AlarmCoordinator.DAILY_SUMMARY_TAG,
                        notificationId = Tak1AlarmCoordinator.DAILY_PLAN_NOTIFICATION_ID,
                        title = "مرور برنامه روزانه همراه تک۱",
                        message = "زمان جمع‌بندی و بررسی برنامه‌ها و کارهای امروز فرا رسیده است.",
                        hour = hour,
                        minute = minute,
                        second = second,
                        alarmSoundKey = soundKey,
                        alarmSoundUri = soundUri,
                        targetType = Tak1AlarmCoordinator.TARGET_DAILY_PLAN
                    )
                    exactScheduled = dispatch.usedExactAlarm
                } else {
                    reminderScheduler.cancelReminder(Tak1AlarmCoordinator.DAILY_SUMMARY_TAG)
                }
            }
            if (enabled) {
                val timeStr = PersianTextUtils.formatTimeWithSeconds(
                    hour,
                    minute,
                    second,
                    uiState.value.preferences.usePersianDigits
                )
                emitReminderSaveFeedback(
                    savedMessage = "زنگ مرور روزانه برای ساعت $timeStr در حافظه برنامه ثبت شد.",
                    reminderRequested = true,
                    exactScheduled = exactScheduled,
                    permissionStatus = permStatus
                )
            } else {
                _feedback.emit(ActionFeedback.Success("زنگ مرور برنامه روزانه غیرفعال شد."))
            }
        }
    }

    fun setDefaultAlarmSound(soundKey: String, soundUri: String?) {
        viewModelScope.launch {
            preferencesRepository.setDefaultAlarmSound(soundKey, soundUri)
            _feedback.emit(ActionFeedback.Success("نوای پیش‌فرض یادآورها ذخیره شد."))
        }
    }

    fun setUsePersianDigits(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setUsePersianDigits(enabled)
        }
    }

    fun sendTestNotification() {
        reminderScheduler.sendImmediateTestNotification()
    }

    // Categories
    fun saveCategory(name: String, colorHex: Long, editing: CategoryEntity? = null) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            viewModelScope.launch { _feedback.emit(ActionFeedback.Error("نام دسته‌بندی نمی‌تواند خالی باشد.")) }
            return
        }
        viewModelScope.launch {
            if (editing != null) {
                repository.updateCategory(editing.copy(name = trimmed, colorHex = colorHex))
                _feedback.emit(ActionFeedback.Success("دسته‌بندی ویرایش شد."))
            } else {
                repository.saveCategory(CategoryEntity(name = trimmed, colorHex = colorHex))
                _feedback.emit(ActionFeedback.Success("دسته‌بندی جدید اضافه شد."))
            }
        }
    }

    fun deleteCategory(category: CategoryEntity) {
        viewModelScope.launch {
            repository.deleteCategory(category)
            _feedback.emit(ActionFeedback.Success("دسته‌بندی حذف شد."))
        }
    }

    // Goals
    fun saveGoal(
        goalId: Long?,
        title: String,
        description: String,
        categoryId: Long?,
        startEpochDay: Long,
        endEpochDay: Long?,
        status: String,
        progress: Int,
        priority: Int,
        reminderEnabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int,
        reminderSecond: Int = 0,
        reminderEpochDay: Long? = null,
        reminderRepeatingDaily: Boolean = true,
        alarmSoundKey: String = "DEFAULT_ALARM",
        alarmSoundUri: String? = null,
        targetAmount: Double? = null,
        currentAmount: Double = 0.0,
        amountUnit: String = "",
        onSaved: () -> Unit
    ) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            viewModelScope.launch { _feedback.emit(ActionFeedback.Error("لطفاً عنوان هدف را وارد کنید.")) }
            return
        }
        if (endEpochDay != null && endEpochDay < startEpochDay) {
            viewModelScope.launch { _feedback.emit(ActionFeedback.Error("تاریخ پایان نمی‌تواند قبل از تاریخ شروع باشد.")) }
            return
        }
        viewModelScope.launch {
            try {
                val existing = goalId?.let { repository.getGoalById(it) }
                val effectiveTarget = targetAmount ?: existing?.targetAmount
                val effectiveCurrent = if (targetAmount != null || currentAmount > 0.0) currentAmount else (existing?.currentAmount ?: 0.0)
                val effectiveUnit = amountUnit.ifBlank { existing?.amountUnit ?: "" }
                val effectiveProgress = if (effectiveTarget != null && effectiveTarget > 0.0) {
                    ((effectiveCurrent / effectiveTarget) * 100.0).toInt().coerceIn(0, 100)
                } else {
                    progress.coerceIn(0, 100)
                }
                val finalStatus = if (effectiveProgress >= 100) "COMPLETED" else status
                val resolvedReminderDay = if (!reminderRepeatingDaily) {
                    reminderEpochDay ?: startEpochDay
                } else {
                    reminderEpochDay
                }
                val entity = GoalEntity(
                    id = goalId ?: 0L,
                    title = trimmed,
                    description = description.trim(),
                    categoryId = categoryId,
                    startEpochDay = startEpochDay,
                    endEpochDay = endEpochDay,
                    status = finalStatus,
                    progress = effectiveProgress,
                    priority = priority,
                    reminderEnabled = reminderEnabled,
                    reminderHour = reminderHour.coerceIn(0, 23),
                    reminderMinute = reminderMinute.coerceIn(0, 59),
                    reminderSecond = reminderSecond.coerceIn(0, 59),
                    reminderEpochDay = resolvedReminderDay,
                    reminderRepeatingDaily = reminderRepeatingDaily,
                    alarmSoundKey = alarmSoundKey,
                    alarmSoundUri = alarmSoundUri,
                    createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                    completedAt = if (effectiveProgress >= 100 || status == "COMPLETED") System.currentTimeMillis() else null,
                    targetAmount = effectiveTarget,
                    currentAmount = effectiveCurrent,
                    amountUnit = effectiveUnit
                )
                val savedId = repository.saveGoal(entity)
                val savedEntity = entity.copy(id = savedId)
                val coordinator = alarmCoordinator
                val reminderActive = reminderEnabled && finalStatus != "COMPLETED" && finalStatus != "ARCHIVED"
                var exactScheduled = false
                var permStatus = inspectAlarmPermissions()
                if (coordinator != null) {
                    val outcome = coordinator.scheduleGoalReminder(savedEntity)
                    if (outcome != null) {
                        exactScheduled = outcome.usedExactAlarm
                        permStatus = outcome.permissionStatus
                    }
                } else {
                    val tag = "goal_$savedId"
                    if (reminderActive) {
                        val remDay = resolvedReminderDay ?: startEpochDay
                        val dispatch = if (reminderRepeatingDaily) {
                            reminderScheduler.scheduleDailyReminderWithStatus(
                                uniqueTag = tag,
                                notificationId = 10000 + savedId.toInt(),
                                title = trimmed,
                                message = "زمان رسیدگی به هدف «$trimmed» است.",
                                hour = savedEntity.reminderHour,
                                minute = savedEntity.reminderMinute,
                                second = savedEntity.reminderSecond,
                                alarmSoundKey = alarmSoundKey,
                                alarmSoundUri = alarmSoundUri,
                                targetType = Tak1AlarmCoordinator.TARGET_GOAL
                            )
                        } else {
                            reminderScheduler.scheduleOneTimeReminderWithStatus(
                                uniqueTag = tag,
                                notificationId = 10000 + savedId.toInt(),
                                title = trimmed,
                                message = "زمان رسیدگی به هدف «$trimmed» است.",
                                epochDay = remDay,
                                hour = savedEntity.reminderHour,
                                minute = savedEntity.reminderMinute,
                                second = savedEntity.reminderSecond,
                                alarmSoundKey = alarmSoundKey,
                                alarmSoundUri = alarmSoundUri,
                                targetType = Tak1AlarmCoordinator.TARGET_GOAL
                            )
                        }
                        exactScheduled = dispatch.usedExactAlarm
                        repository.replaceReminderForTarget(
                            ReminderEntity(
                                targetType = "GOAL",
                                targetId = savedId,
                                title = trimmed,
                                message = "زمان رسیدگی به هدف «$trimmed» است.",
                                hour = savedEntity.reminderHour,
                                minute = savedEntity.reminderMinute,
                                second = savedEntity.reminderSecond,
                                epochDay = remDay,
                                isRepeatingDaily = reminderRepeatingDaily,
                                workRequestUuid = dispatch.workToken,
                                alarmSoundKey = alarmSoundKey,
                                alarmSoundUri = alarmSoundUri
                            )
                        )
                    } else {
                        reminderScheduler.cancelReminder(tag)
                        repository.removeReminderForTarget("GOAL", savedId)
                    }
                }
                reminderScheduler.sendRegistrationNotification(
                    itemType = "هدف",
                    title = trimmed,
                    details = if (reminderEnabled) {
                        "همراه با یادآور ساعت ${PersianTextUtils.formatTimeWithSeconds(savedEntity.reminderHour, savedEntity.reminderMinute, savedEntity.reminderSecond, uiState.value.preferences.usePersianDigits)}"
                    } else {
                        "هدف با موفقیت ذخیره شد."
                    }
                )
                emitReminderSaveFeedback(
                    savedMessage = "هدف در برنامه ذخیره شد.",
                    reminderRequested = reminderActive,
                    exactScheduled = exactScheduled,
                    permissionStatus = permStatus
                )
                onSaved()
            } catch (e: Exception) {
                _feedback.emit(ActionFeedback.Error("خطا در ذخیره هدف: ${e.localizedMessage ?: ""}"))
            }
        }
    }

    fun updateGoalStatus(goal: GoalEntity, newStatus: String) {
        viewModelScope.launch {
            val updated = goal.copy(
                status = newStatus,
                progress = if (newStatus == "COMPLETED") 100 else goal.progress,
                completedAt = if (newStatus == "COMPLETED") System.currentTimeMillis() else null
            )
            repository.updateGoal(updated)
            val needsReminder = newStatus != "COMPLETED" && newStatus != "ARCHIVED" && updated.reminderEnabled
            var exactScheduled = false
            var permStatus = inspectAlarmPermissions()
            if (!needsReminder) {
                alarmCoordinator?.cancelForTarget(Tak1AlarmCoordinator.TARGET_GOAL, goal.id) ?: run {
                    reminderScheduler.cancelReminder("goal_${goal.id}")
                    repository.removeReminderForTarget("GOAL", goal.id)
                }
            } else {
                val outcome = alarmCoordinator?.scheduleGoalReminder(updated)
                if (outcome != null) {
                    exactScheduled = outcome.usedExactAlarm
                    permStatus = outcome.permissionStatus
                } else {
                    val remDay = updated.reminderEpochDay ?: updated.startEpochDay
                    val dispatch = if (updated.reminderRepeatingDaily) {
                        reminderScheduler.scheduleDailyReminderWithStatus(
                            uniqueTag = "goal_${goal.id}",
                            notificationId = 10000 + goal.id.toInt(),
                            title = updated.title,
                            message = "زمان رسیدگی به هدف «${updated.title}» است.",
                            hour = updated.reminderHour,
                            minute = updated.reminderMinute,
                            second = updated.reminderSecond,
                            alarmSoundKey = updated.alarmSoundKey,
                            alarmSoundUri = updated.alarmSoundUri,
                            targetType = Tak1AlarmCoordinator.TARGET_GOAL
                        )
                    } else {
                        reminderScheduler.scheduleOneTimeReminderWithStatus(
                            uniqueTag = "goal_${goal.id}",
                            notificationId = 10000 + goal.id.toInt(),
                            title = updated.title,
                            message = "زمان رسیدگی به هدف «${updated.title}» است.",
                            epochDay = remDay,
                            hour = updated.reminderHour,
                            minute = updated.reminderMinute,
                            second = updated.reminderSecond,
                            alarmSoundKey = updated.alarmSoundKey,
                            alarmSoundUri = updated.alarmSoundUri,
                            targetType = Tak1AlarmCoordinator.TARGET_GOAL
                        )
                    }
                    exactScheduled = dispatch.usedExactAlarm
                }
            }
            emitReminderSaveFeedback(
                savedMessage = "وضعیت هدف به‌روزرسانی شد.",
                reminderRequested = needsReminder,
                exactScheduled = exactScheduled,
                permissionStatus = permStatus
            )
        }
    }

    fun updateGoalProgress(goal: GoalEntity, newProgress: Int) {
        viewModelScope.launch {
            val clamped = newProgress.coerceIn(0, 100)
            val newStatus = when {
                clamped == 100 -> "COMPLETED"
                clamped > 0 && goal.status == "NOT_STARTED" -> "ACTIVE"
                else -> goal.status
            }
            val updated = goal.copy(
                progress = clamped,
                status = newStatus,
                completedAt = if (clamped == 100) System.currentTimeMillis() else null
            )
            repository.updateGoal(updated)
            if (newStatus == "COMPLETED") {
                alarmCoordinator?.cancelForTarget(Tak1AlarmCoordinator.TARGET_GOAL, goal.id) ?: run {
                    reminderScheduler.cancelReminder("goal_${goal.id}")
                    repository.removeReminderForTarget("GOAL", goal.id)
                }
            }
        }
    }

    fun deleteGoal(goalId: Long) {
        viewModelScope.launch {
            alarmCoordinator?.cancelForTarget(Tak1AlarmCoordinator.TARGET_GOAL, goalId) ?: run {
                reminderScheduler.cancelReminder("goal_$goalId")
                repository.removeReminderForTarget("GOAL", goalId)
            }
            repository.deleteGoal(goalId)
            _feedback.emit(ActionFeedback.Success("هدف حذف شد."))
        }
    }

    // Habits
    fun saveHabit(
        habitId: Long?,
        title: String,
        description: String,
        categoryId: Long?,
        frequencyType: String,
        targetDaysPerWeek: Int,
        startEpochDay: Long,
        status: String,
        reminderEnabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int,
        reminderSecond: Int = 0,
        alarmSoundKey: String = "DEFAULT_ALARM",
        alarmSoundUri: String? = null,
        onSaved: () -> Unit
    ) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            viewModelScope.launch { _feedback.emit(ActionFeedback.Error("لطفاً عنوان عادت را وارد کنید.")) }
            return
        }
        viewModelScope.launch {
            try {
                val existing = habitId?.let { repository.getHabitById(it) }
                val entity = HabitEntity(
                    id = habitId ?: 0L,
                    title = trimmed,
                    description = description.trim(),
                    categoryId = categoryId,
                    frequencyType = frequencyType,
                    targetDaysPerWeek = targetDaysPerWeek.coerceIn(1, 7),
                    startEpochDay = startEpochDay,
                    status = status,
                    currentStreak = existing?.currentStreak ?: 0,
                    bestStreak = existing?.bestStreak ?: 0,
                    reminderEnabled = reminderEnabled,
                    reminderHour = reminderHour.coerceIn(0, 23),
                    reminderMinute = reminderMinute.coerceIn(0, 59),
                    reminderSecond = reminderSecond.coerceIn(0, 59),
                    alarmSoundKey = alarmSoundKey,
                    alarmSoundUri = alarmSoundUri,
                    createdAt = existing?.createdAt ?: System.currentTimeMillis()
                )
                val savedId = repository.saveHabit(entity)
                val savedEntity = entity.copy(id = savedId)
                val coordinator = alarmCoordinator
                val reminderActive = reminderEnabled && status != "ARCHIVED"
                var exactScheduled = false
                var permStatus = inspectAlarmPermissions()
                if (coordinator != null) {
                    val outcome = coordinator.scheduleHabitReminder(savedEntity)
                    if (outcome != null) {
                        exactScheduled = outcome.usedExactAlarm
                        permStatus = outcome.permissionStatus
                    }
                } else {
                    val tag = "habit_$savedId"
                    if (reminderActive) {
                        val dispatch = reminderScheduler.scheduleDailyReminderWithStatus(
                            uniqueTag = tag,
                            notificationId = 20000 + savedId.toInt(),
                            title = trimmed,
                            message = "زمان انجام عادت «$trimmed» فرا رسیده است.",
                            hour = savedEntity.reminderHour,
                            minute = savedEntity.reminderMinute,
                            second = savedEntity.reminderSecond,
                            alarmSoundKey = alarmSoundKey,
                            alarmSoundUri = alarmSoundUri,
                            targetType = Tak1AlarmCoordinator.TARGET_HABIT
                        )
                        exactScheduled = dispatch.usedExactAlarm
                        repository.replaceReminderForTarget(
                            ReminderEntity(
                                targetType = "HABIT",
                                targetId = savedId,
                                title = trimmed,
                                message = "زمان انجام عادت «$trimmed» فرا رسیده است.",
                                hour = savedEntity.reminderHour,
                                minute = savedEntity.reminderMinute,
                                second = savedEntity.reminderSecond,
                                epochDay = startEpochDay,
                                isRepeatingDaily = true,
                                workRequestUuid = dispatch.workToken,
                                alarmSoundKey = alarmSoundKey,
                                alarmSoundUri = alarmSoundUri
                            )
                        )
                    } else {
                        reminderScheduler.cancelReminder(tag)
                        repository.removeReminderForTarget("HABIT", savedId)
                    }
                }
                reminderScheduler.sendRegistrationNotification(
                    itemType = "عادت",
                    title = trimmed,
                    details = "عادت روزانه با موفقیت ذخیره شد."
                )
                emitReminderSaveFeedback(
                    savedMessage = "عادت در برنامه ذخیره شد.",
                    reminderRequested = reminderActive,
                    exactScheduled = exactScheduled,
                    permissionStatus = permStatus
                )
                onSaved()
            } catch (e: Exception) {
                _feedback.emit(ActionFeedback.Error("خطا در ذخیره عادت."))
            }
        }
    }

    fun toggleHabitForDay(habitId: Long, epochDay: Long) {
        viewModelScope.launch {
            repository.toggleHabitCompletion(habitId, epochDay)
        }
    }

    fun updateHabitStatus(habit: HabitEntity, newStatus: String) {
        viewModelScope.launch {
            val updated = habit.copy(status = newStatus)
            repository.updateHabit(updated)
            val needsReminder = newStatus != "ARCHIVED" && updated.reminderEnabled
            var exactScheduled = false
            var permStatus = inspectAlarmPermissions()
            if (!needsReminder) {
                alarmCoordinator?.cancelForTarget(Tak1AlarmCoordinator.TARGET_HABIT, habit.id) ?: run {
                    reminderScheduler.cancelReminder("habit_${habit.id}")
                    repository.removeReminderForTarget("HABIT", habit.id)
                }
            } else {
                val outcome = alarmCoordinator?.scheduleHabitReminder(updated)
                if (outcome != null) {
                    exactScheduled = outcome.usedExactAlarm
                    permStatus = outcome.permissionStatus
                } else {
                    val dispatch = reminderScheduler.scheduleDailyReminderWithStatus(
                        uniqueTag = "habit_${habit.id}",
                        notificationId = 20000 + habit.id.toInt(),
                        title = updated.title,
                        message = "زمان انجام عادت «${updated.title}» فرا رسیده است.",
                        hour = updated.reminderHour,
                        minute = updated.reminderMinute,
                        second = updated.reminderSecond,
                        alarmSoundKey = updated.alarmSoundKey,
                        alarmSoundUri = updated.alarmSoundUri,
                        targetType = Tak1AlarmCoordinator.TARGET_HABIT
                    )
                    exactScheduled = dispatch.usedExactAlarm
                }
            }
            emitReminderSaveFeedback(
                savedMessage = "وضعیت عادت تغییر کرد.",
                reminderRequested = needsReminder,
                exactScheduled = exactScheduled,
                permissionStatus = permStatus
            )
        }
    }

    fun deleteHabit(habitId: Long) {
        viewModelScope.launch {
            alarmCoordinator?.cancelForTarget(Tak1AlarmCoordinator.TARGET_HABIT, habitId) ?: run {
                reminderScheduler.cancelReminder("habit_$habitId")
                repository.removeReminderForTarget("HABIT", habitId)
            }
            repository.deleteHabit(habitId)
            _feedback.emit(ActionFeedback.Success("عادت حذف شد."))
        }
    }

    // Activities
    fun saveActivity(
        activityId: Long?,
        title: String,
        description: String,
        categoryId: Long?,
        goalId: Long?,
        dateEpochDay: Long,
        startTimeMinutes: Int?,
        durationMinutes: Int,
        priority: Int,
        reminderEnabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int,
        reminderSecond: Int = 0,
        reminderEpochDay: Long? = null,
        alarmSoundKey: String = "DEFAULT_ALARM",
        alarmSoundUri: String? = null,
        onSaved: () -> Unit
    ) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            viewModelScope.launch { _feedback.emit(ActionFeedback.Error("لطفاً عنوان فعالیت را وارد کنید.")) }
            return
        }
        viewModelScope.launch {
            try {
                val existing = activityId?.let { repository.getActivityById(it) }
                val effectiveReminderDay = reminderEpochDay ?: dateEpochDay
                val entity = ActivityTaskEntity(
                    id = activityId ?: 0L,
                    title = trimmed,
                    description = description.trim(),
                    categoryId = categoryId,
                    goalId = goalId,
                    dateEpochDay = dateEpochDay,
                    startTimeMinutes = startTimeMinutes,
                    durationMinutes = durationMinutes.coerceAtLeast(5),
                    priority = priority,
                    isCompleted = existing?.isCompleted ?: false,
                    isArchived = existing?.isArchived ?: false,
                    reminderEnabled = reminderEnabled,
                    reminderHour = reminderHour.coerceIn(0, 23),
                    reminderMinute = reminderMinute.coerceIn(0, 59),
                    reminderSecond = reminderSecond.coerceIn(0, 59),
                    reminderEpochDay = effectiveReminderDay,
                    alarmSoundKey = alarmSoundKey,
                    alarmSoundUri = alarmSoundUri,
                    createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                    completedAt = existing?.completedAt
                )
                val savedId = repository.saveActivity(entity)
                val savedEntity = entity.copy(id = savedId)
                val coordinator = alarmCoordinator
                val reminderActive = reminderEnabled && !savedEntity.isCompleted && !savedEntity.isArchived
                var exactScheduled = false
                var permStatus = inspectAlarmPermissions()
                if (coordinator != null) {
                    val outcome = coordinator.scheduleActivityReminder(savedEntity)
                    if (outcome != null) {
                        exactScheduled = outcome.usedExactAlarm
                        permStatus = outcome.permissionStatus
                    }
                } else {
                    val tag = "activity_$savedId"
                    if (reminderActive) {
                        val dispatch = reminderScheduler.scheduleOneTimeReminderWithStatus(
                            uniqueTag = tag,
                            notificationId = 30000 + savedId.toInt(),
                            title = trimmed,
                            message = "زمان انجام فعالیت «$trimmed» فرا رسیده است.",
                            epochDay = effectiveReminderDay,
                            hour = savedEntity.reminderHour,
                            minute = savedEntity.reminderMinute,
                            second = savedEntity.reminderSecond,
                            alarmSoundKey = alarmSoundKey,
                            alarmSoundUri = alarmSoundUri,
                            targetType = Tak1AlarmCoordinator.TARGET_ACTIVITY
                        )
                        exactScheduled = dispatch.usedExactAlarm
                        repository.replaceReminderForTarget(
                            ReminderEntity(
                                targetType = "ACTIVITY",
                                targetId = savedId,
                                title = trimmed,
                                message = "زمان انجام فعالیت «$trimmed» فرا رسیده است.",
                                hour = savedEntity.reminderHour,
                                minute = savedEntity.reminderMinute,
                                second = savedEntity.reminderSecond,
                                epochDay = effectiveReminderDay,
                                isRepeatingDaily = false,
                                workRequestUuid = dispatch.workToken,
                                alarmSoundKey = alarmSoundKey,
                                alarmSoundUri = alarmSoundUri
                            )
                        )
                    } else {
                        reminderScheduler.cancelReminder(tag)
                        repository.removeReminderForTarget("ACTIVITY", savedId)
                    }
                }
                reminderScheduler.sendRegistrationNotification(
                    itemType = "فعالیت",
                    title = trimmed,
                    details = "برای ${JalaliCalendar.formatEpochDayLabel(dateEpochDay, true)}"
                )
                emitReminderSaveFeedback(
                    savedMessage = "فعالیت در برنامه ثبت شد.",
                    reminderRequested = reminderActive,
                    exactScheduled = exactScheduled,
                    permissionStatus = permStatus
                )
                onSaved()
            } catch (e: Exception) {
                _feedback.emit(ActionFeedback.Error("خطا در ذخیره فعالیت."))
            }
        }
    }

    fun toggleActivityComplete(activity: ActivityTaskEntity) {
        viewModelScope.launch {
            val completing = !activity.isCompleted
            repository.toggleActivityComplete(activity)
            if (completing) {
                alarmCoordinator?.cancelForTarget(Tak1AlarmCoordinator.TARGET_ACTIVITY, activity.id) ?: run {
                    reminderScheduler.cancelReminder("activity_${activity.id}")
                    repository.removeReminderForTarget("ACTIVITY", activity.id)
                }
            } else if (activity.reminderEnabled && !activity.isArchived) {
                val restored = activity.copy(isCompleted = false)
                val outcome = alarmCoordinator?.scheduleActivityReminder(restored)
                val permStatus = outcome?.permissionStatus ?: inspectAlarmPermissions()
                val exactScheduled = outcome?.usedExactAlarm ?: reminderScheduler.scheduleOneTimeReminderWithStatus(
                    uniqueTag = "activity_${activity.id}",
                    notificationId = 30000 + activity.id.toInt(),
                    title = restored.title,
                    message = "زمان انجام فعالیت «${restored.title}» فرا رسیده است.",
                    epochDay = restored.reminderEpochDay ?: restored.dateEpochDay,
                    hour = restored.reminderHour,
                    minute = restored.reminderMinute,
                    second = restored.reminderSecond,
                    alarmSoundKey = restored.alarmSoundKey,
                    alarmSoundUri = restored.alarmSoundUri,
                    targetType = Tak1AlarmCoordinator.TARGET_ACTIVITY
                ).usedExactAlarm
                if (permStatus.hasCriticalIssue || !exactScheduled) {
                    emitReminderSaveFeedback(
                        savedMessage = "فعالیت دوباره فعال شد",
                        reminderRequested = true,
                        exactScheduled = exactScheduled,
                        permissionStatus = permStatus
                    )
                }
            }
        }
    }

    fun toggleActivityArchive(activity: ActivityTaskEntity) {
        viewModelScope.launch {
            val archiving = !activity.isArchived
            val updated = activity.copy(isArchived = archiving)
            repository.updateActivity(updated)
            val needsReminder = !archiving && updated.reminderEnabled && !updated.isCompleted
            var exactScheduled = false
            var permStatus = inspectAlarmPermissions()
            if (archiving) {
                alarmCoordinator?.cancelForTarget(Tak1AlarmCoordinator.TARGET_ACTIVITY, activity.id) ?: run {
                    reminderScheduler.cancelReminder("activity_${activity.id}")
                    repository.removeReminderForTarget("ACTIVITY", activity.id)
                }
            } else if (needsReminder) {
                val outcome = alarmCoordinator?.scheduleActivityReminder(updated)
                if (outcome != null) {
                    exactScheduled = outcome.usedExactAlarm
                    permStatus = outcome.permissionStatus
                } else {
                    exactScheduled = reminderScheduler.scheduleOneTimeReminderWithStatus(
                        uniqueTag = "activity_${activity.id}",
                        notificationId = 30000 + activity.id.toInt(),
                        title = updated.title,
                        message = "زمان انجام فعالیت «${updated.title}» فرا رسیده است.",
                        epochDay = updated.reminderEpochDay ?: updated.dateEpochDay,
                        hour = updated.reminderHour,
                        minute = updated.reminderMinute,
                        second = updated.reminderSecond,
                        alarmSoundKey = updated.alarmSoundKey,
                        alarmSoundUri = updated.alarmSoundUri,
                        targetType = Tak1AlarmCoordinator.TARGET_ACTIVITY
                    ).usedExactAlarm
                }
            }
            emitReminderSaveFeedback(
                savedMessage = if (archiving) "فعالیت بایگانی شد." else "فعالیت از بایگانی خارج شد.",
                reminderRequested = needsReminder,
                exactScheduled = exactScheduled,
                permissionStatus = permStatus
            )
        }
    }

    fun deleteActivity(activity: ActivityTaskEntity) {
        viewModelScope.launch {
            alarmCoordinator?.cancelForTarget(Tak1AlarmCoordinator.TARGET_ACTIVITY, activity.id) ?: run {
                reminderScheduler.cancelReminder("activity_${activity.id}")
                repository.removeReminderForTarget("ACTIVITY", activity.id)
            }
            repository.deleteActivity(activity)
            _feedback.emit(ActionFeedback.Success("فعالیت حذف شد."))
        }
    }

    // Routines
    fun saveRoutine(
        routineId: Long?,
        title: String,
        description: String,
        executionHour: Int,
        executionMinute: Int,
        reminderEnabled: Boolean,
        steps: List<Pair<String, Int>>,
        executionSecond: Int = 0,
        alarmSoundKey: String = "DEFAULT_ALARM",
        alarmSoundUri: String? = null,
        onSaved: () -> Unit
    ) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            viewModelScope.launch { _feedback.emit(ActionFeedback.Error("نام روتین نمی‌تواند خالی باشد.")) }
            return
        }
        viewModelScope.launch {
            val existing = routineId?.let { repository.getRoutineById(it) }
            val entity = RoutineEntity(
                id = routineId ?: 0L,
                title = trimmed,
                description = description.trim(),
                executionHour = executionHour.coerceIn(0, 23),
                executionMinute = executionMinute.coerceIn(0, 59),
                executionSecond = executionSecond.coerceIn(0, 59),
                isActive = existing?.isActive ?: true,
                reminderEnabled = reminderEnabled,
                alarmSoundKey = alarmSoundKey,
                alarmSoundUri = alarmSoundUri,
                lastCompletedEpochDay = existing?.lastCompletedEpochDay,
                completionCount = existing?.completionCount ?: 0,
                createdAt = existing?.createdAt ?: System.currentTimeMillis()
            )
            val savedId = repository.saveRoutine(entity)
            if (routineId == null) {
                steps.filter { it.first.isNotBlank() }.forEachIndexed { idx, (stepTitle, mins) ->
                    repository.addRoutineStep(
                        RoutineStepEntity(
                            routineId = savedId,
                            title = stepTitle.trim(),
                            durationMinutes = mins.coerceAtLeast(1),
                            orderIndex = idx
                        )
                    )
                }
            }
            val savedEntity = entity.copy(id = savedId)
            val coordinator = alarmCoordinator
            val reminderActive = reminderEnabled && savedEntity.isActive
            var exactScheduled = false
            var permStatus = inspectAlarmPermissions()
            if (coordinator != null) {
                val outcome = coordinator.scheduleRoutineReminder(savedEntity)
                if (outcome != null) {
                    exactScheduled = outcome.usedExactAlarm
                    permStatus = outcome.permissionStatus
                }
            } else {
                val tag = "routine_$savedId"
                if (reminderActive) {
                    val dispatch = reminderScheduler.scheduleDailyReminderWithStatus(
                        uniqueTag = tag,
                        notificationId = 40000 + savedId.toInt(),
                        title = trimmed,
                        message = "زمان اجرای روتین «$trimmed» فرا رسیده است.",
                        hour = savedEntity.executionHour,
                        minute = savedEntity.executionMinute,
                        second = savedEntity.executionSecond,
                        alarmSoundKey = alarmSoundKey,
                        alarmSoundUri = alarmSoundUri,
                        targetType = Tak1AlarmCoordinator.TARGET_ROUTINE
                    )
                    exactScheduled = dispatch.usedExactAlarm
                    repository.replaceReminderForTarget(
                        ReminderEntity(
                            targetType = "ROUTINE",
                            targetId = savedId,
                            title = trimmed,
                            message = "زمان اجرای روتین «$trimmed» فرا رسیده است.",
                            hour = savedEntity.executionHour,
                            minute = savedEntity.executionMinute,
                            second = savedEntity.executionSecond,
                            epochDay = JalaliCalendar.todayEpochDay(),
                            isRepeatingDaily = true,
                            workRequestUuid = dispatch.workToken,
                            alarmSoundKey = alarmSoundKey,
                            alarmSoundUri = alarmSoundUri
                        )
                    )
                } else {
                    reminderScheduler.cancelReminder(tag)
                    repository.removeReminderForTarget("ROUTINE", savedId)
                }
            }
            reminderScheduler.sendRegistrationNotification(
                itemType = "روتین",
                title = trimmed,
                details = "روتین روزانه با موفقیت ثبت شد."
            )
            emitReminderSaveFeedback(
                savedMessage = "روتین در برنامه ذخیره شد.",
                reminderRequested = reminderActive,
                exactScheduled = exactScheduled,
                permissionStatus = permStatus
            )
            onSaved()
        }
    }

    fun addStepToRoutine(routineId: Long, stepTitle: String, durationMinutes: Int, orderIndex: Int) {
        if (stepTitle.isBlank()) return
        viewModelScope.launch {
            repository.addRoutineStep(
                RoutineStepEntity(
                    routineId = routineId,
                    title = stepTitle.trim(),
                    durationMinutes = durationMinutes.coerceAtLeast(1),
                    orderIndex = orderIndex
                )
            )
        }
    }

    fun deleteRoutineStep(stepId: Long) {
        viewModelScope.launch {
            repository.deleteRoutineStep(stepId)
        }
    }

    fun toggleRoutineStepToday(step: RoutineStepEntity) {
        viewModelScope.launch {
            repository.toggleRoutineStepToday(step, JalaliCalendar.todayEpochDay())
        }
    }

    fun deleteRoutine(routineId: Long) {
        viewModelScope.launch {
            alarmCoordinator?.cancelForTarget(Tak1AlarmCoordinator.TARGET_ROUTINE, routineId) ?: run {
                reminderScheduler.cancelReminder("routine_$routineId")
                repository.removeReminderForTarget("ROUTINE", routineId)
            }
            repository.deleteRoutine(routineId)
            _feedback.emit(ActionFeedback.Success("روتین حذف شد."))
        }
    }

    // Smart Assistant with 10-Component Plan Melan Architecture & Idempotency
    fun sendAssistantMessage(input: String, explicitClientMessageId: String? = null) {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return
        if (_isAssistantThinking.value || assistantSendJob?.isActive == true) return
        val clientMessageId = explicitClientMessageId ?: UUID.randomUUID().toString()
        assistantSendJob = viewModelScope.launch {
            if (activationRepository != null && !activationRepository.currentActivationSnapshot().isActivated) {
                _assistantError.value = "برای استفاده از هوش مصنوعی TAK1، ابتدا اشتراک خود را فعال کنید."
                return@launch
            }
            _isAssistantThinking.value = true
            _assistantError.value = null
            _lastFailedInput.value = null
            _lastFailedClientMessageId.value = null
            try {
                val prefs = uiState.value.preferences
                val userName = prefs.userName.takeIf { it.isNotBlank() }
                val personality = AssistantPersonality.fromKey(prefs.assistantPersonalityKey)
                val reply = if (conversationManager != null) {
                    conversationManager.sendMessage(
                        conversationId = _activeSessionId.value,
                        userMessage = trimmed,
                        userName = userName,
                        personality = personality,
                        clientMessageId = clientMessageId,
                        allowOfflineTools = false
                    )
                } else {
                    conversationEngine.processMessage(
                        userMessage = trimmed,
                        userName = userName,
                        sessionId = _activeSessionId.value,
                        personality = personality,
                        idempotencyKey = clientMessageId
                    )
                }
                if (reply.isError) {
                    _assistantError.value = reply.text
                    _lastFailedInput.value = trimmed
                    _lastFailedClientMessageId.value = clientMessageId
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _assistantError.value = "خطا در برقراری ارتباط با دستیار: ${e.localizedMessage ?: "نامشخص"}"
                _lastFailedInput.value = trimmed
                _lastFailedClientMessageId.value = clientMessageId
            } finally {
                _isAssistantThinking.value = false
            }
        }
    }

    fun retryLastAssistantMessage() {
        val last = _lastFailedInput.value ?: return
        val key = _lastFailedClientMessageId.value
        _assistantError.value = null
        conversationManager?.refreshAvailability()
        sendAssistantMessage(last, explicitClientMessageId = key)
    }

    fun dismissAssistantError() {
        _assistantError.value = null
    }

    fun refreshAiAvailability() {
        availabilityProvider.refresh()
        conversationManager?.refreshAvailability()
    }

    fun confirmAssistantAction(messageId: Long, approved: Boolean) {
        viewModelScope.launch {
            _isAssistantThinking.value = true
            try {
                if (conversationManager != null) {
                    conversationManager.resolvePendingConfirmation(
                        conversationId = _activeSessionId.value,
                        messageId = messageId,
                        approved = approved,
                        recordUserReply = true
                    )
                } else {
                    conversationEngine.resolvePendingConfirmation(
                        messageId = messageId,
                        approved = approved,
                        sessionId = _activeSessionId.value,
                        recordUserReply = true
                    )
                }
            } finally {
                _isAssistantThinking.value = false
            }
        }
    }

    // Interactive Morning, Evening & Weekly Reviews
    fun submitMorningCheckpoint(
        availableMinutes: Int,
        energy: ReviewEnergyLevel,
        obstacle: ReviewObstacle?,
        note: String
    ) {
        viewModelScope.launch {
            if (activationRepository != null && !activationRepository.currentActivationSnapshot().isActivated) {
                _feedback.emit(ActionFeedback.Error("برای استفاده از هوش مصنوعی، ابتدا اشتراک TAK1 را فعال کنید."))
                return@launch
            }
            _isAssistantThinking.value = true
            try {
                val params = JSONObject().apply {
                    put("availableMinutes", availableMinutes.coerceIn(30, 720))
                    put("energyLevel", energy.key)
                    if (obstacle != null) put("mainObstacle", obstacle.key)
                    if (note.isNotBlank()) put("note", note.trim())
                }
                val res = conversationEngine.dailyReviewEngine.runMorningCheckpoint(
                    params = params,
                    userMessage = "مرور صبحگاهی",
                    idempotencyKey = "morning_${JalaliCalendar.todayEpochDay()}_${availableMinutes}_${energy.key}"
                )
                val styled = conversationEngine.responseGenerator.applyDeterministicPersonalityTone(
                    coreSummary = res.summaryText,
                    personality = assistantUiState.value.selectedPersonality,
                    hasPendingConfirmation = res.pendingConfirmationType != null
                )
                conversationEngine.memoryManager.saveAssistantTurn(
                    sessionId = _activeSessionId.value,
                    userMessage = "ثبت چک‌پوینت صبحگاهی (${energy.persianLabel})",
                    answer = styled,
                    actionTag = res.takeIf { it.executed }?.actionTag,
                    pendingActionType = res.pendingConfirmationType,
                    pendingActionPayload = res.pendingConfirmationPayload,
                    pendingActionStatus = if (res.pendingConfirmationType != null) "PENDING" else null
                )
                _feedback.emit(ActionFeedback.Success("چک‌پوینت صبحگاهی ذخیره شد."))
            } finally {
                _isAssistantThinking.value = false
            }
        }
    }

    fun submitEveningReview(
        energy: ReviewEnergyLevel,
        obstacle: ReviewObstacle,
        note: String
    ) {
        viewModelScope.launch {
            if (activationRepository != null && !activationRepository.currentActivationSnapshot().isActivated) {
                _feedback.emit(ActionFeedback.Error("برای استفاده از هوش مصنوعی، ابتدا اشتراک TAK1 را فعال کنید."))
                return@launch
            }
            _isAssistantThinking.value = true
            try {
                val today = JalaliCalendar.todayEpochDay()
                val res = conversationEngine.dailyReviewEngine.submitEveningReview(
                    energyLevel = energy,
                    mainObstacle = obstacle,
                    note = note,
                    epochDay = today,
                    idempotencyKey = "evening_${today}_${energy.key}_${obstacle.key}_${note.hashCode()}"
                )
                val styled = conversationEngine.responseGenerator.applyDeterministicPersonalityTone(
                    coreSummary = res.summaryText,
                    personality = assistantUiState.value.selectedPersonality,
                    hasPendingConfirmation = res.pendingConfirmationType != null
                )
                conversationEngine.memoryManager.saveAssistantTurn(
                    sessionId = _activeSessionId.value,
                    userMessage = "ثبت مرور پایان روز (انرژی: ${energy.persianLabel}، مانع: ${obstacle.persianLabel})",
                    answer = styled,
                    actionTag = res.takeIf { it.executed }?.actionTag,
                    pendingActionType = res.pendingConfirmationType,
                    pendingActionPayload = res.pendingConfirmationPayload,
                    pendingActionStatus = if (res.pendingConfirmationType != null) "PENDING" else null
                )
                _feedback.emit(ActionFeedback.Success("مرور پایان روز ثبت شد."))
            } finally {
                _isAssistantThinking.value = false
            }
        }
    }

    fun generateWeeklyReview() {
        viewModelScope.launch {
            if (activationRepository != null && !activationRepository.currentActivationSnapshot().isActivated) {
                _feedback.emit(ActionFeedback.Error("برای استفاده از هوش مصنوعی، ابتدا اشتراک TAK1 را فعال کنید."))
                return@launch
            }
            _isAssistantThinking.value = true
            try {
                val res = conversationEngine.weeklyReviewEngine.generateWeeklyReview(
                    idempotencyKey = "weekly_${JalaliCalendar.todayEpochDay()}_${System.currentTimeMillis() / 5000L}"
                )
                val styled = conversationEngine.responseGenerator.applyDeterministicPersonalityTone(
                    coreSummary = res.summaryText,
                    personality = assistantUiState.value.selectedPersonality,
                    hasPendingConfirmation = res.pendingConfirmationType != null
                )
                conversationEngine.memoryManager.saveAssistantTurn(
                    sessionId = _activeSessionId.value,
                    userMessage = "مرور جامع هفتگی و برنامه هفته آینده",
                    answer = styled,
                    actionTag = res.takeIf { it.executed }?.actionTag,
                    pendingActionType = res.pendingConfirmationType,
                    pendingActionPayload = res.pendingConfirmationPayload,
                    pendingActionStatus = if (res.pendingConfirmationType != null) "PENDING" else null
                )
                _feedback.emit(ActionFeedback.Success("گزارش هفتگی تحلیل و ثبت شد."))
            } finally {
                _isAssistantThinking.value = false
            }
        }
    }

    fun startNewAssistantSession() {
        cancelAssistantGeneration()
        viewModelScope.launch {
            val newId = conversationManager?.createConversation("گفتگوی جدید")
                ?: conversationEngine.memoryManager.createNewSession("گفتگوی جدید")
            _activeSessionId.value = newId
            _currentPageNumber.value = 0
            _assistantError.value = null
            _lastFailedInput.value = null
            _lastFailedClientMessageId.value = null
        }
    }

    fun selectAssistantSession(sessionId: Long) {
        cancelAssistantGeneration()
        viewModelScope.launch {
            conversationManager?.continueConversation(sessionId)
            _activeSessionId.value = sessionId
            _currentPageNumber.value = 0
            _assistantError.value = null
            _lastFailedInput.value = null
            _lastFailedClientMessageId.value = null
        }
    }

    fun renameAssistantSession(sessionId: Long, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            val renamed = conversationManager?.renameConversation(sessionId, clean)
                ?: conversationEngine.memoryManager.renameSession(sessionId, clean)
            if (renamed) {
                _feedback.emit(ActionFeedback.Success("عنوان گفتگو تغییر کرد."))
            }
        }
    }

    fun deleteAssistantSession(sessionId: Long) {
        viewModelScope.launch {
            if (conversationManager != null) {
                conversationManager.deleteConversation(sessionId)
            } else {
                conversationEngine.memoryManager.deleteSession(sessionId)
            }
            val remaining = conversationManager?.listConversations() ?: repository.getConversationSessionsOnce()
            if (remaining.isEmpty()) {
                _activeSessionId.value = conversationManager?.ensureDefaultConversation()
                    ?: repository.ensureDefaultSession()
            } else if (_activeSessionId.value == sessionId) {
                _activeSessionId.value = remaining.first().id
            }
            _currentPageNumber.value = 0
        }
    }

    fun loadOlderAssistantMessages() {
        val nextPage = _currentPageNumber.value + 1
        viewModelScope.launch {
            _isFetchingHistory.value = true
            try {
                if (conversationManager != null) {
                    conversationManager.loadHistoryPage(
                        conversationId = _activeSessionId.value,
                        pageNumber = nextPage,
                        pageSize = pageSize
                    )
                }
                _currentPageNumber.value = nextPage
            } finally {
                _isFetchingHistory.value = false
            }
        }
    }

    fun searchMemories(query: String) {
        viewModelScope.launch {
            if (query.isBlank()) {
                _memorySearchResults.value = emptyList()
            } else {
                _memorySearchResults.value = conversationEngine.memoryManager.searchAllMemoryLevels(
                    query = query,
                    sessionId = _activeSessionId.value
                )
            }
        }
    }

    fun saveUserMemory(level: String, content: String) {
        val trimmed = content.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            if (conversationEngine.memoryManager.containsSensitivePersonalData(trimmed)) {
                _feedback.emit(ActionFeedback.Error("اطلاعات حساس بانکی یا رمز عبور قابل ذخیره در حافظه نیست."))
                return@launch
            }
            conversationEngine.memoryManager.saveMemoryWithConsent(level, trimmed, consentGranted = true)
            _feedback.emit(ActionFeedback.Success("مورد در حافظه دستیار ذخیره شد."))
        }
    }

    fun updateUserMemory(memory: UserMemoryEntity) {
        if (memory.content.isBlank()) return
        viewModelScope.launch {
            if (conversationEngine.memoryManager.containsSensitivePersonalData(memory.content)) {
                _feedback.emit(ActionFeedback.Error("اطلاعات حساس قابل ذخیره نیست."))
                return@launch
            }
            conversationEngine.memoryManager.updateMemory(memory)
            _feedback.emit(ActionFeedback.Success("حافظه ویرایش شد."))
        }
    }

    fun deleteUserMemory(id: Long) {
        viewModelScope.launch {
            conversationEngine.memoryManager.deleteMemory(id)
            _feedback.emit(ActionFeedback.Success("مورد از حافظه حذف شد."))
        }
    }

    fun clearAssistantHistory() {
        startNewAssistantSession()
    }

    fun clearAllLocalData() {
        viewModelScope.launch {
            repository.clearAllLocalData()
            _activeSessionId.value = conversationManager?.ensureDefaultConversation()
                ?: repository.ensureDefaultSession()
            _currentPageNumber.value = 0
            _memorySearchResults.value = emptyList()
            _feedback.emit(ActionFeedback.Success("تمامی داده‌های محلی پاکسازی شدند."))
        }
    }

    fun saveAiConfiguration(
        providerId: String,
        modelName: String,
        fallbackProviderId: String,
        fallbackModelName: String,
        backendProxyUrl: String,
        openAiCompatBaseUrl: String,
        runtimeSessionToken: String
    ) {
        viewModelScope.launch {
            val cleanToken = runtimeSessionToken.trim()
            _runtimeSessionToken.value = cleanToken
            onSessionTokenChanged?.invoke(cleanToken)
            preferencesRepository.setAiConfiguration(
                providerId = providerId,
                modelName = modelName,
                fallbackProviderId = fallbackProviderId,
                fallbackModelName = fallbackModelName,
                backendProxyUrl = backendProxyUrl,
                openAiCompatBaseUrl = openAiCompatBaseUrl
            )
            refreshAiAvailability()
            _feedback.emit(ActionFeedback.Success("تنظیمات ارائه‌دهنده و مدل هوش مصنوعی ذخیره شد (بدون ذخیره کلید محرمانه در دستگاه)."))
        }
    }

    fun testAiConnection(
        providerId: String,
        modelName: String,
        backendProxyUrl: String,
        openAiCompatBaseUrl: String,
        runtimeSessionToken: String
    ) {
        viewModelScope.launch {
            _isTestingApi.value = true
            _apiTestResult.value = null
            try {
                val effectiveBackend = backendProxyUrl.trim().ifBlank { defaultBackendUrl }
                val provider = com.example.domain.assistant.AiProviderFactory.buildProvider(
                    providerId = providerId,
                    modelNameOverride = modelName,
                    backendProxyUrl = effectiveBackend,
                    openAiCompatBaseUrl = openAiCompatBaseUrl,
                    sessionAuthToken = runtimeSessionToken.trim(),
                    gatewayClient = aiGatewayClient
                )
                val res = provider.testConnection()
                _apiTestResult.value = res
                if (res.isSuccess) {
                    _feedback.emit(ActionFeedback.Success("تست اتصال به ${provider.providerName} موفق بود!"))
                } else {
                    _feedback.emit(ActionFeedback.Error(res.message))
                }
            } catch (e: Exception) {
                val safeMsg = com.example.domain.assistant.SecretRedactor.redact(e.localizedMessage)
                val errResult = com.example.domain.assistant.ConnectionTestResult(
                    isSuccess = false,
                    statusCode = -1,
                    latencyMs = 0L,
                    message = "خطا در تست اتصال: $safeMsg",
                    modelUsed = modelName,
                    providerUsed = providerId
                )
                _apiTestResult.value = errResult
                _feedback.emit(ActionFeedback.Error(errResult.message))
            } finally {
                _isTestingApi.value = false
            }
        }
    }

    fun cancelAssistantGeneration() {
        assistantSendJob?.cancel()
        assistantSendJob = null
        conversationManager?.cancelGeneration()
        conversationManager?.clearUiTransientState()
        localLLMEngine?.cancelActiveGeneration()
        _isAssistantThinking.value = false
    }

    fun refreshOfflineModelState() {
        val mgr = modelDownloadManager ?: return
        val hasNet = networkMonitor?.refresh() ?: true
        val current = mgr.refreshStateSnapshot()
        if (current.status == OfflineAiSetupStatus.NOT_DOWNLOADED) {
            mgr.markReadyToDownload(hasNetwork = hasNet)
        }
        refreshAiAvailability()
    }

    fun startModelDownload(
        optionalToken: String? = null,
        backendMode: EngineBackendMode = EngineBackendMode.CPU_SAFE
    ) {
        val mgr = modelDownloadManager ?: return
        viewModelScope.launch {
            val snapshot = mgr.startOrResumeDownload(
                optionalBearerToken = optionalToken,
                backendMode = backendMode
            )
            refreshAiAvailability()
            when (snapshot.status) {
                OfflineAiSetupStatus.READY ->
                    _feedback.emit(ActionFeedback.Success("مدل آفلاین Gemma 4 E2B-it نصب و آماده اجرا شد."))
                OfflineAiSetupStatus.FAILED ->
                    _feedback.emit(ActionFeedback.Error(snapshot.statusMessage))
                else -> Unit
            }
        }
    }

    fun pauseModelDownload() {
        modelDownloadManager?.pauseDownload()
    }

    fun cancelModelDownload() {
        modelDownloadManager?.cancelDownload()
        refreshAiAvailability()
    }

    fun deleteDownloadedModel() {
        val mgr = modelDownloadManager ?: return
        viewModelScope.launch {
            mgr.deleteDownloadedModel()
            refreshAiAvailability()
            _feedback.emit(ActionFeedback.Success("فایل مدل آفلاین از حافظه برنامه حذف شد."))
        }
    }

    fun prepareLocalModel(backendMode: EngineBackendMode = EngineBackendMode.CPU_SAFE) {
        val mgr = modelDownloadManager ?: return
        viewModelScope.launch {
            val res = mgr.prepareLocalEngine(backendMode)
            refreshAiAvailability()
            if (res.status == OfflineAiSetupStatus.READY) {
                _feedback.emit(ActionFeedback.Success(res.statusMessage))
            } else {
                _feedback.emit(ActionFeedback.Error(res.statusMessage))
            }
        }
    }

    // Customer Support Chat Actions
    fun setSupportScreenVisible(visible: Boolean) {
        _isSupportScreenVisible.value = visible
        if (visible) {
            viewModelScope.launch {
                val activeId = _activeSupportConversationId.value ?: return@launch
                val conv = repository.getSupportConversationByIdOnce(activeId) ?: return@launch
                val remoteId = conv.remoteConversationId ?: conv.backendTicketId
                if (!remoteId.isNullOrBlank()) {
                    supabaseRealtimeClient?.connect(remoteId, supportGateway.currentRealtimeJwt())
                    markConversationRepliesRead(activeId, remoteId)
                    refreshSupportReplies()
                }
            }
        }
    }

    private suspend fun getSupportIdentity(): SupportCustomerIdentity {
        val (customerId, secret) = preferencesRepository.getOrCreateSupportIdentity()
        return SupportCustomerIdentity(customerId = customerId, customerSecret = secret)
    }

    private suspend fun syncSupportSessionFromServer(activeRemoteId: String?) {
        val identity = getSupportIdentity()
        when (val res = supportGateway.refreshCustomerSession(identity, activeRemoteId)) {
            is SupportSessionRefreshOutcome.Success -> {
                _supportBackendStatus.value = SupportBackendStatus.CONNECTED
                res.conversations.forEach { remoteConv ->
                    repository.upsertRemoteSupportConversation(
                        remoteId = remoteConv.remoteId,
                        customerId = remoteConv.customerId,
                        fullName = remoteConv.fullName,
                        contactPhone = remoteConv.contactPhone,
                        initialProblem = remoteConv.initialProblem,
                        status = remoteConv.status,
                        createdAt = remoteConv.createdAt,
                        updatedAt = remoteConv.updatedAt,
                        closedAt = remoteConv.closedAt
                    )
                }
                if (res.messages.isNotEmpty()) {
                    val targetConv = activeRemoteId?.let { repository.getSupportConversationByRemoteIdOnce(it) }
                    if (targetConv != null) {
                        ingestSyncedMessages(targetConv.id, res.messages, notifyOnAdminReply = false)
                    }
                }
                val connectRemoteId = activeRemoteId ?: res.conversations.firstOrNull()?.remoteId
                if (!connectRemoteId.isNullOrBlank()) {
                    supabaseRealtimeClient?.connect(
                        connectRemoteId,
                        res.realtimeJwt ?: supportGateway.currentRealtimeJwt()
                    )
                }
            }

            is SupportSessionRefreshOutcome.NotConfigured -> {
                _supportBackendStatus.value = SupportBackendStatus.NO_BACKEND_CONFIGURED
            }

            is SupportSessionRefreshOutcome.Failure -> {
                // Preserve local history cleanly without disrupting offline UX
            }
        }
    }

    private suspend fun handleSupportRealtimeEvent(event: SupportRealtimeEvent) {
        when (event) {
            is SupportRealtimeEvent.MessageUpserted -> {
                val remoteMsg = event.message
                val conv = repository.getSupportConversationByRemoteIdOnce(remoteMsg.conversationId) ?: return
                val delivery = when {
                    remoteMsg.readAt != null -> SupportDeliveryStatus.READ.code
                    remoteMsg.deliveredAt != null -> SupportDeliveryStatus.DELIVERED.code
                    else -> SupportDeliveryStatus.SENT.code
                }
                val insertedRowId = repository.addSupportMessage(
                    conversationId = conv.id,
                    text = remoteMsg.text,
                    isFromUser = remoteMsg.senderType == "customer",
                    deliveryStatus = delivery,
                    clientMessageId = remoteMsg.clientMessageId,
                    remoteMessageId = remoteMsg.remoteMessageId,
                    timestamp = remoteMsg.timestamp,
                    deliveredAt = remoteMsg.deliveredAt,
                    readAt = remoteMsg.readAt
                )
                if (insertedRowId != null && remoteMsg.senderType == "admin") {
                    if (_isSupportScreenVisible.value && _activeSupportConversationId.value == conv.id) {
                        markConversationRepliesRead(conv.id, remoteMsg.conversationId)
                    } else {
                        maybeNotifyAdminSupportReply(conv.id, remoteMsg.text)
                    }
                }
            }

            is SupportRealtimeEvent.ConversationUpdated -> {
                val conv = repository.getSupportConversationByRemoteIdOnce(event.remoteId) ?: return
                repository.updateSupportConversationBackendMetadata(
                    conversationId = conv.id,
                    status = event.status,
                    ticketId = event.remoteId,
                    remoteId = event.remoteId,
                    closedAt = event.closedAt,
                    updatedAt = event.updatedAt
                )
            }
        }
    }

    private suspend fun ingestSyncedMessages(
        localConversationId: Long,
        remoteMessages: List<com.example.domain.support.SupportRemoteMessage>,
        notifyOnAdminReply: Boolean
    ) {
        var hasNewAdminReply = false
        var latestAdminText = ""
        remoteMessages.forEach { msg ->
            val delivery = when {
                msg.readAt != null -> SupportDeliveryStatus.READ.code
                msg.deliveredAt != null -> SupportDeliveryStatus.DELIVERED.code
                else -> SupportDeliveryStatus.SENT.code
            }
            val inserted = repository.addSupportMessage(
                conversationId = localConversationId,
                text = msg.text,
                isFromUser = msg.senderType == "customer",
                deliveryStatus = delivery,
                clientMessageId = msg.clientMessageId,
                remoteMessageId = msg.remoteMessageId,
                timestamp = msg.timestamp,
                deliveredAt = msg.deliveredAt,
                readAt = msg.readAt
            )
            if (inserted != null && msg.senderType == "admin") {
                hasNewAdminReply = true
                latestAdminText = msg.text
            }
        }
        if (hasNewAdminReply && notifyOnAdminReply) {
            if (_isSupportScreenVisible.value && _activeSupportConversationId.value == localConversationId) {
                val conv = repository.getSupportConversationByIdOnce(localConversationId)
                val remoteId = conv?.remoteConversationId ?: conv?.backendTicketId
                if (!remoteId.isNullOrBlank()) {
                    markConversationRepliesRead(localConversationId, remoteId)
                }
            } else {
                maybeNotifyAdminSupportReply(localConversationId, latestAdminText)
            }
        }
    }

    private suspend fun markConversationRepliesRead(localConversationId: Long, remoteId: String) {
        repository.markSupportAdminRepliesReadLocally(localConversationId)
        val identity = getSupportIdentity()
        supportGateway.markRepliesAsRead(remoteId, identity)
    }

    private fun maybeNotifyAdminSupportReply(conversationId: Long, messageText: String) {
        val ctx = appContext ?: return
        val preview = messageText.trim().take(120)
        if (preview.isEmpty()) return
        NotificationHelper.showReminderNotification(
            context = ctx,
            notificationId = 91000 + (conversationId % 1000).toInt(),
            title = "پاسخ جدید پشتیبانی همراه تک۱",
            body = preview
        )
    }

    fun startSupportConversation(
        fullName: String,
        contactPhone: String,
        shortProblem: String
    ) {
        if (_isSupportSubmitting.value) return
        val validation = SupportInputValidator.validateStartForm(
            fullName = fullName,
            contactPhone = contactPhone,
            shortProblem = shortProblem
        )
        if (!validation.isValid) {
            _supportErrorMessage.value = validation.nameError
                ?: validation.phoneError
                ?: validation.problemError
                ?: "لطفاً اطلاعات فرم پشتیبانی را به‌درستی وارد کنید."
            return
        }

        viewModelScope.launch {
            _isSupportSubmitting.value = true
            _supportErrorMessage.value = null
            try {
                val identity = getSupportIdentity()
                val clientMsgId = UUID.randomUUID().toString()
                val creationKey = UUID.randomUUID().toString()
                val currentStatus = supportGateway.inspectBackendStatus()
                _supportBackendStatus.value = currentStatus
                val initialDelivery = if (currentStatus == SupportBackendStatus.CONNECTED) {
                    SupportDeliveryStatus.PENDING_DELIVERY.code
                } else {
                    SupportDeliveryStatus.LOCAL_SAVED.code
                }

                val (conversationId, messageId) = repository.createSupportConversationWithInitialMessage(
                    fullName = validation.normalizedName,
                    contactPhone = validation.normalizedPhone,
                    initialProblem = validation.normalizedProblem,
                    initialDeliveryStatus = initialDelivery,
                    clientMessageId = clientMsgId,
                    customerId = identity.customerId,
                    clientCreationKey = creationKey
                )
                _activeSupportConversationId.value = conversationId
                _supportScreenMode.value = SupportScreenMode.CHAT

                when (
                    val outcome = supportGateway.createConversationAndSend(
                        fullName = validation.normalizedName,
                        contactPhone = validation.normalizedPhone,
                        initialMessage = validation.normalizedProblem,
                        clientMessageId = clientMsgId,
                        identity = identity,
                        clientCreationKey = creationKey
                    )
                ) {
                    is SupportSendOutcome.Delivered -> {
                        val finalDelivery = when {
                            outcome.readAt != null -> SupportDeliveryStatus.READ.code
                            outcome.deliveredAt != null -> SupportDeliveryStatus.DELIVERED.code
                            else -> SupportDeliveryStatus.SENT.code
                        }
                        repository.updateSupportMessageDelivery(
                            messageId = messageId,
                            deliveryStatus = finalDelivery,
                            errorMessage = null,
                            remoteMessageId = outcome.remoteMessageId,
                            deliveredAt = outcome.deliveredAt,
                            readAt = outcome.readAt
                        )
                        val remoteId = outcome.remoteTicketId
                        repository.updateSupportConversationBackendMetadata(
                            conversationId = conversationId,
                            status = outcome.conversationStatus ?: "new",
                            ticketId = remoteId,
                            remoteId = remoteId
                        )
                        _supportBackendStatus.value = SupportBackendStatus.CONNECTED
                        if (!remoteId.isNullOrBlank()) {
                            supabaseRealtimeClient?.connect(
                                remoteId,
                                outcome.realtimeJwt ?: supportGateway.currentRealtimeJwt()
                            )
                        }
                    }

                    is SupportSendOutcome.BackendNotConfigured -> {
                        repository.updateSupportMessageDelivery(
                            messageId = messageId,
                            deliveryStatus = SupportDeliveryStatus.LOCAL_SAVED.code,
                            errorMessage = null
                        )
                        repository.updateSupportConversationBackendMetadata(
                            conversationId = conversationId,
                            status = "LOCAL_ONLY",
                            ticketId = null,
                            remoteId = null
                        )
                        _supportBackendStatus.value = SupportBackendStatus.NO_BACKEND_CONFIGURED
                    }

                    is SupportSendOutcome.ConversationClosed -> {
                        repository.updateSupportConversationBackendMetadata(
                            conversationId = conversationId,
                            status = SupportConversationStatus.CLOSED.code,
                            ticketId = null,
                            closedAt = System.currentTimeMillis()
                        )
                        _supportErrorMessage.value = outcome.infoMessage
                    }

                    is SupportSendOutcome.Failure -> {
                        repository.updateSupportMessageDelivery(
                            messageId = messageId,
                            deliveryStatus = SupportDeliveryStatus.FAILED.code,
                            errorMessage = outcome.errorMessage
                        )
                        _supportBackendStatus.value = SupportBackendStatus.UNAVAILABLE
                        _supportErrorMessage.value = outcome.errorMessage
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _supportErrorMessage.value = "خطا در ثبت گفتگوی پشتیبانی: ${e.localizedMessage ?: "نامشخص"}"
            } finally {
                _isSupportSubmitting.value = false
            }
        }
    }

    fun sendSupportMessage(
        rawText: String,
        explicitClientMessageId: String? = null
    ) {
        val conversationId = _activeSupportConversationId.value ?: return
        val cleanText = rawText.trim()
        if (cleanText.isEmpty() || _isSupportSubmitting.value) return
        if (cleanText.length > SupportInputValidator.MAX_CHAT_MESSAGE_LENGTH) {
            _supportErrorMessage.value =
                "حداکثر طول هر پیام ${SupportInputValidator.MAX_CHAT_MESSAGE_LENGTH} کاراکتر است."
            return
        }

        viewModelScope.launch {
            val conv = repository.getSupportConversationByIdOnce(conversationId) ?: return@launch
            if (SupportConversationStatus.fromCode(conv.status).isClosed) {
                _supportErrorMessage.value = "این گفتگو بسته شده است و امکان ارسال پیام جدید وجود ندارد."
                return@launch
            }

            _isSupportSubmitting.value = true
            _supportErrorMessage.value = null
            try {
                val identity = getSupportIdentity()
                val clientMsgId = explicitClientMessageId ?: UUID.randomUUID().toString()
                val currentStatus = supportGateway.inspectBackendStatus()
                _supportBackendStatus.value = currentStatus
                val initialDelivery = if (currentStatus == SupportBackendStatus.CONNECTED) {
                    SupportDeliveryStatus.PENDING_DELIVERY.code
                } else {
                    SupportDeliveryStatus.LOCAL_SAVED.code
                }

                val messageId = repository.addSupportMessage(
                    conversationId = conversationId,
                    text = cleanText,
                    isFromUser = true,
                    deliveryStatus = initialDelivery,
                    clientMessageId = clientMsgId
                ) ?: return@launch

                val remoteId = conv.remoteConversationId ?: conv.backendTicketId
                when (
                    val outcome = supportGateway.sendFollowUpMessage(
                        remoteTicketId = remoteId,
                        messageText = cleanText,
                        clientMessageId = clientMsgId,
                        identity = identity
                    )
                ) {
                    is SupportSendOutcome.Delivered -> {
                        val finalDelivery = when {
                            outcome.readAt != null -> SupportDeliveryStatus.READ.code
                            outcome.deliveredAt != null -> SupportDeliveryStatus.DELIVERED.code
                            else -> SupportDeliveryStatus.SENT.code
                        }
                        repository.updateSupportMessageDelivery(
                            messageId = messageId,
                            deliveryStatus = finalDelivery,
                            errorMessage = null,
                            remoteMessageId = outcome.remoteMessageId,
                            deliveredAt = outcome.deliveredAt,
                            readAt = outcome.readAt
                        )
                        val resolvedRemote = outcome.remoteTicketId ?: remoteId
                        repository.updateSupportConversationBackendMetadata(
                            conversationId = conversationId,
                            status = outcome.conversationStatus ?: conv.status.takeIf { it != "LOCAL_ONLY" } ?: "new",
                            ticketId = resolvedRemote,
                            remoteId = resolvedRemote
                        )
                        _supportBackendStatus.value = SupportBackendStatus.CONNECTED
                        if (!resolvedRemote.isNullOrBlank()) {
                            supabaseRealtimeClient?.connect(
                                resolvedRemote,
                                outcome.realtimeJwt ?: supportGateway.currentRealtimeJwt()
                            )
                        }
                    }

                    is SupportSendOutcome.BackendNotConfigured -> {
                        repository.updateSupportMessageDelivery(
                            messageId = messageId,
                            deliveryStatus = SupportDeliveryStatus.LOCAL_SAVED.code,
                            errorMessage = null
                        )
                        _supportBackendStatus.value = SupportBackendStatus.NO_BACKEND_CONFIGURED
                    }

                    is SupportSendOutcome.ConversationClosed -> {
                        repository.updateSupportMessageDelivery(
                            messageId = messageId,
                            deliveryStatus = SupportDeliveryStatus.FAILED.code,
                            errorMessage = outcome.infoMessage
                        )
                        repository.updateSupportConversationBackendMetadata(
                            conversationId = conversationId,
                            status = SupportConversationStatus.CLOSED.code,
                            ticketId = remoteId,
                            remoteId = remoteId,
                            closedAt = System.currentTimeMillis()
                        )
                        _supportErrorMessage.value = outcome.infoMessage
                    }

                    is SupportSendOutcome.Failure -> {
                        repository.updateSupportMessageDelivery(
                            messageId = messageId,
                            deliveryStatus = SupportDeliveryStatus.FAILED.code,
                            errorMessage = outcome.errorMessage
                        )
                        _supportBackendStatus.value = SupportBackendStatus.UNAVAILABLE
                        _supportErrorMessage.value = outcome.errorMessage
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _supportErrorMessage.value = "خطا در ارسال پیام پشتیبانی: ${e.localizedMessage ?: "نامشخص"}"
            } finally {
                _isSupportSubmitting.value = false
            }
        }
    }

    fun retrySupportMessage(messageId: Long) {
        if (_isSupportSubmitting.value) return
        viewModelScope.launch {
            val existing = repository.getSupportMessageByIdOnce(messageId) ?: return@launch
            val conv = repository.getSupportConversationByIdOnce(existing.conversationId) ?: return@launch
            if (SupportConversationStatus.fromCode(conv.status).isClosed) {
                _supportErrorMessage.value = "این گفتگو بسته شده است و امکان ارسال مجدد وجود ندارد."
                return@launch
            }
            _isSupportSubmitting.value = true
            _supportErrorMessage.value = null
            try {
                val identity = getSupportIdentity()
                repository.updateSupportMessageDelivery(
                    messageId = messageId,
                    deliveryStatus = SupportDeliveryStatus.PENDING_DELIVERY.code,
                    errorMessage = null
                )
                val existingRemoteId = conv.remoteConversationId ?: conv.backendTicketId
                val outcome = if (existingRemoteId.isNullOrBlank()) {
                    supportGateway.createConversationAndSend(
                        fullName = conv.fullName,
                        contactPhone = conv.contactPhone,
                        initialMessage = existing.text,
                        clientMessageId = existing.clientMessageId,
                        identity = identity,
                        clientCreationKey = conv.clientCreationKey.ifBlank { existing.clientMessageId }
                    )
                } else {
                    supportGateway.sendFollowUpMessage(
                        remoteTicketId = existingRemoteId,
                        messageText = existing.text,
                        clientMessageId = existing.clientMessageId,
                        identity = identity
                    )
                }
                when (outcome) {
                    is SupportSendOutcome.Delivered -> {
                        val finalDelivery = when {
                            outcome.readAt != null -> SupportDeliveryStatus.READ.code
                            outcome.deliveredAt != null -> SupportDeliveryStatus.DELIVERED.code
                            else -> SupportDeliveryStatus.SENT.code
                        }
                        val resolvedRemote = outcome.remoteTicketId ?: existingRemoteId
                        repository.updateSupportConversationBackendMetadata(
                            conversationId = conv.id,
                            status = outcome.conversationStatus ?: conv.status.takeIf { it != "LOCAL_ONLY" } ?: "new",
                            ticketId = resolvedRemote,
                            remoteId = resolvedRemote
                        )
                        repository.updateSupportMessageDelivery(
                            messageId = messageId,
                            deliveryStatus = finalDelivery,
                            errorMessage = null,
                            remoteMessageId = outcome.remoteMessageId,
                            deliveredAt = outcome.deliveredAt,
                            readAt = outcome.readAt
                        )
                        _supportBackendStatus.value = SupportBackendStatus.CONNECTED
                        if (!resolvedRemote.isNullOrBlank()) {
                            supabaseRealtimeClient?.connect(
                                resolvedRemote,
                                outcome.realtimeJwt ?: supportGateway.currentRealtimeJwt()
                            )
                        }
                    }

                    is SupportSendOutcome.BackendNotConfigured -> {
                        repository.updateSupportMessageDelivery(
                            messageId = messageId,
                            deliveryStatus = SupportDeliveryStatus.LOCAL_SAVED.code,
                            errorMessage = null
                        )
                        _supportBackendStatus.value = SupportBackendStatus.NO_BACKEND_CONFIGURED
                    }

                    is SupportSendOutcome.ConversationClosed -> {
                        repository.updateSupportMessageDelivery(
                            messageId = messageId,
                            deliveryStatus = SupportDeliveryStatus.FAILED.code,
                            errorMessage = outcome.infoMessage
                        )
                        repository.updateSupportConversationBackendMetadata(
                            conversationId = conv.id,
                            status = SupportConversationStatus.CLOSED.code,
                            ticketId = existingRemoteId,
                            remoteId = existingRemoteId,
                            closedAt = System.currentTimeMillis()
                        )
                        _supportErrorMessage.value = outcome.infoMessage
                    }

                    is SupportSendOutcome.Failure -> {
                        repository.updateSupportMessageDelivery(
                            messageId = messageId,
                            deliveryStatus = SupportDeliveryStatus.FAILED.code,
                            errorMessage = outcome.errorMessage
                        )
                        _supportBackendStatus.value = SupportBackendStatus.UNAVAILABLE
                        _supportErrorMessage.value = outcome.errorMessage
                    }
                }
            } finally {
                _isSupportSubmitting.value = false
            }
        }
    }

    fun refreshSupportReplies() {
        val convId = _activeSupportConversationId.value ?: return
        viewModelScope.launch {
            _supportErrorMessage.value = null
            val conv = repository.getSupportConversationByIdOnce(convId) ?: return@launch
            val remoteId = conv.remoteConversationId ?: conv.backendTicketId
            if (remoteId.isNullOrBlank()) {
                val status = supportGateway.inspectBackendStatus()
                _supportBackendStatus.value = status
                if (status == SupportBackendStatus.CONNECTED) {
                    syncSupportSessionFromServer(null)
                }
                return@launch
            }
            val identity = getSupportIdentity()
            val existingMessages = repository.getSupportMessagesOnce(convId)
            val lastTs = existingMessages.maxOfOrNull { it.timestamp } ?: conv.createdAt
            when (val res = supportGateway.fetchReplies(remoteId, lastTs, identity)) {
                is SupportFetchRepliesOutcome.NotConfigured -> {
                    _supportBackendStatus.value = SupportBackendStatus.NO_BACKEND_CONFIGURED
                }
                is SupportFetchRepliesOutcome.Success -> {
                    _supportBackendStatus.value = SupportBackendStatus.CONNECTED
                    if (!res.conversationStatus.isNullOrBlank()) {
                        repository.updateSupportConversationBackendMetadata(
                            conversationId = convId,
                            status = res.conversationStatus,
                            ticketId = remoteId,
                            remoteId = remoteId,
                            closedAt = res.closedAt
                        )
                    }
                    if (res.syncedMessages.isNotEmpty()) {
                        ingestSyncedMessages(convId, res.syncedMessages, notifyOnAdminReply = true)
                    } else {
                        var hasNew = false
                        var latestText = ""
                        res.replies.forEach { reply ->
                            val rowId = repository.addSupportMessage(
                                conversationId = convId,
                                text = reply.text,
                                isFromUser = false,
                                deliveryStatus = if (reply.readAt != null) {
                                    SupportDeliveryStatus.READ.code
                                } else {
                                    SupportDeliveryStatus.SENT.code
                                },
                                clientMessageId = reply.remoteMessageId,
                                remoteMessageId = reply.remoteMessageId,
                                timestamp = reply.timestamp,
                                deliveredAt = reply.deliveredAt,
                                readAt = reply.readAt
                            )
                            if (rowId != null) {
                                hasNew = true
                                latestText = reply.text
                            }
                        }
                        if (hasNew && !_isSupportScreenVisible.value) {
                            maybeNotifyAdminSupportReply(convId, latestText)
                        }
                    }
                    supabaseRealtimeClient?.connect(
                        remoteId,
                        res.realtimeJwt ?: supportGateway.currentRealtimeJwt()
                    )
                }
                is SupportFetchRepliesOutcome.Failure -> {
                    _supportBackendStatus.value = SupportBackendStatus.UNAVAILABLE
                    _supportErrorMessage.value = res.errorMessage
                }
            }
        }
    }

    fun selectSupportConversation(conversationId: Long) {
        _activeSupportConversationId.value = conversationId
        _supportScreenMode.value = SupportScreenMode.CHAT
        _supportErrorMessage.value = null
        viewModelScope.launch {
            val conv = repository.getSupportConversationByIdOnce(conversationId) ?: return@launch
            val remoteId = conv.remoteConversationId ?: conv.backendTicketId
            if (!remoteId.isNullOrBlank()) {
                supabaseRealtimeClient?.connect(remoteId, supportGateway.currentRealtimeJwt())
                if (_isSupportScreenVisible.value) {
                    markConversationRepliesRead(conversationId, remoteId)
                }
                refreshSupportReplies()
            }
        }
    }

    fun openNewSupportConversationForm() {
        _supportScreenMode.value = SupportScreenMode.INITIAL_FORM
        _supportErrorMessage.value = null
    }

    fun resumeLatestSupportConversation() {
        val currentId = _activeSupportConversationId.value
        if (currentId != null) {
            selectSupportConversation(currentId)
            return
        }
        viewModelScope.launch {
            val first = repository.getSupportConversationsOnce().firstOrNull()
            if (first != null) {
                selectSupportConversation(first.id)
            }
        }
    }

    fun dismissSupportError() {
        _supportErrorMessage.value = null
    }

    // TAK1 Offline AI Activation Actions
    fun submitActivationCode(rawPhone: String, rawCode: String) {
        val repo = activationRepository ?: return
        viewModelScope.launch {
            when (val res = repo.attemptActivation(rawPhone = rawPhone, rawCode = rawCode)) {
                is Tak1ActivationAttemptResult.Activated -> {
                    _isActivationFeedbackError.value = false
                    _activationFeedbackMessage.value = res.message
                    _feedback.emit(ActionFeedback.Success(res.message))
                }
                is Tak1ActivationAttemptResult.CooldownActive -> {
                    _isActivationFeedbackError.value = true
                    _activationFeedbackMessage.value = res.message
                }
                is Tak1ActivationAttemptResult.Failed -> {
                    _isActivationFeedbackError.value = true
                    _activationFeedbackMessage.value = res.reason
                }
            }
        }
    }

    fun refreshActivationCooldown() {
        activationRepository?.refreshCooldown()
    }

    fun clearActivationFeedback() {
        _activationFeedbackMessage.value = null
    }

    private suspend fun persistVerifiedReceiptAndActivate(receipt: Tak1VerifiedPurchaseReceipt) {
        repository.saveVerifiedPurchaseReceipt(receipt)
        activationRepository?.recordPaidPermanentActivation(receipt)
        _selectedReceipt.value = receipt
    }

    private suspend fun restoreOrFetchBillingState(silentStartup: Boolean) {
        val baseAvailability = billingGateway.inspectAvailability()
        _billingUiState.value = baseAvailability
        if (!baseAvailability.isConfigured) {
            return
        }

        _billingUiState.value = baseAvailability.copy(isLoadingProduct = true)
        when (val fetchRes = billingGateway.fetchProductDetails()) {
            is Tak1ProductFetchOutcome.Loaded -> {
                _billingUiState.value = fetchRes.availability.copy(isLoadingProduct = false)
            }
            is Tak1ProductFetchOutcome.NotConfigured -> {
                _billingUiState.value = fetchRes.availability.copy(isLoadingProduct = false)
                return
            }
            is Tak1ProductFetchOutcome.Failed -> {
                _billingUiState.value = fetchRes.availability.copy(isLoadingProduct = false)
                if (!silentStartup) {
                    _isActivationFeedbackError.value = true
                    _activationFeedbackMessage.value = fetchRes.message
                }
            }
        }

        val restored = billingGateway.restoreExistingPurchases()
        when (restored) {
            is Tak1PurchaseOutcome.AlreadyOwnedRestored -> {
                persistVerifiedReceiptAndActivate(restored.receipt)
                if (!silentStartup) {
                    _isActivationFeedbackError.value = false
                    _activationFeedbackMessage.value = "خرید قبلی شما در مایکت با موفقیت بازیابی و تأیید شد."
                    _feedback.emit(ActionFeedback.Success("خرید دائمی شما از مایکت بازیابی شد!"))
                    _navigateToReceiptEvent.emit(restored.receipt)
                }
            }
            is Tak1PurchaseOutcome.VerifiedSuccess -> {
                persistVerifiedReceiptAndActivate(restored.receipt)
                if (!silentStartup) {
                    _isActivationFeedbackError.value = false
                    _activationFeedbackMessage.value = "خرید دائمی با موفقیت بازیابی شد."
                    _feedback.emit(ActionFeedback.Success("خرید دائمی شما از مایکت بازیابی شد!"))
                    _navigateToReceiptEvent.emit(restored.receipt)
                }
            }
            is Tak1PurchaseOutcome.PendingVerification -> {
                if (!silentStartup) {
                    _isActivationFeedbackError.value = true
                    _activationFeedbackMessage.value = restored.message
                }
            }
            is Tak1PurchaseOutcome.Failed -> {
                if (!silentStartup) {
                    _isActivationFeedbackError.value = true
                    _activationFeedbackMessage.value = restored.errorMessage
                }
            }
            else -> {
                if (!silentStartup) {
                    _isActivationFeedbackError.value = false
                    _activationFeedbackMessage.value = "خرید دائمی قبلی در حساب مایکت یافت نشد."
                }
            }
        }
    }

    fun refreshBillingProductInfo() {
        viewModelScope.launch {
            restoreOrFetchBillingState(silentStartup = true)
        }
    }

    fun restorePurchasesFromMyket(openReceiptIfFound: Boolean = true) {
        if (_isPurchaseInProgress.value) return
        viewModelScope.launch {
            _isPurchaseInProgress.value = true
            try {
                val baseAvailability = billingGateway.inspectAvailability()
                _billingUiState.value = baseAvailability
                if (!baseAvailability.isConfigured) {
                    _isActivationFeedbackError.value = true
                    _activationFeedbackMessage.value = baseAvailability.statusMessage
                    _feedback.emit(ActionFeedback.Error(baseAvailability.statusMessage))
                    return@launch
                }
                when (val restored = billingGateway.restoreExistingPurchases()) {
                    is Tak1PurchaseOutcome.AlreadyOwnedRestored -> {
                        persistVerifiedReceiptAndActivate(restored.receipt)
                        _isActivationFeedbackError.value = false
                        _activationFeedbackMessage.value = "خرید دائمی قبلی شما در مایکت تأیید و بازیابی شد."
                        _feedback.emit(ActionFeedback.Success("خرید دائمی با موفقیت بازیابی شد ✓"))
                        if (openReceiptIfFound) {
                            _navigateToReceiptEvent.emit(restored.receipt)
                        }
                    }
                    is Tak1PurchaseOutcome.VerifiedSuccess -> {
                        persistVerifiedReceiptAndActivate(restored.receipt)
                        _isActivationFeedbackError.value = false
                        _activationFeedbackMessage.value = "خرید دائمی قبلی شما در مایکت تأیید و بازیابی شد."
                        _feedback.emit(ActionFeedback.Success("خرید دائمی با موفقیت بازیابی شد ✓"))
                        if (openReceiptIfFound) {
                            _navigateToReceiptEvent.emit(restored.receipt)
                        }
                    }
                    is Tak1PurchaseOutcome.PendingVerification -> {
                        _isActivationFeedbackError.value = true
                        _activationFeedbackMessage.value = restored.message
                        _feedback.emit(ActionFeedback.Error(restored.message))
                    }
                    is Tak1PurchaseOutcome.Failed -> {
                        _isActivationFeedbackError.value = true
                        _activationFeedbackMessage.value = restored.errorMessage
                        _feedback.emit(ActionFeedback.Error(restored.errorMessage))
                    }
                    is Tak1PurchaseOutcome.NotConfigured -> {
                        _isActivationFeedbackError.value = true
                        _activationFeedbackMessage.value = restored.message
                        _feedback.emit(ActionFeedback.Error(restored.message))
                    }
                    else -> {
                        _isActivationFeedbackError.value = true
                        _activationFeedbackMessage.value = "خرید دائمی قبلی در حساب مایکت یافت نشد."
                        _feedback.emit(ActionFeedback.Error("خرید دائمی قبلی در حساب مایکت یافت نشد."))
                    }
                }
            } finally {
                _isPurchaseInProgress.value = false
            }
        }
    }

    fun selectReceiptForViewing(receipt: Tak1VerifiedPurchaseReceipt?) {
        _selectedReceipt.value = receipt
    }

    fun attemptPaidActivation(phoneOrReference: String = "") {
        if (_isPurchaseInProgress.value) return
        viewModelScope.launch {
            _isPurchaseInProgress.value = true
            _isActivationFeedbackError.value = false
            _activationFeedbackMessage.value = "در حال اتصال به درگاه پرداخت مایکت..."
            try {
                when (val outcome = billingGateway.startPermanentPurchase(phoneOrReference)) {
                    is Tak1PurchaseOutcome.NotConfigured -> {
                        _billingUiState.value = billingGateway.inspectAvailability()
                        _isActivationFeedbackError.value = true
                        _activationFeedbackMessage.value = outcome.message
                        _feedback.emit(ActionFeedback.Error(outcome.message))
                    }
                    is Tak1PurchaseOutcome.Failed -> {
                        _billingUiState.value = billingGateway.inspectAvailability()
                        _isActivationFeedbackError.value = true
                        _activationFeedbackMessage.value = outcome.errorMessage
                        _feedback.emit(ActionFeedback.Error(outcome.errorMessage))
                    }
                    is Tak1PurchaseOutcome.Cancelled -> {
                        _isActivationFeedbackError.value = true
                        _activationFeedbackMessage.value = outcome.reason
                    }
                    is Tak1PurchaseOutcome.PendingVerification -> {
                        _isActivationFeedbackError.value = true
                        _activationFeedbackMessage.value = outcome.message
                        _feedback.emit(ActionFeedback.Error(outcome.message))
                    }
                    is Tak1PurchaseOutcome.AlreadyOwnedRestored -> {
                        persistVerifiedReceiptAndActivate(outcome.receipt)
                        _isActivationFeedbackError.value = false
                        _activationFeedbackMessage.value = "این محصول قبلاً خریداری شده و مجدداً تأیید و فعال شد."
                        _feedback.emit(ActionFeedback.Success("خرید دائمی همراه تک۱ بازیابی و فعال شد ✓"))
                        _navigateToReceiptEvent.emit(outcome.receipt)
                    }
                    is Tak1PurchaseOutcome.VerifiedSuccess -> {
                        persistVerifiedReceiptAndActivate(outcome.receipt)
                        _isActivationFeedbackError.value = false
                        _activationFeedbackMessage.value = "پرداخت با موفقیت تأیید شد و دسترسی دائمی فعال گردید."
                        _feedback.emit(ActionFeedback.Success("خرید دائمی همراه تک۱ با موفقیت فعال شد!"))
                        _navigateToReceiptEvent.emit(outcome.receipt)
                    }
                }
            } finally {
                _isPurchaseInProgress.value = false
            }
        }
    }

    fun recordFreeRequestEmailPrepared(fullName: String, phone: String) {
        val repo = activationRepository ?: return
        viewModelScope.launch {
            val recorded = repo.recordFreeRequestPrepared(fullName = fullName, phone = phone)
            if (!recorded) {
                _feedback.emit(
                    ActionFeedback.Error(
                        "درخواست فعال‌سازی رایگان قبلاً برای شما ثبت شده است و امکان ثبت مجدد وجود ندارد."
                    )
                )
            }
        }
    }

    fun confirmFreeRequestSent() {
        val repo = activationRepository ?: return
        viewModelScope.launch {
            val updated = repo.confirmFreeRequestSent()
            if (updated) {
                _feedback.emit(
                    ActionFeedback.Success(
                        "درخواست شما به‌عنوان ارسال‌شده ثبت شد و در انتظار بررسی قرار گرفت."
                    )
                )
            } else {
                _feedback.emit(
                    ActionFeedback.Error(
                        "درخواست فعال‌سازی پیش‌تر نهایی شده یا هنوز اطلاعاتی ثبت نشده است."
                    )
                )
            }
        }
    }

    fun updateFreeRequestStatus(status: Tak1FreeRequestStatus) {
        val repo = activationRepository ?: return
        viewModelScope.launch {
            repo.updateFreeRequestStatus(status)
        }
    }

    fun handleAlarmNotificationIntent(intent: Intent?) {
        if (intent == null || intent.action != AlarmSoundService.ACTION_NOTIFICATION_TAP) return
        val triggerInstanceId = intent.getStringExtra(AlarmSoundService.EXTRA_TRIGGER_INSTANCE_ID)
        if (!triggerInstanceId.isNullOrBlank() && triggerInstanceId == lastHandledAlarmTriggerInstanceId) {
            return
        }
        if (!triggerInstanceId.isNullOrBlank()) {
            lastHandledAlarmTriggerInstanceId = triggerInstanceId
        }

        val uniqueTag = intent.getStringExtra(AlarmSoundService.EXTRA_UNIQUE_TAG)
        val parsed = Tak1AlarmCoordinator.parseTargetFromTag(uniqueTag)
        val rawType = intent.getStringExtra(AlarmSoundService.EXTRA_TARGET_TYPE)
            ?: Tak1AlarmCoordinator.TARGET_CUSTOM
        val resolvedType = if (
            rawType == Tak1AlarmCoordinator.TARGET_CUSTOM &&
            parsed.targetType != Tak1AlarmCoordinator.TARGET_CUSTOM
        ) {
            parsed.targetType
        } else {
            rawType
        }
        val targetId = intent.getLongExtra(AlarmSoundService.EXTRA_TARGET_ID, 0L)
            .let { if (it > 0L) it else parsed.targetId }
        val reminderId = intent.getLongExtra(AlarmSoundService.EXTRA_REMINDER_ID, 0L)
            .let { if (it > 0L) it else parsed.reminderId }
        val epochDay = intent.getLongExtra(AlarmSoundService.EXTRA_EPOCH_DAY, 0L)
        val notificationId = intent.getIntExtra(AlarmSoundService.EXTRA_NOTIFICATION_ID, 88888)

        _pendingAlarmNavigation.value = AlarmNavigationTarget(
            targetType = resolvedType,
            targetId = targetId,
            reminderId = reminderId,
            epochDay = epochDay,
            notificationId = notificationId,
            triggerInstanceId = triggerInstanceId
        )
    }

    fun consumePendingAlarmNavigation() {
        _pendingAlarmNavigation.value = null
    }

    override fun onCleared() {
        super.onCleared()
        supabaseRealtimeClient?.disconnect()
    }

    companion object {
        fun factory(app: PlanYarApplication): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return PlannerViewModel(
                        repository = app.repository,
                        preferencesRepository = app.preferencesRepository,
                        reminderScheduler = app.reminderScheduler,
                        conversationEngine = app.conversationEngine,
                        availabilityProvider = app.localModelAvailabilityProvider,
                        conversationManager = app.conversationManager,
                        aiGatewayClient = app.gatewayClient,
                        onSessionTokenChanged = { app.updateRuntimeSessionToken(it) },
                        initialSessionToken = app.sessionAuthToken,
                        localLLMEngine = app.localLLMEngine,
                        modelDownloadManager = app.modelDownloadManager,
                        networkMonitor = app.networkMonitor,
                        supportGateway = app.supportGateway,
                        supabaseRealtimeClient = app.supabaseRealtimeClient,
                        appContext = app.applicationContext,
                        activationRepository = app.activationRepository,
                        billingGateway = app.billingGateway,
                        alarmCoordinator = app.alarmCoordinator
                    ) as T
                }
            }
    }
}
