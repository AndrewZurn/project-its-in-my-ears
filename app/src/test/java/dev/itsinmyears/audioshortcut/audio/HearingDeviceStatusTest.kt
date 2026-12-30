package dev.itsinmyears.audioshortcut.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import dev.itsinmyears.audioshortcut.domain.AudioEnvironmentState
import dev.itsinmyears.audioshortcut.domain.HearingAidConnectionState
import dev.itsinmyears.audioshortcut.domain.OutputSwitcherTier
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.AudioDeviceInfoBuilder

@RunWith(RobolectricTestRunner::class)
class HearingDeviceStatusTest {

    private lateinit var context: Context
    private lateinit var probe: AudioRouteCapabilityProbe

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        probe = AudioRouteCapabilityProbe(context, sdkInt = 35)
    }

    @Test
    fun `mapDeviceSnapshot detects ASHA hearing aid and speaker`() {
        val state = mapDeviceSnapshot(
            devices = listOf(
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, "Pixel Speaker"),
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_HEARING_AID, "Phonak Lumity"),
            ),
            audioMode = AudioManager.MODE_NORMAL,
            isMusicActive = true,
            activePlaybackCount = 0,
            bestAvailableTier = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
            sdkInt = 35,
        )

        assertEquals(HearingAidConnectionState.CONNECTED_ASHA, state.hearingAidState)
        assertEquals("Phonak Lumity", state.hearingAidName)
        assertTrue(state.hasBuiltInSpeaker)
        assertTrue(state.isMediaLikelyActive)
        assertFalse(state.isPhoneCallActive)
        assertEquals(OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER, state.bestAvailableTier)
    }

    @Test
    fun `mapDeviceSnapshot detects LE Audio headset and speaker`() {
        val headsetState = mapDeviceSnapshot(
            devices = listOf(
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BLE_HEADSET, "Oticon Intent"),
            ),
            audioMode = AudioManager.MODE_NORMAL,
            isMusicActive = false,
            activePlaybackCount = 1,
            bestAvailableTier = OutputSwitcherTier.VOLUME_PANEL,
            sdkInt = 35,
        )
        assertEquals(HearingAidConnectionState.CONNECTED_LE_AUDIO, headsetState.hearingAidState)
        assertEquals("Oticon Intent", headsetState.hearingAidName)
        assertFalse(headsetState.hasBuiltInSpeaker)
        assertTrue(headsetState.isMediaLikelyActive)

        val speakerState = mapDeviceSnapshot(
            devices = listOf(
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BLE_SPEAKER, "LE Aid"),
            ),
            audioMode = AudioManager.MODE_NORMAL,
            isMusicActive = false,
            activePlaybackCount = 0,
            bestAvailableTier = OutputSwitcherTier.VOLUME_PANEL,
            sdkInt = 35,
        )
        assertEquals(HearingAidConnectionState.CONNECTED_LE_AUDIO, speakerState.hearingAidState)
        assertEquals("LE Aid", speakerState.hearingAidName)
        assertFalse(speakerState.isMediaLikelyActive)
    }

    @Test
    fun `mapDeviceSnapshot prioritizes ASHA over LE Audio and ignores blank names`() {
        val state = mapDeviceSnapshot(
            devices = listOf(
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BLE_HEADSET, "LE Earbud"),
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_HEARING_AID, "   "),
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_HEARING_AID, "Starkey Edge"),
            ),
            audioMode = AudioManager.MODE_NORMAL,
            isMusicActive = false,
            activePlaybackCount = 0,
            bestAvailableTier = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
            sdkInt = 35,
        )

        assertEquals(HearingAidConnectionState.CONNECTED_ASHA, state.hearingAidState)
        assertEquals("Starkey Edge", state.hearingAidName)

        val disconnected = mapDeviceSnapshot(
            devices = listOf(OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, "Speaker")),
            audioMode = AudioManager.MODE_NORMAL,
            isMusicActive = false,
            activePlaybackCount = 0,
            bestAvailableTier = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
            sdkInt = 35,
        )
        assertEquals(HearingAidConnectionState.DISCONNECTED, disconnected.hearingAidState)
        assertNull(disconnected.hearingAidName)
        assertTrue(disconnected.hasBuiltInSpeaker)
    }

    @Test
    fun `mapDeviceSnapshot identifies active phone call modes across API levels`() {
        val alwaysCallModes = listOf(
            AudioManager.MODE_IN_CALL,
            AudioManager.MODE_IN_COMMUNICATION,
            AudioManager.MODE_RINGTONE,
            AudioManager.MODE_CALL_SCREENING,
        )
        alwaysCallModes.forEach { mode ->
            val state = mapDeviceSnapshot(
                devices = emptyList(),
                audioMode = mode,
                isMusicActive = false,
                activePlaybackCount = 0,
                bestAvailableTier = OutputSwitcherTier.VOLUME_PANEL,
                sdkInt = 31,
            )
            assertTrue("Expected mode $mode to be active call", state.isPhoneCallActive)
        }

        val api33RedirectModes = listOf(
            AudioManager.MODE_CALL_REDIRECT,
            AudioManager.MODE_COMMUNICATION_REDIRECT,
        )
        api33RedirectModes.forEach { mode ->
            assertFalse(isCallActiveMode(mode, sdkInt = 32))
            assertTrue(isCallActiveMode(mode, sdkInt = 33))
        }
        assertFalse(isCallActiveMode(AudioManager.MODE_NORMAL, sdkInt = 35))
        assertTrue(isVoipActiveMode(AudioManager.MODE_IN_COMMUNICATION, sdkInt = 31))
        assertFalse(isVoipActiveMode(AudioManager.MODE_IN_CALL, sdkInt = 35))
        assertFalse(isVoipActiveMode(AudioManager.MODE_NORMAL, sdkInt = 35))
        assertFalse(isVoipActiveMode(AudioManager.MODE_COMMUNICATION_REDIRECT, sdkInt = 32))
        assertTrue(isVoipActiveMode(AudioManager.MODE_COMMUNICATION_REDIRECT, sdkInt = 33))
    }

    @Test
    fun `snapshot reads AudioManager devices, mode, and playback status`() {
        val audioManager = context.getSystemService(AudioManager::class.java)!!
        val shadowAudio = shadowOf(audioManager)
        shadowAudio.setOutputDevices(
            listOf(
                AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER).build(),
                AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BLE_HEADSET).build(),
            ),
        )
        audioManager.mode = AudioManager.MODE_IN_CALL
        shadowAudio.setActivePlaybackConfigurationsFor(
            listOf(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()),
        )

        val status = HearingDeviceStatus(context, probe)
        val snapshot = status.snapshot()

        assertEquals(HearingAidConnectionState.CONNECTED_LE_AUDIO, snapshot.hearingAidState)
        assertTrue(snapshot.hasBuiltInSpeaker)
        assertTrue(snapshot.isPhoneCallActive)
        assertTrue(snapshot.isMediaLikelyActive)
        assertEquals(OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER, snapshot.bestAvailableTier)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `observe emits initial snapshot, updates on device callback, and cleans up on cancel`() = runTest {
        val audioManager = context.getSystemService(AudioManager::class.java)!!
        val shadowAudio = shadowOf(audioManager)
        val speaker = AudioDeviceInfoBuilder.newBuilder()
            .setType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
            .build()
        val hearingAid = AudioDeviceInfoBuilder.newBuilder()
            .setType(AudioDeviceInfo.TYPE_HEARING_AID)
            .build()
        shadowAudio.setOutputDevices(listOf(speaker))

        val status = HearingDeviceStatus(context, probe)
        val emissions = mutableListOf<AudioEnvironmentState>()

        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            status.observe().collect { emissions.add(it) }
        }

        assertEquals(1, emissions.size)
        assertEquals(HearingAidConnectionState.DISCONNECTED, emissions[0].hearingAidState)

        shadowAudio.addOutputDevice(hearingAid, true)
        shadowOf(Looper.getMainLooper()).idle()
        advanceUntilIdle()

        assertEquals(2, emissions.size)
        assertEquals(HearingAidConnectionState.CONNECTED_ASHA, emissions[1].hearingAidState)

        job.cancel()
        advanceUntilIdle()

        shadowAudio.removeOutputDevice(hearingAid, true)
        shadowOf(Looper.getMainLooper()).idle()
        advanceUntilIdle()

        assertEquals(2, emissions.size)
    }

    @Test
    fun `mapDeviceSnapshot extracts unique connected Bluetooth audio devices`() {
        val state = mapDeviceSnapshot(
            devices = listOf(
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, "Pixel Speaker"),
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_HEARING_AID, "Phonak Lumity"),
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, "JBL Flip 6"),
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, "jbl flip 6"),
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BLE_SPEAKER, "Kitchen LE Speaker"),
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BLE_HEADSET, "AirPods Pro"),
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, "   "),
            ),
            audioMode = AudioManager.MODE_NORMAL,
            isMusicActive = false,
            activePlaybackCount = 0,
            bestAvailableTier = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
            sdkInt = 35,
        )

        assertEquals(3, state.connectedBluetoothDevices.size)
        assertEquals("JBL Flip 6", state.connectedBluetoothDevices[0].name)
        assertTrue(state.connectedBluetoothDevices[0].supportsCallAudio)
        assertEquals("Kitchen LE Speaker", state.connectedBluetoothDevices[1].name)
        assertFalse(state.connectedBluetoothDevices[1].supportsCallAudio)
        assertEquals("AirPods Pro", state.connectedBluetoothDevices[2].name)
        assertTrue(state.connectedBluetoothDevices[2].supportsCallAudio)
    }

    @Test
    fun `mapDeviceSnapshot resolves active call output and microphone input`() {
        val ashaCall = mapDeviceSnapshot(
            devices = listOf(
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, "Pixel Speaker"),
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_HEARING_AID, "Phonak Lumity"),
            ),
            audioMode = AudioManager.MODE_IN_CALL,
            isMusicActive = false,
            activePlaybackCount = 0,
            bestAvailableTier = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
            sdkInt = 35,
            communicationDevice = OutputDeviceDescriptor(AudioDeviceInfo.TYPE_HEARING_AID, "Phonak Lumity"),
            inputDevices = listOf(OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BUILTIN_MIC, "Pixel Mic")),
        )
        assertEquals("Phonak Lumity", ashaCall.activeCommunicationDeviceName)
        assertEquals(AudioDeviceInfo.TYPE_HEARING_AID, ashaCall.activeCommunicationDeviceType)
        assertEquals("Phone mic", ashaCall.activeInputDeviceName)

        val btHeadsetCall = mapDeviceSnapshot(
            devices = listOf(
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, "Pixel Speaker"),
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, "Bose Revolve"),
            ),
            audioMode = AudioManager.MODE_IN_CALL,
            isMusicActive = false,
            activePlaybackCount = 0,
            bestAvailableTier = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
            sdkInt = 35,
            communicationDevice = OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, "Bose Revolve"),
            availableCommunicationDevices = listOf(
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, "Bose Revolve"),
            ),
            inputDevices = listOf(
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BUILTIN_MIC, "Pixel Mic"),
                OutputDeviceDescriptor(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, "Bose Revolve"),
            ),
        )
        assertEquals("Bose Revolve", btHeadsetCall.activeCommunicationDeviceName)
        assertEquals("Bose Revolve", btHeadsetCall.activeInputDeviceName)
        assertTrue(btHeadsetCall.connectedBluetoothDevices.single().supportsCallAudio)
    }
}
