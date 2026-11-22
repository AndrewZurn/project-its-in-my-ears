package dev.itsinmyears.audioshortcut.audio

import android.app.Activity
import android.content.Context
import android.provider.Settings
import dev.itsinmyears.audioshortcut.domain.AudioEnvironmentState
import dev.itsinmyears.audioshortcut.domain.AudioOutputController
import dev.itsinmyears.audioshortcut.domain.AudioRouteTarget
import dev.itsinmyears.audioshortcut.domain.HearingAidConnectionState
import dev.itsinmyears.audioshortcut.domain.OutputSwitcherTier
import dev.itsinmyears.audioshortcut.domain.SwitchResult
import kotlinx.coroutines.CancellationException

/**
 * Coordinates pre-flight safety guards and the tiered assisted-switching fallback strategy.
 * Never claims [SwitchResult.Switched] for unverified control launches and never disconnects
 * Bluetooth hearing aids.
 */
class AudioRouteCoordinator(
    private val environmentSource: EnvironmentStatusSource,
    private val launcher: OutputControlLauncher,
    private val activityProvider: () -> Activity?,
    private val fallbackContext: Context,
) : AudioOutputController {

    override suspend fun switchToPhoneSpeaker(): SwitchResult =
        requestSwitch(AudioRouteTarget.PHONE_SPEAKER)

    override suspend fun switchToHearingAids(): SwitchResult =
        requestSwitch(AudioRouteTarget.HEARING_AIDS)

    private fun requestSwitch(target: AudioRouteTarget): SwitchResult {
        val state = environmentSource.snapshot()

        if (state.isPhoneCallActive) {
            return SwitchResult.Unavailable(
                "You are on a phone call. This app only switches media audio — use the Speaker button on your call screen.",
            )
        }
        if (target == AudioRouteTarget.HEARING_AIDS &&
            state.hearingAidState == HearingAidConnectionState.DISCONNECTED
        ) {
            return SwitchResult.Unavailable(
                "No hearing aids are connected. Make sure they are turned on and paired in Bluetooth settings.",
            )
        }
        if (target == AudioRouteTarget.PHONE_SPEAKER && !state.hasBuiltInSpeaker) {
            return SwitchResult.Unavailable(
                "Built-in phone speaker was not detected on this device.",
            )
        }

        val foregroundActivity = activityProvider()
        if (foregroundActivity != null &&
            runLauncherStep(fallback = false) { launcher.tryShowSystemOutputSwitcher(foregroundActivity) }
        ) {
            return assistedResult(
                target = target,
                tier = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
                openedControlLabel = LABEL_OPENED_CONTROLS,
                state = state,
            )
        }

        if (runLauncherStep(fallback = false) { launcher.tryShowVolumePanel() }) {
            return assistedResult(
                target = target,
                tier = OutputSwitcherTier.VOLUME_PANEL,
                openedControlLabel = LABEL_OPENED_CONTROLS,
                state = state,
            )
        }

        val launchContext = foregroundActivity ?: fallbackContext
        val openedSettingsAction = runLauncherStep(fallback = null) {
            launcher.tryOpenAudioSettings(launchContext)
        }
        if (openedSettingsAction != null) {
            return assistedResult(
                target = target,
                tier = OutputSwitcherTier.SYSTEM_SETTINGS,
                openedControlLabel = LABEL_OPENED_SETTINGS,
                state = state,
                settingsAction = openedSettingsAction,
            )
        }

        return assistedResult(
            target = target,
            tier = OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY,
            openedControlLabel = LABEL_MANUAL_STEPS,
            state = state,
        )
    }

    private fun assistedResult(
        target: AudioRouteTarget,
        tier: OutputSwitcherTier,
        openedControlLabel: String,
        state: AudioEnvironmentState,
        settingsAction: String? = null,
    ): SwitchResult.NeedsUserAction = SwitchResult.NeedsUserAction(
        instruction = buildInstruction(
            target = target,
            tier = tier,
            state = state,
            settingsAction = settingsAction,
        ),
        openedControlLabel = openedControlLabel,
        tierUsed = tier,
    )

    private inline fun <T> runLauncherStep(fallback: T, block: () -> T): T =
        try {
            block()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            fallback
        }

    private fun buildInstruction(
        target: AudioRouteTarget,
        tier: OutputSwitcherTier,
        state: AudioEnvironmentState,
        settingsAction: String? = null,
    ): String {
        val targetLabel = when (target) {
            AudioRouteTarget.PHONE_SPEAKER -> "\"This phone\""
            AudioRouteTarget.HEARING_AIDS ->
                state.hearingAidName?.let { "your hearing aids ($it)" } ?: "your hearing aids"
        }

        return when (tier) {
            OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER -> {
                if (state.isMediaLikelyActive) {
                    "Select $targetLabel in audio controls."
                } else {
                    "No active media found. Start playback or select $targetLabel in audio controls."
                }
            }
            OutputSwitcherTier.VOLUME_PANEL -> {
                if (state.isMediaLikelyActive) {
                    "Tap the output selector in the volume panel and choose $targetLabel."
                } else {
                    "No active media found. Start playback, or tap the output selector in the volume panel and choose $targetLabel."
                }
            }
            OutputSwitcherTier.SYSTEM_SETTINGS -> {
                val settingsStep = when (settingsAction) {
                    Settings.ACTION_SOUND_SETTINGS ->
                        "In Sound settings, open Media or output options and choose $targetLabel."
                    Settings.ACTION_BLUETOOTH_SETTINGS ->
                        "In Bluetooth settings, open your hearing aids' options to choose $targetLabel for media."
                    Settings.ACTION_ACCESSIBILITY_SETTINGS ->
                        "In Accessibility settings, open Hearing devices to check media output for $targetLabel."
                    else ->
                        "In Settings, choose $targetLabel for media playback."
                }
                if (state.isMediaLikelyActive) {
                    settingsStep
                } else {
                    "No active media found. Start playback, then follow this step: $settingsStep"
                }
            }
            OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY -> {
                if (state.isMediaLikelyActive) {
                    "Press a volume button on the side of your phone, tap the output selector in the volume slider, and choose $targetLabel."
                } else {
                    "No active media found. Start playback, then press a volume button on the side of your phone, tap the output selector, and choose $targetLabel."
                }
            }
        }
    }

    companion object {
        private const val LABEL_OPENED_CONTROLS = "Opened audio controls"
        private const val LABEL_OPENED_SETTINGS = "Opened audio settings"
        private const val LABEL_MANUAL_STEPS = "Manual steps required"
    }
}
