package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.example.features.drawer.DrawerSupportScreen
import com.example.features.drawer.Tak1ContactConfig
import com.example.ui.theme.PlanYarTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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
    fun contactUsScreen_displaysOnlyEmailAndEitaaCardsWithActions() {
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

        // Assert Method 1: Email Card
        composeTestRule.onNodeWithTag("contact_email_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("ارتباط از طریق ایمیل").assertIsDisplayed()
        composeTestRule.onNodeWithText("twshdhndganbazytk@gmail.com").assertIsDisplayed()
        composeTestRule.onNodeWithText("درخواست پشتیبانی همراه تک۱").assertIsDisplayed()
        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("open_email_button"))
        composeTestRule.onNodeWithTag("open_email_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("copy_email_button").assertIsDisplayed()

        // Assert Method 2: Eitaa Card
        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("contact_eitaa_card"))
        composeTestRule.onNodeWithTag("contact_eitaa_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("ارتباط از طریق ایتا").assertIsDisplayed()
        composeTestRule.onNodeWithText("https://eitaa.com/Tosedahndeantk1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("open_eitaa_button"))
        composeTestRule.onNodeWithTag("open_eitaa_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("share_eitaa_text_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("copy_eitaa_text_button").assertIsDisplayed()

        // Test copying email to clipboard
        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("copy_email_button"))
        composeTestRule.onNodeWithTag("copy_email_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("contact_feedback_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("آدرس ایمیل پشتیبانی در کلیپ‌بورد کپی شد ✓").assertIsDisplayed()

        // Test copying eitaa text to clipboard
        composeTestRule.onNodeWithTag("contact_lazy_column").performScrollToNode(hasTestTag("copy_eitaa_text_button"))
        composeTestRule.onNodeWithTag("copy_eitaa_text_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("contact_feedback_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("متن پیام در کلیپ‌بورد کپی شد ✓").assertIsDisplayed()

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

        composeTestRule.onNodeWithTag("unlock_name_input").performTextInput("کاربر تک۱")
        composeTestRule.onNodeWithTag("unlock_phone_input").performTextInput("09123456789")
        composeTestRule.onNodeWithTag("unlock_submit_button").performClick()

        assertEquals("کاربر تک۱", recordedName)
        assertEquals("09123456789", recordedPhone)
    }
}
