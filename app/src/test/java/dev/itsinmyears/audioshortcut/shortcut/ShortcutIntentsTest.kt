package dev.itsinmyears.audioshortcut.shortcut

import android.app.Application
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import dev.itsinmyears.audioshortcut.R
import dev.itsinmyears.audioshortcut.domain.AudioRouteTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAppWidgetManager

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ShortcutIntentsTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun createShortcutIntent_phoneSpeaker_setsActionComponentExtraAndFlags() {
        val intent = ShortcutIntents.createShortcutIntent(context, AudioRouteTarget.PHONE_SPEAKER)

        assertEquals(ShortcutIntents.ACTION_PHONE_SPEAKER, intent.action)
        assertEquals(ShortcutEntryActivity::class.java.name, intent.component?.className)
        assertEquals(
            AudioRouteTarget.PHONE_SPEAKER.name,
            intent.getStringExtra(ShortcutIntents.EXTRA_TARGET),
        )
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)
        assertEquals(AudioRouteTarget.PHONE_SPEAKER, ShortcutIntents.parseTarget(intent))
    }

    @Test
    fun createShortcutIntent_hearingAids_setsActionComponentExtraAndFlags() {
        val intent = ShortcutIntents.createShortcutIntent(context, AudioRouteTarget.HEARING_AIDS)

        assertEquals(ShortcutIntents.ACTION_HEARING_AIDS, intent.action)
        assertEquals(ShortcutEntryActivity::class.java.name, intent.component?.className)
        assertEquals(
            AudioRouteTarget.HEARING_AIDS.name,
            intent.getStringExtra(ShortcutIntents.EXTRA_TARGET),
        )
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)
        assertEquals(AudioRouteTarget.HEARING_AIDS, ShortcutIntents.parseTarget(intent))
    }

    @Test
    fun parseTarget_handlesFallbackExtraAndPrecedence() {
        val speakerExtraOnly = Intent(context, ShortcutEntryActivity::class.java).apply {
            putExtra(ShortcutIntents.EXTRA_TARGET, AudioRouteTarget.PHONE_SPEAKER.name)
        }
        assertEquals(AudioRouteTarget.PHONE_SPEAKER, ShortcutIntents.parseTarget(speakerExtraOnly))

        val hearingAidsExtraOnly = Intent(context, ShortcutEntryActivity::class.java).apply {
            putExtra(ShortcutIntents.EXTRA_TARGET, AudioRouteTarget.HEARING_AIDS.name)
        }
        assertEquals(AudioRouteTarget.HEARING_AIDS, ShortcutIntents.parseTarget(hearingAidsExtraOnly))

        val actionOverridesExtra = Intent(ShortcutIntents.ACTION_HEARING_AIDS).apply {
            putExtra(ShortcutIntents.EXTRA_TARGET, AudioRouteTarget.PHONE_SPEAKER.name)
        }
        assertEquals(AudioRouteTarget.HEARING_AIDS, ShortcutIntents.parseTarget(actionOverridesExtra))
    }

    @Test
    fun parseTarget_returnsNullForNullEmptyOrMalformedIntents() {
        assertNull(ShortcutIntents.parseTarget(null))
        assertNull(ShortcutIntents.parseTarget(Intent()))
        assertNull(ShortcutIntents.parseTarget(Intent("dev.itsinmyears.audioshortcut.action.UNKNOWN")))
        assertNull(
            ShortcutIntents.parseTarget(
                Intent().putExtra(ShortcutIntents.EXTRA_TARGET, "INVALID_TARGET"),
            ),
        )
        assertNull(
            ShortcutIntents.parseTarget(
                Intent().putExtra(ShortcutIntents.EXTRA_TARGET, 12345),
            ),
        )
    }

    @Test
    fun widgetProviders_renderDistinctLabelsAndLaunchShortcutEntryActivity() {
        val appWidgetManager = android.appwidget.AppWidgetManager.getInstance(context)
        val shadowWidgetManager: ShadowAppWidgetManager = Shadows.shadowOf(appWidgetManager)

        val speakerWidgetId = shadowWidgetManager.createWidget(
            PhoneSpeakerWidgetProvider::class.java,
            R.layout.widget_audio_shortcut,
        )
        val speakerView = shadowWidgetManager.getViewFor(speakerWidgetId)
        assertEquals(
            "Phone Speaker",
            speakerView.findViewById<TextView>(R.id.widget_label).text.toString(),
        )
        speakerView.findViewById<View>(R.id.widget_root).performClick()

        val speakerStartedIntent = Shadows.shadowOf(context as Application).nextStartedActivity
        assertNotNull(speakerStartedIntent)
        assertEquals(ShortcutIntents.ACTION_PHONE_SPEAKER, speakerStartedIntent.action)
        assertEquals(
            ShortcutEntryActivity::class.java.name,
            speakerStartedIntent.component?.className,
        )

        val hearingAidsWidgetId = shadowWidgetManager.createWidget(
            HearingAidsWidgetProvider::class.java,
            R.layout.widget_audio_shortcut,
        )
        val hearingAidsView = shadowWidgetManager.getViewFor(hearingAidsWidgetId)
        assertEquals(
            "Hearing Aids",
            hearingAidsView.findViewById<TextView>(R.id.widget_label).text.toString(),
        )
        hearingAidsView.findViewById<View>(R.id.widget_root).performClick()

        val hearingAidsStartedIntent = Shadows.shadowOf(context as Application).nextStartedActivity
        assertNotNull(hearingAidsStartedIntent)
        assertEquals(ShortcutIntents.ACTION_HEARING_AIDS, hearingAidsStartedIntent.action)
        assertEquals(
            ShortcutEntryActivity::class.java.name,
            hearingAidsStartedIntent.component?.className,
        )
    }
}
