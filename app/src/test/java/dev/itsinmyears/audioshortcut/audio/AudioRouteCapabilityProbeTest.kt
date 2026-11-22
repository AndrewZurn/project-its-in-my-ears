package dev.itsinmyears.audioshortcut.audio

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import dev.itsinmyears.audioshortcut.domain.OutputSwitcherTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.AudioDeviceInfoBuilder

@RunWith(RobolectricTestRunner::class)
class AudioRouteCapabilityProbeTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun `supportsSystemOutputSwitcher reflects API 34 threshold`() {
        assertFalse(AudioRouteCapabilityProbe(context, sdkInt = 31).supportsSystemOutputSwitcher())
        assertFalse(AudioRouteCapabilityProbe(context, sdkInt = 32).supportsSystemOutputSwitcher())
        assertFalse(AudioRouteCapabilityProbe(context, sdkInt = 33).supportsSystemOutputSwitcher())
        assertTrue(AudioRouteCapabilityProbe(context, sdkInt = 34).supportsSystemOutputSwitcher())
        assertTrue(AudioRouteCapabilityProbe(context, sdkInt = 35).supportsSystemOutputSwitcher())
    }

    @Test
    fun `resolveFirstAudioSettingsIntent returns null when resolveActivity returns null`() {
        val probe = AudioRouteCapabilityProbe(context, sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)

        assertNull(probe.resolveFirstAudioSettingsIntent())
        assertTrue(probe.resolvableSettingsActions().isEmpty())
    }

    @Test
    fun `resolveFirstAudioSettingsIntent prefers sound then bluetooth then accessibility`() {
        val shadowPm = shadowOf(context.packageManager)
        shadowPm.addResolveInfoForIntent(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            fakeResolveInfo("AccessibilitySettings"),
        )
        assertEquals(
            Settings.ACTION_ACCESSIBILITY_SETTINGS,
            AudioRouteCapabilityProbe(context, sdkInt = 35).resolveFirstAudioSettingsIntent()?.action,
        )

        shadowPm.addResolveInfoForIntent(
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
            fakeResolveInfo("BluetoothSettings"),
        )

        val probeApi35 = AudioRouteCapabilityProbe(context, sdkInt = 35)
        assertEquals(
            Settings.ACTION_BLUETOOTH_SETTINGS,
            probeApi35.resolveFirstAudioSettingsIntent()?.action,
        )
        assertEquals(
            listOf(
                Settings.ACTION_BLUETOOTH_SETTINGS,
                Settings.ACTION_ACCESSIBILITY_SETTINGS,
            ),
            probeApi35.resolvableSettingsActions(),
        )

        shadowPm.addResolveInfoForIntent(
            Intent(Settings.ACTION_SOUND_SETTINGS),
            fakeResolveInfo("SoundSettings"),
        )

        val probeApi32 = AudioRouteCapabilityProbe(context, sdkInt = 32)
        assertEquals(
            Settings.ACTION_SOUND_SETTINGS,
            probeApi32.resolveFirstAudioSettingsIntent()?.action,
        )
        assertEquals(
            listOf(
                Settings.ACTION_SOUND_SETTINGS,
                Settings.ACTION_BLUETOOTH_SETTINGS,
                Settings.ACTION_ACCESSIBILITY_SETTINGS,
            ),
            probeApi32.resolvableSettingsActions(),
        )
    }

    @Test
    fun `candidate settings actions exclude hidden and deprecated panel actions`() {
        assertFalse(
            AudioRouteCapabilityProbe.CANDIDATE_SETTINGS_ACTIONS.contains(
                "android.settings.HEARING_DEVICES_SETTINGS",
            ),
        )
        assertFalse(
            AudioRouteCapabilityProbe.CANDIDATE_SETTINGS_ACTIONS.contains(
                "android.settings.panel.action.VOLUME",
            ),
        )
    }

    @Test
    fun `bestAvailableTier ranks all four tiers accurately`() {
        val api34Probe = AudioRouteCapabilityProbe(context, sdkInt = 34)
        assertEquals(
            OutputSwitcherTier.SYSTEM_OUTPUT_SWITCHER,
            api34Probe.bestAvailableTier(hasResolvableSettings = false, hasAudioManager = false),
        )

        val api33Probe = AudioRouteCapabilityProbe(context, sdkInt = 33)
        assertEquals(
            OutputSwitcherTier.VOLUME_PANEL,
            api33Probe.bestAvailableTier(hasResolvableSettings = false, hasAudioManager = true),
        )
        assertEquals(
            OutputSwitcherTier.SYSTEM_SETTINGS,
            api33Probe.bestAvailableTier(hasResolvableSettings = true, hasAudioManager = false),
        )
        assertEquals(
            OutputSwitcherTier.MANUAL_INSTRUCTIONS_ONLY,
            api33Probe.bestAvailableTier(hasResolvableSettings = false, hasAudioManager = false),
        )
    }

    @Test
    fun `buildDiagnosticReport captures device, outputs, mode, and playback state`() {
        val shadowPm = shadowOf(context.packageManager)
        shadowPm.addResolveInfoForIntent(
            Intent(Settings.ACTION_SOUND_SETTINGS),
            fakeResolveInfo("SoundSettings"),
        )

        val audioManager = context.getSystemService(AudioManager::class.java)
        assertNotNull(audioManager)
        val shadowAudioManager = shadowOf(audioManager!!)
        shadowAudioManager.setOutputDevices(
            listOf(
                AudioDeviceInfoBuilder.newBuilder()
                    .setType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
                    .build(),
                AudioDeviceInfoBuilder.newBuilder()
                    .setType(AudioDeviceInfo.TYPE_HEARING_AID)
                    .build(),
            ),
        )
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        shadowAudioManager.setIsMusicActive(true)
        shadowAudioManager.setActivePlaybackConfigurationsFor(
            listOf(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build(),
            ),
        )

        val report = AudioRouteCapabilityProbe(context, sdkInt = 35).buildDiagnosticReport(audioManager)

        assertEquals(35, report.sdkInt)
        assertTrue(report.supportsSystemOutputSwitcher)
        assertEquals(listOf(Settings.ACTION_SOUND_SETTINGS), report.resolvableSettingsActions)
        assertEquals(2, report.outputDevicesSummary.size)
        assertTrue(report.outputDevicesSummary[0].startsWith("Built-in Speaker"))
        assertTrue(report.outputDevicesSummary[1].startsWith("Hearing Aid (ASHA)"))
        assertEquals("MODE_IN_COMMUNICATION", report.audioModeDescription)
        assertTrue(report.isMusicActive)
        assertEquals(1, report.activePlaybackCount)
    }

    @Test
    fun `buildDiagnosticReport handles null AudioManager cleanly`() {
        val report = AudioRouteCapabilityProbe(context, sdkInt = 32).buildDiagnosticReport(null)

        assertFalse(report.supportsSystemOutputSwitcher)
        assertTrue(report.outputDevicesSummary.isEmpty())
        assertEquals("AUDIO_MANAGER_UNAVAILABLE", report.audioModeDescription)
        assertFalse(report.isMusicActive)
        assertEquals(0, report.activePlaybackCount)
    }

    private fun fakeResolveInfo(activityName: String): ResolveInfo = ResolveInfo().apply {
        activityInfo = ActivityInfo().apply {
            packageName = "com.android.settings"
            name = "com.android.settings.$activityName"
            exported = true
            applicationInfo = ApplicationInfo().apply {
                packageName = "com.android.settings"
            }
        }
    }
}
