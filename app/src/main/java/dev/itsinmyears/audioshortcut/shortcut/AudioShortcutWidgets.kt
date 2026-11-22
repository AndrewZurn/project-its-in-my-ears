package dev.itsinmyears.audioshortcut.shortcut

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import dev.itsinmyears.audioshortcut.R
import dev.itsinmyears.audioshortcut.domain.AudioRouteTarget

/** Shared base widget provider binding a 1x1 home-screen button to [ShortcutEntryActivity]. */
abstract class BaseAudioShortcutWidgetProvider(
    private val target: AudioRouteTarget,
) : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (appWidgetId in appWidgetIds) {
            updateShortcutWidget(context, appWidgetManager, appWidgetId, target)
        }
    }
}

/** 1x1 home-screen widget fallback for switching media playback to the phone speaker. */
class PhoneSpeakerWidgetProvider :
    BaseAudioShortcutWidgetProvider(AudioRouteTarget.PHONE_SPEAKER)

/** 1x1 home-screen widget fallback for switching media playback to connected hearing aids. */
class HearingAidsWidgetProvider :
    BaseAudioShortcutWidgetProvider(AudioRouteTarget.HEARING_AIDS)

internal fun updateShortcutWidget(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int,
    target: AudioRouteTarget,
) {
    val labelRes: Int
    val iconRes: Int
    val contentDescRes: Int
    when (target) {
        AudioRouteTarget.PHONE_SPEAKER -> {
            labelRes = R.string.widget_phone_speaker_label
            iconRes = R.drawable.ic_phone_speaker
            contentDescRes = R.string.widget_phone_speaker_cd
        }
        AudioRouteTarget.HEARING_AIDS -> {
            labelRes = R.string.widget_hearing_aids_label
            iconRes = R.drawable.ic_hearing_aids
            contentDescRes = R.string.widget_hearing_aids_cd
        }
    }

    val launchIntent = ShortcutIntents.createShortcutIntent(context, target)
    val requestCode = (target.ordinal + 1) * REQUEST_CODE_STRIDE + appWidgetId
    val pendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        launchIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val views = RemoteViews(context.packageName, R.layout.widget_audio_shortcut).apply {
        setTextViewText(R.id.widget_label, context.getString(labelRes))
        setImageViewResource(R.id.widget_icon, iconRes)
        setContentDescription(R.id.widget_root, context.getString(contentDescRes))
        setOnClickPendingIntent(R.id.widget_root, pendingIntent)
    }

    appWidgetManager.updateAppWidget(appWidgetId, views)
}

private const val REQUEST_CODE_STRIDE = 10_000
