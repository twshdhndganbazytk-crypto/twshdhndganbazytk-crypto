package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.components.MyketReviewHelper
import com.example.components.ReviewDialog
import com.example.notifications.ReviewReminderWorker
import com.example.ui.theme.PlanYarTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w420dp-h1000dp")
class Tak1MyketReviewPromptTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun r01_reviewNotificationMentionsOnlyMyketAndIncludesDirectMyketAction() {
        val posted = ReviewReminderWorker.postReviewNotification(context)
        assertTrue(posted)

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = shadowOf(nm)
        val notification = shadowNm.getNotification(ReviewReminderWorker.NOTIFICATION_ID)
        assertNotNull(notification)

        val extras = notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
        val combined = "$title\n$text\n$bigText\n$subText"

        assertTrue(combined.contains("مایکت"))
        assertFalse(combined.contains("کافه‌بازار"))
        assertFalse(combined.contains("کافه بازار"))
        assertFalse(combined.lowercase().contains("bazaar"))

        val actions = notification.actions?.toList().orEmpty()
        assertEquals(1, actions.size)
        assertEquals("ثبت نظر در مایکت", actions.first().title.toString())
        assertNotNull(notification.contentIntent)
    }

    @Test
    fun r02_myketReviewHelperBuildsOnlyMyketIntentsUsingAppPackageName() {
        val intents = MyketReviewHelper.candidateIntents(context)
        assertEquals(3, intents.size)
        assertEquals("myket://comment?id=${context.packageName}", intents[0].dataString)
        assertEquals(MyketReviewHelper.MYKET_PACKAGE, intents[0].`package`)
        assertEquals("myket://details?id=${context.packageName}", intents[1].dataString)
        assertEquals(MyketReviewHelper.MYKET_PACKAGE, intents[1].`package`)
        assertEquals("https://myket.ir/app/${context.packageName}", intents[2].dataString)
        assertTrue(intents.none { it.dataString.orEmpty().contains("cafebazaar") })
    }

    @Test
    fun r03_reviewDialogDisplaysPolishedMyketOnlyUiWithInteractiveStarsAndDismiss() {
        var dismissed = false

        composeTestRule.setContent {
            PlanYarTheme {
                ReviewDialog(onDismiss = { dismissed = true })
            }
        }

        composeTestRule.onNodeWithTag("review_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("review_myket_badge").assertIsDisplayed()
        composeTestRule.onNodeWithText("انتشار اختصاصی در مایکت").assertIsDisplayed()
        composeTestRule.onNodeWithText("امتیاز و نظر در مایکت").assertIsDisplayed()

        // No CafeBazaar button or mention
        composeTestRule.onNodeWithText("ثبت نظر در کافه‌بازار").assertDoesNotExist()

        // Interactive 5-star selection updates Persian feedback
        composeTestRule.onNodeWithTag("review_star_3").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("تجربه خوب — نظرتان به ما کمک می‌کند").assertIsDisplayed()

        composeTestRule.onNodeWithTag("review_star_5").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("فوق‌العاده! ممنون از انرژی و همراهی شما ✨").assertIsDisplayed()

        // Clicking primary Myket CTA launches Myket intent & dismisses
        composeTestRule.onNodeWithTag("review_submit_myket_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertTrue(dismissed)

        val launchedIntent: Intent? = shadowOf(context).nextStartedActivity
        assertNotNull(launchedIntent)
        val launchedUri = launchedIntent?.dataString.orEmpty()
        assertTrue(launchedUri.startsWith("https://myket.ir/app/") || launchedUri.startsWith("myket://"))
        assertFalse(launchedUri.contains("cafebazaar"))
    }
}
