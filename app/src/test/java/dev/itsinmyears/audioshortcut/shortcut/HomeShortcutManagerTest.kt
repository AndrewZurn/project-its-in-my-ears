package dev.itsinmyears.audioshortcut.shortcut

import android.app.Application
import android.content.Context
import android.content.pm.ShortcutManager
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.test.core.app.ApplicationProvider
import dev.itsinmyears.audioshortcut.domain.PinShortcutOutcome
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowShortcutManager

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class HomeShortcutManagerTest {

    private lateinit var context: Context
    private lateinit var shadowShortcutManager: ShadowShortcutManager
    private lateinit var shortcutManager: HomeShortcutManager

    @Before
    fun setUp() {
        ShadowShortcutManager.reset()
        context = ApplicationProvider.getApplicationContext()
        val platformManager = context.getSystemService(ShortcutManager::class.java)
        shadowShortcutManager = Shadows.shadowOf(platformManager)
        shortcutManager = HomeShortcutManager(context)
    }

    @After
    fun tearDown() {
        ShadowShortcutManager.reset()
    }

    @Test
    fun isPinningSupported_reflectsLauncherCapability() {
        shadowShortcutManager.setIsRequestPinShortcutSupported(true)
        assertTrue(shortcutManager.isPinningSupported())

        shadowShortcutManager.setIsRequestPinShortcutSupported(false)
        assertFalse(shortcutManager.isPinningSupported())
    }

    @Test
    fun requestPin_returnsUnsupportedWhenLauncherDoesNotSupportPinning() {
        shadowShortcutManager.setIsRequestPinShortcutSupported(false)

        assertEquals(
            PinShortcutOutcome.UNSUPPORTED_BY_LAUNCHER,
            shortcutManager.requestPinPhoneSpeaker(),
        )
        assertEquals(
            PinShortcutOutcome.UNSUPPORTED_BY_LAUNCHER,
            shortcutManager.requestPinHearingAids(),
        )
        assertTrue(
            context.getSystemService(ShortcutManager::class.java).pinnedShortcuts.isEmpty(),
        )
    }

    @Test
    fun requestPinPhoneSpeaker_pinsShortcutAndDetectsAlreadyPinned() {
        shadowShortcutManager.setIsRequestPinShortcutSupported(true)

        val firstOutcome = shortcutManager.requestPinPhoneSpeaker()
        assertEquals(PinShortcutOutcome.REQUESTED, firstOutcome)

        val pinned = context.getSystemService(ShortcutManager::class.java).pinnedShortcuts
        val speakerShortcut = pinned.firstOrNull {
            it.id == HomeShortcutManager.SHORTCUT_ID_PHONE_SPEAKER
        }
        assertNotNull(speakerShortcut)
        assertEquals("Phone Speaker", speakerShortcut?.shortLabel?.toString())
        assertEquals(ShortcutIntents.ACTION_PHONE_SPEAKER, speakerShortcut?.intent?.action)

        val secondOutcome = shortcutManager.requestPinPhoneSpeaker()
        assertEquals(PinShortcutOutcome.ALREADY_PINNED, secondOutcome)
    }

    @Test
    fun requestPinHearingAids_pinsShortcutAndDetectsAlreadyPinned() {
        shadowShortcutManager.setIsRequestPinShortcutSupported(true)

        val firstOutcome = shortcutManager.requestPinHearingAids()
        assertEquals(PinShortcutOutcome.REQUESTED, firstOutcome)

        val pinned = context.getSystemService(ShortcutManager::class.java).pinnedShortcuts
        val hearingAidsShortcut = pinned.firstOrNull {
            it.id == HomeShortcutManager.SHORTCUT_ID_HEARING_AIDS
        }
        assertNotNull(hearingAidsShortcut)
        assertEquals("Hearing Aids", hearingAidsShortcut?.shortLabel?.toString())
        assertEquals(ShortcutIntents.ACTION_HEARING_AIDS, hearingAidsShortcut?.intent?.action)

        val secondOutcome = shortcutManager.requestPinHearingAids()
        assertEquals(PinShortcutOutcome.ALREADY_PINNED, secondOutcome)
    }

    @Test
    fun requestPin_returnsFailedWhenGatewayRejectsOrThrows() {
        val rejectingManager = HomeShortcutManager(
            context = context,
            gateway = object : ShortcutCompatGateway {
                override fun isRequestPinShortcutSupported(context: Context): Boolean = true
                override fun getPinnedShortcutIds(context: Context): Set<String> = emptySet()
                override fun requestPinShortcut(
                    context: Context,
                    shortcutInfo: ShortcutInfoCompat,
                ): Boolean = false
            },
        )
        assertEquals(PinShortcutOutcome.FAILED, rejectingManager.requestPinPhoneSpeaker())

        val throwingManager = HomeShortcutManager(
            context = context,
            gateway = object : ShortcutCompatGateway {
                override fun isRequestPinShortcutSupported(context: Context): Boolean = true
                override fun getPinnedShortcutIds(context: Context): Set<String> = emptySet()
                override fun requestPinShortcut(
                    context: Context,
                    shortcutInfo: ShortcutInfoCompat,
                ): Boolean {
                    throw IllegalStateException("Shortcut service unavailable")
                }
            },
        )
        assertEquals(PinShortcutOutcome.FAILED, throwingManager.requestPinHearingAids())
    }
}
