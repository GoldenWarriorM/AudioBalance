package gwm.audiobalance.receiver

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothLeAudio
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbManager
import android.media.AudioDeviceInfo
import android.util.Log
import gwm.audiobalance.AudioBalanceApp

/**
 * Event-driven entry point that works even when the app process is dead.
 *
 * All of these are system broadcasts exempt from implicit-broadcast restrictions:
 *  - Bluetooth A2DP / LE Audio connection state
 *  - Bluetooth adapter on/off
 *  - wired headset plug/unplug
 *  - USB attach/detach
 *  - boot completed / app updated
 */
class AudioDeviceReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as AudioBalanceApp
        val controller = app.controller
        val pending = goAsync()
        var finished = false
        val done: () -> Unit = {
            if (!finished) {
                finished = true
                try {
                    pending.finish()
                } catch (_: Throwable) {
                    // The system already finished this broadcast.
                }
            }
        }

        try {
            when (val action = intent.action) {
                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED -> handleBluetoothProfile(
                    intent,
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    controller,
                    done,
                )

                BluetoothLeAudio.ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED -> handleBluetoothProfile(
                    intent,
                    AudioDeviceInfo.TYPE_BLE_HEADSET,
                    controller,
                    done,
                )

                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    if (state == BluetoothAdapter.STATE_OFF || state == BluetoothAdapter.STATE_TURNING_OFF) {
                        controller.onBluetoothAdapterOff(done)
                    } else {
                        controller.onGenericDeviceEvent("bluetooth adapter state=$state", done)
                    }
                }

                Intent.ACTION_HEADSET_PLUG -> {
                    val plugged = intent.getIntExtra("state", -1) == 1
                    controller.onGenericDeviceEvent("headset plug=$plugged", done)
                }

                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                UsbManager.ACTION_USB_DEVICE_DETACHED,
                UsbManager.ACTION_USB_ACCESSORY_ATTACHED,
                UsbManager.ACTION_USB_ACCESSORY_DETACHED,
                -> controller.onGenericDeviceEvent("usb ${action.substringAfterLast('.')}", done)

                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
                -> controller.onGenericDeviceEvent("boot/replaced ${action.substringAfterLast('.')}", done)

                else -> done()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "receiver failed for ${intent.action}", t)
            done()
        }
    }

    private fun handleBluetoothProfile(
        intent: Intent,
        audioType: Int,
        controller: gwm.audiobalance.system.BalanceController,
        done: () -> Unit,
    ) {
        val state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED)
        val device: BluetoothDevice? =
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        val address = try {
            device?.address
        } catch (_: Throwable) {
            null
        }
        if (address.isNullOrBlank()) {
            // No device identity in the broadcast: still re-evaluate the active route.
            controller.onGenericDeviceEvent("bt profile state=$state without address", done)
            return
        }
        val name = try {
            device?.name
        } catch (_: Throwable) {
            null
        }
        controller.onBluetoothProfileEvent(audioType, address, name, state, done)
    }

    private companion object {
        const val TAG = "AudioBalance"
    }
}
