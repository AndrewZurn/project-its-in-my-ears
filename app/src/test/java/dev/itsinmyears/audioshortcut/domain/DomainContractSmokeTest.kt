package dev.itsinmyears.audioshortcut.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainContractSmokeTest {

    @Test
    fun `frozen enums expose expected values`() {
        assertEquals(
            listOf(AudioRouteTarget.PHONE_SPEAKER, AudioRouteTarget.HEARING_AIDS),
            AudioRouteTarget.entries,
        )
        assertEquals(
            listOf(
                HearingAidConnectionState.CONNECTED_ASHA,
                HearingAidConnectionState.CONNECTED_LE_AUDIO,
                HearingAidConnectionState.CONNECTED_UNKNOWN_PROTOCOL,
                HearingAidConnectionState.DISCONNECTED,
            ),
            HearingAidConnectionState.entries,
        )
        assertEquals(
            listOf(
                OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
                OutputSwitcherTier.VOLUME_PANEL,
                OutputSwitcherTier.SYSTEM_SETTINGS,
                OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY,
            ),
            OutputSwitcherTier.entries,
        )
        assertEquals(
            listOf(
                PinShortcutOutcome.REQUESTED,
                PinShortcutOutcome.ALREADY_PINNED,
                PinShortcutOutcome.UNSUPPORTED_BY_LAUNCHER,
                PinShortcutOutcome.FAILED,
            ),
            PinShortcutOutcome.entries,
        )
    }

    @Test
    fun `state and result defaults match frozen contracts`() {
        val defaultState = AudioEnvironmentState()
        assertEquals(HearingAidConnectionState.DISCONNECTED, defaultState.hearingAidState)
        assertNull(defaultState.hearingAidName)
        assertFalse(defaultState.isMediaLikelyActive)
        assertFalse(defaultState.isPhoneCallActive)
        assertTrue(defaultState.hasBuiltInSpeaker)
        assertEquals(OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY, defaultState.bestAvailableTier)

        val needsUserAction = SwitchResult.NeedsUserAction(instruction = "Select This phone.")
        assertEquals("Select This phone.", needsUserAction.instruction)
        assertEquals("Opened audio controls", needsUserAction.openedControlLabel)
        assertEquals(OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY, needsUserAction.tierUsed)

        val unavailable = SwitchResult.Unavailable("No output device")
        assertEquals("No output device", unavailable.reason)
        assertEquals(SwitchResult.Switched, SwitchResult.Switched)
    }

    @Test
    fun `app host and controller contracts work asynchronously`() = runTest {
        val expectedReport = DiagnosticReport(
            deviceManufacturer = "Google",
            deviceModel = "Pixel",
            androidRelease = "15",
            sdkInt = 35,
            supportsSystemOutputSwitcher = true,
            resolvableSettingsActions = listOf("android.settings.SOUND_SETTINGS"),
            outputDevicesSummary = listOf("Built-in Speaker", "Hearing Aid (ASHA)"),
            audioModeDescription = "MODE_NORMAL",
            isMusicActive = true,
            activePlaybackCount = 1,
        )
        val expectedState = AudioEnvironmentState(
            hearingAidState = HearingAidConnectionState.CONNECTED_ASHA,
            hearingAidName = "Hearing Aid",
            isMediaLikelyActive = true,
            isPhoneCallActive = false,
            hasBuiltInSpeaker = true,
            bestAvailableTier = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
        )

        val fakeHost = object : AppHost {
            override val audioOutputController: AudioOutputController = object : AudioOutputController {
                override suspend fun switchToPhoneSpeaker(): SwitchResult =
                    SwitchResult.NeedsUserAction(
                        instruction = "Choose This phone",
                        tierUsed = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
                    )

                override suspend fun switchToHearingAids(): SwitchResult =
                    SwitchResult.NeedsUserAction(
                        instruction = "Choose Hearing Aid",
                        tierUsed = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
                    )
            }

            override val shortcutPinningController: ShortcutPinningController =
                object : ShortcutPinningController {
                    override fun isPinningSupported(): Boolean = true
                    override fun requestPinPhoneSpeaker(): PinShortcutOutcome = PinShortcutOutcome.REQUESTED
                    override fun requestPinHearingAids(): PinShortcutOutcome = PinShortcutOutcome.ALREADY_PINNED
                }

            override fun observeEnvironmentState(): Flow<AudioEnvironmentState> = flowOf(expectedState)

            override fun buildDiagnosticReport(): DiagnosticReport = expectedReport
        }

        val speakerResult = fakeHost.audioOutputController.switchToPhoneSpeaker()
        assertTrue(speakerResult is SwitchResult.NeedsUserAction)
        assertEquals(
            OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
            (speakerResult as SwitchResult.NeedsUserAction).tierUsed,
        )
        assertEquals(
            PinShortcutOutcome.REQUESTED,
            fakeHost.shortcutPinningController.requestPinPhoneSpeaker(),
        )
        assertEquals(
            PinShortcutOutcome.ALREADY_PINNED,
            fakeHost.shortcutPinningController.requestPinHearingAids(),
        )
        assertTrue(fakeHost.shortcutPinningController.isPinningSupported())
        assertEquals(expectedState, fakeHost.observeEnvironmentState().first())
        assertEquals(expectedReport, fakeHost.buildDiagnosticReport())
    }
}
