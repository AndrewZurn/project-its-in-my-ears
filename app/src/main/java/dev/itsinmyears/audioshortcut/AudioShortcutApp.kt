package dev.itsinmyears.audioshortcut

import android.app.Activity
import android.app.Application
import android.os.Bundle
import dev.itsinmyears.audioshortcut.domain.AppHost
import dev.itsinmyears.audioshortcut.domain.AudioEnvironmentState
import dev.itsinmyears.audioshortcut.domain.AudioOutputController
import dev.itsinmyears.audioshortcut.domain.DiagnosticReport
import dev.itsinmyears.audioshortcut.domain.SavedDeviceStore
import dev.itsinmyears.audioshortcut.domain.ShortcutPinningController
import kotlinx.coroutines.flow.Flow
import java.lang.ref.WeakReference

/**
 * Application subclass hosting [AppContainer] and tracking the currently resumed foreground
 * [Activity] so `MediaRouter2.showSystemOutputSwitcher()` receives an active window context.
 */
class AudioShortcutApp : Application(), AppHost {

    @Volatile
    private var currentForegroundActivityRef: WeakReference<Activity>? = null

    lateinit var container: AppContainer
        private set

    private val foregroundActivityTracker = object : ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit

        override fun onActivityResumed(activity: Activity) {
            currentForegroundActivityRef = WeakReference(activity)
        }

        override fun onActivityPaused(activity: Activity) {
            clearForegroundActivityIfMatching(activity)
        }

        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

        override fun onActivityDestroyed(activity: Activity) {
            clearForegroundActivityIfMatching(activity)
        }
    }

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(foregroundActivityTracker)
        container = AppContainer(
            context = this,
            foregroundActivityProvider = {
                currentForegroundActivityRef?.get()?.takeUnless { it.isFinishing || it.isDestroyed }
            },
        )
    }

    override val audioOutputController: AudioOutputController
        get() = container.audioOutputController

    override val shortcutPinningController: ShortcutPinningController
        get() = container.shortcutPinningController

    override val savedDeviceStore: SavedDeviceStore
        get() = container.savedDeviceStore

    override fun observeEnvironmentState(): Flow<AudioEnvironmentState> =
        container.observeEnvironmentState()

    override fun currentEnvironmentState(): AudioEnvironmentState =
        container.hearingDeviceStatus.snapshot()

    override fun buildDiagnosticReport(): DiagnosticReport =
        container.buildDiagnosticReport()

    override fun openBluetoothSettings(): Boolean =
        container.openBluetoothSettings()

    internal fun currentForegroundActivity(): Activity? =
        currentForegroundActivityRef?.get()?.takeUnless { it.isFinishing || it.isDestroyed }

    private fun clearForegroundActivityIfMatching(activity: Activity) {
        if (currentForegroundActivityRef?.get() === activity) {
            currentForegroundActivityRef = null
        }
    }
}
