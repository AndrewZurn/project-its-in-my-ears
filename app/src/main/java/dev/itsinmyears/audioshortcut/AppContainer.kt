package dev.itsinmyears.audioshortcut

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import dev.itsinmyears.audioshortcut.audio.AndroidOutputControlLauncher
import dev.itsinmyears.audioshortcut.audio.AudioRouteCapabilityProbe
import dev.itsinmyears.audioshortcut.audio.AudioRouteCoordinator
import dev.itsinmyears.audioshortcut.audio.AutoSwitchCoordinator
import dev.itsinmyears.audioshortcut.audio.HearingDeviceStatus
import dev.itsinmyears.audioshortcut.audio.SharedPreferencesSavedDeviceStore
import dev.itsinmyears.audioshortcut.domain.AudioEnvironmentState
import dev.itsinmyears.audioshortcut.domain.AudioOutputController
import dev.itsinmyears.audioshortcut.domain.DiagnosticReport
import dev.itsinmyears.audioshortcut.domain.SavedDeviceStore
import dev.itsinmyears.audioshortcut.domain.ShortcutPinningController
import dev.itsinmyears.audioshortcut.shortcut.HomeShortcutManager
import kotlinx.coroutines.flow.Flow

/** Application-scoped dependency graph for audio routing, environment observation, diagnostics, and shortcuts. */
class AppContainer(
    context: Context,
    foregroundActivityProvider: () -> Activity?,
) {
    private val appContext: Context = context.applicationContext ?: context

    val capabilityProbe: AudioRouteCapabilityProbe = AudioRouteCapabilityProbe(appContext)
    val hearingDeviceStatus: HearingDeviceStatus = HearingDeviceStatus(appContext, capabilityProbe)
    val outputControlLauncher: AndroidOutputControlLauncher =
        AndroidOutputControlLauncher(appContext, capabilityProbe)
    val autoSwitchCoordinator: AutoSwitchCoordinator = AutoSwitchCoordinator(appContext).also {
        AutoSwitchCoordinator.activeCoordinator = it
    }
    val audioRouteCoordinator: AudioRouteCoordinator = AudioRouteCoordinator(
        environmentSource = hearingDeviceStatus,
        launcher = outputControlLauncher,
        activityProvider = foregroundActivityProvider,
        fallbackContext = appContext,
        autoSwitchController = autoSwitchCoordinator,
    )
    val homeShortcutManager: HomeShortcutManager = HomeShortcutManager(appContext)
    val savedDeviceRepository: SharedPreferencesSavedDeviceStore =
        SharedPreferencesSavedDeviceStore(appContext)

    val audioOutputController: AudioOutputController
        get() = audioRouteCoordinator

    val shortcutPinningController: ShortcutPinningController
        get() = homeShortcutManager

    val savedDeviceStore: SavedDeviceStore
        get() = savedDeviceRepository

    fun openBluetoothSettings(): Boolean = audioRouteCoordinator.openBluetoothSettings()

    fun observeEnvironmentState(): Flow<AudioEnvironmentState> =
        hearingDeviceStatus.observe()

    fun buildDiagnosticReport(): DiagnosticReport {
        val audioManager = runCatching {
            appContext.getSystemService(AudioManager::class.java)
        }.getOrNull()
        return capabilityProbe.buildDiagnosticReport(audioManager)
    }
}
