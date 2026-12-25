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
    private val autoSwitchController: AutoSwitchController = NoOpAutoSwitchController,
) : AudioOutputController {

    override suspend fun switchToPhoneSpeaker(): SwitchResult =
        requestSwitch(RouteTarget.PhoneSpeaker)

    override suspend fun switchToHearingAids(): SwitchResult =
        requestSwitch(RouteTarget.HearingAids)

    override suspend fun switchToBluetoothDevice(
        deviceName: String,
        isLikelyConnected: Boolean,
    ): SwitchResult = switchToBluetoothDevice(
        deviceName = deviceName,
        isLikelyConnected = isLikelyConnected,
        matchProductName = null,
    )

    override suspend fun switchToBluetoothDevice(
        deviceName: String,
        isLikelyConnected: Boolean,
        matchProductName: String?,
    ): SwitchResult = requestSwitch(
        RouteTarget.BluetoothDevice(
            name = deviceName.trim().ifEmpty { "Bluetooth device" },
            isLikelyConnected = isLikelyConnected,
            matchProductName = matchProductName?.trim()?.takeIf { it.isNotEmpty() },
        ),
    )

    fun openBluetoothSettings(): Boolean {
        val launchContext = activityProvider() ?: fallbackContext
        return runLauncherStep(fallback = false) {
            launcher.tryOpenBluetoothSettings(launchContext)
        }
    }

    private sealed interface RouteTarget {
        data object PhoneSpeaker : RouteTarget
        data object HearingAids : RouteTarget
        data class BluetoothDevice(
            val name: String,
            val isLikelyConnected: Boolean,
            val matchProductName: String? = null,
        ) : RouteTarget
    }

    private fun requestSwitch(target: RouteTarget): SwitchResult {
        val state = environmentSource.snapshot()

        if (state.isPhoneCallActive) {
            return SwitchResult.Unavailable(
                "You are on a phone call. This app only switches media audio — use the Speaker button on your call screen.",
            )
        }
        if (target == RouteTarget.PhoneSpeaker && !state.hasBuiltInSpeaker) {
            return SwitchResult.Unavailable(
                "Built-in phone speaker was not detected on this device.",
            )
        }

        val foregroundActivity = activityProvider()
        if (foregroundActivity != null) {
            val autoSwitchArmed = armAutoSwitchIfEnabled(target = target, state = state)
            val switcherOpened = runLauncherStep(fallback = false) {
                launcher.tryShowSystemOutputSwitcher(foregroundActivity)
            }
            if (switcherOpened) {
                return assistedResult(
                    target = target,
                    tier = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
                    openedControlLabel = if (autoSwitchArmed) LABEL_AUTO_SWITCHING else LABEL_OPENED_CONTROLS,
                    state = state,
                    autoSwitchArmed = autoSwitchArmed,
                )
            }
            if (autoSwitchArmed) {
                autoSwitchController.disarm()
            }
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

    private fun armAutoSwitchIfEnabled(
        target: RouteTarget,
        state: AudioEnvironmentState,
    ): Boolean {
        if (!autoSwitchController.isAutoSwitchEnabled()) return false
        when (target) {
            RouteTarget.PhoneSpeaker -> autoSwitchController.armForPhoneSpeaker()
            RouteTarget.HearingAids -> autoSwitchController.armForHearingAids(
                state.hearingAidName ?: autoSwitchController.lastKnownHearingAidName(),
            )
            is RouteTarget.BluetoothDevice -> autoSwitchController.armForBluetoothDevice(
                deviceName = target.name,
                matchProductName = target.matchProductName,
            )
        }
        return true
    }

    private fun assistedResult(
        target: RouteTarget,
        tier: OutputSwitcherTier,
        openedControlLabel: String,
        state: AudioEnvironmentState,
        settingsAction: String? = null,
        autoSwitchArmed: Boolean = false,
    ): SwitchResult.NeedsUserAction = SwitchResult.NeedsUserAction(
        instruction = buildInstruction(
            target = target,
            tier = tier,
            state = state,
            settingsAction = settingsAction,
            autoSwitchArmed = autoSwitchArmed,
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
        target: RouteTarget,
        tier: OutputSwitcherTier,
        state: AudioEnvironmentState,
        settingsAction: String? = null,
        autoSwitchArmed: Boolean = false,
    ): String {
        val targetLabel = when (target) {
            RouteTarget.PhoneSpeaker -> "\"This phone\""
            RouteTarget.HearingAids ->
                (state.hearingAidName ?: autoSwitchController.lastKnownHearingAidName())
                    ?.let { "your hearing aids ($it)" }
                    ?: "your hearing aids"
            is RouteTarget.BluetoothDevice -> "\"${target.name}\""
        }
        if (autoSwitchArmed && tier == OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER) {
            return if (state.isMediaLikelyActive) {
                "Auto-selecting $targetLabel in Android audio controls."
            } else {
                "No active media found. Attempting to select $targetLabel in Android audio controls."
            }
        }
        val disconnectedHearingAidHint = if (target == RouteTarget.HearingAids &&
            state.hearingAidState == HearingAidConnectionState.DISCONNECTED
        ) {
            " If they are not listed, open Bluetooth settings to connect them."
        } else {
            ""
        }
        val disconnectedBluetoothHint = if (target is RouteTarget.BluetoothDevice && !target.isLikelyConnected) {
            " If it is not listed, make sure it is turned on and paired in Bluetooth settings."
        } else {
            ""
        }

        val baseInstruction = when (tier) {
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
                        if (target is RouteTarget.BluetoothDevice) {
                            "In Bluetooth settings, make sure $targetLabel is connected and set for media."
                        } else {
                            "In Bluetooth settings, open your hearing aids' options to choose $targetLabel for media."
                        }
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
        return baseInstruction + disconnectedHearingAidHint + disconnectedBluetoothHint
    }

    companion object {
        private const val LABEL_OPENED_CONTROLS = "Opened audio controls"
        private const val LABEL_AUTO_SWITCHING = "Selecting audio output…"
        private const val LABEL_OPENED_SETTINGS = "Opened audio settings"
        private const val LABEL_MANUAL_STEPS = "Manual steps required"
    }
}
