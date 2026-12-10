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
import androidx.compose.ui.test.assertIsNotEnabled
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
import com.example.data.activation.Tak1ActivationState
import com.example.data.activation.Tak1FreeRequestStatus
import com.example.features.drawer.DrawerSupportScreen
import com.example.features.drawer.EitaaLaunchOutcome
import com.example.features.drawer.EmailLaunchOutcome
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
    fun contactConfig_keepsInternalRoutingConstantsOutOfVisibleUi() {
        assertEquals("twshdhndganbazytk@gmail.com", Tak1ContactConfig.SUPPORT_EMAIL)
        assertEquals("درخواست پشتیبانی همراه تک۱", Tak1ContactConfig.EMAIL_SUBJECT)
        assertEquals("Tosedahndeantk1", Tak1ContactConfig.EITAA_ID)
        assertEquals("https://eitaa.com/Tosedahndeantk1", Tak1ContactConfig.EITAA_URL)

        val body = Tak1ContactConfig.buildInitialMessageBody("1.0")
        assertTrue(body.contains("سلام، وقت بخیر"))
        assertTrue(body.contains("من از کاربران برنامه همراه تک۱ هستم و برای دریافت پشتیبانی پیام می‌دهم."))
        assertTrue(body.contains("نسخه برنامه:"))
        assertTrue(body.contains("با تشکر"))
    }

    @Test
    fun contactUsScreen_displaysOnlyTwoCardsWithLogosAndZeroPersonalDeveloperIdentifiers() {
        var backClicked = false

        composeTestRule.setContent {
            PlanYarTheme {
                DrawerSupportScreen(
                    onBack = { backClicked = true },
                    initialTab = 0
                )
            }
        }

        composeTestRule.onNodeWithTag("drawer_support_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("ارتباط با ما").assertIsDisplayed()

        // Privacy scrub: zero developer personal emails, handles, or URLs may be visible anywhere
        composeTestRule.onNodeWithText("twshdhndganbazytk@gmail.com", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Tosedahndeantk1", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("eitaa.com", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithTag("copy_email_button").assertDoesNotExist()

        // Card 1 (Primary): Email with Gmail logo & 2 embedded options
        composeTestRule.onNodeWithTag("contact_email_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("contact_gmail_logo", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("ارتباط از طریق ایمیل").assertIsDisplayed()
        composeTestRule.onNodeWithText("روش اصلی ارتباط با پشتیبانی").assertIsDisplayed()
        composeTestRule.onNodeWithTag("email_primary_badge", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("روش اصلی").assertIsDisplayed()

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

        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("eitaa_bug_report_option"))
        composeTestRule.onNodeWithTag("eitaa_bug_report_option").assertIsDisplayed()
        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("eitaa_free_ai_unlock_option"))
        composeTestRule.onNodeWithTag("eitaa_free_ai_unlock_option").assertIsDisplayed()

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
        composeTestRule.onNodeWithTag("send_method_chooser_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("روش ارسال درخواست را انتخاب کنید").assertIsDisplayed()
    }

    @Test
    fun freeActivationAndBugReportValidation_enforcePersianNameAndStrict11DigitPhone() {
        val validAscii = Tak1SupportContactHelper.validateFreeActivationInput("علی رضایی", "09123456789")
        assertTrue(validAscii.isValid)
        assertEquals("علی رضایی", validAscii.normalizedName)
        assertEquals("09123456789", validAscii.normalizedPhone)

        val validPersian = Tak1SupportContactHelper.validateFreeActivationInput("سارا محمدی", "۰۹۱۲۳۴۵۶۷۸۹")
        assertTrue(validPersian.isValid)
        assertEquals("09123456789", validPersian.normalizedPhone)

        // Reject Latin name, digits in name, 10-digit, 12-digit, letters, non-09, blank name
        assertFalse(Tak1SupportContactHelper.validateFreeActivationInput("Ali Rezaei", "09123456789").isValid)
        assertFalse(Tak1SupportContactHelper.validateFreeActivationInput("علی12", "09123456789").isValid)
        assertFalse(Tak1SupportContactHelper.validateFreeActivationInput("علی رضایی", "0912345678").isValid)
        assertFalse(Tak1SupportContactHelper.validateFreeActivationInput("علی رضایی", "091234567890").isValid)
        assertFalse(Tak1SupportContactHelper.validateFreeActivationInput("علی رضایی", "0912345678a").isValid)
        assertFalse(Tak1SupportContactHelper.validateFreeActivationInput("علی رضایی", "02112345678").isValid)
        assertFalse(Tak1SupportContactHelper.validateFreeActivationInput(" ", "09123456789").isValid)

        // Bug report description requires at least 10 chars
        assertFalse(Tak1SupportContactHelper.validateBugReportInput("علی رضایی", "09123456789", "خطا").isValid)
        val validBug = Tak1SupportContactHelper.validateBugReportInput(
            "علی رضایی",
            "۰۹۱۲۳۴۵۶۷۸۹",
            "زنگ یادآور در ساعت مشخص شده عمل نکرد."
        )
        assertTrue(validBug.isValid)
        assertEquals("09123456789", validBug.normalizedPhone)
    }

    @Test
    fun freeActivationMessageTemplate_containsExactRequiredLines() {
        val text = Tak1SupportContactHelper.buildFreeActivationRequestMessage(
            fullName = "مهدی حسینی",
            phone11Digits = "09123456789"
        )
        val expected = """
سلام، وقت بخیر

درخواست فعال‌سازی رایگان برنامه همراه تک۱ را دارم.

اطلاعات متقاضی:

نام و نام خانوادگی: مهدی حسینی

شماره تماس: 09123456789

نوع درخواست: فعال‌سازی رایگان

لطفاً درخواست من را بررسی و نتیجه را اعلام کنید.

با تشکر
کاربر همراه تک۱
        """.trimIndent()
        assertEquals(expected, text)
    }

    @Test
    fun freeActivationFlow_preventsInvalidPhoneAndBlocksDuplicateAfterSentConfirmation() {
        var confirmedSent = false
        composeTestRule.setContent {
            PlanYarTheme {
                DrawerSupportScreen(
                    onBack = {},
                    initialTab = 1,
                    activationState = Tak1ActivationState(
                        isActivated = false,
                        freeRequestStatus = Tak1FreeRequestStatus.WAITING_OWNER_REVIEW,
                        freeRequestName = "علی رضایی",
                        freeRequestPhone = "09123456789"
                    ),
                    onConfirmFreeRequestSent = { confirmedSent = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("free_request_locked_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unlock_submit_button").performScrollTo().assertIsNotEnabled()
        assertFalse(confirmedSent)
    }

    @Test
    fun freeActivationEitaaChoice_copiesExactTextOpensSupportShowsPasteGuideAndSupportsManualSentConfirm() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val shadowPm = shadowOf(context.packageManager)
        val shadowApp = shadowOf(context)

        val browserComp = ComponentName("com.android.chrome", "com.google.android.apps.chrome.Main")
        val httpsFilter = IntentFilter(Intent.ACTION_VIEW).apply {
            addDataScheme("https")
            addCategory(Intent.CATEGORY_DEFAULT)
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        shadowPm.addActivityIfNotPresent(browserComp)
        shadowPm.addIntentFilterForActivity(browserComp, httpsFilter)

        var confirmClicked = false
        composeTestRule.setContent {
            PlanYarTheme {
                DrawerSupportScreen(
                    onBack = {},
                    initialTab = 1,
                    onConfirmFreeRequestSent = { confirmClicked = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("unlock_name_input").performTextInput("حسین کریمی")
        composeTestRule.onNodeWithTag("unlock_phone_input").performTextInput("09123456789")
        composeTestRule.onNodeWithTag("unlock_submit_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("send_method_chooser_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("choose_eitaa_method_button").performClick()
        composeTestRule.waitForIdle()

        // Privacy check: zero personal Eitaa ID or URL visible on guide
        composeTestRule.onNodeWithText("Tosedahndeantk1", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("eitaa.com", substring = true).assertDoesNotExist()

        composeTestRule.onNodeWithTag("eitaa_step_1_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("eitaa_request_status_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("وضعیت درخواست: در انتظار ارسال توسط کاربر").assertIsDisplayed()

        composeTestRule.onNodeWithTag("eitaa_copy_request_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(copied.contains("نام و نام خانوادگی: حسین کریمی"))
        assertTrue(copied.contains("شماره تماس: 09123456789"))

        composeTestRule.onNodeWithTag("eitaa_open_support_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        val eitaaIntent = shadowApp.nextStartedActivity
        assertNotNull(eitaaIntent)
        assertEquals(Intent.ACTION_VIEW, eitaaIntent.action)
        assertEquals("https://eitaa.com/Tosedahndeantk1", eitaaIntent.dataString)

        // Manual user confirmation transitions cleanly via callback
        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("eitaa_step_3_card"))
        composeTestRule.onNodeWithTag("confirm_free_request_sent_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(confirmClicked)
    }

    @Test
    fun path1_emailBugReport_opensValidatedDialogAndLaunchesMailtoWithoutLeakingEmail() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val shadowPm = shadowOf(context.packageManager)
        val shadowApp = shadowOf(context)

        composeTestRule.setContent {
            PlanYarTheme {
                DrawerSupportScreen(onBack = {}, initialTab = 0)
            }
        }

        // Open Bug Report Dialog
        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("email_bug_report_option"))
        composeTestRule.onNodeWithTag("email_bug_report_option").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bug_report_dialog").assertIsDisplayed()

        // Try submitting empty -> validation errors appear, no external intent
        composeTestRule.onNodeWithTag("bug_report_submit_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bug_report_name_error", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(null, shadowApp.nextStartedActivity)

        // Enter valid Persian name, 11-digit phone, and problem description
        composeTestRule.onNodeWithTag("bug_report_name_input").performTextInput("علی رضایی")
        composeTestRule.onNodeWithTag("bug_report_phone_input").performTextInput("09123456789")
        composeTestRule.onNodeWithTag("bug_report_description_input")
            .performTextInput("یادآور فعالیت در ساعت ۱۴:۰۰ صدا پخش نکرد.")
        composeTestRule.onNodeWithTag("bug_report_submit_button").performClick()
        composeTestRule.waitForIdle()

        // Case A: No email app -> banner shown WITHOUT leaking twshdhndganbazytk@gmail.com
        composeTestRule.onNodeWithTag("email_missing_guide_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("twshdhndganbazytk@gmail.com", substring = true).assertDoesNotExist()

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(copied.contains("علی رضایی"))
        assertTrue(copied.contains("09123456789"))
        assertTrue(copied.contains("یادآور فعالیت در ساعت ۱۴:۰۰ صدا پخش نکرد."))

        // Case B: Email app installed -> opens ACTION_SENDTO mailto with user's validated info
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
        composeTestRule.onNodeWithTag("bug_report_name_input").performTextInput("علی رضایی")
        composeTestRule.onNodeWithTag("bug_report_phone_input").performTextInput("09123456789")
        composeTestRule.onNodeWithTag("bug_report_description_input")
            .performTextInput("یادآور فعالیت در ساعت ۱۴:۰۰ صدا پخش نکرد.")
        composeTestRule.onNodeWithTag("bug_report_submit_button").performClick()
        composeTestRule.waitForIdle()

        val intent = shadowApp.nextStartedActivity
        assertNotNull(intent)
        assertEquals(Intent.ACTION_SENDTO, intent.action)
        val uri = intent.dataString.orEmpty()
        assertTrue(uri.startsWith("mailto:twshdhndganbazytk@gmail.com"))
        assertTrue(uri.contains(Uri.encode("گزارش مشکل همراه تک۱")))
        assertTrue(uri.contains(Uri.encode("علی رضایی")))
        assertTrue(uri.contains(Uri.encode("09123456789")))
    }

    @Test
    fun path2_emailFreeAiUnlock_routesToValidatedFormAndHidesRawEmailInGuide() {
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
                    activationState = Tak1ActivationState(
                        freeRequestName = "علی کریمی",
                        freeRequestPhone = "09123456789"
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("email_free_ai_unlock_option"))
        composeTestRule.onNodeWithTag("email_free_ai_unlock_option").performClick()
        composeTestRule.waitForIdle()

        // Must land on validated Free Activation Form rather than firing blank template
        composeTestRule.onNodeWithTag("free_activation_form_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unlock_submit_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        val intent = shadowApp.nextStartedActivity
        assertNotNull(intent)
        assertEquals(Intent.ACTION_SENDTO, intent.action)
        val uri = intent.dataString.orEmpty()
        assertTrue(uri.startsWith("mailto:twshdhndganbazytk@gmail.com"))
        assertTrue(uri.contains(Uri.encode("درخواست فعال‌سازی رایگان همراه تک۱")))
        assertTrue(uri.contains(Uri.encode("علی کریمی")))
        assertTrue(uri.contains(Uri.encode("09123456789")))

        // Guide screen must NOT expose raw developer email
        composeTestRule.onNodeWithTag("email_launched_guide_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("twshdhndganbazytk@gmail.com", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("گیرنده: پشتیبانی رسمی همراه تک۱").assertIsDisplayed()
    }

    @Test
    fun path3_eitaaBugReport_validatesDialogCopiesFilledReportAndNeverClaimsSent() {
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

        composeTestRule.onNodeWithTag("bug_report_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("bug_report_name_input").performTextInput("زهرا مرادی")
        composeTestRule.onNodeWithTag("bug_report_phone_input").performTextInput("09123456789")
        composeTestRule.onNodeWithTag("bug_report_description_input")
            .performTextInput("بخش عادت‌ها پس از ثبت ذخیره نشد.")
        composeTestRule.onNodeWithTag("bug_report_submit_button").performClick()
        composeTestRule.waitForIdle()

        val eitaaIntent = shadowApp.nextStartedActivity
        assertNotNull(eitaaIntent)
        assertEquals(Intent.ACTION_VIEW, eitaaIntent.action)
        assertEquals("https://eitaa.com/Tosedahndeantk1", eitaaIntent.dataString)

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(copied.contains("زهرا مرادی"))
        assertTrue(copied.contains("09123456789"))
        assertTrue(copied.contains("بخش عادت‌ها پس از ثبت ذخیره نشد."))

        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("eitaa_bug_report_guide_banner"))
        composeTestRule.onNodeWithTag("eitaa_bug_report_guide_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("پیام شما ارسال شد", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("eitaa.com", substring = true).assertDoesNotExist()
    }

    @Test
    fun path4_eitaaFreeAiUnlock_routesToValidatedFormAndOpensEitaaAppCleanly() {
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
                    activationState = Tak1ActivationState(
                        freeRequestName = "رضا محمدی",
                        freeRequestPhone = "09351112233"
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("eitaa_free_ai_unlock_option"))
        composeTestRule.onNodeWithTag("eitaa_free_ai_unlock_option").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("free_activation_form_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unlock_submit_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("eitaa_copy_request_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(copied.contains("رضا محمدی"))
        assertTrue(copied.contains("09351112233"))

        composeTestRule.onNodeWithTag("eitaa_open_support_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        val eitaaIntent = shadowApp.nextStartedActivity
        assertNotNull(eitaaIntent)
        assertEquals(Intent.ACTION_VIEW, eitaaIntent.action)
        assertEquals(eitaaPkg, eitaaIntent.`package`)
        assertEquals("https://eitaa.com/Tosedahndeantk1", eitaaIntent.dataString)
        composeTestRule.onNodeWithText("Tosedahndeantk1", substring = true).assertDoesNotExist()
    }

    @Test
    fun contactUsLogos_preserveOriginal1254x1254QualityEqualOneToOneSizingAndCardOrdering() {
        val context = ApplicationProvider.getApplicationContext<Application>()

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
