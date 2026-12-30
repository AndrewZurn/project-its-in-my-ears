package dev.itsinmyears.audioshortcut.audio

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaRouter2
import android.os.Build
import android.provider.Settings
import android.telecom.TelecomManager

/** Launches documented system audio-output UI controls for user-assisted switching. */
interface OutputControlLauncher {
    fun tryShowSystemOutputSwitcher(activity: Activity): Boolean
    fun tryShowVolumePanel(): Boolean
    fun tryShowCallVolumePanel(): Boolean = tryShowVolumePanel()
    fun tryOpenCallScreen(context: Context): Boolean = false
    fun tryOpenAudioSettings(context: Context): String?
    fun tryOpenBluetoothSettings(context: Context): Boolean = false
}

/**
 * Android SDK implementation of [OutputControlLauncher] backed by [MediaRouter2] (API 34+),
 * [AudioManager.adjustStreamVolume] UI trigger (API 31+), and resolved public Settings Intents.
 */
class AndroidOutputControlLauncher(
    context: Context,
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

    override fun tryShowCallVolumePanel(): Boolean {
        val audioManager = appContext.getSystemService(AudioManager::class.java) ?: return false
        return try {
            audioManager.adjustStreamVolume(
                AudioManager.STREAM_VOICE_CALL,
                AudioManager.ADJUST_SAME,
                AudioManager.FLAG_SHOW_UI,
            )
            true
        } catch (_: Throwable) {
            false
        }
    }

    override fun tryOpenCallScreen(context: Context): Boolean {
        val pm = appContext.packageManager
        val telecomManager = runCatching {
            appContext.getSystemService(TelecomManager::class.java)
        }.getOrNull()
        val candidatePackages = buildList {
            runCatching { telecomManager?.defaultDialerPackage }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.let(::add)
            if ("com.google.android.dialer" !in this) add("com.google.android.dialer")
            if ("com.android.dialer" !in this) add("com.android.dialer")
        }

        for (pkg in candidatePackages) {
            val launchIntent = runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull() ?: continue
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (context !is Activity) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = try {
                context.startActivity(launchIntent)
                true
            } catch (_: ActivityNotFoundException) {
                false
            } catch (_: SecurityException) {
                false
            }
            if (started) return true
        }
        return false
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

    override fun tryOpenBluetoothSettings(context: Context): Boolean {
        val bluetoothIntent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        if (capabilityProbe.resolvableSettingsActions().none { it == Settings.ACTION_BLUETOOTH_SETTINGS }) {
            return false
        }
        if (context !is Activity) {
            bluetoothIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(bluetoothIntent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
