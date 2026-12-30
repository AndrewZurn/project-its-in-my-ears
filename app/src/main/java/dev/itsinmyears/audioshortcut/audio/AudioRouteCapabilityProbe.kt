package dev.itsinmyears.audioshortcut.audio

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import dev.itsinmyears.audioshortcut.domain.DiagnosticReport
import dev.itsinmyears.audioshortcut.domain.OutputSwitcherTier

/**
 * Probes public Android capabilities for assisted audio output switching and builds local-only
 * diagnostic reports without privileged permissions or hidden APIs.
 */
class AudioRouteCapabilityProbe(
    private val packageManager: PackageManager,
    internal val sdkInt: Int = Build.VERSION.SDK_INT,
) {
    constructor(
        context: Context,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ) : this(
        packageManager = context.packageManager,
        sdkInt = sdkInt,
    )

    /** Returns true on Android 14+ (API 34+), where MediaRouter2.showSystemOutputSwitcher exists. */
    fun supportsSystemOutputSwitcher(): Boolean =
        sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    /**
     * Resolves the highest-priority public Settings Intent available on this device, or null if
     * none of the supported Settings actions resolve.
     */
    fun resolveFirstAudioSettingsIntent(): Intent? =
        CANDIDATE_SETTINGS_ACTIONS
            .asSequence()
            .map(::Intent)
            .firstOrNull(::isIntentResolvable)

    /** Returns all supported public Settings actions that resolve on this device, in priority order. */
    fun resolvableSettingsActions(): List<String> =
        CANDIDATE_SETTINGS_ACTIONS.filter { action ->
            isIntentResolvable(Intent(action))
        }

    /** Computes the highest-ranked assisted output-switching tier expected to work on this device. */
    fun bestAvailableTier(
        hasResolvableSettings: Boolean = resolveFirstAudioSettingsIntent() != null,
        hasAudioManager: Boolean = true,
    ): OutputSwitcherTier = when {
        supportsSystemOutputSwitcher() -> OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER
        hasAudioManager -> OutputSwitcherTier.VOLUME_PANEL
        hasResolvableSettings -> OutputSwitcherTier.SYSTEM_SETTINGS
        else -> OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY
    }

    /** Captures a local-only diagnostic snapshot for troubleshooting real-Pixel behavior. */
    fun buildDiagnosticReport(audioManager: AudioManager?): DiagnosticReport {
        val outputDevicesSummary = audioManager
            ?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            ?.map(::formatDeviceSummary)
            .orEmpty()

        val inputDevicesSummary = audioManager
            ?.getDevices(AudioManager.GET_DEVICES_INPUTS)
            ?.map(::formatDeviceSummary)
            .orEmpty()

        val communicationDeviceSummary = audioManager
            ?.let { manager -> runCatching { manager.communicationDevice }.getOrNull() }
            ?.let(::formatDeviceSummary)
            ?: "None"

        val audioModeDescription = audioManager?.let {
            describeAudioMode(mode = it.mode, sdkInt = sdkInt)
        } ?: "AUDIO_MANAGER_UNAVAILABLE"

        return DiagnosticReport(
            deviceManufacturer = Build.MANUFACTURER.orEmpty(),
            deviceModel = Build.MODEL.orEmpty(),
            androidRelease = Build.VERSION.RELEASE.orEmpty(),
            sdkInt = sdkInt,
            supportsSystemOutputSwitcher = supportsSystemOutputSwitcher(),
            resolvableSettingsActions = resolvableSettingsActions(),
            outputDevicesSummary = outputDevicesSummary,
            audioModeDescription = audioModeDescription,
            isMusicActive = audioManager?.isMusicActive ?: false,
            activePlaybackCount = audioManager?.activePlaybackConfigurations?.size ?: 0,
            communicationDeviceSummary = communicationDeviceSummary,
            inputDevicesSummary = inputDevicesSummary,
        )
    }

    private fun isIntentResolvable(intent: Intent): Boolean {
        val resolved = if (sdkInt >= Build.VERSION_CODES.TIRAMISU &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            packageManager.resolveActivity(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return resolved != null
    }

    private fun formatDeviceSummary(device: AudioDeviceInfo): String {
        val productName = device.productName?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: "Unnamed"
        return "${typeLabel(device.type)} ($productName)"
    }

    @SuppressLint("InlinedApi")
    internal fun typeLabel(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Built-in Speaker"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> "Built-in Speaker (Safe)"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Built-in Earpiece"
        AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Built-in Mic"
        AudioDeviceInfo.TYPE_HEARING_AID -> "Hearing Aid (ASHA)"
        AudioDeviceInfo.TYPE_BLE_HEADSET -> "LE Audio Headset"
        AudioDeviceInfo.TYPE_BLE_SPEAKER -> "LE Audio Speaker"
        AudioDeviceInfo.TYPE_BLE_BROADCAST -> "LE Audio Broadcast"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth SCO"
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headset"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired Headphones"
        AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Headset"
        AudioDeviceInfo.TYPE_USB_DEVICE -> "USB Audio Device"
        AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB Audio Accessory"
        AudioDeviceInfo.TYPE_HDMI -> "HDMI"
        AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI ARC"
        AudioDeviceInfo.TYPE_HDMI_EARC -> "HDMI eARC"
        AudioDeviceInfo.TYPE_DOCK -> "Dock"
        AudioDeviceInfo.TYPE_DOCK_ANALOG -> "Dock (Analog)"
        AudioDeviceInfo.TYPE_LINE_ANALOG -> "Line Analog"
        AudioDeviceInfo.TYPE_LINE_DIGITAL -> "Line Digital"
        AudioDeviceInfo.TYPE_AUX_LINE -> "AUX Line"
        AudioDeviceInfo.TYPE_TELEPHONY -> "Telephony"
        AudioDeviceInfo.TYPE_UNKNOWN -> "Unknown"
        else -> "Type $type"
    }

    companion object {
        /** Public Settings actions checked in priority order; avoids hidden/deprecated actions. */
        val CANDIDATE_SETTINGS_ACTIONS: List<String> = listOf(
            Settings.ACTION_SOUND_SETTINGS,
            Settings.ACTION_BLUETOOTH_SETTINGS,
            Settings.ACTION_ACCESSIBILITY_SETTINGS,
        )
    }
}

@SuppressLint("InlinedApi")
internal fun describeAudioMode(mode: Int, sdkInt: Int = Build.VERSION.SDK_INT): String = when {
    mode == AudioManager.MODE_NORMAL -> "MODE_NORMAL"
    mode == AudioManager.MODE_RINGTONE -> "MODE_RINGTONE"
    mode == AudioManager.MODE_IN_CALL -> "MODE_IN_CALL"
    mode == AudioManager.MODE_IN_COMMUNICATION -> "MODE_IN_COMMUNICATION"
    mode == AudioManager.MODE_CALL_SCREENING -> "MODE_CALL_SCREENING"
    sdkInt >= Build.VERSION_CODES.TIRAMISU && mode == AudioManager.MODE_CALL_REDIRECT ->
        "MODE_CALL_REDIRECT"
    sdkInt >= Build.VERSION_CODES.TIRAMISU && mode == AudioManager.MODE_COMMUNICATION_REDIRECT ->
        "MODE_COMMUNICATION_REDIRECT"
    else -> "MODE_UNKNOWN ($mode)"
}
