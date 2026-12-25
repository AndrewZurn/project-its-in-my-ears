package dev.itsinmyears.audioshortcut.audio

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import dev.itsinmyears.audioshortcut.domain.AudioEnvironmentState
import dev.itsinmyears.audioshortcut.domain.HearingAidConnectionState
import dev.itsinmyears.audioshortcut.domain.OutputSwitcherTier
import dev.itsinmyears.audioshortcut.domain.SwitchResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class AudioRouteCoordinatorTest {

    private lateinit var appContext: Context
    private lateinit var foregroundActivity: Activity

    @Before
    fun setUp() {
        appContext = ApplicationProvider.getApplicationContext()
        foregroundActivity = Robolectric.buildActivity(Activity::class.java).create().get()
    }

    @Test
    fun `tier 1 system output switcher succeeds for phone speaker and hearing aids`() = runTest {
        val launcher = FakeOutputControlLauncher(systemSwitcherResult = true)
        val coordinator = createCoordinator(
            state = connectedAshaState(isMediaLikelyActive = true),
            launcher = launcher,
            activityProvider = { foregroundActivity },
        )

        val speakerResult = coordinator.switchToPhoneSpeaker() as SwitchResult.NeedsUserAction
        assertEquals(OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER, speakerResult.tierUsed)
        assertEquals("Opened audio controls", speakerResult.openedControlLabel)
        assertTrue(speakerResult.instruction.contains("This phone"))
        assertFalse(speakerResult.instruction.contains("No active media found"))
        assertFalse(speakerResult.instruction.contains("Switched", ignoreCase = true))

        val aidResult = coordinator.switchToHearingAids() as SwitchResult.NeedsUserAction
        assertEquals(OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER, aidResult.tierUsed)
        assertEquals("Opened audio controls", aidResult.openedControlLabel)
        assertTrue(aidResult.instruction.contains("your hearing aids"))
        assertTrue(aidResult.instruction.contains("Phonak"))
        assertEquals(2, launcher.systemSwitcherCalls)
        assertEquals(0, launcher.volumePanelCalls)
        assertEquals(0, launcher.settingsCalls)
    }

    @Test
    fun `tier 1 returning false falls back to tier 2 volume panel`() = runTest {
        val launcher = FakeOutputControlLauncher(
            systemSwitcherResult = false,
            volumePanelResult = true,
        )
        val coordinator = createCoordinator(
            state = connectedAshaState(isMediaLikelyActive = true),
            launcher = launcher,
            activityProvider = { foregroundActivity },
        )

        val result = coordinator.switchToPhoneSpeaker()

        assertTrue(result is SwitchResult.NeedsUserAction)
        val action = result as SwitchResult.NeedsUserAction
        assertEquals(OutputSwitcherTier.VOLUME_PANEL, action.tierUsed)
        assertEquals("Opened audio controls", action.openedControlLabel)
        assertEquals(1, launcher.systemSwitcherCalls)
        assertEquals(1, launcher.volumePanelCalls)
        assertEquals(0, launcher.settingsCalls)
    }

    @Test
    fun `tier 1 throwing exception falls back cleanly to tier 2 volume panel`() = runTest {
        val launcher = FakeOutputControlLauncher(
            systemSwitcherException = IllegalStateException("SystemUI unavailable"),
            volumePanelResult = true,
        )
        val coordinator = createCoordinator(
            state = connectedAshaState(isMediaLikelyActive = true),
            launcher = launcher,
            activityProvider = { foregroundActivity },
        )

        val result = coordinator.switchToPhoneSpeaker() as SwitchResult.NeedsUserAction

        assertEquals(OutputSwitcherTier.VOLUME_PANEL, result.tierUsed)
        assertEquals("Opened audio controls", result.openedControlLabel)
        assertEquals(1, launcher.systemSwitcherCalls)
        assertEquals(1, launcher.volumePanelCalls)
    }

    @Test
    fun `null foreground activity skips tier 1 and falls back to tier 2`() = runTest {
        val launcher = FakeOutputControlLauncher(
            systemSwitcherResult = true,
            volumePanelResult = true,
        )
        val coordinator = createCoordinator(
            state = connectedAshaState(isMediaLikelyActive = true),
            launcher = launcher,
            activityProvider = { null },
        )

        val result = coordinator.switchToPhoneSpeaker() as SwitchResult.NeedsUserAction

        assertEquals(OutputSwitcherTier.VOLUME_PANEL, result.tierUsed)
        assertEquals(0, launcher.systemSwitcherCalls)
        assertEquals(1, launcher.volumePanelCalls)
    }

    @Test
    fun `tier 3 system settings uses foreground activity when present and fallback context when null`() = runTest {
        val launcherWithActivity = FakeOutputControlLauncher(
            systemSwitcherResult = false,
            volumePanelResult = false,
            settingsResult = Settings.ACTION_SOUND_SETTINGS,
        )
        val coordinatorWithActivity = createCoordinator(
            state = connectedAshaState(isMediaLikelyActive = true),
            launcher = launcherWithActivity,
            activityProvider = { foregroundActivity },
        )

        val result1 = coordinatorWithActivity.switchToPhoneSpeaker() as SwitchResult.NeedsUserAction
        assertEquals(OutputSwitcherTier.SYSTEM_SETTINGS, result1.tierUsed)
        assertEquals("Opened audio settings", result1.openedControlLabel)
        assertSame(foregroundActivity, launcherWithActivity.lastSettingsContext)

        val launcherWithoutActivity = FakeOutputControlLauncher(
            systemSwitcherResult = false,
            volumePanelResult = false,
            settingsResult = Settings.ACTION_BLUETOOTH_SETTINGS,
        )
        val coordinatorWithoutActivity = createCoordinator(
            state = connectedAshaState(isMediaLikelyActive = true),
            launcher = launcherWithoutActivity,
            activityProvider = { null },
        )

        val result2 = coordinatorWithoutActivity.switchToHearingAids() as SwitchResult.NeedsUserAction
        assertEquals(OutputSwitcherTier.SYSTEM_SETTINGS, result2.tierUsed)
        assertEquals("Opened audio settings", result2.openedControlLabel)
        assertSame(appContext, launcherWithoutActivity.lastSettingsContext)
    }

    @Test
    fun `tier 4 manual instructions returned when all control launches fail`() = runTest {
        val launcher = FakeOutputControlLauncher(
            systemSwitcherResult = false,
            volumePanelResult = false,
            settingsResult = null,
        )
        val coordinator = createCoordinator(
            state = connectedAshaState(isMediaLikelyActive = true),
            launcher = launcher,
            activityProvider = { foregroundActivity },
        )

        val result = coordinator.switchToPhoneSpeaker() as SwitchResult.NeedsUserAction

        assertEquals(OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY, result.tierUsed)
        assertEquals("Manual steps required", result.openedControlLabel)
        assertTrue(result.instruction.contains("volume button"))
        assertTrue(result.instruction.contains("This phone"))
    }

    @Test
    fun `active phone call guard blocks both targets without launching controls`() = runTest {
        val launcher = FakeOutputControlLauncher(systemSwitcherResult = true)
        val coordinator = createCoordinator(
            state = AudioEnvironmentState(
                hearingAidState = HearingAidConnectionState.DISCONNECTED,
                isPhoneCallActive = true,
                hasBuiltInSpeaker = true,
            ),
            launcher = launcher,
            activityProvider = { foregroundActivity },
        )

        val speakerResult = coordinator.switchToPhoneSpeaker()
        val aidResult = coordinator.switchToHearingAids()

        assertTrue(speakerResult is SwitchResult.Unavailable)
        assertTrue(aidResult is SwitchResult.Unavailable)
        val expectedReason =
            "You are on a phone call. This app only switches media audio — use the Speaker button on your call screen."
        assertEquals(expectedReason, (speakerResult as SwitchResult.Unavailable).reason)
        assertEquals(expectedReason, (aidResult as SwitchResult.Unavailable).reason)
        assertEquals(0, launcher.totalLaunchAttempts())
    }

    @Test
    fun `disconnected hearing aids still opens output switcher first with bluetooth hint`() = runTest {
        val launcher = FakeOutputControlLauncher(
            systemSwitcherResult = true,
            bluetoothSettingsResult = true,
        )
        val coordinator = createCoordinator(
            state = AudioEnvironmentState(
                hearingAidState = HearingAidConnectionState.DISCONNECTED,
                hasBuiltInSpeaker = true,
                isMediaLikelyActive = true,
            ),
            launcher = launcher,
            activityProvider = { foregroundActivity },
        )

        val aidResult = coordinator.switchToHearingAids() as SwitchResult.NeedsUserAction
        assertEquals("Opened audio controls", aidResult.openedControlLabel)
        assertEquals(OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER, aidResult.tierUsed)
        assertTrue(aidResult.instruction.contains("Bluetooth settings"))
        assertEquals(1, launcher.systemSwitcherCalls)
        assertEquals(0, launcher.bluetoothSettingsCalls)

        val speakerResult = coordinator.switchToPhoneSpeaker()
        assertTrue(speakerResult is SwitchResult.NeedsUserAction)
        assertEquals(2, launcher.systemSwitcherCalls)
    }

    @Test
    fun `missing built-in speaker guard blocks phone speaker target`() = runTest {
        val launcher = FakeOutputControlLauncher(systemSwitcherResult = true)
        val coordinator = createCoordinator(
            state = connectedAshaState(isMediaLikelyActive = true).copy(hasBuiltInSpeaker = false),
            launcher = launcher,
            activityProvider = { foregroundActivity },
        )

        val result = coordinator.switchToPhoneSpeaker()
        assertTrue(result is SwitchResult.Unavailable)
        assertEquals(
            "Built-in phone speaker was not detected on this device.",
            (result as SwitchResult.Unavailable).reason,
        )
        assertEquals(0, launcher.totalLaunchAttempts())
    }

    @Test
    fun `idle media includes gentle guidance copy across tiers`() = runTest {
        val launcher = FakeOutputControlLauncher(systemSwitcherResult = true)
        val coordinator = createCoordinator(
            state = AudioEnvironmentState(
                hearingAidState = HearingAidConnectionState.CONNECTED_LE_AUDIO,
                hearingAidName = null,
                isMediaLikelyActive = false,
                isPhoneCallActive = false,
                hasBuiltInSpeaker = true,
            ),
            launcher = launcher,
            activityProvider = { foregroundActivity },
        )

        val speakerResult = coordinator.switchToPhoneSpeaker() as SwitchResult.NeedsUserAction
        val aidResult = coordinator.switchToHearingAids() as SwitchResult.NeedsUserAction

        assertTrue(speakerResult.instruction.contains("No active media found"))
        assertTrue(speakerResult.instruction.contains("This phone"))
        assertTrue(aidResult.instruction.contains("No active media found"))
        assertTrue(aidResult.instruction.contains("your hearing aids"))
        assertNotEquals(SwitchResult.Switched, speakerResult)
        assertNotEquals(SwitchResult.Switched, aidResult)
    }

    @Test
    fun `android launcher handles finishing activity, unresolved settings, and new-task flag`() {
        val probe = AudioRouteCapabilityProbe(appContext, sdkInt = 35)
        val androidLauncher = AndroidOutputControlLauncher(appContext, probe)

        assertTrue(androidLauncher.tryShowVolumePanel())
        assertNull(androidLauncher.tryOpenAudioSettings(appContext))

        shadowOf(appContext.packageManager).addResolveInfoForIntent(
            Intent(Settings.ACTION_SOUND_SETTINGS),
            ResolveInfo().apply {
                activityInfo = ActivityInfo().apply {
                    packageName = "com.android.settings"
                    name = "com.android.settings.SoundSettings"
                    exported = true
                    applicationInfo = ApplicationInfo().apply {
                        packageName = "com.android.settings"
                    }
                }
            },
        )

        val launchedFromApp = androidLauncher.tryOpenAudioSettings(appContext)
        assertEquals(Settings.ACTION_SOUND_SETTINGS, launchedFromApp)
        val appStartedIntent = shadowOf(appContext as Application).nextStartedActivity
        assertNotNull(appStartedIntent)
        assertTrue((appStartedIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)

        val launchedFromActivity = androidLauncher.tryOpenAudioSettings(foregroundActivity)
        assertEquals(Settings.ACTION_SOUND_SETTINGS, launchedFromActivity)
        val activityStartedIntent = shadowOf(foregroundActivity).nextStartedActivity
        assertNotNull(activityStartedIntent)
        assertEquals(0, activityStartedIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK)

        foregroundActivity.finish()
        assertFalse(androidLauncher.tryShowSystemOutputSwitcher(foregroundActivity))
    }

    @Test
    fun `switchToBluetoothDevice opens controls with device name and disconnected hint when offline`() = runTest {
        val launcher = FakeOutputControlLauncher(systemSwitcherResult = true)
        val coordinator = createCoordinator(
            state = AudioEnvironmentState(
                hearingAidState = HearingAidConnectionState.DISCONNECTED,
                isMediaLikelyActive = true,
                hasBuiltInSpeaker = true,
            ),
            launcher = launcher,
            activityProvider = { foregroundActivity },
        )

        val offlineResult = coordinator.switchToBluetoothDevice(
            deviceName = "Kitchen Speaker",
            isLikelyConnected = false,
        ) as SwitchResult.NeedsUserAction
        assertEquals(OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER, offlineResult.tierUsed)
        assertTrue(offlineResult.instruction.contains("Kitchen Speaker"))
        assertTrue(offlineResult.instruction.contains("turned on and paired"))

        val onlineResult = coordinator.switchToBluetoothDevice(
            deviceName = "JBL Flip 6",
            isLikelyConnected = true,
        ) as SwitchResult.NeedsUserAction
        assertTrue(onlineResult.instruction.contains("JBL Flip 6"))
        assertFalse(onlineResult.instruction.contains("turned on and paired"))
    }

    @Test
    fun `switchToBluetoothDevice is blocked during active phone call`() = runTest {
        val launcher = FakeOutputControlLauncher(systemSwitcherResult = true)
        val coordinator = createCoordinator(
            state = AudioEnvironmentState(isPhoneCallActive = true),
            launcher = launcher,
            activityProvider = { foregroundActivity },
        )

        val result = coordinator.switchToBluetoothDevice("Kitchen Speaker", isLikelyConnected = true)
        assertTrue(result is SwitchResult.Unavailable)
        assertEquals(0, launcher.totalLaunchAttempts())
    }

    @Test
    fun `openBluetoothSettings delegates to launcher with foreground activity or fallback context`() {
        val launcher = FakeOutputControlLauncher(bluetoothSettingsResult = true)
        val withActivity = createCoordinator(
            state = AudioEnvironmentState(),
            launcher = launcher,
            activityProvider = { foregroundActivity },
        )
        assertTrue(withActivity.openBluetoothSettings())
        assertSame(foregroundActivity, launcher.lastBluetoothSettingsContext)

        val withoutActivity = createCoordinator(
            state = AudioEnvironmentState(),
            launcher = launcher,
            activityProvider = { null },
        )
        assertTrue(withoutActivity.openBluetoothSettings())
        assertSame(appContext, launcher.lastBluetoothSettingsContext)
    }

    @Test
    fun `enabled autoSwitchController is armed on tier 1 success and disarmed on tier 1 failure`() = runTest {
        val autoSwitch = FakeAutoSwitchController(enabled = true)
        val succeedingLauncher = FakeOutputControlLauncher(systemSwitcherResult = true)
        val succeedingCoordinator = AudioRouteCoordinator(
            environmentSource = object : EnvironmentStatusSource {
                override fun snapshot(): AudioEnvironmentState = connectedAshaState(isMediaLikelyActive = true)
                override fun observe(): Flow<AudioEnvironmentState> = flowOf(connectedAshaState(isMediaLikelyActive = true))
            },
            launcher = succeedingLauncher,
            activityProvider = { foregroundActivity },
            fallbackContext = appContext,
            autoSwitchController = autoSwitch,
        )

        val result = succeedingCoordinator.switchToHearingAids() as SwitchResult.NeedsUserAction
        assertEquals("Selecting audio output…", result.openedControlLabel)
        assertEquals(listOf("hearing:Phonak"), autoSwitch.events)

        autoSwitch.events.clear()
        val failingLauncher = FakeOutputControlLauncher(systemSwitcherResult = false, volumePanelResult = true)
        val failingCoordinator = AudioRouteCoordinator(
            environmentSource = object : EnvironmentStatusSource {
                override fun snapshot(): AudioEnvironmentState = connectedAshaState(isMediaLikelyActive = true)
                override fun observe(): Flow<AudioEnvironmentState> = flowOf(connectedAshaState(isMediaLikelyActive = true))
            },
            launcher = failingLauncher,
            activityProvider = { foregroundActivity },
            fallbackContext = appContext,
            autoSwitchController = autoSwitch,
        )

        val fallbackResult = failingCoordinator.switchToPhoneSpeaker() as SwitchResult.NeedsUserAction
        assertEquals(OutputSwitcherTier.VOLUME_PANEL, fallbackResult.tierUsed)
        assertEquals(listOf("speaker", "disarm"), autoSwitch.events)
    }

    private fun createCoordinator(
        state: AudioEnvironmentState,
        launcher: OutputControlLauncher,
        activityProvider: () -> Activity?,
    ): AudioRouteCoordinator {
        val statusSource = object : EnvironmentStatusSource {
            override fun snapshot(): AudioEnvironmentState = state
            override fun observe(): Flow<AudioEnvironmentState> = flowOf(state)
        }
        return AudioRouteCoordinator(
            environmentSource = statusSource,
            launcher = launcher,
            activityProvider = activityProvider,
            fallbackContext = appContext,
        )
    }

    private fun connectedAshaState(isMediaLikelyActive: Boolean) = AudioEnvironmentState(
        hearingAidState = HearingAidConnectionState.CONNECTED_ASHA,
        hearingAidName = "Phonak",
        isMediaLikelyActive = isMediaLikelyActive,
        isPhoneCallActive = false,
        hasBuiltInSpeaker = true,
        bestAvailableTier = OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
    )

    private class FakeOutputControlLauncher(
        private val systemSwitcherResult: Boolean = false,
        private val systemSwitcherException: Throwable? = null,
        private val volumePanelResult: Boolean = false,
        private val settingsResult: String? = null,
        private val bluetoothSettingsResult: Boolean = false,
    ) : OutputControlLauncher {
        var systemSwitcherCalls = 0
        var volumePanelCalls = 0
        var settingsCalls = 0
        var bluetoothSettingsCalls = 0
        var lastSettingsContext: Context? = null
        var lastBluetoothSettingsContext: Context? = null

        override fun tryShowSystemOutputSwitcher(activity: Activity): Boolean {
            systemSwitcherCalls++
            systemSwitcherException?.let { throw it }
            return systemSwitcherResult
        }

        override fun tryShowVolumePanel(): Boolean {
            volumePanelCalls++
            return volumePanelResult
        }

        override fun tryOpenAudioSettings(context: Context): String? {
            settingsCalls++
            lastSettingsContext = context
            return settingsResult
        }

        override fun tryOpenBluetoothSettings(context: Context): Boolean {
            bluetoothSettingsCalls++
            lastBluetoothSettingsContext = context
            return bluetoothSettingsResult
        }

        fun totalLaunchAttempts(): Int =
            systemSwitcherCalls + volumePanelCalls + settingsCalls + bluetoothSettingsCalls
    }

    private class FakeAutoSwitchController(
        private val enabled: Boolean,
    ) : AutoSwitchController {
        val events = mutableListOf<String>()
        override fun isAutoSwitchEnabled(): Boolean = enabled
        override fun armForPhoneSpeaker() {
            events.add("speaker")
        }
        override fun armForHearingAids(deviceName: String?) {
            events.add("hearing:$deviceName")
        }
        override fun armForBluetoothDevice(deviceName: String, matchProductName: String?) {
            events.add("bt:$deviceName")
        }
        override fun disarm() {
            events.add("disarm")
        }
    }
}
