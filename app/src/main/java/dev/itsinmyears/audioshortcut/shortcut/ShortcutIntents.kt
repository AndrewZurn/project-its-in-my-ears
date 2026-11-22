package dev.itsinmyears.audioshortcut.shortcut

import android.content.Context
import android.content.Intent
import dev.itsinmyears.audioshortcut.domain.AudioRouteTarget

/** Intent actions, extras, and helpers for shortcut and widget entry points. */
object ShortcutIntents {
    const val ACTION_PHONE_SPEAKER = "dev.itsinmyears.audioshortcut.action.PHONE_SPEAKER"
    const val ACTION_HEARING_AIDS = "dev.itsinmyears.audioshortcut.action.HEARING_AIDS"
    const val EXTRA_TARGET = "dev.itsinmyears.audioshortcut.extra.TARGET"

    /** Builds an explicit [Intent] targeting [ShortcutEntryActivity] for [target]. */
    fun createShortcutIntent(context: Context, target: AudioRouteTarget): Intent {
        val action = when (target) {
            AudioRouteTarget.PHONE_SPEAKER -> ACTION_PHONE_SPEAKER
            AudioRouteTarget.HEARING_AIDS -> ACTION_HEARING_AIDS
        }
        return Intent(action).apply {
            setClass(context, ShortcutEntryActivity::class.java)
            putExtra(EXTRA_TARGET, target.name)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
    }

    /** Parses the requested [AudioRouteTarget] from an intent action or fallback extra. */
    fun parseTarget(intent: Intent?): AudioRouteTarget? {
        if (intent == null) return null
        return when (intent.action) {
            ACTION_PHONE_SPEAKER -> AudioRouteTarget.PHONE_SPEAKER
            ACTION_HEARING_AIDS -> AudioRouteTarget.HEARING_AIDS
            else -> {
                val rawTarget = try {
                    intent.getStringExtra(EXTRA_TARGET)?.trim()
                } catch (_: RuntimeException) {
                    null
                } ?: return null
                AudioRouteTarget.entries.firstOrNull { it.name == rawTarget }
            }
        }
    }
}
