package gwm.audiobalance

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import gwm.audiobalance.sound.TestTonePlayer
import gwm.audiobalance.ui.AudioBalanceTheme
import gwm.audiobalance.ui.BalanceScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val controller = (application as AudioBalanceApp).controller

        setContent {
            AudioBalanceTheme {
                val state by controller.state.collectAsState()
                var tonePlaying by remember { mutableStateOf(false) }
                val tonePlayer = remember { TestTonePlayer() }
                val lifecycleOwner = LocalLifecycleOwner.current

                val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) {
                    controller.onBluetoothPermissionChanged()
                }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> controller.refreshOnResume()
                            Lifecycle.Event.ON_STOP -> {
                                // Never leave the test tone running in the background.
                                tonePlayer.stop()
                                tonePlaying = false
                            }

                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        tonePlayer.stop()
                    }
                }

                LaunchedEffect(Unit) {
                    if (!state.bluetoothPermission && controller.shouldAutoRequestBluetoothPermission()) {
                        controller.markBluetoothPermissionAsked()
                        bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    }
                }

                BalanceScreen(
                    state = state,
                    tonePlaying = tonePlaying,
                    onBalanceChange = controller::setBalanceFromUser,
                    onBalanceChangeFinished = {},
                    onNudge = controller::nudgeBalance,
                    onCenter = controller::centerBalance,
                    onPerDeviceChange = controller::setPerDevice,
                    onDeleteProfile = controller::deleteProfile,
                    onRetryAccess = controller::retryAccess,
                    onDismissError = controller::dismissError,
                    onRequestBluetoothPermission = {
                        bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    },
                    onToggleTone = {
                        if (tonePlaying) {
                            tonePlayer.stop()
                            tonePlaying = false
                        } else {
                            tonePlayer.start()
                            tonePlaying = true
                        }
                    },
                )
            }
        }
    }
}
