package dev.itsinmyears.audioshortcut.audio

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaRouter2
import android.os.Build

/** Launches documented system audio-output UI controls for user-assisted switching. */
interface OutputControlLauncher {
    fun tryShowSystemOutputSwitcher(activity: Activity): Boolean
    fun tryShowVolumePanel(): Boolean
    fun tryOpenAudioSettings(context: Context): String?
}

/**
 * Android SDK implementation of [OutputControlLauncher] backed by [MediaRouter2] (API 34+),
 * [AudioManager.adjustStreamVolume] UI trigger (API 31+), and resolved public Settings Intents.
 */
class AndroidOutputControlLauncher(
    private val context: Context,
    private val capabilityProbe: AudioRouteCapabilityProbe,
) : OutputControlLauncher {

    private val appContext: Context = context.applicationContext ?: context

    override fun tryShowSystemOutputSwitcher(activity: Activity): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return false
        }
        if (activity.isFinishing || activity.isDestroyed) {
            return false
        }
        return try {
            MediaRouter2.getInstance(activity).showSystemOutputSwitcher()
        } catch (_: Throwable) {
            false
        }
    }

    override fun tryShowVolumePanel(): Boolean {
        val audioManager = appContext.getSystemService(AudioManager::class.java) ?: return false
        return try {
            audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                AudioManager.ADJUST_SAME,
                AudioManager.FLAG_SHOW_UI,
            )
            true
        } catch (_: Throwable) {
            false
        }
    }

    override fun tryOpenAudioSettings(context: Context): String? {
        val settingsIntent = capabilityProbe.resolveFirstAudioSettingsIntent() ?: return null
        if (context !is Activity) {
            settingsIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(settingsIntent)
            settingsIntent.action
        } catch (_: ActivityNotFoundException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }
}
