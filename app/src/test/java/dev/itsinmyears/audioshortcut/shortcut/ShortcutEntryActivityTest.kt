package dev.itsinmyears.audioshortcut.shortcut

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dev.itsinmyears.audioshortcut.MainActivity
import dev.itsinmyears.audioshortcut.domain.AudioOutputController
import dev.itsinmyears.audioshortcut.domain.AudioRouteTarget
import dev.itsinmyears.audioshortcut.domain.OutputSwitcherTier
import dev.itsinmyears.audioshortcut.domain.SwitchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ShortcutEntryActivityTest {

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun phoneSpeakerShortcut_waitsForWindowFocus_dispatchesOnce_andDisplaysNeedsUserAction() {
        val instruction = "Select \"This phone\" in audio controls."
        val fakeController = FakeAudioOutputController(
            speakerResult = SwitchResult.NeedsUserAction(
                instruction = instruction,
                openedControlLabel = "Opened audio controls",
                tierUsed = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
            ),
        )
        val intent = ShortcutIntents.createShortcutIntent(context, AudioRouteTarget.PHONE_SPEAKER)

        withResumedShortcutActivity(intent) { controller, activity ->
            activity.controllerOverride = fakeController
            assertEquals(0, fakeController.phoneSpeakerCalls)

            controller.visible()
            activity.onWindowFocusChanged(true)
            composeTestRule.waitForIdle()

            assertEquals(1, fakeController.phoneSpeakerCalls)
            assertEquals(0, fakeController.hearingAidsCalls)

            // Losing and regaining focus (e.g., system Output Switcher dialog closing) must not loop.
            activity.onWindowFocusChanged(false)
            activity.onWindowFocusChanged(true)
            composeTestRule.waitForIdle()
            assertEquals(1, fakeController.phoneSpeakerCalls)

            composeTestRule.onNodeWithText("Phone Speaker").assertIsDisplayed()
            composeTestRule.onNodeWithText("Opened audio controls").assertIsDisplayed()
            composeTestRule.onNodeWithText(instruction).assertIsDisplayed()
            composeTestRule.onNodeWithText("Switched", substring = true, ignoreCase = true)
                .assertDoesNotExist()
        }
    }

    @Test
    fun hearingAidsShortcut_dispatchesSwitchToHearingAids_andTryAgainReinvokes() {
        val instruction = "Select your hearing aids in audio controls."
        val fakeController = FakeAudioOutputController(
            hearingAidsResult = SwitchResult.NeedsUserAction(
                instruction = instruction,
                openedControlLabel = "Opened audio controls",
                tierUsed = OutputSwitcherTier.VOLUME_PANEL,
            ),
        )
        val intent = ShortcutIntents.createShortcutIntent(context, AudioRouteTarget.HEARING_AIDS)

        withResumedShortcutActivity(intent) { controller, activity ->
            activity.controllerOverride = fakeController
            controller.visible()
            activity.onWindowFocusChanged(true)
            composeTestRule.waitForIdle()

            assertEquals(1, fakeController.hearingAidsCalls)
            composeTestRule.onNodeWithText("Hearing Aids").assertIsDisplayed()
            composeTestRule.onNodeWithText("Opened audio controls").assertIsDisplayed()
            composeTestRule.onNodeWithText(instruction).assertIsDisplayed()

            composeTestRule.onNodeWithText("Try Again")
                .performScrollTo()
                .assertHeightIsAtLeast(56.dp)
                .performClick()
            composeTestRule.waitForIdle()

            assertEquals(2, fakeController.hearingAidsCalls)
        }
    }

    @Test
    fun onNewIntent_updatesTargetAndResetsFocusDispatchGuard() {
        val fakeController = FakeAudioOutputController()
        val initialIntent =
            ShortcutIntents.createShortcutIntent(context, AudioRouteTarget.PHONE_SPEAKER)

        withResumedShortcutActivity(initialIntent) { controller, activity ->
            activity.controllerOverride = fakeController
            controller.visible()
            activity.onWindowFocusChanged(true)
            composeTestRule.waitForIdle()
            assertEquals(1, fakeController.phoneSpeakerCalls)
            assertEquals(0, fakeController.hearingAidsCalls)

            val newIntent =
                ShortcutIntents.createShortcutIntent(context, AudioRouteTarget.HEARING_AIDS)
            controller.newIntent(newIntent)
            activity.onWindowFocusChanged(true)
            composeTestRule.waitForIdle()

            assertEquals(1, fakeController.phoneSpeakerCalls)
            assertEquals(1, fakeController.hearingAidsCalls)
            composeTestRule.onNodeWithText("Hearing Aids").assertIsDisplayed()
        }
    }

    @Test
    fun unavailableResult_displaysReasonWithoutClaimingSwitched() {
        val callReason =
            "You are on a phone call. This app only switches media audio — use the Speaker button on your call screen."
        val fakeController = FakeAudioOutputController(
            speakerResult = SwitchResult.Unavailable(callReason),
        )
        val intent = ShortcutIntents.createShortcutIntent(context, AudioRouteTarget.PHONE_SPEAKER)

        withResumedShortcutActivity(intent) { controller, activity ->
            activity.controllerOverride = fakeController
            controller.visible()
            activity.onWindowFocusChanged(true)
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithText("Cannot open audio controls").assertIsDisplayed()
            composeTestRule.onNodeWithText(callReason).assertIsDisplayed()
            composeTestRule.onNodeWithText("Switched", substring = true, ignoreCase = true)
                .assertDoesNotExist()
        }
    }

    @Test
    fun missingOrMalformedIntent_showsSafeUnavailableGuidanceWithoutCrashing() {
        val malformedIntent = Intent("dev.itsinmyears.audioshortcut.action.UNKNOWN")

        withResumedShortcutActivity(malformedIntent) { controller, _ ->
            controller.visible()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithText("Audio Output").assertIsDisplayed()
            composeTestRule.onNodeWithText("Cannot open audio controls").assertIsDisplayed()
            composeTestRule.onNodeWithText(
                "Could not tell whether you wanted Phone Speaker or Hearing Aids",
                substring = true,
            ).assertIsDisplayed()
            composeTestRule.onNodeWithText("Switched", substring = true, ignoreCase = true)
                .assertDoesNotExist()
        }
    }

    @Test
    fun missingController_showsSafeUnavailableGuidance() {
        val intent = ShortcutIntents.createShortcutIntent(context, AudioRouteTarget.PHONE_SPEAKER)

        withResumedShortcutActivity(intent) { controller, activity ->
            controller.visible()
            activity.onWindowFocusChanged(true)
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithText("Cannot open audio controls").assertIsDisplayed()
            composeTestRule.onNodeWithText(
                "Audio controls are not ready right now",
                substring = true,
            ).assertIsDisplayed()
        }
    }

    @Test
    fun actionButtons_meetAccessibleSizeAndSemantics_andOpenAppLaunchesMainActivity() {
        val fakeController = FakeAudioOutputController()
        val intent = ShortcutIntents.createShortcutIntent(context, AudioRouteTarget.PHONE_SPEAKER)
        val roleIsButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

        withResumedShortcutActivity(intent) { controller, activity ->
            activity.controllerOverride = fakeController
            controller.visible()
            activity.onWindowFocusChanged(true)
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithText("Try Again")
                .performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(56.dp)
                .assert(hasClickAction())
                .assert(roleIsButton)
                .assert(hasContentDescription("Try Again", substring = true))

            val openAppButton = composeTestRule.onNodeWithText("Open App")
            openAppButton
                .performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(56.dp)
                .assert(hasClickAction())
                .assert(roleIsButton)
                .assert(hasContentDescription("Open App", substring = true))

            composeTestRule.onNodeWithText("Done")
                .performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(56.dp)
                .assert(hasClickAction())
                .assert(roleIsButton)
                .assert(hasContentDescription("Done", substring = true))

            openAppButton.performClick()
            composeTestRule.waitForIdle()

            val started = Shadows.shadowOf(activity).nextStartedActivity
            assertNotNull(started)
            assertEquals(MainActivity::class.java.name, started.component?.className)
            assertTrue(activity.isFinishing)
        }
    }

    @Test
    fun doneButton_finishesActivity() {
        val fakeController = FakeAudioOutputController()
        val intent = ShortcutIntents.createShortcutIntent(context, AudioRouteTarget.PHONE_SPEAKER)

        withResumedShortcutActivity(intent) { controller, activity ->
            activity.controllerOverride = fakeController
            controller.visible()
            activity.onWindowFocusChanged(true)
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithText("Done")
                .performScrollTo()
                .performClick()
            composeTestRule.waitForIdle()

            assertTrue(activity.isFinishing)
        }
    }

    private fun withResumedShortcutActivity(
        intent: Intent,
        block: (ActivityController<ShortcutEntryActivity>, ShortcutEntryActivity) -> Unit,
    ) {
        val controller = Robolectric.buildActivity(ShortcutEntryActivity::class.java, intent)
            .create()
            .start()
            .resume()
        try {
            block(controller, controller.get())
        } finally {
            runCatching {
                controller.pause().stop().destroy()
            }
        }
    }

    private class FakeAudioOutputController(
        private val speakerResult: SwitchResult = SwitchResult.NeedsUserAction(
            instruction = "Select \"This phone\" in audio controls.",
            openedControlLabel = "Opened audio controls",
            tierUsed = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
        ),
        private val hearingAidsResult: SwitchResult = SwitchResult.NeedsUserAction(
            instruction = "Select your hearing aids in audio controls.",
            openedControlLabel = "Opened audio controls",
            tierUsed = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
        ),
    ) : AudioOutputController {
        var phoneSpeakerCalls = 0
            private set
        var hearingAidsCalls = 0
            private set

        override suspend fun switchToPhoneSpeaker(): SwitchResult {
            phoneSpeakerCalls++
            return speakerResult
        }

        override suspend fun switchToHearingAids(): SwitchResult {
            hearingAidsCalls++
            return hearingAidsResult
        }
    }
}
