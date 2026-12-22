package gwm.audiobalance.data

import android.content.Context
import gwm.audiobalance.R
import gwm.audiobalance.audio.AudioDeviceUi
import gwm.audiobalance.audio.DeviceCategory

data class SavedProfile(
    val key: String,
    val name: String,
    val detail: String,
    val category: DeviceCategory,
    val percent: Int,
)

/**
 * Local profile storage. Device profiles live in SharedPreferences under a prefix so
 * adding another device never requires a schema migration.
 */
class BalanceStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var perDevice: Boolean
        get() = prefs.getBoolean(KEY_PER_DEVICE, true)
        set(value) = prefs.edit().putBoolean(KEY_PER_DEVICE, value).apply()

    var globalPercent: Int
        get() = prefs.getInt(KEY_GLOBAL_PERCENT, 0).coerceIn(-100, 100)
        set(value) = prefs.edit().putInt(KEY_GLOBAL_PERCENT, value.coerceIn(-100, 100)).apply()

    var initialized: Boolean
        get() = prefs.getBoolean(KEY_INITIALIZED, false)
        set(value) = prefs.edit().putBoolean(KEY_INITIALIZED, value).apply()

    var rootAutoAttempted: Boolean
        get() = prefs.getBoolean(KEY_ROOT_AUTO_ATTEMPTED, false)
        set(value) = prefs.edit().putBoolean(KEY_ROOT_AUTO_ATTEMPTED, value).apply()

    var bluetoothPermissionAsked: Boolean
        get() = prefs.getBoolean(KEY_BT_PERMISSION_ASKED, false)
        set(value) = prefs.edit().putBoolean(KEY_BT_PERMISSION_ASKED, value).apply()

    fun savedPercent(key: String): Int? =
        if (prefs.contains(PROFILE_PREFIX + key)) {
            prefs.getInt(PROFILE_PREFIX + key, 0).coerceIn(-100, 100)
        } else {
            null
        }

    fun percentFor(key: String): Int = savedPercent(key) ?: 0

    fun saveProfile(device: AudioDeviceUi, percent: Int) {
        saveProfile(device.key, device.name, device.detail, device.category, percent)
    }

    fun saveProfile(key: String, name: String, detail: String, category: DeviceCategory, percent: Int) {
        prefs.edit()
            .putInt(PROFILE_PREFIX + key, percent.coerceIn(-100, 100))
            .putString(NAME_PREFIX + key, name)
            .putString(DETAIL_PREFIX + key, detail)
            .putString(CATEGORY_PREFIX + key, category.name)
            .apply()
    }

    /** Updates display metadata for a seen device without creating a saved profile. */
    fun rememberDevice(device: AudioDeviceUi) {
        if (!prefs.contains(PROFILE_PREFIX + device.key)) return
        val editor = prefs.edit()
        if (prefs.getString(NAME_PREFIX + device.key, null) != device.name) {
            editor.putString(NAME_PREFIX + device.key, device.name)
        }
        if (prefs.getString(DETAIL_PREFIX + device.key, null) != device.detail) {
            editor.putString(DETAIL_PREFIX + device.key, device.detail)
        }
        if (prefs.getString(CATEGORY_PREFIX + device.key, null) != device.category.name) {
            editor.putString(CATEGORY_PREFIX + device.key, device.category.name)
        }
        editor.apply()
    }

    fun deleteProfile(key: String) {
        prefs.edit()
            .remove(PROFILE_PREFIX + key)
            .remove(NAME_PREFIX + key)
            .remove(DETAIL_PREFIX + key)
            .remove(CATEGORY_PREFIX + key)
            .apply()
    }

    fun profiles(): List<SavedProfile> {
        val all = prefs.all
        return all.keys
            .asSequence()
            .filter { it.startsWith(PROFILE_PREFIX) }
            .map { profileKey ->
                val key = profileKey.removePrefix(PROFILE_PREFIX)
                SavedProfile(
                    key = key,
                    name = all[NAME_PREFIX + key] as? String
                        ?: appContext.getString(R.string.device_unknown),
                    detail = all[DETAIL_PREFIX + key] as? String
                        ?: appContext.getString(R.string.device_audio_output),
                    category = runCatching {
                        DeviceCategory.valueOf(all[CATEGORY_PREFIX + key] as? String ?: "")
                    }.getOrDefault(DeviceCategory.OTHER),
                    percent = (all[profileKey] as? Int ?: 0).coerceIn(-100, 100),
                )
            }
            .sortedWith(compareBy({ it.name.lowercase() }, { it.key }))
            .toList()
    }

    private companion object {
        const val PREFS_NAME = "audio_balance"
        const val KEY_PER_DEVICE = "per_device"
        const val KEY_GLOBAL_PERCENT = "global_percent"
        const val KEY_INITIALIZED = "initialized_v1"
        const val KEY_ROOT_AUTO_ATTEMPTED = "root_auto_attempted"
        const val KEY_BT_PERMISSION_ASKED = "bt_permission_asked"
        const val PROFILE_PREFIX = "p_"
        const val NAME_PREFIX = "n_"
        const val DETAIL_PREFIX = "d_"
        const val CATEGORY_PREFIX = "c_"
    }
}
