package dev.itsinmyears.audioshortcut.audio

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.itsinmyears.audioshortcut.domain.DetectedBluetoothDevice
import dev.itsinmyears.audioshortcut.domain.SaveDeviceResult
import dev.itsinmyears.audioshortcut.domain.SavedBluetoothDevice
import dev.itsinmyears.audioshortcut.domain.SavedDeviceKind
import dev.itsinmyears.audioshortcut.domain.isLikelyConnected
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SharedPreferencesSavedDeviceStoreTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(SharedPreferencesSavedDeviceStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `addDevice persists across store instances and emits reactively`() = runTest {
        var nextId = 0
        val prefs = context.getSharedPreferences(
            SharedPreferencesSavedDeviceStore.PREFS_NAME,
            Context.MODE_PRIVATE,
        )
        val store1 = SharedPreferencesSavedDeviceStore(prefs) { "id-${++nextId}" }

        assertTrue(store1.observeDevices().first().isEmpty())

        val addSpeaker = store1.addDevice(
            name = "  Kitchen Speaker  ",
            kind = SavedDeviceKind.SPEAKER,
            matchProductName = "JBL Flip 6",
        )
        assertTrue(addSpeaker is SaveDeviceResult.Saved)
        val savedSpeaker = (addSpeaker as SaveDeviceResult.Saved).device
        assertEquals("id-1", savedSpeaker.id)
        assertEquals("Kitchen Speaker", savedSpeaker.name)
        assertEquals(SavedDeviceKind.SPEAKER, savedSpeaker.kind)
        assertEquals("JBL Flip 6", savedSpeaker.matchProductName)

        val addHeadphones = store1.addDevice(
            name = "Sony WH-1000XM5",
            kind = SavedDeviceKind.HEADPHONES,
        )
        assertTrue(addHeadphones is SaveDeviceResult.Saved)

        val store2 = SharedPreferencesSavedDeviceStore(prefs) { "id-${++nextId}" }
        val reloaded = store2.observeDevices().first()
        assertEquals(2, reloaded.size)
        assertEquals("Kitchen Speaker", reloaded[0].name)
        assertEquals("JBL Flip 6", reloaded[0].matchProductName)
        assertEquals("Sony WH-1000XM5", reloaded[1].name)
        assertEquals(SavedDeviceKind.HEADPHONES, reloaded[1].kind)
    }

    @Test
    fun `addDevice rejects blank names and duplicates`() {
        val prefs = context.getSharedPreferences(
            SharedPreferencesSavedDeviceStore.PREFS_NAME,
            Context.MODE_PRIVATE,
        )
        val store = SharedPreferencesSavedDeviceStore(prefs)

        assertEquals(SaveDeviceResult.InvalidName, store.addDevice("   "))
        assertTrue(
            store.addDevice(
                name = "Living Room Speaker",
                kind = SavedDeviceKind.SPEAKER,
                matchProductName = "Sonos Roam",
            ) is SaveDeviceResult.Saved,
        )

        assertEquals(SaveDeviceResult.Duplicate, store.addDevice("living room speaker"))
        assertEquals(
            SaveDeviceResult.Duplicate,
            store.addDevice(
                name = "Patio Speaker",
                matchProductName = "sonos roam",
            ),
        )
    }

    @Test
    fun `removeDevice deletes entry and persists removal`() {
        val prefs = context.getSharedPreferences(
            SharedPreferencesSavedDeviceStore.PREFS_NAME,
            Context.MODE_PRIVATE,
        )
        val store = SharedPreferencesSavedDeviceStore(prefs) { "speaker-1" }

        store.addDevice("Deck Speaker", SavedDeviceKind.SPEAKER)
        assertFalse(store.removeDevice("missing-id"))
        assertTrue(store.removeDevice("speaker-1"))
        assertTrue(store.getDevices().isEmpty())

        val reloaded = SharedPreferencesSavedDeviceStore(prefs)
        assertTrue(reloaded.getDevices().isEmpty())
    }

    @Test
    fun `corrupted JSON falls back cleanly to empty list`() {
        val prefs = context.getSharedPreferences(
            SharedPreferencesSavedDeviceStore.PREFS_NAME,
            Context.MODE_PRIVATE,
        )
        prefs.edit()
            .putString(SharedPreferencesSavedDeviceStore.KEY_SAVED_DEVICES, "{not-valid-json")
            .commit()

        val store = SharedPreferencesSavedDeviceStore(prefs)
        assertTrue(store.getDevices().isEmpty())
    }

    @Test
    fun `isLikelyConnected matches either matchProductName or display name case-insensitively`() {
        val connected = listOf(
            DetectedBluetoothDevice(name = "JBL Flip 6", suggestedKind = SavedDeviceKind.OTHER_BLUETOOTH),
            DetectedBluetoothDevice(name = "Bedroom Speaker", suggestedKind = SavedDeviceKind.SPEAKER),
        )

        val renamedDevice = SavedBluetoothDevice(
            id = "1",
            name = "Kitchen Speaker",
            kind = SavedDeviceKind.SPEAKER,
            matchProductName = "jbl flip 6",
        )
        val manualMatch = SavedBluetoothDevice(
            id = "2",
            name = "bedroom speaker",
            kind = SavedDeviceKind.SPEAKER,
        )
        val offlineDevice = SavedBluetoothDevice(
            id = "3",
            name = "Garage Speaker",
            kind = SavedDeviceKind.SPEAKER,
        )

        assertTrue(renamedDevice.isLikelyConnected(connected))
        assertTrue(manualMatch.isLikelyConnected(connected))
        assertFalse(offlineDevice.isLikelyConnected(connected))
    }
}
