package dev.itsinmyears.audioshortcut.audio

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dev.itsinmyears.audioshortcut.domain.SaveDeviceResult
import dev.itsinmyears.audioshortcut.domain.SavedBluetoothDevice
import dev.itsinmyears.audioshortcut.domain.SavedDeviceKind
import dev.itsinmyears.audioshortcut.domain.SavedDeviceStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Local-only [SavedDeviceStore] backed by [SharedPreferences] and JSON serialization.
 * Requires zero permissions and keeps saved Bluetooth devices across app restarts.
 */
class SharedPreferencesSavedDeviceStore internal constructor(
    private val preferences: SharedPreferences,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) : SavedDeviceStore {

    constructor(context: Context) : this(
        preferences = (context.applicationContext ?: context)
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    private val lock = Any()
    private val devicesFlow = MutableStateFlow(loadFromPreferences())

    override fun observeDevices(): Flow<List<SavedBluetoothDevice>> = devicesFlow.asStateFlow()

    override fun getDevices(): List<SavedBluetoothDevice> = devicesFlow.value

    override fun addDevice(
        name: String,
        kind: SavedDeviceKind,
        matchProductName: String?,
    ): SaveDeviceResult {
        val cleanedName = name.trim()
        if (cleanedName.isEmpty()) {
            return SaveDeviceResult.InvalidName
        }
        val cleanedMatch = matchProductName?.trim()?.takeIf { it.isNotEmpty() }

        synchronized(lock) {
            val current = devicesFlow.value
            val isDuplicate = current.any { existing ->
                existing.name.equals(cleanedName, ignoreCase = true) ||
                    (
                        cleanedMatch != null &&
                            existing.matchProductName?.equals(cleanedMatch, ignoreCase = true) == true
                        )
            }
            if (isDuplicate) {
                return SaveDeviceResult.Duplicate
            }

            val newDevice = SavedBluetoothDevice(
                id = idGenerator(),
                name = cleanedName,
                kind = kind,
                matchProductName = cleanedMatch,
            )
            val updated = current + newDevice
            persistToPreferences(updated)
            devicesFlow.value = updated
            return SaveDeviceResult.Saved(newDevice)
        }
    }

    override fun removeDevice(id: String): Boolean {
        synchronized(lock) {
            val current = devicesFlow.value
            val updated = current.filterNot { it.id == id }
            if (updated.size == current.size) {
                return false
            }
            persistToPreferences(updated)
            devicesFlow.value = updated
            return true
        }
    }

    private fun loadFromPreferences(): List<SavedBluetoothDevice> {
        val raw = preferences.getString(KEY_SAVED_DEVICES, null) ?: return emptyList()
        return deserializeDevices(raw)
    }

    private fun persistToPreferences(devices: List<SavedBluetoothDevice>) {
        preferences.edit {
            putString(KEY_SAVED_DEVICES, serializeDevices(devices))
        }
    }

    internal companion object {
        const val PREFS_NAME = "audio_shortcut_saved_devices"
        const val KEY_SAVED_DEVICES = "saved_bluetooth_devices_json"

        private const val FIELD_ID = "id"
        private const val FIELD_NAME = "name"
        private const val FIELD_KIND = "kind"
        private const val FIELD_MATCH_PRODUCT_NAME = "matchProductName"

        internal fun serializeDevices(devices: List<SavedBluetoothDevice>): String {
            val array = JSONArray()
            devices.forEach { device ->
                val obj = JSONObject().apply {
                    put(FIELD_ID, device.id)
                    put(FIELD_NAME, device.name)
                    put(FIELD_KIND, device.kind.name)
                    if (!device.matchProductName.isNullOrBlank()) {
                        put(FIELD_MATCH_PRODUCT_NAME, device.matchProductName)
                    }
                }
                array.put(obj)
            }
            return array.toString()
        }

        internal fun deserializeDevices(rawJson: String): List<SavedBluetoothDevice> {
            return try {
                val array = JSONArray(rawJson)
                buildList(array.length()) {
                    for (index in 0 until array.length()) {
                        val obj = array.optJSONObject(index) ?: continue
                        val id = obj.optString(FIELD_ID).trim()
                        val name = obj.optString(FIELD_NAME).trim()
                        if (id.isEmpty() || name.isEmpty()) continue
                        val rawKind = obj.optString(FIELD_KIND)
                        val kind = SavedDeviceKind.entries.firstOrNull { it.name == rawKind }
                            ?: SavedDeviceKind.SPEAKER
                        val matchProductName = obj.optString(FIELD_MATCH_PRODUCT_NAME)
                            .trim()
                            .takeIf { it.isNotEmpty() }
                        add(
                            SavedBluetoothDevice(
                                id = id,
                                name = name,
                                kind = kind,
                                matchProductName = matchProductName,
                            ),
                        )
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
