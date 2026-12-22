package gwm.audiobalance.audio

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import gwm.audiobalance.R
import java.util.Locale

enum class DeviceCategory {
    BLUETOOTH,
    WIRED,
    USB,
    SPEAKER,
    OTHER,
}

/** Everything the UI needs to identify an audio output and its saved profile. */
data class AudioDeviceUi(
    val key: String,
    val name: String,
    val detail: String,
    val category: DeviceCategory,
)

/**
 * Maps Android audio devices to stable profile keys and human readable labels.
 *
 * Profile keys deliberately avoid display names for Bluetooth devices (which can change):
 * Bluetooth devices are keyed by profile type + MAC address.
 */
object AudioDevices {
    private val mediaAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    /** Output currently chosen by AudioPolicy for media, if any. */
    fun currentMediaDevice(context: Context): AudioDeviceInfo? {
        val am = context.getSystemService(AudioManager::class.java)
        val active = try {
            am.getAudioDevicesForAttributes(mediaAttributes)
        } catch (_: Throwable) {
            emptyList()
        }
        active.firstOrNull { it.isUsableSink() }?.let { return it }

        return connectedOutputs(context).sortedWith(compareBy { priority(it.type) }).firstOrNull()
    }

    /**
     * Best connected output that is not [excludeKey].
     *
     * Used right after a disconnect broadcast, when AudioPolicy may still briefly report
     * the device that just went away.
     */
    fun bestConnectedExcluding(
        context: Context,
        excludeKey: String?,
        excludeBluetooth: Boolean = false,
        excludeAddress: String? = null,
    ): AudioDeviceInfo? {
        val addr = excludeAddress?.uppercase(Locale.US)
        return connectedOutputs(context)
            .asSequence()
            .filter { keyFor(it) != excludeKey }
            .filter { !(excludeBluetooth && categoryFor(it.type) == DeviceCategory.BLUETOOTH) }
            // A Bluetooth headset exposes several profiles (A2DP, SCO) with the same MAC.
            // While A2DP is going away, its SCO sibling must not be picked as the fallback.
            .filter {
                !(addr != null &&
                    categoryFor(it.type) == DeviceCategory.BLUETOOTH &&
                    it.address.orEmpty().uppercase(Locale.US) == addr)
            }
            .sortedWith(compareBy { priority(it.type) })
            .firstOrNull()
    }

    private fun connectedOutputs(context: Context): List<AudioDeviceInfo> {
        val am = context.getSystemService(AudioManager::class.java)
        return try {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.isUsableSink() }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun AudioDeviceInfo.isUsableSink(): Boolean =
        isSink && type != AudioDeviceInfo.TYPE_TELEPHONY && type != AudioDeviceInfo.TYPE_REMOTE_SUBMIX

    private fun priority(type: Int): Int = when (type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> 0
        AudioDeviceInfo.TYPE_BLE_HEADSET -> 1
        AudioDeviceInfo.TYPE_BLE_SPEAKER -> 2
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> 3
        AudioDeviceInfo.TYPE_BLE_BROADCAST -> 4
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> 10
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> 11
        AudioDeviceInfo.TYPE_USB_HEADSET -> 12
        AudioDeviceInfo.TYPE_USB_DEVICE -> 13
        AudioDeviceInfo.TYPE_USB_ACCESSORY -> 14
        AudioDeviceInfo.TYPE_LINE_ANALOG -> 15
        AudioDeviceInfo.TYPE_LINE_DIGITAL -> 16
        AudioDeviceInfo.TYPE_AUX_LINE -> 17
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> 50
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> 51
        // The earpiece is listed among outputs but is never a media fallback while the
        // loudspeaker is available.
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> 60
        else -> 40
    }

    fun btKey(type: Int, address: String, fallbackName: String? = null): String {
        val addr = address.uppercase(Locale.US)
        val id = addr.ifEmpty { fallbackName.orEmpty().lowercase(Locale.ROOT) }
        return "bt:$type:$id"
    }

    fun keyFor(device: AudioDeviceInfo): String {
        val address = device.address.orEmpty().uppercase(Locale.US)
        val product = device.productName?.toString().orEmpty().trim()
        return when (device.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST,
            -> "bt:${device.type}:" + address.ifEmpty { product.lowercase(Locale.ROOT) }

            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
            -> "builtin"

            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL,
            AudioDeviceInfo.TYPE_AUX_LINE,
            -> "wired:${device.type}:" + address.ifEmpty { product.lowercase(Locale.ROOT) }

            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
            -> "usb:${device.type}:" + address.ifEmpty { product.lowercase(Locale.ROOT) }

            else -> "other:${device.type}:$address:$product"
        }
    }

    fun categoryFor(type: Int): DeviceCategory = when (type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_BLE_BROADCAST,
        -> DeviceCategory.BLUETOOTH

        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_LINE_ANALOG,
        AudioDeviceInfo.TYPE_LINE_DIGITAL,
        AudioDeviceInfo.TYPE_AUX_LINE,
        -> DeviceCategory.WIRED

        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_ACCESSORY,
        -> DeviceCategory.USB

        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
        -> DeviceCategory.SPEAKER

        else -> DeviceCategory.OTHER
    }

    fun detailFor(context: Context, type: Int): String = context.getString(
        when (type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> R.string.detail_bt_a2dp
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> R.string.detail_bt_sco
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            -> R.string.detail_bt_le_audio

            AudioDeviceInfo.TYPE_BLE_BROADCAST -> R.string.detail_bt_auracast
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> R.string.detail_wired_headset
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> R.string.detail_wired_headphones
            AudioDeviceInfo.TYPE_LINE_ANALOG -> R.string.detail_line_analog
            AudioDeviceInfo.TYPE_LINE_DIGITAL -> R.string.detail_line_digital
            AudioDeviceInfo.TYPE_AUX_LINE -> R.string.detail_aux
            AudioDeviceInfo.TYPE_USB_HEADSET -> R.string.detail_usb_headset
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
            -> R.string.detail_usb_audio

            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
            -> R.string.detail_speaker

            else -> R.string.detail_audio_output
        },
    )

    fun toUi(context: Context, device: AudioDeviceInfo): AudioDeviceUi {
        val type = device.type
        val category = categoryFor(type)
        val product = device.productName?.toString()?.trim().orEmpty()
        val name = when (category) {
            DeviceCategory.BLUETOOTH -> {
                val remote = bluetoothName(context, device.address)
                when {
                    remote.isNotBlank() -> remote
                    product.isNotBlank() && !isGenericName(product) -> product
                    else -> context.getString(R.string.device_bluetooth_headphones)
                }
            }

            DeviceCategory.SPEAKER -> context.getString(R.string.device_speaker)
            DeviceCategory.WIRED -> when {
                product.isNotBlank() && !isGenericName(product) -> product
                type == AudioDeviceInfo.TYPE_WIRED_HEADSET -> context.getString(R.string.detail_wired_headset)
                else -> context.getString(R.string.detail_wired_headphones)
            }

            DeviceCategory.USB -> product.ifBlank { context.getString(R.string.detail_usb_audio) }
            DeviceCategory.OTHER -> product.ifBlank { context.getString(R.string.device_audio_output) }
        }
        return AudioDeviceUi(
            key = keyFor(device),
            name = name,
            detail = detailFor(context, type),
            category = category,
        )
    }

    /** Identity for a Bluetooth broadcast, usable before AudioPolicy exposes the device. */
    fun btIdentity(context: Context, type: Int, address: String, name: String?): AudioDeviceUi {
        val remote = name?.trim().orEmpty().ifBlank { bluetoothName(context, address) }
        return AudioDeviceUi(
            key = btKey(type, address, remote),
            name = remote.ifBlank { context.getString(R.string.device_bluetooth_headphones) },
            detail = detailFor(context, type),
            category = DeviceCategory.BLUETOOTH,
        )
    }

    private fun isGenericName(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return lower == "bluetooth" ||
            lower == "bluetooth audio" ||
            lower == "bluetooth a2dp" ||
            lower == "unknown" ||
            lower.startsWith("bluetooth ")
    }

    private fun bluetoothName(context: Context, address: String?): String {
        if (address.isNullOrBlank()) return ""
        if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            return ""
        }
        return try {
            val manager = context.getSystemService(BluetoothManager::class.java)
            val adapter: BluetoothAdapter = manager?.adapter ?: return ""
            if (!adapter.isEnabled) return ""
            adapter.getRemoteDevice(address).name.orEmpty()
        } catch (_: Throwable) {
            ""
        }
    }
}
