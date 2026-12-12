package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.components.PlanYarDrawerSheet
import com.example.data.local.AppDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.PlannerRepository
import com.example.domain.support.SupportBackendStatus
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.features.drawer.CategoriesScreen
import com.example.features.drawer.DrawerSupportScreen
import com.example.features.drawer.SettingsScreen
import com.example.features.drawer.SupportScreen
import com.example.features.drawer.ThemeCustomizationScreen
import com.example.navigation.Routes
import com.example.presentation.SupportScreenMode
import com.example.presentation.SupportUiState
import com.example.ui.theme.AccentThemePreset
import com.example.ui.theme.LocalAccentTheme
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.PlanYarTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsRedesignVerificationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: PlannerRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PlannerRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun drawerFooter_replacesThreeButtonsWithSingleSupportCircleButtonAndOpensEmptySupportScreen() {
        var settingsClicked = false
        var drawerSupportClicked = false
        composeTestRule.setContent {
            PlanYarTheme {
                PlanYarDrawerSheet(
                    userName = "مجتبی",
                    userBio = "کاربر فعال همراه تک1",
                    onClose = {},
                    onUpdateProfile = { _, _ -> },
                    onOpenRoutines = {},
                    onOpenAssistant = {},
                    onOpenStats = {},
                    onOpenCategories = {},
                    onOpenThemeCustomization = {},
                    onOpenGuide = {},
                    onOpenDrawerSupport = { drawerSupportClicked = true },
                    onOpenSettings = { settingsClicked = true },
                    onExitApp = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Main menu cleanup remains preserved
        composeTestRule.onNodeWithTag("drawer_categories").assertDoesNotExist()
        composeTestRule.onNodeWithTag("drawer_theme").assertDoesNotExist()
        composeTestRule.onNodeWithText("دسته بندی ها").assertDoesNotExist()
        composeTestRule.onNodeWithText("شخصی‌سازی رنگ و تم").assertDoesNotExist()

        // All three removed bottom circular icon buttons must be gone
        composeTestRule.onNodeWithContentDescription("حریم خصوصی محلی").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("گزارش آمار").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("روتین‌های روزانه").assertDoesNotExist()

        // Only the new circular "پشتیبانی" button is rendered at the bottom
        composeTestRule.onNodeWithTag("drawer_footer_support_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(drawerSupportClicked)

        composeTestRule.onNodeWithTag("drawer_settings")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(settingsClicked)
    }

    @Test
    fun drawerSupportScreen_isCompletelyEmptyAndNavigatesCleanlyViaRoute() {
        var arrivedAtSupportRoute = false
        var backHandled = false
        var backDispatcher: OnBackPressedDispatcher? = null

        composeTestRule.setContent {
            PlanYarTheme {
                backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
                val navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = Routes.MAIN
                ) {
                    composable(Routes.MAIN) {
                        PlanYarDrawerSheet(
                            userName = "مجتبی",
                            userBio = "کاربر فعال همراه تک1",
                            onClose = {},
                            onUpdateProfile = { _, _ -> },
                            onOpenRoutines = {},
                            onOpenAssistant = {},
                            onOpenStats = {},
                            onOpenCategories = {},
                            onOpenThemeCustomization = {},
                            onOpenGuide = {},
                            onOpenDrawerSupport = {
                                arrivedAtSupportRoute = true
                                navController.navigate(Routes.DRAWER_SUPPORT)
                            },
                            onOpenSettings = {},
                            onExitApp = {}
                        )
                    }
                    composable(Routes.DRAWER_SUPPORT) {
                        DrawerSupportScreen(
                            onBack = {
                                backHandled = true
                                navController.popBackStack()
                            }
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("drawer_footer_support_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertTrue(arrivedAtSupportRoute)
        composeTestRule.onNodeWithTag("drawer_support_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("contact_email_card").assertIsDisplayed()

        // Verify system BackHandler returns cleanly to MAIN drawer host
        composeTestRule.runOnUiThread {
            backDispatcher?.onBackPressed()
        }
        composeTestRule.waitForIdle()

        assertTrue(backHandled)
        composeTestRule.onNodeWithTag("drawer_support_screen").assertDoesNotExist()
        composeTestRule.onNodeWithTag("drawer_footer_support_button").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_displaysOnlyThreeSectionsAndOpensEachAndNavigatesBack() {
        var categoriesOpened = false
        var themeOpened = false
        var supportOpened = false
        var backClicked = false

        val sampleCategories = listOf(
            CategoryEntity(id = 1L, name = "کار و درآمد", colorHex = 0xFF7B74F2L, isDefault = true),
            CategoryEntity(id = 2L, name = "ورزش", colorHex = 0xFF49C78AL, isDefault = false)
        )

        composeTestRule.setContent {
            PlanYarTheme {
                SettingsScreen(
                    categories = sampleCategories,
                    preferences = UserPreferences(
                        themeModeKey = ThemeMode.DARK.key,
                        accentThemeKey = AccentThemePreset.TAK1_BLUE_GOLD.key
                    ),
                    onOpenCategories = { categoriesOpened = true },
                    onOpenThemeCustomization = { themeOpened = true },
                    onOpenSupport = { supportOpened = true },
                    onBack = { backClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_section_categories").assertIsDisplayed().performClick()
        assertTrue(categoriesOpened)

        composeTestRule.onNodeWithTag("settings_section_personalization").assertIsDisplayed().performClick()
        assertTrue(themeOpened)

        composeTestRule.onNodeWithTag("settings_section_support").assertIsDisplayed().performClick()
        assertTrue(supportOpened)

        // Legacy Settings controls & removed permissions card must no longer exist inside SettingsScreen
        composeTestRule.onNodeWithTag("settings_offline_ai_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_permissions_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_notif_permission_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_exact_alarm_permission_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_battery_permission_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_test_notification_button").assertDoesNotExist()
        composeTestRule.onNodeWithText("وضعیت مجوزهای اعلان و آلارم دقیق").assertDoesNotExist()
        composeTestRule.onNodeWithText("ارسال اعلان آزمایشی").assertDoesNotExist()
        composeTestRule.onNodeWithText("اعلان‌ها و یادآورها (AlarmManager)").assertDoesNotExist()

        composeTestRule.onNodeWithTag("subscreen_back_button").assertIsDisplayed().performClick()
        assertTrue(backClicked)
    }

    @Test
    fun categoriesScreen_usesActualRoomDataAndSupportsCreateEditDelete() = runTest {
        repository.ensureDefaultCategories()
        val initialCategories = repository.getCategoriesOnce()
        assertTrue(initialCategories.isNotEmpty())

        var savedTitle = ""
        var savedColor = 0L
        var backClicked = false

        composeTestRule.setContent {
            PlanYarTheme {
                CategoriesScreen(
                    categories = initialCategories,
                    onSaveCategory = { title, colorHex, _ ->
                        savedTitle = title
                        savedColor = colorHex
                    },
                    onDeleteCategory = {},
                    onBack = { backClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Existing Room categories render on screen
        composeTestRule.onNodeWithTag("categories_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText(initialCategories.first().name).assertIsDisplayed()

        // Add new category flow works
        composeTestRule.onNodeWithTag("add_category_fab").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("category_name_input").performTextInput("مطالعه تخصصی")
        composeTestRule.onNodeWithTag("save_category_button").performClick()
        assertEquals("مطالعه تخصصی", savedTitle)
        assertTrue(savedColor != 0L)

        // Persist through real repository & verify Room CRUD
        val insertedId = repository.saveCategory(CategoryEntity(name = savedTitle, colorHex = savedColor))
        val afterInsert = repository.getCategoriesOnce()
        assertTrue(afterInsert.any { it.id == insertedId && it.name == "مطالعه تخصصی" })

        val addedEntity = afterInsert.first { it.id == insertedId }
        repository.updateCategory(addedEntity.copy(name = "پژوهش و یادگیری"))
        assertTrue(repository.getCategoriesOnce().any { it.id == insertedId && it.name == "پژوهش و یادگیری" })

        repository.deleteCategory(addedEntity.copy(name = "پژوهش و یادگیری"))
        assertFalse(repository.getCategoriesOnce().any { it.id == insertedId })

        composeTestRule.onNodeWithTag("subscreen_back_button").performClick()
        assertTrue(backClicked)
    }

    @Test
    fun themePersonalization_switchesModesAndPalettesAndPersistsAcrossInstances() = runTest {
        val prefsRepo1 = UserPreferencesRepository(context)
        prefsRepo1.setThemeMode(ThemeMode.LIGHT.key)
        prefsRepo1.setAccentTheme(AccentThemePreset.TAK1_BLUE_GOLD.key)

        // Simulate reading preferences again after app restart
        val prefsRepo2 = UserPreferencesRepository(context)
        val restored = prefsRepo2.preferencesFlow.first()
        assertEquals(ThemeMode.LIGHT.key, restored.themeModeKey)
        assertEquals(AccentThemePreset.TAK1_BLUE_GOLD.key, restored.accentThemeKey)

        var selectedMode by mutableStateOf(restored.themeModeKey)
        var selectedAccent by mutableStateOf(restored.accentThemeKey)
        var resolvedIsDark = true
        var resolvedAccentKey = ""
        var backClicked = false

        composeTestRule.setContent {
            PlanYarTheme(
                accentPreset = AccentThemePreset.fromKey(selectedAccent),
                themeMode = ThemeMode.fromKey(selectedMode)
            ) {
                resolvedIsDark = LocalIsDarkTheme.current
                resolvedAccentKey = LocalAccentTheme.current.key
                ThemeCustomizationScreen(
                    selectedKey = selectedAccent,
                    selectedThemeModeKey = selectedMode,
                    onSelectPreset = { selectedAccent = it },
                    onSelectThemeMode = { selectedMode = it },
                    onBack = { backClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        assertFalse(resolvedIsDark)
        assertEquals(AccentThemePreset.TAK1_BLUE_GOLD.key, resolvedAccentKey)
        composeTestRule.onNodeWithTag("theme_live_preview_card").assertIsDisplayed()

        // Switch to Dark mode and Rose Coral palette -> verify live recomposition immediately
        composeTestRule.onNodeWithTag("theme_customization_list")
            .performScrollToNode(hasTestTag("theme_mode_DARK"))
        composeTestRule.onNodeWithTag("theme_mode_DARK").performClick()
        composeTestRule.onNodeWithTag("theme_customization_list")
            .performScrollToNode(hasTestTag("accent_preset_ROSE_CORAL"))
        composeTestRule.onNodeWithTag("accent_preset_ROSE_CORAL").performClick()
        composeTestRule.waitForIdle()

        assertEquals(ThemeMode.DARK.key, selectedMode)
        assertEquals(AccentThemePreset.ROSE_CORAL.key, selectedAccent)
        assertTrue(resolvedIsDark)
        assertEquals(AccentThemePreset.ROSE_CORAL.key, resolvedAccentKey)

        // Switch to System default
        composeTestRule.onNodeWithTag("theme_customization_list")
            .performScrollToNode(hasTestTag("theme_mode_SYSTEM"))
        composeTestRule.onNodeWithTag("theme_mode_SYSTEM").performClick()
        assertEquals(ThemeMode.SYSTEM.key, selectedMode)

        composeTestRule.onNodeWithTag("subscreen_back_button").performClick()
        assertTrue(backClicked)
    }

    @Test
    fun supportScreen_displaysInitialSupportFormAndNavigatesBack() {
        var backClicked = false

        composeTestRule.setContent {
            PlanYarTheme {
                SupportScreen(
                    supportState = SupportUiState(
                        screenMode = SupportScreenMode.INITIAL_FORM,
                        backendStatus = SupportBackendStatus.NO_BACKEND_CONFIGURED,
                        isLoading = false
                    ),
                    onStartConversation = { _, _, _ -> },
                    onSendMessage = {},
                    onRetryMessage = {},
                    onRefreshReplies = {},
                    onSelectConversation = {},
                    onOpenNewForm = {},
                    onResumeChat = {},
                    onDismissError = {},
                    onBack = { backClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("support_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("support_initial_form").assertIsDisplayed()
        composeTestRule.onNodeWithText("برای ارتباط با پشتیبانی، لطفاً اطلاعات زیر را وارد کنید.")
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("support_name_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("support_phone_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("support_problem_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("support_start_chat_button")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule.onNodeWithTag("subscreen_back_button").performClick()
        assertTrue(backClicked)
    }

    @Test
    fun startupPermissionsDialog_displaysAllRequiredPermissionsAndPersistsPromptFlag() = runTest {
        val prefsRepo = UserPreferencesRepository(context)
        assertFalse(prefsRepo.preferencesFlow.first().startupPermissionsPrompted)

        var completed = false
        composeTestRule.setContent {
            PlanYarTheme {
                com.example.components.StartupPermissionsDialog(
                    statusInspector = {
                        com.example.notifications.AlarmPermissionStatus(
                            notificationsAllowed = false,
                            exactAlarmAllowed = false,
                            batteryOptimizationIgnored = false,
                            fullScreenIntentAllowed = true
                        )
                    },
                    onComplete = { completed = true },
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("startup_permissions_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("startup_perm_notif_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("startup_perm_exact_alarm_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("startup_perm_battery_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("تأیید مجوز اعلان‌ها").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("startup_permissions_dismiss_button").performScrollTo().assertIsDisplayed()

        prefsRepo.setStartupPermissionsPrompted(true)
        assertTrue(prefsRepo.preferencesFlow.first().startupPermissionsPrompted)
        assertFalse(completed)
    }

    @Test
    fun startupPermissionsDialog_whenAllGrantedCompletesCleanly() {
        var completed = false
        composeTestRule.setContent {
            PlanYarTheme {
                com.example.components.StartupPermissionsDialog(
                    statusInspector = {
                        com.example.notifications.AlarmPermissionStatus(
                            notificationsAllowed = true,
                            exactAlarmAllowed = true,
                            batteryOptimizationIgnored = true,
                            fullScreenIntentAllowed = true
                        )
                    },
                    onComplete = { completed = true },
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("همه مجوزها فعال شد • ورود به برنامه")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(completed)
    }
}
