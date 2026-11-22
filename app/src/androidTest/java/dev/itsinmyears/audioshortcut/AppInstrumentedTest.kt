package dev.itsinmyears.audioshortcut

import android.content.Context
import android.content.Intent
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.itsinmyears.audioshortcut.shortcut.ShortcutEntryActivity
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented smoke and accessibility tests for exported app entry points.
 *
 * Interacts strictly through public Activity classes, exported Intent actions,
 * and user-visible accessibility labels to remain decoupled from internal helpers.
 */
@RunWith(AndroidJUnit4::class)
class AppInstrumentedTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun mainActivity_displaysAccessiblePhoneSpeakerAndHearingAidsControls() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertTrue(
                "MainActivity should reach at least STARTED state",
                scenario.state.isAtLeast(Lifecycle.State.STARTED),
            )

            assertAccessiblePrimaryControl(LABEL_PHONE_SPEAKER)
            assertAccessiblePrimaryControl(LABEL_HEARING_AIDS)
        }
    }

    @Test
    fun shortcutEntryActivity_phoneSpeakerAction_rendersRecoveryOrInstructionUi() {
        val intent = shortcutIntent(ACTION_PHONE_SPEAKER)
        launchShortcutAndAssertRendered(
            intent = intent,
            expectedTitle = LABEL_PHONE_SPEAKER,
            requireRecoveryOrInstruction = true,
        )
    }

    @Test
    fun shortcutEntryActivity_hearingAidsAction_launchesCleanly() {
        val intent = shortcutIntent(ACTION_HEARING_AIDS)
        launchShortcutAndAssertRendered(
            intent = intent,
            expectedTitle = LABEL_HEARING_AIDS,
            requireRecoveryOrInstruction = true,
        )
    }

    @Test
    fun shortcutEntryActivity_emptyIntent_handlesGracefullyWithoutCrashing() {
        val emptyIntent = Intent(appContext(), ShortcutEntryActivity::class.java)
        launchShortcutAndAssertRendered(
            intent = emptyIntent,
            expectedTitle = null,
            requireRecoveryOrInstruction = true,
        )
    }

    @Test
    fun shortcutEntryActivity_malformedIntent_handlesGracefullyWithoutCrashing() {
        val malformedIntent = Intent(appContext(), ShortcutEntryActivity::class.java).apply {
            action = "dev.itsinmyears.audioshortcut.action.UNKNOWN_ACTION"
            putExtra("dev.itsinmyears.audioshortcut.extra.TARGET", "NOT_A_VALID_TARGET")
        }
        launchShortcutAndAssertRendered(
            intent = malformedIntent,
            expectedTitle = null,
            requireRecoveryOrInstruction = true,
        )
    }

    private fun launchShortcutAndAssertRendered(
        intent: Intent,
        expectedTitle: String?,
        requireRecoveryOrInstruction: Boolean,
    ) {
        ActivityScenario.launch<ShortcutEntryActivity>(intent).use { scenario ->
            assertTrue(
                "ShortcutEntryActivity should remain alive without crashing",
                scenario.state.isAtLeast(Lifecycle.State.CREATED),
            )

            composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MS) {
                val texts = collectNonBlankUiTexts()
                val titleSatisfied = expectedTitle == null ||
                    texts.any { it.contains(expectedTitle, ignoreCase = true) }
                val recoverySatisfied = !requireRecoveryOrInstruction ||
                    texts.any { text ->
                        (expectedTitle == null || !text.equals(expectedTitle, ignoreCase = true)) &&
                            hasRecoveryOrInstructionCue(text)
                    }
                titleSatisfied && recoverySatisfied
            }

            val finalTexts = collectNonBlankUiTexts()
            assertTrue(
                "Expected non-empty UI content on ShortcutEntryActivity",
                finalTexts.isNotEmpty(),
            )
            if (expectedTitle != null) {
                assertTrue(
                    "Expected title containing '$expectedTitle' in $finalTexts",
                    finalTexts.any { it.contains(expectedTitle, ignoreCase = true) },
                )
            }
            if (requireRecoveryOrInstruction) {
                assertTrue(
                    "Expected recovery or instruction UI text in $finalTexts",
                    finalTexts.any { text ->
                        (expectedTitle == null || !text.equals(expectedTitle, ignoreCase = true)) &&
                            hasRecoveryOrInstructionCue(text)
                    },
                )
            }
        }
    }

    private fun assertAccessiblePrimaryControl(label: String) {
        val matcher = primaryActionControlMatcher(label)
        composeRule.waitUntil(timeoutMillis = UI_WAIT_TIMEOUT_MS) {
            composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }

        val control: SemanticsNodeInteraction = composeRule.onAllNodes(matcher)[0]
        runCatching { control.performScrollTo() }
        control.assertIsDisplayed()
        control.assertIsEnabled()
        control.assertHasClickAction()
        control.assertHeightIsAtLeast(MIN_TOUCH_TARGET_DP.dp)
        assertTrue(
            "Control '$label' must expose a non-blank TalkBack label",
            control.fetchSemanticsNode().hasTalkBackLabel(),
        )
    }

    private fun primaryActionControlMatcher(label: String): SemanticsMatcher {
        val exactTextMatch = hasClickAction() and hasText(label, substring = false, ignoreCase = false)
        val fallbackLabelMatch = hasClickAction() and
            (hasText(label, substring = true, ignoreCase = true) or
                hasContentDescription(label, substring = true, ignoreCase = true)) and
            hasText("Shortcut", substring = true, ignoreCase = true).not() and
            hasText("Add", substring = true, ignoreCase = true).not()
        return exactTextMatch or fallbackLabelMatch
    }

    private fun collectNonBlankUiTexts(): List<String> =
        composeRule.onAllNodes(hasAnyNonBlankSemanticsLabel())
            .fetchSemanticsNodes()
            .flatMap { node ->
                val textValues = node.config.getOrNull(SemanticsProperties.Text)
                    .orEmpty()
                    .map { it.text.trim() }
                val descValues = node.config.getOrNull(SemanticsProperties.ContentDescription)
                    .orEmpty()
                    .map { it.trim() }
                textValues + descValues
            }
            .filter { it.isNotEmpty() }
            .distinct()

    private fun hasAnyNonBlankSemanticsLabel(): SemanticsMatcher =
        SemanticsMatcher("has non-blank text or contentDescription") { node ->
            node.hasTalkBackLabel()
        }

    private fun SemanticsNode.hasTalkBackLabel(): Boolean {
        val descriptions = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        if (descriptions.any { it.isNotBlank() }) return true
        val texts = config.getOrNull(SemanticsProperties.Text).orEmpty()
        return texts.any { it.text.isNotBlank() }
    }

    private fun hasRecoveryOrInstructionCue(text: String): Boolean {
        val normalized = text.lowercase()
        return RECOVERY_KEYWORDS.any { keyword -> normalized.contains(keyword) } ||
            text.length >= MIN_INSTRUCTION_CHAR_LENGTH
    }

    private fun appContext(): Context = ApplicationProvider.getApplicationContext()

    private fun shortcutIntent(action: String): Intent =
        Intent(appContext(), ShortcutEntryActivity::class.java).apply {
            this.action = action
        }

    private companion object {
        const val ACTION_PHONE_SPEAKER = "dev.itsinmyears.audioshortcut.action.PHONE_SPEAKER"
        const val ACTION_HEARING_AIDS = "dev.itsinmyears.audioshortcut.action.HEARING_AIDS"
        const val LABEL_PHONE_SPEAKER = "Phone Speaker"
        const val LABEL_HEARING_AIDS = "Hearing Aids"
        const val MIN_TOUCH_TARGET_DP = 56
        const val MIN_INSTRUCTION_CHAR_LENGTH = 12
        const val UI_WAIT_TIMEOUT_MS = 5_000L

        val RECOVERY_KEYWORDS = listOf(
            "opened audio controls",
            "audio",
            "this phone",
            "speaker",
            "hearing",
            "try again",
            "open app",
            "done",
            "unavailable",
            "manual",
            "settings",
            "call",
        )
    }
}
