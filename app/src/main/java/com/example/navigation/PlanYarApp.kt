package com.example.navigation

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.components.FeedbackToastCard
import com.example.components.GradientAddFab
import com.example.components.PlanYarBottomNavigation
import com.example.components.PlanYarDrawerSheet
import com.example.components.QuickCreateBottomSheet
import com.example.components.ReviewDialog
import com.example.components.StartupPermissionsDialog
import com.example.features.activation.PurchaseHistoryScreen
import com.example.features.activation.Tak1ActivationScreen
import com.example.features.activation.Tak1DigitalReceiptScreen
import com.example.features.activities.ActivitiesScreen
import com.example.features.activities.ActivityFormScreen
import com.example.features.assistant.AssistantScreen
import com.example.features.assistant.OfflineAiSetupScreen
import com.example.features.drawer.AppGuideScreen
import com.example.features.drawer.CategoriesScreen
import com.example.features.drawer.DrawerSupportScreen
import com.example.features.drawer.SettingsScreen
import com.example.features.drawer.SupportScreen
import com.example.features.drawer.ThemeCustomizationScreen
import com.example.features.goals.GoalDetailScreen
import com.example.features.goals.GoalFormScreen
import com.example.features.goals.GoalsScreen
import com.example.features.habits.HabitFormScreen
import com.example.features.habits.HabitsScreen
import com.example.features.onboarding.OnboardingScreen
import com.example.features.routines.RoutinesScreen
import com.example.features.stats.StatisticsScreen
import com.example.features.today.TodayScreen
import com.example.notifications.AlarmPermissionHelper
import com.example.notifications.NotificationHelper
import com.example.notifications.Tak1AlarmCoordinator
import com.example.presentation.ActionFeedback
import com.example.presentation.PlannerUiState
import com.example.presentation.PlannerViewModel
import com.example.ui.theme.DarkBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PlanYarApp(
    viewModel: PlannerViewModel,
    state: PlannerUiState,
    onExitApp: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    var currentTab by remember { mutableStateOf(MainTab.TODAY) }
    var showQuickCreateSheet by remember { mutableStateOf(false) }
    var showAssistantSheet by remember { mutableStateOf(false) }
    var isAssistantExpanded by remember { mutableStateOf(false) }
    var activeToast by remember { mutableStateOf<ActionFeedback?>(null) }
    var pendingGoalIdForActivity by remember { mutableStateOf<Long?>(null) }

    var showStartupPermissionsDialog by remember { mutableStateOf(false) }
    var autoNotifLaunchedOnEntry by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {
            if (!AlarmPermissionHelper.inspect(context).hasAnyIssue) {
                showStartupPermissionsDialog = false
                viewModel.markStartupPermissionsPrompted()
            }
        }
    )

    LaunchedEffect(Unit) {
        viewModel.feedback.collect { event ->
            activeToast = event
        }
    }

    LaunchedEffect(activeToast) {
        if (activeToast != null) {
            delay(3200L)
            activeToast = null
        }
    }

    // In-app review fallback: 60 minutes after first launch if review dialog hasn't been shown yet
    LaunchedEffect(state.preferences.firstLaunchTimestamp, state.preferences.reviewDialogShown) {
        val firstLaunch = state.preferences.firstLaunchTimestamp
        if (firstLaunch > 0 && !state.preferences.reviewDialogShown) {
            val now = System.currentTimeMillis()
            val elapsed = now - firstLaunch
            val oneHour = 60 * 60 * 1000L
            if (elapsed >= oneHour) {
                viewModel.setShowReviewDialog(true)
            }
        }
    }

    val showReview by viewModel.showReviewDialog.collectAsStateWithLifecycle()
    val assistantState by viewModel.assistantUiState.collectAsStateWithLifecycle()
    val supportState by viewModel.supportUiState.collectAsStateWithLifecycle()
    val modelDownloadState by viewModel.modelDownloadState.collectAsStateWithLifecycle()
    val activationState by viewModel.activationState.collectAsStateWithLifecycle()
    val activationFeedback by viewModel.activationFeedbackMessage.collectAsStateWithLifecycle()
    val isActivationFeedbackError by viewModel.isActivationFeedbackError.collectAsStateWithLifecycle()
    val billingAvailability by viewModel.billingUiState.collectAsStateWithLifecycle()
    val isPurchaseInProgress by viewModel.isPurchaseInProgress.collectAsStateWithLifecycle()
    val purchaseReceipts by viewModel.purchaseReceipts.collectAsStateWithLifecycle()
    val selectedReceipt by viewModel.selectedReceipt.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.navigateToReceiptEvent.collect { receipt ->
            viewModel.selectReceiptForViewing(receipt)
            isAssistantExpanded = false
            showAssistantSheet = false
            navController.navigate(Routes.DIGITAL_RECEIPT) {
                launchSingleTop = true
            }
        }
    }

    if (state.isLoading) {
        Box(modifier = Modifier.fillMaxSize().background(DarkBackground))
        return
    }

    val pendingAlarmNav by viewModel.pendingAlarmNavigation.collectAsStateWithLifecycle()
    val startRoute = if (state.preferences.onboardingCompleted) Routes.MAIN else Routes.ONBOARDING

    // Request all required permissions (notifications, exact alarm, battery exemption) on first entry
    LaunchedEffect(state.isLoading, state.preferences.startupPermissionsPrompted) {
        if (state.isLoading || state.preferences.startupPermissionsPrompted) {
            showStartupPermissionsDialog = false
            return@LaunchedEffect
        }
        if (pendingAlarmNav != null) return@LaunchedEffect

        val permStatus = AlarmPermissionHelper.inspect(context)
        if (!permStatus.hasAnyIssue) {
            viewModel.markStartupPermissionsPrompted()
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !permStatus.notificationsAllowed &&
                !autoNotifLaunchedOnEntry
            ) {
                autoNotifLaunchedOnEntry = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            showStartupPermissionsDialog = true
        }
    }

    LaunchedEffect(pendingAlarmNav) {
        val navTarget = pendingAlarmNav ?: return@LaunchedEffect
        viewModel.consumePendingAlarmNavigation()
        showStartupPermissionsDialog = false
        showQuickCreateSheet = false
        showAssistantSheet = false
        isAssistantExpanded = false
        if (drawerState.isOpen) {
            drawerState.close()
        }

        val matchedReminder = if (navTarget.reminderId > 0L) {
            state.reminders.firstOrNull { it.id == navTarget.reminderId }
        } else {
            null
        }
        val effectiveType = if (
            navTarget.targetType == Tak1AlarmCoordinator.TARGET_CUSTOM &&
            matchedReminder != null &&
            matchedReminder.targetType != Tak1AlarmCoordinator.TARGET_CUSTOM
        ) {
            matchedReminder.targetType
        } else {
            navTarget.targetType
        }
        val effectiveId = if (navTarget.targetId > 0L) {
            navTarget.targetId
        } else {
            matchedReminder?.targetId ?: 0L
        }
        val effectiveDay = if (navTarget.epochDay > 0L) {
            navTarget.epochDay
        } else {
            matchedReminder?.epochDay ?: 0L
        }

        val route: String? = when (effectiveType) {
            Tak1AlarmCoordinator.TARGET_ACTIVITY -> {
                val activity = state.activities.firstOrNull { it.id == effectiveId }
                val dayToSelect = activity?.dateEpochDay ?: effectiveDay
                if (dayToSelect > 0L) {
                    viewModel.selectDay(dayToSelect)
                }
                currentTab = MainTab.ACTIVITIES
                if (effectiveId > 0L) {
                    Routes.activityForm(activityId = effectiveId)
                } else {
                    null
                }
            }
            Tak1AlarmCoordinator.TARGET_GOAL -> {
                currentTab = MainTab.GOALS
                if (effectiveId > 0L) {
                    Routes.goalDetail(effectiveId)
                } else {
                    null
                }
            }
            Tak1AlarmCoordinator.TARGET_HABIT -> {
                currentTab = MainTab.HABITS
                if (effectiveId > 0L) {
                    Routes.habitForm(effectiveId)
                } else {
                    null
                }
            }
            Tak1AlarmCoordinator.TARGET_ROUTINE -> {
                Routes.ROUTINES
            }
            else -> {
                if (effectiveDay > 0L) {
                    viewModel.selectDay(effectiveDay)
                }
                currentTab = MainTab.TODAY
                null
            }
        }

        if (state.preferences.onboardingCompleted) {
            runCatching { navController.popBackStack(Routes.MAIN, inclusive = false) }
        }
        if (route != null) {
            navController.navigate(route) {
                launchSingleTop = true
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(DarkBackground)) {
        NavHost(
            navController = navController,
            startDestination = startRoute
        ) {
            composable(Routes.ONBOARDING) {
                OnboardingScreen(
                    onFinishWithProfile = { fullName ->
                        viewModel.updateProfile(fullName, "کاربر فعال همراه تک1")
                        viewModel.completeOnboarding()
                        navController.navigate(Routes.MAIN) {
                            popUpTo(Routes.ONBOARDING) { inclusive = true }
                        }
                    }
                )
            }

            composable(Routes.MAIN) {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        PlanYarDrawerSheet(
                            userName = state.preferences.userName,
                            userBio = state.preferences.userBio,
                            onClose = { scope.launch { drawerState.close() } },
                            onUpdateProfile = { name, bio -> viewModel.updateProfile(name, bio) },
                            onOpenRoutines = {
                                scope.launch { drawerState.close() }
                                navController.navigate(Routes.ROUTINES)
                            },
                            onOpenAssistant = {
                                scope.launch { drawerState.close() }
                                isAssistantExpanded = false
                                showAssistantSheet = true
                            },
                            onOpenOfflineAiSetup = {
                                scope.launch { drawerState.close() }
                                navController.navigate(Routes.OFFLINE_AI_SETUP)
                            },
                            onOpenStats = {
                                scope.launch { drawerState.close() }
                                navController.navigate(Routes.STATISTICS)
                            },
                            onOpenCategories = {
                                scope.launch { drawerState.close() }
                                navController.navigate(Routes.CATEGORIES)
                            },
                            onOpenThemeCustomization = {
                                scope.launch { drawerState.close() }
                                navController.navigate(Routes.THEME_CUSTOMIZATION)
                            },
                            onOpenGuide = {
                                scope.launch { drawerState.close() }
                                navController.navigate(Routes.GUIDE)
                            },
                            onOpenPurchaseHistory = {
                                scope.launch { drawerState.close() }
                                navController.navigate(Routes.PURCHASE_HISTORY)
                            },
                            onOpenDrawerSupport = {
                                scope.launch { drawerState.close() }
                                navController.navigate(Routes.DRAWER_SUPPORT)
                            },
                            onOpenSettings = {
                                scope.launch { drawerState.close() }
                                navController.navigate(Routes.SETTINGS)
                            },
                            onExitApp = onExitApp
                        )
                    }
                ) {
                    Scaffold(
                        containerColor = DarkBackground,
                        bottomBar = {
                            PlanYarBottomNavigation(
                                currentTab = currentTab,
                                usePersianDigits = state.preferences.usePersianDigits,
                                onSelectTab = { currentTab = it },
                                onAssistantClick = {
                                    isAssistantExpanded = false
                                    showAssistantSheet = true
                                }
                            )
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = innerPadding.calculateBottomPadding())
                        ) {
                            when (currentTab) {
                                MainTab.TODAY -> TodayScreen(
                                    state = state,
                                    onMenuClick = { scope.launch { drawerState.open() } },
                                    onSelectDay = { viewModel.selectDay(it) },
                                    onToggleActivity = { viewModel.toggleActivityComplete(it) },
                                    onEditActivity = { id ->
                                        pendingGoalIdForActivity = null
                                        navController.navigate(Routes.activityForm(activityId = id))
                                    },
                                    onToggleHabitToday = { hId ->
                                        viewModel.toggleHabitForDay(hId, state.selectedEpochDay)
                                    },
                                    onOpenRoutines = { navController.navigate(Routes.ROUTINES) },
                                    onOpenGoalDetail = { gId -> navController.navigate(Routes.goalDetail(gId)) },
                                    onAdvanceCoachStep = { total -> viewModel.advanceCoachStep(total) },
                                    onDismissCoachTour = { viewModel.dismissCoachTour() }
                                )

                                MainTab.ACTIVITIES -> ActivitiesScreen(
                                    state = state,
                                    onMenuClick = { scope.launch { drawerState.open() } },
                                    onToggleComplete = { viewModel.toggleActivityComplete(it) },
                                    onToggleArchive = { viewModel.toggleActivityArchive(it) },
                                    onEditActivity = { id ->
                                        pendingGoalIdForActivity = null
                                        navController.navigate(Routes.activityForm(activityId = id))
                                    },
                                    onDeleteActivity = { viewModel.deleteActivity(it) }
                                )

                                MainTab.HABITS -> HabitsScreen(
                                    state = state,
                                    onMenuClick = { scope.launch { drawerState.open() } },
                                    onToggleHabitForDay = { hId, day -> viewModel.toggleHabitForDay(hId, day) },
                                    onUpdateHabitStatus = { h, st -> viewModel.updateHabitStatus(h, st) },
                                    onEditHabit = { id -> navController.navigate(Routes.habitForm(id)) },
                                    onDeleteHabit = { id -> viewModel.deleteHabit(id) }
                                )

                                MainTab.GOALS -> GoalsScreen(
                                    state = state,
                                    onMenuClick = { scope.launch { drawerState.open() } },
                                    onOpenGoalDetail = { id -> navController.navigate(Routes.goalDetail(id)) },
                                    onEditGoal = { id -> navController.navigate(Routes.goalForm(id)) },
                                    onDeleteGoal = { id -> viewModel.deleteGoal(id) }
                                )
                            }

                            // Floating gradient + button at bottom-end (left in RTL, matching screenshots!)
                            GradientAddFab(
                                onClick = {
                                    when (currentTab) {
                                        MainTab.TODAY -> showQuickCreateSheet = true
                                        MainTab.ACTIVITIES -> {
                                            pendingGoalIdForActivity = null
                                            navController.navigate(Routes.activityForm(epochDay = state.selectedEpochDay))
                                        }
                                        MainTab.HABITS -> navController.navigate(Routes.habitForm())
                                        MainTab.GOALS -> navController.navigate(Routes.goalForm())
                                    }
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 18.dp, bottom = 18.dp)
                            )
                        }
                    }
                }
            }

            composable(
                route = Routes.GOAL_FORM,
                arguments = listOf(navArgument("goalId") { type = NavType.LongType; defaultValue = -1L })
            ) { backStack ->
                val goalIdArg = backStack.arguments?.getLong("goalId") ?: -1L
                val existing = if (goalIdArg > 0) state.goals.firstOrNull { it.id == goalIdArg } else null
                GoalFormScreen(
                    existingGoal = existing,
                    categories = state.categories,
                    usePersianDigits = state.preferences.usePersianDigits,
                    defaultAlarmSoundKey = state.preferences.defaultAlarmSoundKey,
                    defaultAlarmSoundUri = state.preferences.defaultAlarmSoundUri,
                    onSave = { id, title, desc, catId, startDay, endDay, status, progress, prio, remOn, remH, remM, remS, remEpochDay, remDaily, soundKey, soundUri, targetAmt, currentAmt, unit ->
                        viewModel.saveGoal(
                            goalId = id,
                            title = title,
                            description = desc,
                            categoryId = catId,
                            startEpochDay = startDay,
                            endEpochDay = endDay,
                            status = status,
                            progress = progress,
                            priority = prio,
                            reminderEnabled = remOn,
                            reminderHour = remH,
                            reminderMinute = remM,
                            reminderSecond = remS,
                            reminderEpochDay = remEpochDay,
                            reminderRepeatingDaily = remDaily,
                            alarmSoundKey = soundKey,
                            alarmSoundUri = soundUri,
                            targetAmount = targetAmt,
                            currentAmount = currentAmt,
                            amountUnit = unit,
                            onSaved = { navController.popBackStack() }
                        )
                    },
                    onCancel = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.GOAL_DETAIL,
                arguments = listOf(navArgument("goalId") { type = NavType.LongType })
            ) { backStack ->
                val goalId = backStack.arguments?.getLong("goalId") ?: -1L
                val goal = state.goals.firstOrNull { it.id == goalId }
                val cat = goal?.categoryId?.let { cId -> state.categories.firstOrNull { it.id == cId } }
                val linked = state.activities.filter { it.goalId == goalId && !it.isArchived }
                GoalDetailScreen(
                    goal = goal,
                    category = cat,
                    linkedActivities = linked,
                    usePersianDigits = state.preferences.usePersianDigits,
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(Routes.goalForm(id)) },
                    onDelete = { id -> viewModel.deleteGoal(id) },
                    onUpdateProgress = { g, p -> viewModel.updateGoalProgress(g, p) },
                    onUpdateStatus = { g, s -> viewModel.updateGoalStatus(g, s) },
                    onToggleLinkedActivity = { act -> viewModel.toggleActivityComplete(act) },
                    onAddLinkedActivity = { gId ->
                        pendingGoalIdForActivity = gId
                        navController.navigate(Routes.activityForm(epochDay = state.selectedEpochDay))
                    }
                )
            }

            composable(
                route = Routes.HABIT_FORM,
                arguments = listOf(navArgument("habitId") { type = NavType.LongType; defaultValue = -1L })
            ) { backStack ->
                val habitIdArg = backStack.arguments?.getLong("habitId") ?: -1L
                val existing = if (habitIdArg > 0) state.habits.firstOrNull { it.id == habitIdArg } else null
                HabitFormScreen(
                    existingHabit = existing,
                    categories = state.categories,
                    usePersianDigits = state.preferences.usePersianDigits,
                    defaultAlarmSoundKey = state.preferences.defaultAlarmSoundKey,
                    defaultAlarmSoundUri = state.preferences.defaultAlarmSoundUri,
                    onSave = { id, title, desc, catId, freq, daysPerWeek, startDay, status, remOn, remH, remM, remS, soundKey, soundUri ->
                        viewModel.saveHabit(
                            habitId = id,
                            title = title,
                            description = desc,
                            categoryId = catId,
                            frequencyType = freq,
                            targetDaysPerWeek = daysPerWeek,
                            startEpochDay = startDay,
                            status = status,
                            reminderEnabled = remOn,
                            reminderHour = remH,
                            reminderMinute = remM,
                            reminderSecond = remS,
                            alarmSoundKey = soundKey,
                            alarmSoundUri = soundUri,
                            onSaved = { navController.popBackStack() }
                        )
                    },
                    onCancel = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.ACTIVITY_FORM,
                arguments = listOf(
                    navArgument("activityId") { type = NavType.LongType; defaultValue = -1L },
                    navArgument("epochDay") { type = NavType.LongType; defaultValue = -1L }
                )
            ) { backStack ->
                val actIdArg = backStack.arguments?.getLong("activityId") ?: -1L
                val epochArg = backStack.arguments?.getLong("epochDay") ?: -1L
                val existing = if (actIdArg > 0) state.activities.firstOrNull { it.id == actIdArg } else null
                val initDay = if (epochArg > 0) epochArg else state.selectedEpochDay
                ActivityFormScreen(
                    existingActivity = existing,
                    initialEpochDay = initDay,
                    initialGoalId = pendingGoalIdForActivity,
                    categories = state.categories,
                    goals = state.goals,
                    usePersianDigits = state.preferences.usePersianDigits,
                    defaultAlarmSoundKey = state.preferences.defaultAlarmSoundKey,
                    defaultAlarmSoundUri = state.preferences.defaultAlarmSoundUri,
                    onSave = { id, title, desc, catId, goalId, day, startMin, dur, prio, remOn, remH, remM, remS, remEpochDay, soundKey, soundUri ->
                        viewModel.saveActivity(
                            activityId = id,
                            title = title,
                            description = desc,
                            categoryId = catId,
                            goalId = goalId,
                            dateEpochDay = day,
                            startTimeMinutes = startMin,
                            durationMinutes = dur,
                            priority = prio,
                            reminderEnabled = remOn,
                            reminderHour = remH,
                            reminderMinute = remM,
                            reminderSecond = remS,
                            reminderEpochDay = remEpochDay,
                            alarmSoundKey = soundKey,
                            alarmSoundUri = soundUri,
                            onSaved = {
                                pendingGoalIdForActivity = null
                                navController.popBackStack()
                            }
                        )
                    },
                    onCancel = {
                        pendingGoalIdForActivity = null
                        navController.popBackStack()
                    }
                )
            }

            composable(Routes.ROUTINES) {
                RoutinesScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onSaveRoutine = { rId, title, desc, h, m, s, rem, soundKey, soundUri, steps ->
                        viewModel.saveRoutine(
                            routineId = rId,
                            title = title,
                            description = desc,
                            executionHour = h,
                            executionMinute = m,
                            reminderEnabled = rem,
                            steps = steps,
                            executionSecond = s,
                            alarmSoundKey = soundKey,
                            alarmSoundUri = soundUri
                        ) {}
                    },
                    onAddStep = { rId, sTitle, dur, idx -> viewModel.addStepToRoutine(rId, sTitle, dur, idx) },
                    onDeleteStep = { sId -> viewModel.deleteRoutineStep(sId) },
                    onToggleStepToday = { step -> viewModel.toggleRoutineStepToday(step) },
                    onDeleteRoutine = { rId -> viewModel.deleteRoutine(rId) }
                )
            }

            composable(Routes.STATISTICS) {
                StatisticsScreen(
                    state = state,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.ASSISTANT) {
                if (!activationState.isActivated) {
                    Tak1ActivationScreen(
                        activationState = activationState,
                        billingAvailability = billingAvailability,
                        feedbackMessage = activationFeedback,
                        isFeedbackError = isActivationFeedbackError,
                        isPurchaseInProgress = isPurchaseInProgress,
                        onSubmitCode = { phone, code -> viewModel.submitActivationCode(phone, code) },
                        onAttemptPaidPurchase = { viewModel.attemptPaidActivation() },
                        onRetryFetchProduct = { viewModel.refreshBillingProductInfo() },
                        onOpenPurchaseHistory = { navController.navigate(Routes.PURCHASE_HISTORY) },
                        onRefreshCooldown = { viewModel.refreshActivationCooldown() },
                        onOpenFreeActivationSupport = { navController.navigate(Routes.DRAWER_SUPPORT_FREE_AI) },
                        onOpenSupport = { navController.navigate(Routes.DRAWER_SUPPORT) },
                        onOpenDigitalReceipt = {
                            val latest = selectedReceipt ?: purchaseReceipts.firstOrNull()
                            viewModel.selectReceiptForViewing(latest)
                            navController.navigate(Routes.DIGITAL_RECEIPT)
                        },
                        onBack = { navController.popBackStack() }
                    )
                } else {
                    AssistantScreen(
                        messages = assistantState.messages,
                        isThinking = assistantState.isThinking,
                        userName = state.preferences.userName,
                        goals = state.goals,
                        todayTasks = state.activities.filter { !it.isArchived && it.dateEpochDay == state.selectedEpochDay },
                    habits = state.habits,
                    sessions = assistantState.sessions,
                    activeSessionId = assistantState.activeSessionId,
                    hasMoreMessages = assistantState.hasMoreMessages,
                    isFetchingHistory = assistantState.isFetchingHistory,
                    isServiceAvailable = assistantState.isServiceAvailable,
                    availabilityMessage = assistantState.availabilityMessage,
                    errorMessage = assistantState.errorMessage,
                    canRetry = assistantState.lastFailedInput != null,
                    userMemories = assistantState.userMemories,
                    selectedPersonality = assistantState.selectedPersonality,
                    todayMorningReview = assistantState.todayMorningReview,
                    todayEveningReview = assistantState.todayEveningReview,
                    latestWeeklyReview = assistantState.latestWeeklyReview,
                    memorySearchResults = assistantState.memorySearchResults,
                    onSendMessage = { viewModel.sendAssistantMessage(it) },
                    onClearHistory = { viewModel.startNewAssistantSession() },
                    onLoadOlderMessages = { viewModel.loadOlderAssistantMessages() },
                    onRetryLastMessage = { viewModel.retryLastAssistantMessage() },
                    onRefreshAvailability = { viewModel.refreshAiAvailability() },
                    onConfirmAction = { id, ok -> viewModel.confirmAssistantAction(id, ok) },
                    onSelectSession = { viewModel.selectAssistantSession(it) },
                    onRenameSession = { id, title -> viewModel.renameAssistantSession(id, title) },
                    onDeleteSession = { viewModel.deleteAssistantSession(it) },
                    onSelectPersonality = { viewModel.setAssistantPersonality(it) },
                    onSearchMemories = { viewModel.searchMemories(it) },
                    onSaveMemory = { lvl, content -> viewModel.saveUserMemory(lvl, content) },
                    onUpdateMemory = { viewModel.updateUserMemory(it) },
                    onDeleteMemory = { viewModel.deleteUserMemory(it) },
                    onSubmitMorningReview = { mins, en, obs, note -> viewModel.submitMorningCheckpoint(mins, en, obs, note) },
                    onSubmitEveningReview = { en, obs, note -> viewModel.submitEveningReview(en, obs, note) },
                    onGenerateWeeklyReview = { viewModel.generateWeeklyReview() },
                    streamingText = assistantState.streamingText,
                    modelSetupStatus = assistantState.modelSetupStatus,
                    modelDownloadProgress = assistantState.modelDownloadProgress,
                    modelDownloadedBytes = assistantState.modelDownloadedBytes,
                    modelTotalBytes = assistantState.modelTotalBytes,
                    activeBackendLabel = assistantState.activeBackendLabel,
                    onCancelGeneration = { viewModel.cancelAssistantGeneration() },
                    onOpenOfflineAiSetup = { navController.navigate(Routes.OFFLINE_AI_SETUP) },
                    onOpenGoalDetail = { gId ->
                        navController.navigate(Routes.goalDetail(gId))
                    },
                    onNavigateToModule = { moduleKey ->
                        when (moduleKey.uppercase()) {
                            "GOALS" -> {
                                currentTab = MainTab.GOALS
                                navController.popBackStack()
                            }
                            "TASKS", "PLANNING" -> {
                                currentTab = MainTab.TODAY
                                navController.popBackStack()
                            }
                            "HABITS" -> {
                                currentTab = MainTab.HABITS
                                navController.popBackStack()
                            }
                            "ROUTINES" -> navController.navigate(Routes.ROUTINES)
                            "STATS" -> navController.navigate(Routes.STATISTICS)
                            "CATEGORIES" -> navController.navigate(Routes.CATEGORIES)
                            "PROFILE_SETTINGS" -> navController.navigate(Routes.SETTINGS)
                            else -> navController.popBackStack()
                        }
                    },
                        onBack = { navController.popBackStack() }
                    )
                }
            }

            composable(Routes.OFFLINE_AI_SETUP) {
                OfflineAiSetupScreen(
                    snapshot = modelDownloadState,
                    onRefreshState = { viewModel.refreshOfflineModelState() },
                    onStartOrResumeDownload = { viewModel.startModelDownload() },
                    onPauseDownload = { viewModel.pauseModelDownload() },
                    onCancelDownload = { viewModel.cancelModelDownload() },
                    onPrepareEngine = { viewModel.prepareLocalModel() },
                    onDeleteModel = { viewModel.deleteDownloadedModel() },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.CATEGORIES) {
                CategoriesScreen(
                    categories = state.categories,
                    onSaveCategory = { name, colorHex, editing -> viewModel.saveCategory(name, colorHex, editing) },
                    onDeleteCategory = { viewModel.deleteCategory(it) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.THEME_CUSTOMIZATION) {
                ThemeCustomizationScreen(
                    selectedKey = state.preferences.accentThemeKey,
                    selectedThemeModeKey = state.preferences.themeModeKey,
                    onSelectPreset = { viewModel.selectAccentTheme(it) },
                    onSelectThemeMode = { viewModel.selectThemeMode(it) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    categories = state.categories,
                    preferences = state.preferences,
                    onOpenCategories = { navController.navigate(Routes.CATEGORIES) },
                    onOpenThemeCustomization = { navController.navigate(Routes.THEME_CUSTOMIZATION) },
                    onOpenSupport = { navController.navigate(Routes.SUPPORT) },
                    onSaveDailySummaryReminder = { enabled, hour, minute, second, soundKey, soundUri ->
                        viewModel.setDailySummaryReminder(enabled, hour, minute, second, soundKey, soundUri)
                    },
                    onSetDefaultAlarmSound = { soundKey, soundUri ->
                        viewModel.setDefaultAlarmSound(soundKey, soundUri)
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.SUPPORT) {
                DrawerSupportScreen(
                    onBack = { navController.popBackStack() },
                    initialTab = 0,
                    activationState = activationState,
                    onRecordFreeRequestPrepared = { name, phone -> viewModel.recordFreeRequestEmailPrepared(name, phone) },
                    onUpdateFreeRequestStatus = { status -> viewModel.updateFreeRequestStatus(status) },
                    onConfirmFreeRequestSent = { viewModel.confirmFreeRequestSent() },
                    onOpenActivationScreen = { navController.navigate(Routes.AI_ACTIVATION) }
                )
            }

            composable(Routes.GUIDE) {
                AppGuideScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.DRAWER_SUPPORT) {
                DrawerSupportScreen(
                    onBack = { navController.popBackStack() },
                    initialTab = 0,
                    activationState = activationState,
                    onRecordFreeRequestPrepared = { name, phone -> viewModel.recordFreeRequestEmailPrepared(name, phone) },
                    onUpdateFreeRequestStatus = { status -> viewModel.updateFreeRequestStatus(status) },
                    onConfirmFreeRequestSent = { viewModel.confirmFreeRequestSent() },
                    onOpenActivationScreen = { navController.navigate(Routes.AI_ACTIVATION) }
                )
            }

            composable(Routes.DRAWER_SUPPORT_FREE_AI) {
                DrawerSupportScreen(
                    onBack = { navController.popBackStack() },
                    initialTab = 1,
                    activationState = activationState,
                    onRecordFreeRequestPrepared = { name, phone -> viewModel.recordFreeRequestEmailPrepared(name, phone) },
                    onUpdateFreeRequestStatus = { status -> viewModel.updateFreeRequestStatus(status) },
                    onConfirmFreeRequestSent = { viewModel.confirmFreeRequestSent() },
                    onOpenActivationScreen = { navController.navigate(Routes.AI_ACTIVATION) }
                )
            }

            composable(Routes.AI_ACTIVATION) {
                Tak1ActivationScreen(
                    activationState = activationState,
                    billingAvailability = billingAvailability,
                    feedbackMessage = activationFeedback,
                    isFeedbackError = isActivationFeedbackError,
                    isPurchaseInProgress = isPurchaseInProgress,
                    onSubmitCode = { phone, code -> viewModel.submitActivationCode(phone, code) },
                    onAttemptPaidPurchase = { viewModel.attemptPaidActivation() },
                    onRetryFetchProduct = { viewModel.refreshBillingProductInfo() },
                    onOpenPurchaseHistory = { navController.navigate(Routes.PURCHASE_HISTORY) },
                    onRefreshCooldown = { viewModel.refreshActivationCooldown() },
                    onOpenFreeActivationSupport = { navController.navigate(Routes.DRAWER_SUPPORT_FREE_AI) },
                    onOpenSupport = { navController.navigate(Routes.DRAWER_SUPPORT) },
                    onOpenDigitalReceipt = {
                        val latest = selectedReceipt ?: purchaseReceipts.firstOrNull()
                        viewModel.selectReceiptForViewing(latest)
                        navController.navigate(Routes.DIGITAL_RECEIPT)
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.DIGITAL_RECEIPT) {
                Tak1DigitalReceiptScreen(
                    receipt = selectedReceipt ?: purchaseReceipts.firstOrNull(),
                    usePersianDigits = state.preferences.usePersianDigits,
                    onBack = { navController.popBackStack() },
                    onReturnToApp = {
                        navController.popBackStack(Routes.MAIN, inclusive = false)
                    }
                )
            }

            composable(Routes.PURCHASE_HISTORY) {
                PurchaseHistoryScreen(
                    receipts = purchaseReceipts,
                    usePersianDigits = state.preferences.usePersianDigits,
                    onOpenReceipt = { receipt ->
                        viewModel.selectReceiptForViewing(receipt)
                        navController.navigate(Routes.DIGITAL_RECEIPT)
                    },
                    onBack = { navController.popBackStack() }
                )
            }
        }

        // Quick Create Picker Sheet from Today's + FAB
        if (showQuickCreateSheet) {
            QuickCreateBottomSheet(
                onCreateActivity = {
                    showQuickCreateSheet = false
                    pendingGoalIdForActivity = null
                    navController.navigate(Routes.activityForm(epochDay = state.selectedEpochDay))
                },
                onCreateHabit = {
                    showQuickCreateSheet = false
                    navController.navigate(Routes.habitForm())
                },
                onCreateGoal = {
                    showQuickCreateSheet = false
                    navController.navigate(Routes.goalForm())
                },
                onCreateRoutine = {
                    showQuickCreateSheet = false
                    navController.navigate(Routes.ROUTINES)
                },
                onDismiss = { showQuickCreateSheet = false }
            )
        }

        // Expandable AI Assistant Sheet Overlay over dimmed main screen (matches screenshots)
        val sheetTopOffset by animateDpAsState(
            targetValue = if (isAssistantExpanded) 0.dp else 72.dp,
            label = "assistantSheetTop"
        )
        AnimatedVisibility(
            visible = showAssistantSheet,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.54f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (!isAssistantExpanded) {
                            showAssistantSheet = false
                        }
                    }
            ) {
                AnimatedVisibility(
                    visible = showAssistantSheet,
                    enter = slideInVertically(initialOffsetY = { it / 2 }),
                    exit = slideOutVertically(targetOffsetY = { it }),
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (isAssistantExpanded) Modifier else Modifier.statusBarsPadding())
                        .padding(top = sheetTopOffset)
                ) {
                    if (!activationState.isActivated) {
                        Tak1ActivationScreen(
                            activationState = activationState,
                            billingAvailability = billingAvailability,
                            feedbackMessage = activationFeedback,
                            isFeedbackError = isActivationFeedbackError,
                            isPurchaseInProgress = isPurchaseInProgress,
                            onSubmitCode = { phone, code -> viewModel.submitActivationCode(phone, code) },
                            onAttemptPaidPurchase = { viewModel.attemptPaidActivation() },
                            onRetryFetchProduct = { viewModel.refreshBillingProductInfo() },
                            onOpenPurchaseHistory = {
                                isAssistantExpanded = false
                                showAssistantSheet = false
                                navController.navigate(Routes.PURCHASE_HISTORY)
                            },
                            onRefreshCooldown = { viewModel.refreshActivationCooldown() },
                            onOpenFreeActivationSupport = {
                                isAssistantExpanded = false
                                showAssistantSheet = false
                                navController.navigate(Routes.DRAWER_SUPPORT_FREE_AI)
                            },
                            onOpenSupport = {
                                isAssistantExpanded = false
                                showAssistantSheet = false
                                navController.navigate(Routes.DRAWER_SUPPORT)
                            },
                            onOpenDigitalReceipt = {
                                val latest = selectedReceipt ?: purchaseReceipts.firstOrNull()
                                viewModel.selectReceiptForViewing(latest)
                                isAssistantExpanded = false
                                showAssistantSheet = false
                                navController.navigate(Routes.DIGITAL_RECEIPT)
                            },
                            onBack = {
                                isAssistantExpanded = false
                                showAssistantSheet = false
                            },
                            isSheetMode = true
                        )
                    } else {
                        AssistantScreen(
                            messages = assistantState.messages,
                            isThinking = assistantState.isThinking,
                            userName = state.preferences.userName,
                            goals = state.goals,
                            todayTasks = state.activities.filter { !it.isArchived && it.dateEpochDay == state.selectedEpochDay },
                        habits = state.habits,
                        sessions = assistantState.sessions,
                        activeSessionId = assistantState.activeSessionId,
                        hasMoreMessages = assistantState.hasMoreMessages,
                        isFetchingHistory = assistantState.isFetchingHistory,
                        isServiceAvailable = assistantState.isServiceAvailable,
                        availabilityMessage = assistantState.availabilityMessage,
                        errorMessage = assistantState.errorMessage,
                        canRetry = assistantState.lastFailedInput != null,
                        userMemories = assistantState.userMemories,
                        selectedPersonality = assistantState.selectedPersonality,
                        todayMorningReview = assistantState.todayMorningReview,
                        todayEveningReview = assistantState.todayEveningReview,
                        latestWeeklyReview = assistantState.latestWeeklyReview,
                        memorySearchResults = assistantState.memorySearchResults,
                        isSheetMode = true,
                        isExpanded = isAssistantExpanded,
                        onToggleExpand = { isAssistantExpanded = !isAssistantExpanded },
                        onSendMessage = { viewModel.sendAssistantMessage(it) },
                        onClearHistory = { viewModel.startNewAssistantSession() },
                        onLoadOlderMessages = { viewModel.loadOlderAssistantMessages() },
                        onRetryLastMessage = { viewModel.retryLastAssistantMessage() },
                        onRefreshAvailability = { viewModel.refreshAiAvailability() },
                        onConfirmAction = { id, ok -> viewModel.confirmAssistantAction(id, ok) },
                        onSelectSession = { viewModel.selectAssistantSession(it) },
                        onRenameSession = { id, title -> viewModel.renameAssistantSession(id, title) },
                        onDeleteSession = { viewModel.deleteAssistantSession(it) },
                        onSelectPersonality = { viewModel.setAssistantPersonality(it) },
                        onSearchMemories = { viewModel.searchMemories(it) },
                        onSaveMemory = { lvl, content -> viewModel.saveUserMemory(lvl, content) },
                        onUpdateMemory = { viewModel.updateUserMemory(it) },
                        onDeleteMemory = { viewModel.deleteUserMemory(it) },
                        onSubmitMorningReview = { mins, en, obs, note -> viewModel.submitMorningCheckpoint(mins, en, obs, note) },
                        onSubmitEveningReview = { en, obs, note -> viewModel.submitEveningReview(en, obs, note) },
                        onGenerateWeeklyReview = { viewModel.generateWeeklyReview() },
                        streamingText = assistantState.streamingText,
                        modelSetupStatus = assistantState.modelSetupStatus,
                        modelDownloadProgress = assistantState.modelDownloadProgress,
                        modelDownloadedBytes = assistantState.modelDownloadedBytes,
                        modelTotalBytes = assistantState.modelTotalBytes,
                        activeBackendLabel = assistantState.activeBackendLabel,
                        onCancelGeneration = { viewModel.cancelAssistantGeneration() },
                        onOpenOfflineAiSetup = {
                            isAssistantExpanded = false
                            showAssistantSheet = false
                            navController.navigate(Routes.OFFLINE_AI_SETUP)
                        },
                        onOpenGoalDetail = { gId ->
                            isAssistantExpanded = false
                            showAssistantSheet = false
                            navController.navigate(Routes.goalDetail(gId))
                        },
                        onNavigateToModule = { moduleKey ->
                            isAssistantExpanded = false
                            showAssistantSheet = false
                            when (moduleKey.uppercase()) {
                                "GOALS" -> currentTab = MainTab.GOALS
                                "TASKS", "PLANNING" -> currentTab = MainTab.TODAY
                                "HABITS" -> currentTab = MainTab.HABITS
                                "ROUTINES" -> navController.navigate(Routes.ROUTINES)
                                "STATS" -> navController.navigate(Routes.STATISTICS)
                                "CATEGORIES" -> navController.navigate(Routes.CATEGORIES)
                                "PROFILE_SETTINGS" -> navController.navigate(Routes.SETTINGS)
                            }
                        },
                            onBack = {
                                if (isAssistantExpanded) {
                                    isAssistantExpanded = false
                                } else {
                                    showAssistantSheet = false
                                }
                            }
                        )
                    }
                }
            }
        }

        // Floating feedback toast matching reference screenshot
        AnimatedVisibility(
            visible = activeToast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 110.dp)
        ) {
            activeToast?.let { toast ->
                when (toast) {
                    is ActionFeedback.Success -> FeedbackToastCard(
                        message = toast.message,
                        isError = false,
                        onDismiss = { activeToast = null }
                    )
                    is ActionFeedback.Error -> FeedbackToastCard(
                        message = toast.message,
                        isError = true,
                        onDismiss = { activeToast = null }
                    )
                }
            }
        }

        // First-entry permissions request dialog (notifications, exact alarm, battery exemption)
        if (showStartupPermissionsDialog && !showReview) {
            StartupPermissionsDialog(
                onComplete = {
                    showStartupPermissionsDialog = false
                    viewModel.markStartupPermissionsPrompted()
                },
                onDismiss = {
                    showStartupPermissionsDialog = false
                    viewModel.markStartupPermissionsPrompted()
                }
            )
        }

        // In-app review dialog
        if (showReview) {
            ReviewDialog(onDismiss = { viewModel.setShowReviewDialog(false) })
        }
    }
}
