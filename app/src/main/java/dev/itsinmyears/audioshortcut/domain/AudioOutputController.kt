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

/** Category used to display a clear icon for a user-saved Bluetooth audio device. */
enum class SavedDeviceKind {
    SPEAKER,
    HEADPHONES,
    OTHER_BLUETOOTH,
}

/** A user-saved Bluetooth output device retained locally in the app list. */
data class SavedBluetoothDevice(
    val id: String,
    val name: String,
    val kind: SavedDeviceKind = SavedDeviceKind.SPEAKER,
    val matchProductName: String? = null,
)

/** A Bluetooth audio output device currently reported by [android.media.AudioManager]. */
data class DetectedBluetoothDevice(
    val name: String,
    val suggestedKind: SavedDeviceKind = SavedDeviceKind.SPEAKER,
    val supportsCallAudio: Boolean = false,
)

/** Result of trying to save a Bluetooth device into the local app list. */
sealed interface SaveDeviceResult {
    data class Saved(val device: SavedBluetoothDevice) : SaveDeviceResult
    data object Duplicate : SaveDeviceResult
    data object InvalidName : SaveDeviceResult
}

/** Local persistence contract for user-saved Bluetooth output devices. */
interface SavedDeviceStore {
    fun observeDevices(): Flow<List<SavedBluetoothDevice>>
    fun getDevices(): List<SavedBluetoothDevice>
    fun addDevice(
        name: String,
        kind: SavedDeviceKind = SavedDeviceKind.SPEAKER,
        matchProductName: String? = null,
    ): SaveDeviceResult
    fun removeDevice(id: String): Boolean
}

/** Returns true when [device] matches a currently connected Bluetooth output device. */
fun SavedBluetoothDevice.isLikelyConnected(connectedDevices: List<DetectedBluetoothDevice>): Boolean {
    val targetMatch = matchProductName?.trim()?.takeIf { it.isNotEmpty() }
    val targetName = name.trim()
    return connectedDevices.any { detected ->
        val detectedName = detected.name.trim()
        detectedName.isNotEmpty() && (
            (targetMatch != null && detectedName.equals(targetMatch, ignoreCase = true)) ||
                detectedName.equals(targetName, ignoreCase = true)
            )
    }
}

/** Snapshot of current audio devices, call state, and best switching tier. */
data class AudioEnvironmentState(
    val hearingAidState: HearingAidConnectionState = HearingAidConnectionState.DISCONNECTED,
    val hearingAidName: String? = null,
    val isMediaLikelyActive: Boolean = false,
    val isPhoneCallActive: Boolean = false,
    val isVoipCallActive: Boolean = false,
    val hasBuiltInSpeaker: Boolean = true,
    val bestAvailableTier: OutputSwitcherTier = OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY,
    val connectedBluetoothDevices: List<DetectedBluetoothDevice> = emptyList(),
    val activeCommunicationDeviceName: String? = null,
    val activeCommunicationDeviceType: Int? = null,
    val activeInputDeviceName: String? = null,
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
    val communicationDeviceSummary: String = "None",
    val inputDevicesSummary: List<String> = emptyList(),
)

/** Entry point for switching media audio toward the phone speaker, hearing aids, or saved Bluetooth devices. */
interface AudioOutputController {
    suspend fun switchToPhoneSpeaker(): SwitchResult
    suspend fun switchToHearingAids(): SwitchResult
    suspend fun switchToBluetoothDevice(
        deviceName: String,
        isLikelyConnected: Boolean = false,
    ): SwitchResult = SwitchResult.NeedsUserAction(
        instruction = "Select \"$deviceName\" in audio controls.",
        openedControlLabel = "Opened audio controls",
        tierUsed = OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY,
    )
    suspend fun switchToBluetoothDevice(
        deviceName: String,
        isLikelyConnected: Boolean,
        matchProductName: String?,
    ): SwitchResult = switchToBluetoothDevice(
        deviceName = deviceName,
        isLikelyConnected = isLikelyConnected,
    )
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
    val savedDeviceStore: SavedDeviceStore
        get() = EmptySavedDeviceStore
    fun observeEnvironmentState(): Flow<AudioEnvironmentState>
    fun currentEnvironmentState(): AudioEnvironmentState? = null
    fun buildDiagnosticReport(): DiagnosticReport
    fun openBluetoothSettings(): Boolean = false
}

private object EmptySavedDeviceStore : SavedDeviceStore {
    override fun observeDevices(): Flow<List<SavedBluetoothDevice>> =
        kotlinx.coroutines.flow.flowOf(emptyList())

    override fun getDevices(): List<SavedBluetoothDevice> = emptyList()

    override fun addDevice(
        name: String,
        kind: SavedDeviceKind,
        matchProductName: String?,
    ): SaveDeviceResult = SaveDeviceResult.InvalidName

    override fun removeDevice(id: String): Boolean = false
}
