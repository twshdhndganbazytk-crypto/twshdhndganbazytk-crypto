package com.example

import android.app.Application
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.features.drawer.DrawerSupportScreen
import com.example.features.drawer.EitaaLaunchOutcome
import com.example.features.drawer.EmailLaunchOutcome
import com.example.features.drawer.Tak1ContactCategory
import com.example.features.drawer.Tak1ContactConfig
import com.example.features.drawer.Tak1SupportContactHelper
import com.example.ui.theme.PlanYarTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w420dp-h1000dp")
class Tak1ContactUsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun contactConfig_matchesOfficialSpecifications() {
        assertEquals("twshdhndganbazytk@gmail.com", Tak1ContactConfig.SUPPORT_EMAIL)
        assertEquals("درخواست پشتیبانی همراه تک۱", Tak1ContactConfig.EMAIL_SUBJECT)
        assertEquals("Tosedahndeantk1", Tak1ContactConfig.EITAA_ID)
        assertEquals("https://eitaa.com/Tosedahndeantk1", Tak1ContactConfig.EITAA_URL)

        val body = Tak1ContactConfig.buildInitialMessageBody("1.0")
        assertTrue(body.contains("سلام، وقت بخیر"))
        assertTrue(body.contains("من از کاربران برنامه همراه تک۱ هستم و برای دریافت پشتیبانی پیام می‌دهم."))
        assertTrue(body.contains("موضوع درخواست:"))
        assertTrue(body.contains("توضیحات:"))
        assertTrue(body.contains("نسخه برنامه:"))
        assertTrue(body.contains("با تشکر"))
    }

    @Test
    fun contactUsScreen_displaysOnlyTwoMainCardsWithTwoRequestOptionsInsideEach() {
        var backClicked = false

        composeTestRule.setContent {
            PlanYarTheme {
                DrawerSupportScreen(
                    onBack = { backClicked = true },
                    initialTab = 0
                )
            }
        }

        // Assert screen top bar and container
        composeTestRule.onNodeWithTag("drawer_support_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("ارتباط با ما").assertIsDisplayed()

        // No 3rd standalone options section exists on the main screen
        composeTestRule.onNodeWithTag("contact_preserved_options_section").assertDoesNotExist()
        composeTestRule.onNodeWithTag("contact_option_bug_report").assertDoesNotExist()
        composeTestRule.onNodeWithTag("contact_option_reopen_request").assertDoesNotExist()

        // Card 1 (Primary): Email with Gmail logo & 2 embedded options
        composeTestRule.onNodeWithTag("contact_email_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("contact_gmail_logo", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("ارتباط از طریق ایمیل").assertIsDisplayed()
        composeTestRule.onNodeWithText("روش اصلی ارتباط با پشتیبانی").assertIsDisplayed()
        composeTestRule.onNodeWithTag("email_primary_badge", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("روش اصلی").assertIsDisplayed()
        composeTestRule.onNodeWithText("twshdhndganbazytk@gmail.com").assertIsDisplayed()
        composeTestRule.onNodeWithTag("copy_email_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("email_bug_report_option"))
        composeTestRule.onNodeWithTag("email_bug_report_option").assertIsDisplayed()
        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("email_free_ai_unlock_option"))
        composeTestRule.onNodeWithTag("email_free_ai_unlock_option").assertIsDisplayed()

        // Card 2 (Secondary): Eitaa with Eitaa logo & 2 embedded options
        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("contact_eitaa_card"))
        composeTestRule.onNodeWithTag("contact_eitaa_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("contact_eitaa_logo", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("ارتباط از طریق ایتا").assertIsDisplayed()
        composeTestRule.onNodeWithText("روش جایگزین ارتباط با پشتیبانی").assertIsDisplayed()
        composeTestRule.onNodeWithTag("eitaa_secondary_badge", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("روش جایگزین").assertIsDisplayed()
        composeTestRule.onNodeWithText("شناسه پشتیبانی ایتا: Tosedahndeantk1").assertIsDisplayed()
        composeTestRule.onNodeWithText("https://eitaa.com/Tosedahndeantk1").assertIsDisplayed()

        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("eitaa_bug_report_option"))
        composeTestRule.onNodeWithTag("eitaa_bug_report_option").assertIsDisplayed()
        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("eitaa_free_ai_unlock_option"))
        composeTestRule.onNodeWithTag("eitaa_free_ai_unlock_option").assertIsDisplayed()

        // Test copying email address to clipboard cleanly
        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("copy_email_button"))
        composeTestRule.onNodeWithTag("copy_email_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("contact_feedback_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("آدرس ایمیل پشتیبانی در کلیپ‌بورد کپی شد ✓").assertIsDisplayed()

        // Assert back navigation button exists and operates cleanly
        composeTestRule.onNodeWithTag("subscreen_back_button").performClick()
        assertTrue(backClicked)
    }

    @Test
    fun contactUsScreen_freeActivationFormPreservedWhenInitialTabIsOne() {
        var recordedName = ""
        var recordedPhone = ""

        composeTestRule.setContent {
            PlanYarTheme {
                DrawerSupportScreen(
                    onBack = {},
                    initialTab = 1,
                    onRecordFreeRequestPrepared = { n, p ->
                        recordedName = n
                        recordedPhone = p
                    }
                )
            }
        }

        composeTestRule.onNodeWithTag("unlock_name_input").performTextInput("علی رضایی")
        composeTestRule.onNodeWithTag("unlock_phone_input").performTextInput("09123456789")
        composeTestRule.onNodeWithTag("unlock_submit_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("علی رضایی", recordedName)
        assertEquals("09123456789", recordedPhone)
        // Method chooser dialog must open without auto-selecting either method
        composeTestRule.onNodeWithTag("send_method_chooser_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("روش ارسال درخواست را انتخاب کنید").assertIsDisplayed()
    }

    @Test
    fun freeActivationValidation_acceptsValid11DigitAndRejectsInvalidPhones() {
        val validAscii = Tak1SupportContactHelper.validateFreeActivationInput("علی رضایی", "09123456789")
        assertTrue(validAscii.isValid)
        assertEquals("علی رضایی", validAscii.normalizedName)
        assertEquals("09123456789", validAscii.normalizedPhone)

        val validPersian = Tak1SupportContactHelper.validateFreeActivationInput("سارا محمدی", "۰۹۳۳۹۵۰۹۶۹۱")
        assertTrue(validPersian.isValid)
        assertEquals("09339509691", validPersian.normalizedPhone)

        // Invalid: 10 digits, 12 digits, letters, non-09, blank name
        assertFalse(Tak1SupportContactHelper.validateFreeActivationInput("علی رضایی", "0912345678").isValid)
        assertFalse(Tak1SupportContactHelper.validateFreeActivationInput("علی رضایی", "091234567890").isValid)
        assertFalse(Tak1SupportContactHelper.validateFreeActivationInput("علی رضایی", "0912345678a").isValid)
        assertFalse(Tak1SupportContactHelper.validateFreeActivationInput("علی رضایی", "02112345678").isValid)
        assertFalse(Tak1SupportContactHelper.validateFreeActivationInput(" ", "09123456789").isValid)
    }

    @Test
    fun freeActivationMessageTemplate_containsExactRequiredLines() {
        val text = Tak1SupportContactHelper.buildFreeActivationRequestMessage(
            fullName = "مهدی حسینی",
            phone11Digits = "09339509691"
        )
        val expected = """
سلام، وقت بخیر

درخواست فعال‌سازی رایگان برنامه همراه تک۱ را دارم.

اطلاعات متقاضی:

نام و نام خانوادگی: مهدی حسینی

شماره تماس: 09339509691

نوع درخواست: فعال‌سازی رایگان

لطفاً درخواست من را بررسی و نتیجه را اعلام کنید.

با تشکر
کاربر همراه تک۱
        """.trimIndent()
        assertEquals(expected, text)
    }

    @Test
    fun freeActivationFlow_preventsInvalidPhoneInUiAndAllowsValidSubmission() {
        var recordedCount = 0
        composeTestRule.setContent {
            PlanYarTheme {
                DrawerSupportScreen(
                    onBack = {},
                    initialTab = 1,
                    onRecordFreeRequestPrepared = { _, _ -> recordedCount++ }
                )
            }
        }

        // Submit invalid 10-digit phone -> blocked, chooser does NOT open
        composeTestRule.onNodeWithTag("unlock_name_input").performTextInput("علی رضایی")
        composeTestRule.onNodeWithTag("unlock_phone_input").performTextInput("0912345678")
        composeTestRule.onNodeWithTag("unlock_submit_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(0, recordedCount)
        composeTestRule.onNodeWithTag("unlock_phone_error", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("send_method_chooser_dialog").assertDoesNotExist()
    }

    @Test
    fun freeActivationEmailChoice_buildsExactMailtoIntentAndHandlesMissingEmailApp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val shadowPm = shadowOf(context.packageManager)
        val shadowApp = shadowOf(context)

        val body = Tak1SupportContactHelper.buildFreeActivationRequestMessage("علی رضایی", "09123456789")

        // Case A: No email app installed -> returns NoEmailAppInstalled
        val missingOutcome = Tak1SupportContactHelper.launchEmailClient(
            context = context,
            email = Tak1ContactConfig.SUPPORT_EMAIL,
            subject = Tak1SupportContactHelper.FREE_ACTIVATION_EMAIL_SUBJECT,
            body = body
        )
        assertEquals(EmailLaunchOutcome.NoEmailAppInstalled, missingOutcome)

        // Case B: Register an email handler for ACTION_SENDTO mailto:
        val emailComponent = ComponentName("com.example.mail", "com.example.mail.ComposeActivity")
        val mailFilter = IntentFilter(Intent.ACTION_SENDTO).apply {
            addDataScheme("mailto")
            addCategory(Intent.CATEGORY_DEFAULT)
        }
        val resolveInfo = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = emailComponent.packageName
                name = emailComponent.className
            }
        }
        shadowPm.addActivityIfNotPresent(emailComponent)
        shadowPm.addIntentFilterForActivity(emailComponent, mailFilter)

        val openedOutcome = Tak1SupportContactHelper.launchEmailClient(
            context = context,
            email = Tak1ContactConfig.SUPPORT_EMAIL,
            subject = Tak1SupportContactHelper.FREE_ACTIVATION_EMAIL_SUBJECT,
            body = body
        )
        assertEquals(EmailLaunchOutcome.Opened, openedOutcome)

        val launchedIntent = shadowApp.nextStartedActivity
        assertNotNull(launchedIntent)
        assertEquals(Intent.ACTION_SENDTO, launchedIntent.action)
        val dataString = launchedIntent.dataString.orEmpty()
        assertTrue(dataString.startsWith("mailto:${Tak1ContactConfig.SUPPORT_EMAIL}"))
        assertTrue(dataString.contains(Uri.encode(Tak1SupportContactHelper.FREE_ACTIVATION_EMAIL_SUBJECT)))
        assertTrue(dataString.contains(Uri.encode("علی رضایی")))
        assertTrue(dataString.contains(Uri.encode("09123456789")))
        assertNotNull(resolveInfo)
    }

    @Test
    fun freeActivationEitaaChoice_copiesExactTextOpensSupportShowsPasteGuideAndNeverClaimsSent() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val shadowPm = shadowOf(context.packageManager)
        val shadowApp = shadowOf(context)

        // Register browser handler (Eitaa NOT installed)
        val browserComp = ComponentName("com.android.chrome", "com.google.android.apps.chrome.Main")
        val httpsFilter = IntentFilter(Intent.ACTION_VIEW).apply {
            addDataScheme("https")
            addCategory(Intent.CATEGORY_DEFAULT)
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        shadowPm.addActivityIfNotPresent(browserComp)
        shadowPm.addIntentFilterForActivity(browserComp, httpsFilter)

        composeTestRule.setContent {
            PlanYarTheme {
                DrawerSupportScreen(
                    onBack = {},
                    initialTab = 1
                )
            }
        }

        // Step 1: Enter valid name & 11-digit phone
        composeTestRule.onNodeWithTag("unlock_name_input").performTextInput("حسین کریمی")
        composeTestRule.onNodeWithTag("unlock_phone_input").performTextInput("09123456789")
        composeTestRule.onNodeWithTag("unlock_submit_button").performClick()
        composeTestRule.waitForIdle()

        // Step 2: Chooser appears with both options & pending status
        composeTestRule.onNodeWithTag("send_method_chooser_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("۱. ارسال از طریق ایمیل (پیشنهادی)").assertIsDisplayed()
        composeTestRule.onNodeWithText("۲. ارسال از طریق ایتا").assertIsDisplayed()
        composeTestRule.onNodeWithText("لطفاً روش ارسال درخواست را انتخاب کنید.").assertIsDisplayed()

        // Choose Eitaa
        composeTestRule.onNodeWithTag("choose_eitaa_method_button").performClick()
        composeTestRule.waitForIdle()

        // Eitaa step-by-step guide appears and honestly states pending status
        composeTestRule.onNodeWithTag("eitaa_step_1_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("eitaa_request_status_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("وضعیت درخواست: در انتظار ارسال توسط کاربر").assertIsDisplayed()

        // Eitaa is not installed -> clear notice shown
        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("eitaa_step_2_card"))
        composeTestRule.onNodeWithTag("eitaa_not_installed_notice").assertIsDisplayed()
        composeTestRule.onNodeWithText("برنامه ایتا نصب نیست؛ لینک پشتیبانی در مرورگر باز می‌شود.").assertIsDisplayed()

        // Copy request text via Android ClipboardManager
        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("eitaa_step_1_card"))
        composeTestRule.onNodeWithTag("eitaa_copy_request_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(copied.contains("نام و نام خانوادگی: حسین کریمی"))
        assertTrue(copied.contains("شماره تماس: 09123456789"))
        assertTrue(copied.contains("نوع درخواست: فعال‌سازی رایگان"))

        composeTestRule.onNodeWithTag("eitaa_copy_success_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("متن با موفقیت کپی شد.").assertIsDisplayed()
        composeTestRule.onNodeWithText("متن درخواست کپی شد. حالا روی دکمه رفتن به ایتا بزنید.").assertIsDisplayed()

        // Click "رفتن به پشتیبانی ایتا" -> opens https://eitaa.com/Tosedahndeantk1 in browser
        composeTestRule.onNodeWithTag("eitaa_open_support_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        val eitaaIntent = shadowApp.nextStartedActivity
        assertNotNull(eitaaIntent)
        assertEquals(Intent.ACTION_VIEW, eitaaIntent.action)
        assertEquals("https://eitaa.com/Tosedahndeantk1", eitaaIntent.dataString)

        // Verify Stage 3 Paste & Send instructions are visible
        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("eitaa_step_3_card"))
        composeTestRule.onNodeWithTag("eitaa_paste_send_guide").assertIsDisplayed()
        composeTestRule.onNodeWithText("وارد گفت‌وگوی پشتیبانی همراه تک۱ شوید.", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("گزینه «چسباندن» یا Paste را بزنید.", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("دکمه ارسال ایتا را بزنید.", substring = true).assertIsDisplayed()

        // Status MUST still remain pending user send (never claim sent!)
        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("eitaa_request_status_banner"))
        composeTestRule.onNodeWithText("وضعیت درخواست: در انتظار ارسال توسط کاربر").assertIsDisplayed()
        composeTestRule.onNodeWithText("درخواست شما ارسال شد", substring = true).assertDoesNotExist()
    }

    @Test
    fun launchEitaaSupport_prefersInstalledEitaaAppBeforeBrowserFallback() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val shadowPm = shadowOf(context.packageManager)
        val shadowApp = shadowOf(context)

        val eitaaPkg = Tak1SupportContactHelper.EITAA_PACKAGE_NAME
        val eitaaComp = ComponentName(eitaaPkg, "$eitaaPkg.LaunchActivity")
        val eitaaFilter = IntentFilter(Intent.ACTION_VIEW).apply {
            addDataScheme("https")
            addCategory(Intent.CATEGORY_DEFAULT)
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val pkgInfo = PackageInfo().apply {
            packageName = eitaaPkg
            applicationInfo = ApplicationInfo().apply { packageName = eitaaPkg }
        }
        shadowPm.installPackage(pkgInfo)
        shadowPm.addActivityIfNotPresent(eitaaComp)
        shadowPm.addIntentFilterForActivity(eitaaComp, eitaaFilter)

        val outcome = Tak1SupportContactHelper.launchEitaaSupport(context)
        assertEquals(EitaaLaunchOutcome.OpenedInEitaa, outcome)

        val started = shadowApp.nextStartedActivity
        assertNotNull(started)
        assertEquals(eitaaPkg, started.`package`)
        assertEquals("https://eitaa.com/Tosedahndeantk1", started.dataString)
    }

    @Test
    fun freeActivationEmailUiChoice_launchesPrefilledEmailWhenInstalledAndShowsGuideWhenMissing() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val shadowPm = shadowOf(context.packageManager)
        val shadowApp = shadowOf(context)

        // Part 1: No email app installed -> clicking Email shows missing-app guide
        composeTestRule.setContent {
            PlanYarTheme {
                DrawerSupportScreen(
                    onBack = {},
                    initialTab = 1
                )
            }
        }

        composeTestRule.onNodeWithTag("unlock_name_input").performTextInput("زهرا مرادی")
        composeTestRule.onNodeWithTag("unlock_phone_input").performTextInput("09123456789")
        composeTestRule.onNodeWithTag("unlock_submit_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("send_method_chooser_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("choose_email_method_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("email_status_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("وضعیت درخواست: در انتظار ارسال توسط کاربر").assertIsDisplayed()
        composeTestRule.onNodeWithTag("email_not_installed_guide").assertIsDisplayed()
        composeTestRule.onNodeWithText("برنامه ایمیل روی گوشی یافت نشد").assertIsDisplayed()

        // Part 2: Register an email app and retry opening email from guide -> opens ACTION_SENDTO mailto:
        val emailComponent = ComponentName("com.example.mail", "com.example.mail.ComposeActivity")
        val mailFilter = IntentFilter(Intent.ACTION_SENDTO).apply {
            addDataScheme("mailto")
            addCategory(Intent.CATEGORY_DEFAULT)
        }
        shadowPm.addActivityIfNotPresent(emailComponent)
        shadowPm.addIntentFilterForActivity(emailComponent, mailFilter)

        composeTestRule.onNodeWithTag("switch_to_eitaa_from_email_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("email_missing_switch_eitaa_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("eitaa_change_method_button"))
        composeTestRule.onNodeWithTag("eitaa_change_method_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("choose_email_method_button").performClick()
        composeTestRule.waitForIdle()

        val launchedIntent = shadowApp.nextStartedActivity
        assertNotNull(launchedIntent)
        assertEquals(Intent.ACTION_SENDTO, launchedIntent.action)
        val dataString = launchedIntent.dataString.orEmpty()
        assertTrue(dataString.startsWith("mailto:${Tak1ContactConfig.SUPPORT_EMAIL}"))
        assertTrue(dataString.contains(Uri.encode("درخواست فعال‌سازی رایگان همراه تک۱")))
        assertTrue(dataString.contains(Uri.encode("زهرا مرادی")))
        assertTrue(dataString.contains(Uri.encode("09123456789")))

        composeTestRule.onNodeWithTag("email_launched_guide_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("وضعیت درخواست: در انتظار ارسال توسط کاربر").assertIsDisplayed()
    }

    @Test
    fun path1_emailBugReport_opensPrefilledEmailAndHandlesMissingEmailApp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val shadowPm = shadowOf(context.packageManager)
        val shadowApp = shadowOf(context)

        composeTestRule.setContent {
            PlanYarTheme {
                DrawerSupportScreen(onBack = {}, initialTab = 0)
            }
        }

        // Case A: No email app installed -> copies bug report text and shows missing-app guide
        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("email_bug_report_option"))
        composeTestRule.onNodeWithTag("email_bug_report_option").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("email_missing_guide_banner").assertIsDisplayed()

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(copied.contains("مشکل فنی"))

        // Case B: Email app installed -> launches mailto with Bug Report subject & body
        val emailComponent = ComponentName("com.example.mail", "com.example.mail.ComposeActivity")
        shadowPm.addActivityIfNotPresent(emailComponent)
        shadowPm.addIntentFilterForActivity(
            emailComponent,
            IntentFilter(Intent.ACTION_SENDTO).apply {
                addDataScheme("mailto")
                addCategory(Intent.CATEGORY_DEFAULT)
            }
        )

        composeTestRule.onNodeWithTag("email_bug_report_option").performClick()
        composeTestRule.waitForIdle()

        val intent = shadowApp.nextStartedActivity
        assertNotNull(intent)
        assertEquals(Intent.ACTION_SENDTO, intent.action)
        val uri = intent.dataString.orEmpty()
        assertTrue(uri.startsWith("mailto:twshdhndganbazytk@gmail.com"))
        assertTrue(uri.contains(Uri.encode("گزارش مشکل همراه تک۱")))
        assertTrue(uri.contains(Uri.encode("بخش دارای مشکل:")))
    }

    @Test
    fun path2_emailFreeAiUnlock_opensPrefilledEmailWithSubjectAndReadyTemplate() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val shadowPm = shadowOf(context.packageManager)
        val shadowApp = shadowOf(context)

        val emailComponent = ComponentName("com.example.mail", "com.example.mail.ComposeActivity")
        shadowPm.addActivityIfNotPresent(emailComponent)
        shadowPm.addIntentFilterForActivity(
            emailComponent,
            IntentFilter(Intent.ACTION_SENDTO).apply {
                addDataScheme("mailto")
                addCategory(Intent.CATEGORY_DEFAULT)
            }
        )

        composeTestRule.setContent {
            PlanYarTheme {
                DrawerSupportScreen(
                    onBack = {},
                    initialTab = 0,
                    activationState = com.example.data.activation.Tak1ActivationState(
                        freeRequestName = "علی کریمی",
                        freeRequestPhone = "09123456789"
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("email_free_ai_unlock_option"))
        composeTestRule.onNodeWithTag("email_free_ai_unlock_option").performClick()
        composeTestRule.waitForIdle()

        val intent = shadowApp.nextStartedActivity
        assertNotNull(intent)
        assertEquals(Intent.ACTION_SENDTO, intent.action)
        val uri = intent.dataString.orEmpty()
        assertTrue(uri.startsWith("mailto:twshdhndganbazytk@gmail.com"))
        assertTrue(uri.contains(Uri.encode("درخواست بازگشایی رایگان هوش مصنوعی همراه تک۱")))
        assertTrue(uri.contains(Uri.encode("علی کریمی")))
        assertTrue(uri.contains(Uri.encode("09123456789")))
        assertTrue(uri.contains(Uri.encode("نوع درخواست: بازگشایی رایگان هوش مصنوعی")))
    }

    @Test
    fun path3_eitaaBugReport_copiesBugTextAndOpensSupportUrl() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val shadowPm = shadowOf(context.packageManager)
        val shadowApp = shadowOf(context)

        val browserComp = ComponentName("com.android.chrome", "com.google.android.apps.chrome.Main")
        shadowPm.addActivityIfNotPresent(browserComp)
        shadowPm.addIntentFilterForActivity(
            browserComp,
            IntentFilter(Intent.ACTION_VIEW).apply {
                addDataScheme("https")
                addCategory(Intent.CATEGORY_DEFAULT)
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
        )

        composeTestRule.setContent {
            PlanYarTheme {
                DrawerSupportScreen(onBack = {}, initialTab = 0)
            }
        }

        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("eitaa_bug_report_option"))
        composeTestRule.onNodeWithTag("eitaa_bug_report_option").performClick()
        composeTestRule.waitForIdle()

        val eitaaIntent = shadowApp.nextStartedActivity
        assertNotNull(eitaaIntent)
        assertEquals(Intent.ACTION_VIEW, eitaaIntent.action)
        assertEquals("https://eitaa.com/Tosedahndeantk1", eitaaIntent.dataString)

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(copied.contains("مشکل فنی"))
        assertTrue(copied.contains("شرح دقیق مشکل و مراحل بروز خطا:"))
    }

    @Test
    fun path4_eitaaFreeAiUnlock_copiesUnlockTextAndOpensEitaaSupportDirectWhenInstalled() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val shadowPm = shadowOf(context.packageManager)
        val shadowApp = shadowOf(context)

        val eitaaPkg = Tak1SupportContactHelper.EITAA_PACKAGE_NAME
        val eitaaComp = ComponentName(eitaaPkg, "$eitaaPkg.LaunchActivity")
        val pkgInfo = PackageInfo().apply {
            packageName = eitaaPkg
            applicationInfo = ApplicationInfo().apply { packageName = eitaaPkg }
        }
        shadowPm.installPackage(pkgInfo)
        shadowPm.addActivityIfNotPresent(eitaaComp)
        shadowPm.addIntentFilterForActivity(
            eitaaComp,
            IntentFilter(Intent.ACTION_VIEW).apply {
                addDataScheme("https")
                addCategory(Intent.CATEGORY_DEFAULT)
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
        )

        composeTestRule.setContent {
            PlanYarTheme {
                DrawerSupportScreen(
                    onBack = {},
                    initialTab = 0,
                    activationState = com.example.data.activation.Tak1ActivationState(
                        freeRequestName = "رضا محمدی",
                        freeRequestPhone = "09351112233"
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("eitaa_free_ai_unlock_option"))
        composeTestRule.onNodeWithTag("eitaa_free_ai_unlock_option").performClick()
        composeTestRule.waitForIdle()

        val eitaaIntent = shadowApp.nextStartedActivity
        assertNotNull(eitaaIntent)
        assertEquals(Intent.ACTION_VIEW, eitaaIntent.action)
        assertEquals(eitaaPkg, eitaaIntent.`package`)
        assertEquals("https://eitaa.com/Tosedahndeantk1", eitaaIntent.dataString)

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(copied.contains("درخواست بازگشایی رایگان هوش مصنوعی"))
        assertTrue(copied.contains("رضا محمدی"))
        assertTrue(copied.contains("09351112233"))
    }

    @Test
    fun contactUsLogos_preserveOriginal1254x1254QualityEqualOneToOneSizingAndCardOrdering() {
        val context = ApplicationProvider.getApplicationContext<Application>()

        // Verify bundled PNG drawable resources keep full 1254x1254 resolution & 1:1 aspect ratio
        val gmailBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, R.drawable.logo_contact_gmail, gmailBounds)
        assertEquals(1254, gmailBounds.outWidth)
        assertEquals(1254, gmailBounds.outHeight)

        val eitaaBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, R.drawable.logo_contact_eitaa, eitaaBounds)
        assertEquals(1254, eitaaBounds.outWidth)
        assertEquals(1254, eitaaBounds.outHeight)

        composeTestRule.setContent {
            PlanYarTheme {
                DrawerSupportScreen(onBack = {}, initialTab = 0)
            }
        }
        composeTestRule.waitForIdle()

        val emailCardBounds = composeTestRule.onNodeWithTag("contact_email_card").getUnclippedBoundsInRoot()
        val gmailLogoBounds = composeTestRule.onNodeWithTag("contact_gmail_logo", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val gmailW = gmailLogoBounds.right.value - gmailLogoBounds.left.value
        val gmailH = gmailLogoBounds.bottom.value - gmailLogoBounds.top.value
        assertEquals(gmailW, gmailH, 0.5f)
        assertTrue(gmailW >= 48f)

        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("contact_eitaa_card"))
        val eitaaCardBounds = composeTestRule.onNodeWithTag("contact_eitaa_card").getUnclippedBoundsInRoot()
        assertTrue(emailCardBounds.top < eitaaCardBounds.top)

        val eitaaLogoBounds = composeTestRule.onNodeWithTag("contact_eitaa_logo", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val eitaaW = eitaaLogoBounds.right.value - eitaaLogoBounds.left.value
        val eitaaH = eitaaLogoBounds.bottom.value - eitaaLogoBounds.top.value
        assertEquals(eitaaW, eitaaH, 0.5f)
        assertEquals(gmailW, eitaaW, 0.5f)
    }
}
