package dev.itsinmyears.audioshortcut

import android.app.Activity
import android.app.Application
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import dev.itsinmyears.audioshortcut.audio.SharedPreferencesSavedDeviceStore
import dev.itsinmyears.audioshortcut.domain.AppHost
import dev.itsinmyears.audioshortcut.domain.AudioRouteTarget
import dev.itsinmyears.audioshortcut.domain.HearingAidConnectionState
import dev.itsinmyears.audioshortcut.shortcut.ShortcutEntryActivity
import dev.itsinmyears.audioshortcut.shortcut.ShortcutIntents
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.AudioDeviceInfoBuilder

@RunWith(RobolectricTestRunner::class)
class AudioShortcutAppTest {

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    @Test
    fun manifestApplication_isAudioShortcutAppImplementingAppHostAndContainer() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertTrue(app is AudioShortcutApp)
        assertTrue(app is AppHost)

        val shortcutApp = app as AudioShortcutApp
        assertNotNull(shortcutApp.container.capabilityProbe)
        assertNotNull(shortcutApp.container.hearingDeviceStatus)
        assertNotNull(shortcutApp.container.outputControlLauncher)
        assertNotNull(shortcutApp.container.audioRouteCoordinator)
        assertNotNull(shortcutApp.container.homeShortcutManager)
        assertNotNull(shortcutApp.container.savedDeviceRepository)
        assertSame(shortcutApp.container.audioRouteCoordinator, shortcutApp.audioOutputController)
        assertSame(shortcutApp.container.homeShortcutManager, shortcutApp.shortcutPinningController)
        assertSame(shortcutApp.container.savedDeviceRepository, shortcutApp.savedDeviceStore)

        val state = shortcutApp.observeEnvironmentState().first()
        assertEquals(HearingAidConnectionState.DISCONNECTED, state.hearingAidState)

        val report = shortcutApp.buildDiagnosticReport()
        assertTrue(report.sdkInt > 0)
    }

    @Test
    fun foregroundActivityTracker_tracksResumedActivity_andClearsOnlyMatchingInstance() {
        val app = ApplicationProvider.getApplicationContext<AudioShortcutApp>()
        assertNull(app.currentForegroundActivity())

        val firstController = Robolectric.buildActivity(Activity::class.java).create().start().resume()
        val firstActivity = firstController.get()
        assertSame(firstActivity, app.currentForegroundActivity())

        val secondController = Robolectric.buildActivity(Activity::class.java).create().start().resume()
        val secondActivity = secondController.get()
        assertSame(secondActivity, app.currentForegroundActivity())

        // Pausing or destroying firstActivity must not clear secondActivity from foreground tracking.
        firstController.pause().stop().destroy()
        assertSame(secondActivity, app.currentForegroundActivity())

        secondController.pause()
        assertNull(app.currentForegroundActivity())

        secondController.resume()
        assertSame(secondActivity, app.currentForegroundActivity())

        secondController.destroy()
        assertNull(app.currentForegroundActivity())
    }

    @Test
    fun mainActivity_wiresToAudioShortcutApp_andInvokesRealCoordinator() {
        val app = ApplicationProvider.getApplicationContext<AudioShortcutApp>()
        val audioManager = app.getSystemService(AudioManager::class.java)!!
        shadowOf(audioManager).setOutputDevices(
            listOf(
                AudioDeviceInfoBuilder.newBuilder()
                    .setType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
                    .build(),
            ),
        )

        val controller = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
        try {
            controller.visible()
            val activity = controller.get()
            assertSame(activity, app.currentForegroundActivity())
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithText("Phone Speaker")
                .performScrollTo()
                .assertIsDisplayed()
                .performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithText("Opened audio controls")
                .performScrollTo()
                .assertIsDisplayed()
            composeTestRule.onNodeWithText("Switched", substring = true, ignoreCase = true)
                .assertDoesNotExist()
        } finally {
            runCatching { controller.pause().stop().destroy() }
        }
    }

    @Test
    fun shortcutEntryActivity_wiresToAudioShortcutApp_withoutOverride() {
        val app = ApplicationProvider.getApplicationContext<AudioShortcutApp>()
        val audioManager = app.getSystemService(AudioManager::class.java)!!
        shadowOf(audioManager).setOutputDevices(
            listOf(
                AudioDeviceInfoBuilder.newBuilder()
                    .setType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
                    .build(),
            ),
        )

        val intent = ShortcutIntents.createShortcutIntent(app, AudioRouteTarget.PHONE_SPEAKER)
        val controller = Robolectric.buildActivity(ShortcutEntryActivity::class.java, intent)
            .create()
            .start()
            .resume()
        try {
            val activity = controller.get()
            assertSame(activity, app.currentForegroundActivity())
            controller.visible()
            activity.onWindowFocusChanged(true)
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithText("Phone Speaker").assertIsDisplayed()
            composeTestRule.onNodeWithText("Opened audio controls").assertIsDisplayed()
        } finally {
            runCatching { controller.pause().stop().destroy() }
        }
    }

    @Test
    fun mainActivity_addBluetoothSpeaker_persistsInSavedDevicesList() {
        val app = ApplicationProvider.getApplicationContext<AudioShortcutApp>()
        app.getSharedPreferences(SharedPreferencesSavedDeviceStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        val controller = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
        try {
            controller.visible()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithText("Add Bluetooth Device")
                .performScrollTo()
                .assertIsDisplayed()
                .performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithText("Device name")
                .performScrollTo()
                .performTextInput("Living Room Speaker")
            composeTestRule.onNodeWithText("Save Device")
                .performScrollTo()
                .performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithText("Living Room Speaker")
                .performScrollTo()
                .assertIsDisplayed()
            assertEquals(1, app.savedDeviceStore.getDevices().size)
            assertEquals("Living Room Speaker", app.savedDeviceStore.getDevices().first().name)
        } finally {
            runCatching { controller.pause().stop().destroy() }
        }
    }
}
