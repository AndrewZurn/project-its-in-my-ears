package dev.itsinmyears.audioshortcut.shortcut

import android.content.Context
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import dev.itsinmyears.audioshortcut.R
import dev.itsinmyears.audioshortcut.domain.AudioRouteTarget
import dev.itsinmyears.audioshortcut.domain.PinShortcutOutcome
import dev.itsinmyears.audioshortcut.domain.ShortcutPinningController

/** Gateway isolating [ShortcutManagerCompat] calls for deterministic unit testing. */
internal interface ShortcutCompatGateway {
    fun isRequestPinShortcutSupported(context: Context): Boolean
    fun getPinnedShortcutIds(context: Context): Set<String>
    fun requestPinShortcut(context: Context, shortcutInfo: ShortcutInfoCompat): Boolean
}

internal object AndroidShortcutCompatGateway : ShortcutCompatGateway {
    override fun isRequestPinShortcutSupported(context: Context): Boolean =
        ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    override fun getPinnedShortcutIds(context: Context): Set<String> =
        ShortcutManagerCompat
            .getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED)
            .mapTo(mutableSetOf()) { it.id }

    override fun requestPinShortcut(context: Context, shortcutInfo: ShortcutInfoCompat): Boolean =
        ShortcutManagerCompat.requestPinShortcut(context, shortcutInfo, null)
}

/** Manages checking and pinning home-screen shortcuts for audio route targets. */
class HomeShortcutManager internal constructor(
    private val context: Context,
    private val gateway: ShortcutCompatGateway,
) : ShortcutPinningController {

    constructor(context: Context) : this(context, AndroidShortcutCompatGateway)

    override fun isPinningSupported(): Boolean = try {
        gateway.isRequestPinShortcutSupported(context)
    } catch (_: Exception) {
        false
    }

    override fun requestPinPhoneSpeaker(): PinShortcutOutcome =
        requestPin(AudioRouteTarget.PHONE_SPEAKER)

    override fun requestPinHearingAids(): PinShortcutOutcome =
        requestPin(AudioRouteTarget.HEARING_AIDS)

    private fun requestPin(target: AudioRouteTarget): PinShortcutOutcome {
        if (!isPinningSupported()) {
            return PinShortcutOutcome.UNSUPPORTED_BY_LAUNCHER
        }

        val spec = specFor(target)
        return try {
            val pinnedIds = gateway.getPinnedShortcutIds(context)
            if (spec.id in pinnedIds) {
                return PinShortcutOutcome.ALREADY_PINNED
            }

            val shortcutInfo = ShortcutInfoCompat.Builder(context, spec.id)
                .setShortLabel(context.getString(spec.shortLabelRes))
                .setLongLabel(context.getString(spec.longLabelRes))
                .setIcon(IconCompat.createWithResource(context, spec.iconRes))
                .setIntent(ShortcutIntents.createShortcutIntent(context, target))
                .build()

            if (gateway.requestPinShortcut(context, shortcutInfo)) {
                PinShortcutOutcome.REQUESTED
            } else {
                PinShortcutOutcome.FAILED
            }
        } catch (_: Exception) {
            PinShortcutOutcome.FAILED
        }
    }

    private fun specFor(target: AudioRouteTarget): ShortcutSpec = when (target) {
        AudioRouteTarget.PHONE_SPEAKER -> ShortcutSpec(
            id = SHORTCUT_ID_PHONE_SPEAKER,
            shortLabelRes = R.string.shortcut_phone_speaker_short_label,
            longLabelRes = R.string.shortcut_phone_speaker_long_label,
            iconRes = R.drawable.ic_phone_speaker,
        )
        AudioRouteTarget.HEARING_AIDS -> ShortcutSpec(
            id = SHORTCUT_ID_HEARING_AIDS,
            shortLabelRes = R.string.shortcut_hearing_aids_short_label,
            longLabelRes = R.string.shortcut_hearing_aids_long_label,
            iconRes = R.drawable.ic_hearing_aids,
        )
    }

    private data class ShortcutSpec(
        val id: String,
        val shortLabelRes: Int,
        val longLabelRes: Int,
        val iconRes: Int,
    )

    companion object {
        const val SHORTCUT_ID_PHONE_SPEAKER = "shortcut_phone_speaker"
        const val SHORTCUT_ID_HEARING_AIDS = "shortcut_hearing_aids"
    }
}
