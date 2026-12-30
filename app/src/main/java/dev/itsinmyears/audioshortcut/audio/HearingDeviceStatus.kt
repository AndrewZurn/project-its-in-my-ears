package dev.itsinmyears.audioshortcut.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import dev.itsinmyears.audioshortcut.domain.AudioEnvironmentState
import dev.itsinmyears.audioshortcut.domain.DetectedBluetoothDevice
import dev.itsinmyears.audioshortcut.domain.HearingAidConnectionState
import dev.itsinmyears.audioshortcut.domain.OutputSwitcherTier
import dev.itsinmyears.audioshortcut.domain.SavedDeviceKind
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** Read-only source of current and observed hearing-aid, speaker, call, and media status. */
interface EnvironmentStatusSource {
    fun snapshot(): AudioEnvironmentState
    fun observe(): Flow<AudioEnvironmentState>
}

/** Lightweight representation of an output device for pure unit-testable state mapping. */
internal data class OutputDeviceDescriptor(
    val type: Int,
    val productName: String? = null,
)

/**
 * Observes hearing-aid connection transport, built-in speaker availability, active phone calls,
 * and likely media playback using public [AudioManager] APIs without dangerous permissions or
 * background services.
 */
class HearingDeviceStatus internal constructor(
    private val audioManager: AudioManager?,
    private val capabilityProbe: AudioRouteCapabilityProbe,
    private val mainLooperProvider: () -> Looper?,
) : EnvironmentStatusSource {

    constructor(
        context: Context,
        capabilityProbe: AudioRouteCapabilityProbe,
    ) : this(
        audioManager = (context.applicationContext ?: context).getSystemService(AudioManager::class.java),
        capabilityProbe = capabilityProbe,
        mainLooperProvider = { Looper.getMainLooper() },
    )

    override fun snapshot(): AudioEnvironmentState {
        val manager = audioManager
            ?: return AudioEnvironmentState(
                hasBuiltInSpeaker = false,
                bestAvailableTier = capabilityProbe.bestAvailableTier(hasAudioManager = false),
            )

        val devices = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { device ->
            OutputDeviceDescriptor(
                type = device.type,
                productName = device.productName?.toString(),
            )
        }
        val inputDevices = runCatching {
            manager.getDevices(AudioManager.GET_DEVICES_INPUTS).map { device ->
                OutputDeviceDescriptor(
                    type = device.type,
                    productName = device.productName?.toString(),
                )
            }
        }.getOrDefault(emptyList())
        val communicationDevice = runCatching {
            manager.communicationDevice?.let { device ->
                OutputDeviceDescriptor(
                    type = device.type,
                    productName = device.productName?.toString(),
                )
            }
        }.getOrNull()
        val availableCommunicationDevices = runCatching {
            manager.availableCommunicationDevices.map { device ->
                OutputDeviceDescriptor(
                    type = device.type,
                    productName = device.productName?.toString(),
                )
            }
        }.getOrDefault(emptyList())

        return mapDeviceSnapshot(
            devices = devices,
            audioMode = manager.mode,
            isMusicActive = manager.isMusicActive,
            activePlaybackCount = manager.activePlaybackConfigurations.size,
            bestAvailableTier = capabilityProbe.bestAvailableTier(hasAudioManager = true),
            sdkInt = capabilityProbe.sdkInt,
            communicationDevice = communicationDevice,
            availableCommunicationDevices = availableCommunicationDevices,
            inputDevices = inputDevices,
        )
    }

    override fun observe(): Flow<AudioEnvironmentState> = callbackFlow {
        trySend(snapshot())

        val manager = audioManager
        if (manager == null) {
            awaitClose {}
            return@callbackFlow
        }

        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                trySend(snapshot())
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                trySend(snapshot())
            }
        }

        val handler = mainLooperProvider()?.let(::Handler)
        manager.registerAudioDeviceCallback(callback, handler)

        val commListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && handler != null) {
            AudioManager.OnCommunicationDeviceChangedListener {
                trySend(snapshot())
            }.also { listener ->
                runCatching {
                    manager.addOnCommunicationDeviceChangedListener({ command -> handler.post(command) }, listener)
                }
            }
        } else {
            null
        }

        awaitClose {
            manager.unregisterAudioDeviceCallback(callback)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && commListener != null) {
                runCatching {
                    manager.removeOnCommunicationDeviceChangedListener(commListener)
                }
            }
        }
    }.distinctUntilChanged()
}

/**
 * Maps raw output device descriptors and [AudioManager] metadata into [AudioEnvironmentState].
 * ASHA (`TYPE_HEARING_AID`) takes priority over LE Audio (`TYPE_BLE_HEADSET` / `TYPE_BLE_SPEAKER`)
 * if both appear simultaneously.
 */
internal fun mapDeviceSnapshot(
    devices: List<OutputDeviceDescriptor>,
    audioMode: Int,
    isMusicActive: Boolean,
    activePlaybackCount: Int,
    bestAvailableTier: OutputSwitcherTier,
    sdkInt: Int = Build.VERSION.SDK_INT,
    communicationDevice: OutputDeviceDescriptor? = null,
    availableCommunicationDevices: List<OutputDeviceDescriptor> = emptyList(),
    inputDevices: List<OutputDeviceDescriptor> = emptyList(),
): AudioEnvironmentState {
    val ashaDevices = devices.filter { it.type == AudioDeviceInfo.TYPE_HEARING_AID }
    val leAudioDevices = devices.filter {
        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
    }

    val (hearingAidState, hearingAidName) = when {
        ashaDevices.isNotEmpty() -> {
            HearingAidConnectionState.CONNECTED_ASHA to
                ashaDevices.firstNotNullOfOrNull { it.productName?.takeIf(String::isNotBlank) }
        }
        leAudioDevices.isNotEmpty() -> {
            HearingAidConnectionState.CONNECTED_LE_AUDIO to
                leAudioDevices.firstNotNullOfOrNull { it.productName?.takeIf(String::isNotBlank) }
        }
        else -> HearingAidConnectionState.DISCONNECTED to null
    }

    val hasBuiltInSpeaker = devices.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
    val callCapableNames = availableCommunicationDevices
        .mapNotNull { it.productName?.trim()?.lowercase()?.takeIf(String::isNotEmpty) }
        .toSet()
    val connectedBluetoothDevices = extractConnectedBluetoothDevices(
        devices = devices,
        callCapableNames = callCapableNames,
    )
    val activeCommName = formatCommunicationDeviceName(communicationDevice)
    val activeInputName = resolveActiveInputDeviceName(
        communicationDevice = communicationDevice,
        inputDevices = inputDevices,
    )

    return AudioEnvironmentState(
        hearingAidState = hearingAidState,
        hearingAidName = hearingAidName,
        isMediaLikelyActive = isMusicActive || activePlaybackCount > 0,
        isPhoneCallActive = isCallActiveMode(audioMode = audioMode, sdkInt = sdkInt),
        isVoipCallActive = isVoipActiveMode(audioMode = audioMode, sdkInt = sdkInt),
        hasBuiltInSpeaker = hasBuiltInSpeaker,
        bestAvailableTier = bestAvailableTier,
        connectedBluetoothDevices = connectedBluetoothDevices,
        activeCommunicationDeviceName = activeCommName,
        activeCommunicationDeviceType = communicationDevice?.type,
        activeInputDeviceName = activeInputName,
    )
}

@SuppressLint("InlinedApi")
internal fun extractConnectedBluetoothDevices(
    devices: List<OutputDeviceDescriptor>,
    callCapableNames: Set<String> = emptySet(),
): List<DetectedBluetoothDevice> {
    val resultByName = linkedMapOf<String, DetectedBluetoothDevice>()
    devices.forEach { device ->
        val suggestedKind = bluetoothKindForDeviceType(device.type) ?: return@forEach
        val name = device.productName?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEach
        val normalized = name.lowercase()
        val isCallCapable = isCallCapableBluetoothType(device.type) || normalized in callCapableNames
        val existing = resultByName[normalized]
        if (existing == null) {
            resultByName[normalized] = DetectedBluetoothDevice(
                name = name,
                suggestedKind = suggestedKind,
                supportsCallAudio = isCallCapable,
            )
        } else if (isCallCapable && !existing.supportsCallAudio) {
            resultByName[normalized] = existing.copy(supportsCallAudio = true)
        }
    }
    return resultByName.values.toList()
}

@SuppressLint("InlinedApi")
private fun isCallCapableBluetoothType(type: Int): Boolean = when (type) {
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_HEARING_AID -> true
    else -> false
}

@SuppressLint("InlinedApi")
private fun formatCommunicationDeviceName(device: OutputDeviceDescriptor?): String? {
    if (device == null) return null
    return when (device.type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> "Phone Speaker"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Phone Earpiece"
        AudioDeviceInfo.TYPE_HEARING_AID ->
            device.productName?.trim()?.takeIf { it.isNotEmpty() } ?: "Hearing Aids"
        else -> device.productName?.trim()?.takeIf { it.isNotEmpty() }
    }
}

@SuppressLint("InlinedApi")
private fun resolveActiveInputDeviceName(
    communicationDevice: OutputDeviceDescriptor?,
    inputDevices: List<OutputDeviceDescriptor>,
): String? {
    val commType = communicationDevice?.type
    val commName = communicationDevice?.productName?.trim()?.takeIf { it.isNotEmpty() }

    if (commType == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || commType == AudioDeviceInfo.TYPE_BLE_HEADSET) {
        val matchingInput = inputDevices.firstOrNull { input ->
            input.type == commType &&
                (commName == null || input.productName?.trim().equals(commName, ignoreCase = true))
        }
        return matchingInput?.productName?.trim()?.takeIf { it.isNotEmpty() } ?: commName ?: "Bluetooth mic"
    }

    if (commType == AudioDeviceInfo.TYPE_WIRED_HEADSET || commType == AudioDeviceInfo.TYPE_USB_HEADSET) {
        return commName ?: "Headset mic"
    }

    // ASHA hearing aids are receive-only, and phone speaker/earpiece use the built-in mic.
    if (commType == AudioDeviceInfo.TYPE_HEARING_AID ||
        commType == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ||
        commType == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE ||
        commType == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
    ) {
        return if (inputDevices.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC } || inputDevices.isEmpty()) {
            "Phone mic"
        } else {
            inputDevices.firstNotNullOfOrNull { it.productName?.trim()?.takeIf(String::isNotEmpty) } ?: "Phone mic"
        }
    }

    val btOrHeadsetInput = inputDevices.firstOrNull { input ->
        input.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            input.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
            input.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            input.type == AudioDeviceInfo.TYPE_USB_HEADSET
    }
    if (btOrHeadsetInput != null) {
        return btOrHeadsetInput.productName?.trim()?.takeIf { it.isNotEmpty() } ?: "Headset mic"
    }

    return if (inputDevices.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }) {
        "Phone mic"
    } else {
        null
    }
}

@SuppressLint("InlinedApi")
private fun bluetoothKindForDeviceType(type: Int): SavedDeviceKind? = when (type) {
    AudioDeviceInfo.TYPE_BLE_SPEAKER -> SavedDeviceKind.SPEAKER
    AudioDeviceInfo.TYPE_BLE_HEADSET -> SavedDeviceKind.HEADPHONES
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    AudioDeviceInfo.TYPE_BLE_BROADCAST -> SavedDeviceKind.OTHER_BLUETOOTH
    else -> null
}

@SuppressLint("InlinedApi")
internal fun isCallActiveMode(audioMode: Int, sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
    when (audioMode) {
        AudioManager.MODE_IN_CALL,
        AudioManager.MODE_IN_COMMUNICATION,
        AudioManager.MODE_RINGTONE,
        AudioManager.MODE_CALL_SCREENING -> true
        AudioManager.MODE_CALL_REDIRECT,
        AudioManager.MODE_COMMUNICATION_REDIRECT -> sdkInt >= Build.VERSION_CODES.TIRAMISU
        else -> false
    }

@SuppressLint("InlinedApi")
internal fun isVoipActiveMode(audioMode: Int, sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
    when (audioMode) {
        AudioManager.MODE_IN_COMMUNICATION -> true
        AudioManager.MODE_COMMUNICATION_REDIRECT -> sdkInt >= Build.VERSION_CODES.TIRAMISU
        else -> false
    }
