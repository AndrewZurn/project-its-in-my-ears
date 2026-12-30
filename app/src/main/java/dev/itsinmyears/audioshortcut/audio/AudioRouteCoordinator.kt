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
    private val ongoingCallOpener: () -> Boolean = {
        OutputSwitcherAccessibilityService.tryOpenActiveCallFromStatusBar()
    },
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

        if (target == RouteTarget.PhoneSpeaker && !state.hasBuiltInSpeaker) {
            return SwitchResult.Unavailable(
                "Built-in phone speaker was not detected on this device.",
            )
        }

        if (state.isPhoneCallActive) {
            return requestCallSwitch(target = target, state = state)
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

    private fun requestCallSwitch(
        target: RouteTarget,
        state: AudioEnvironmentState,
    ): SwitchResult {
        val foregroundActivity = activityProvider()
        val launchContext = foregroundActivity ?: fallbackContext
        val autoSwitchArmed = armCallAutoSwitchIfEnabled(target = target, state = state)

        // Prefer tapping the live SystemUI status-bar call chip, which jumps directly into the
        // active call screen (Phone InCallActivity or VoIP app like WhatsApp) instead of opening
        // Google Phone's Call Log / Home tab.
        val openedFromChip = autoSwitchArmed && runLauncherStep(fallback = false) {
            ongoingCallOpener()
        }
        if (openedFromChip) {
            return SwitchResult.NeedsUserAction(
                instruction = buildCallInstruction(
                    target = target,
                    state = state,
                    tier = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
                    autoSwitchArmed = true,
                ),
                openedControlLabel = LABEL_CALL_AUTO_SWITCHING,
                tierUsed = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
            )
        }

        // For VoIP calls (e.g., WhatsApp, Meet, Zoom), never fall back to opening the cellular Phone app.
        if (state.isVoipCallActive) {
            if (autoSwitchArmed) {
                autoSwitchController.disarm()
            }
            if (foregroundActivity != null) {
                val mediaAutoSwitchArmed = armAutoSwitchIfEnabled(target = target, state = state)
                val switcherOpened = runLauncherStep(fallback = false) {
                    launcher.tryShowSystemOutputSwitcher(foregroundActivity)
                }
                if (switcherOpened) {
                    return SwitchResult.NeedsUserAction(
                        instruction = buildCallInstruction(
                            target = target,
                            state = state,
                            tier = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
                            autoSwitchArmed = mediaAutoSwitchArmed,
                        ),
                        openedControlLabel = if (mediaAutoSwitchArmed) LABEL_AUTO_SWITCHING else LABEL_OPENED_CONTROLS,
                        tierUsed = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
                    )
                }
                if (mediaAutoSwitchArmed) {
                    autoSwitchController.disarm()
                }
            }
        } else {
            val callScreenOpened = runLauncherStep(fallback = false) {
                launcher.tryOpenCallScreen(launchContext)
            }
            if (callScreenOpened) {
                return SwitchResult.NeedsUserAction(
                    instruction = buildCallInstruction(
                        target = target,
                        state = state,
                        tier = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
                        autoSwitchArmed = autoSwitchArmed,
                    ),
                    openedControlLabel = if (autoSwitchArmed) LABEL_CALL_AUTO_SWITCHING else LABEL_OPENED_CALL_SCREEN,
                    tierUsed = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
                )
            }
            if (autoSwitchArmed) {
                autoSwitchController.disarm()
            }
        }

        if (runLauncherStep(fallback = false) { launcher.tryShowCallVolumePanel() }) {
            return SwitchResult.NeedsUserAction(
                instruction = buildCallInstruction(
                    target = target,
                    state = state,
                    tier = OutputSwitcherTier.VOLUME_PANEL,
                    autoSwitchArmed = false,
                ),
                openedControlLabel = LABEL_OPENED_CONTROLS,
                tierUsed = OutputSwitcherTier.VOLUME_PANEL,
            )
        }

        val openedSettingsAction = runLauncherStep(fallback = null) {
            launcher.tryOpenAudioSettings(launchContext)
        }
        if (openedSettingsAction != null) {
            return SwitchResult.NeedsUserAction(
                instruction = buildCallInstruction(
                    target = target,
                    state = state,
                    tier = OutputSwitcherTier.SYSTEM_SETTINGS,
                    autoSwitchArmed = false,
                ),
                openedControlLabel = LABEL_OPENED_SETTINGS,
                tierUsed = OutputSwitcherTier.SYSTEM_SETTINGS,
            )
        }

        return SwitchResult.NeedsUserAction(
            instruction = buildCallInstruction(
                target = target,
                state = state,
                tier = OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY,
                autoSwitchArmed = false,
            ),
            openedControlLabel = LABEL_MANUAL_STEPS,
            tierUsed = OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY,
        )
    }

    private fun armCallAutoSwitchIfEnabled(
        target: RouteTarget,
        state: AudioEnvironmentState,
    ): Boolean {
        if (!autoSwitchController.isAutoSwitchEnabled()) return false
        when (target) {
            RouteTarget.PhoneSpeaker -> autoSwitchController.armForCallTarget(
                targetKind = AutoSwitchTargetKind.PHONE_SPEAKER,
                activeDeviceName = state.activeCommunicationDeviceName,
            )
            RouteTarget.HearingAids -> autoSwitchController.armForCallTarget(
                targetKind = AutoSwitchTargetKind.HEARING_AIDS,
                deviceName = state.hearingAidName ?: autoSwitchController.lastKnownHearingAidName(),
                activeDeviceName = state.activeCommunicationDeviceName,
            )
            is RouteTarget.BluetoothDevice -> autoSwitchController.armForCallTarget(
                targetKind = AutoSwitchTargetKind.BLUETOOTH_DEVICE,
                deviceName = target.name,
                matchProductName = target.matchProductName,
                activeDeviceName = state.activeCommunicationDeviceName,
            )
        }
        return true
    }

    private fun buildCallInstruction(
        target: RouteTarget,
        state: AudioEnvironmentState,
        tier: OutputSwitcherTier,
        autoSwitchArmed: Boolean,
    ): String {
        val targetLabel = when (target) {
            RouteTarget.PhoneSpeaker -> "\"Speaker\""
            RouteTarget.HearingAids ->
                (state.hearingAidName ?: autoSwitchController.lastKnownHearingAidName())
                    ?.let { "your hearing aids ($it)" }
                    ?: "your hearing aids"
            is RouteTarget.BluetoothDevice -> "\"${target.name}\""
        }
        val micNote = when (target) {
            RouteTarget.PhoneSpeaker -> " This moves both call audio and microphone to your phone."
            RouteTarget.HearingAids ->
                if (state.hearingAidState == HearingAidConnectionState.CONNECTED_ASHA) {
                    " Call voice plays in your hearing aids and uses your phone mic."
                } else {
                    " If your hearing aids support LE Audio, both call audio and mic move together."
                }
            is RouteTarget.BluetoothDevice ->
                " Bluetooth call audio moves both speaker and microphone together."
        }
        val matchedConnected = if (target is RouteTarget.BluetoothDevice) {
            val matchKey = target.matchProductName?.trim()
            state.connectedBluetoothDevices.firstOrNull { detected ->
                detected.name.equals(target.name, ignoreCase = true) ||
                    (matchKey != null && detected.name.equals(matchKey, ignoreCase = true))
            }
        } else {
            null
        }
        val callSupportHint = if (target is RouteTarget.BluetoothDevice) {
            when {
                matchedConnected != null && !matchedConnected.supportsCallAudio ->
                    " Note: $targetLabel appears connected for media only — enable Phone calls in Bluetooth settings if supported."
                !target.isLikelyConnected ->
                    " If it is not listed, make sure it is turned on and paired for Phone calls in Bluetooth settings."
                else -> ""
            }
        } else {
            ""
        }

        if (autoSwitchArmed && tier == OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER) {
            return if (state.isVoipCallActive) {
                "Auto-selecting $targetLabel for your call app (like WhatsApp).$micNote$callSupportHint"
            } else {
                "Auto-selecting $targetLabel on your phone call screen.$micNote$callSupportHint"
            }
        }

        val base = when (tier) {
            OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER ->
                if (state.isVoipCallActive) {
                    "Select $targetLabel in audio controls, or switch in your call app (like WhatsApp)."
                } else {
                    "Tap Audio or Speaker on your call screen and choose $targetLabel."
                }
            OutputSwitcherTier.VOLUME_PANEL ->
                if (state.isVoipCallActive) {
                    "Return to your call app (like WhatsApp), tap Speaker or Bluetooth, and choose $targetLabel."
                } else {
                    "Return to your call screen, tap Audio or Speaker, and choose $targetLabel."
                }
            OutputSwitcherTier.SYSTEM_SETTINGS ->
                "In Settings, check that $targetLabel is enabled for Phone calls, then choose it on your call screen."
            OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY ->
                if (state.isVoipCallActive) {
                    "Open your call app (like WhatsApp), tap Speaker or Bluetooth, and choose $targetLabel."
                } else {
                    "Open your active phone call screen, tap Audio or Speaker, and choose $targetLabel."
                }
        }
        return base + micNote + callSupportHint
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
        private const val LABEL_OPENED_CALL_SCREEN = "Opened call screen"
        private const val LABEL_AUTO_SWITCHING = "Selecting audio output…"
        private const val LABEL_CALL_AUTO_SWITCHING = "Switching call audio…"
        private const val LABEL_OPENED_SETTINGS = "Opened audio settings"
        private const val LABEL_MANUAL_STEPS = "Manual steps required"
    }
}
