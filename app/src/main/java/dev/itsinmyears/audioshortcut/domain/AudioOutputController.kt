package dev.itsinmyears.audioshortcut.domain

import kotlinx.coroutines.flow.Flow

/** Desired media audio output target for user-initiated switching. */
enum class AudioRouteTarget {
    PHONE_SPEAKER,
    HEARING_AIDS,
}

/** Observed hearing-aid connection transport and status using public audio APIs. */
enum class HearingAidConnectionState {
    CONNECTED_ASHA,
    CONNECTED_LE_AUDIO,
    CONNECTED_UNKNOWN_PROTOCOL,
    DISCONNECTED,
}

/** Ranked assisted-switching control surfaces available on the device. */
enum class OutputSwitcherTier {
    SYSTEM_OUTPUT_SWITCHER,
    VOLUME_PANEL,
    SYSTEM_SETTINGS,
    MANUAL_INSTRUCTIONS_ONLY,
}

/** Result of requesting or checking a pinned home-screen shortcut. */
enum class PinShortcutOutcome {
    REQUESTED,
    ALREADY_PINNED,
    UNSUPPORTED_BY_LAUNCHER,
    FAILED,
}

/** Snapshot of current audio devices, call state, and best switching tier. */
data class AudioEnvironmentState(
    val hearingAidState: HearingAidConnectionState = HearingAidConnectionState.DISCONNECTED,
    val hearingAidName: String? = null,
    val isMediaLikelyActive: Boolean = false,
    val isPhoneCallActive: Boolean = false,
    val hasBuiltInSpeaker: Boolean = true,
    val bestAvailableTier: OutputSwitcherTier = OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY,
)

/** Local-only diagnostic summary for troubleshooting real-device behavior. */
data class DiagnosticReport(
    val deviceManufacturer: String,
    val deviceModel: String,
    val androidRelease: String,
    val sdkInt: Int,
    val supportsSystemOutputSwitcher: Boolean,
    val resolvableSettingsActions: List<String>,
    val outputDevicesSummary: List<String>,
    val audioModeDescription: String,
    val isMusicActive: Boolean,
    val activePlaybackCount: Int,
)

/** Entry point for switching media audio toward the phone speaker or hearing aids. */
interface AudioOutputController {
    suspend fun switchToPhoneSpeaker(): SwitchResult
    suspend fun switchToHearingAids(): SwitchResult
}

/** Outcome of a route switch attempt, distinguishing verified switches from assisted prompts. */
sealed interface SwitchResult {
    data object Switched : SwitchResult
    data class NeedsUserAction(
        val instruction: String,
        val openedControlLabel: String = "Opened audio controls",
        val tierUsed: OutputSwitcherTier = OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY,
    ) : SwitchResult
    data class Unavailable(val reason: String) : SwitchResult
}

/** Platform abstraction for checking and pinning home-screen shortcuts. */
interface ShortcutPinningController {
    fun isPinningSupported(): Boolean
    fun requestPinPhoneSpeaker(): PinShortcutOutcome
    fun requestPinHearingAids(): PinShortcutOutcome
}

/** Top-level host contract binding domain controllers and environment observation. */
interface AppHost {
    val audioOutputController: AudioOutputController
    val shortcutPinningController: ShortcutPinningController
    fun observeEnvironmentState(): Flow<AudioEnvironmentState>
    fun buildDiagnosticReport(): DiagnosticReport
}
