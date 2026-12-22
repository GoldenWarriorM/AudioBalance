package gwm.audiobalance.system

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import gwm.audiobalance.R
import gwm.audiobalance.audio.AudioDeviceUi
import gwm.audiobalance.audio.AudioDevices
import gwm.audiobalance.audio.DeviceCategory
import gwm.audiobalance.data.BalanceStore
import gwm.audiobalance.data.SavedProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class UiState(
    val currentPercent: Int = 0,
    val activeDevice: AudioDeviceUi? = null,
    val profiles: List<SavedProfile> = emptyList(),
    val perDevice: Boolean = true,
    /** null while an explicit access check is running. */
    val accessMode: AccessMode? = null,
    val bluetoothPermission: Boolean = false,
    val lastError: String? = null,
)

/**
 * Single source of truth for the UI and for all background entry points
 * (Activity, AudioDeviceCallback, manifest BroadcastReceiver).
 *
 * Workers:
 *  - one single-thread executor serializes reconciles and setting writes, so the last
 *    event always wins and a stale device switch can never overwrite a newer one;
 *  - all root / settings I/O happens on that executor, never on the main thread.
 */
class BalanceController(private val app: Application) {
    private val store = BalanceStore(app)
    private val writer = BalanceWriter(app)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "balance-worker").apply { isDaemon = true }
    }

    private val _state = MutableStateFlow(UiState(perDevice = store.perDevice))
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val started = AtomicBoolean(false)
    private val generation = AtomicInteger(0)

    // Guarded by writeLock.
    private val writeLock = Any()
    private var pendingUserWrite: PendingWrite? = null
    private var userDrainScheduled = false

    @Volatile private var currentKey: String = "global"
    @Volatile private var activeDeviceUi: AudioDeviceUi? = null
    @Volatile private var lastWrittenPercent: Int? = null
    @Volatile private var lastWriteAt: Long = 0L

    // After a Bluetooth disconnect the media route may keep reporting the old device for a
    // moment, and other Bluetooth profiles of the same headset may still linger. Suppress
    // them for a short window so follow-up AudioDeviceCallback/stale reconciles do not
    // flip the balance back to the headphones before AudioPolicy settles.
    @Volatile private var suppressAddress: String? = null
    @Volatile private var suppressAllBluetooth: Boolean = false
    @Volatile private var suppressUntil: Long = 0L

    private val retryRunnables = ArrayList<Runnable>()

    private data class PendingWrite(val percent: Int, val generation: Int)

    private val settingObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            executor.execute { handleExternalSettingChange() }
        }
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            onAudioDevicesChanged("added ${addedDevices.joinToString { "${it.type}:${it.productName}" }}")
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            onAudioDevicesChanged("removed ${removedDevices.joinToString { "${it.type}:${it.productName}" }}")
        }
    }

    // ---------------------------------------------------------------------------------------
    // Lifecycle
    // ---------------------------------------------------------------------------------------

    fun start() {
        if (!started.compareAndSet(false, true)) return
        _state.update {
            it.copy(
                perDevice = store.perDevice,
                bluetoothPermission = hasBluetoothPermission(),
                profiles = store.profiles(),
            )
        }
        app.contentResolver.registerContentObserver(
            Settings.System.getUriFor(BalanceWriter.KEY_MASTER_BALANCE),
            false,
            settingObserver,
        )
        app.getSystemService(AudioManager::class.java)
            .registerAudioDeviceCallback(deviceCallback, mainHandler)
        executor.execute { initializeInternal() }
    }

    private fun initializeInternal() {
        // Root is the primary path on Android 16+: SettingsProvider rejects direct writes
        // to master_balance even with WRITE_SECURE_SETTINGS. Probing su may show the
        // Magisk prompt once if the app has not been authorized yet.
        val mode = detectMode(allowPrompt = true)
        val systemPercent = writer.readSystemPercent() ?: 0
        val activeUi = AudioDevices.currentMediaDevice(app)?.let { AudioDevices.toUi(app, it) }

        if (!store.initialized) {
            // First run: adopt whatever balance the user already had in Android for the
            // currently active output, and start every other (future) device at 0%.
            store.globalPercent = systemPercent
            if (activeUi != null) store.saveProfile(activeUi, systemPercent)
            store.initialized = true
            Log.i(TAG, "first run: migrated $systemPercent% to ${activeUi?.key ?: "global"}")
        }

        Log.i(TAG, "init: mode=$mode active=${activeUi?.key} system=$systemPercent%")
        _state.update {
            it.copy(accessMode = mode, bluetoothPermission = hasBluetoothPermission())
        }
        if (mode == AccessMode.NONE) {
            val perDevice = store.perDevice
            val key = if (perDevice) activeUi?.key ?: "global" else "global"
            val percent = when {
                key == "global" -> store.globalPercent
                else -> store.percentFor(key)
            }
            currentKey = key
            activeDeviceUi = activeUi
            _state.update {
                it.copy(
                    currentPercent = percent,
                    activeDevice = activeUi,
                    profiles = store.profiles(),
                )
            }
        } else {
            reconcileNow(preferred = null, excludeKey = null, excludeBluetooth = false)
        }
    }

    private fun detectMode(allowPrompt: Boolean): AccessMode {
        val timeout = if (allowPrompt) 20_000L else 2_500L
        if (writer.isRootAvailable(timeout)) return AccessMode.ROOT
        if (writer.hasDirectPermission) return AccessMode.DIRECT
        return AccessMode.NONE
    }

    /** Called when the Activity resumes: picks up permissions granted while we were away. */
    fun refreshOnResume() {
        executor.execute {
            val mode = _state.value.accessMode
            if (mode == AccessMode.NONE && writer.isRootAvailable(1_500L)) {
                Log.i(TAG, "root access detected on resume")
                _state.update { it.copy(accessMode = AccessMode.ROOT, lastError = null) }
                reconcileNow(preferred = null, excludeKey = null, excludeBluetooth = false)
                return@execute
            }
            if (mode != AccessMode.ROOT) {
                val direct = writer.hasDirectPermission
                if (direct && mode != AccessMode.DIRECT) {
                    Log.i(TAG, "direct permission detected")
                    _state.update { it.copy(accessMode = AccessMode.DIRECT, lastError = null) }
                    reconcileNow(preferred = null, excludeKey = null, excludeBluetooth = false)
                    return@execute
                }
                if (!direct && mode == AccessMode.DIRECT) {
                    Log.w(TAG, "direct permission was revoked")
                    _state.update { it.copy(accessMode = AccessMode.NONE) }
                }
            }
            val bt = hasBluetoothPermission()
            if (bt != _state.value.bluetoothPermission) {
                _state.update { it.copy(bluetoothPermission = bt) }
                if (bt) reconcileNow(preferred = null, excludeKey = null, excludeBluetooth = false)
            }
        }
    }

    /** Explicit user action from the access card: asks Magisk for root and re-checks. */
    fun retryAccess() {
        _state.update { it.copy(accessMode = null, lastError = null) }
        executor.execute {
            val mode = detectMode(allowPrompt = true)
            Log.i(TAG, "retryAccess -> $mode")
            _state.update { it.copy(accessMode = mode) }
            if (mode == AccessMode.NONE) {
                _state.update {
                    it.copy(
                        lastError = app.getString(R.string.error_root_not_granted),
                    )
                }
            } else {
                reconcileNow(preferred = null, excludeKey = null, excludeBluetooth = false)
            }
        }
    }

    fun dismissError() {
        _state.update { it.copy(lastError = null) }
    }

    // ---------------------------------------------------------------------------------------
    // Bluetooth runtime permission
    // ---------------------------------------------------------------------------------------

    fun shouldAutoRequestBluetoothPermission(): Boolean = !store.bluetoothPermissionAsked

    fun markBluetoothPermissionAsked() {
        store.bluetoothPermissionAsked = true
    }

    fun onBluetoothPermissionChanged() {
        executor.execute {
            val granted = hasBluetoothPermission()
            _state.update { it.copy(bluetoothPermission = granted) }
            // Names/addresses of Bluetooth devices become readable with the permission.
            if (granted) reconcileNow(preferred = null, excludeKey = null, excludeBluetooth = false)
        }
    }

    private fun hasBluetoothPermission(): Boolean =
        app.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    // ---------------------------------------------------------------------------------------
    // Background events
    // ---------------------------------------------------------------------------------------

    /**
     * A2DP / LE Audio connection state broadcast. CONNECTED applies the headphone profile
     * immediately; DISCONNECTED switches to the next output (speaker / wired) right away.
     */
    fun onBluetoothProfileEvent(
        type: Int,
        address: String,
        name: String?,
        state: Int,
        onDone: (() -> Unit)? = null,
    ) {
        when (state) {
            android.bluetooth.BluetoothProfile.STATE_CONNECTED -> {
                val identity = AudioDevices.btIdentity(app, type, address, name)
                Log.i(TAG, "BT connected: ${identity.key} (${identity.name})")
                clearSuppression()
                executor.execute {
                    reconcileNow(preferred = identity, excludeKey = null, excludeBluetooth = false)
                    finish(onDone)
                    scheduleRetries()
                }
            }

            android.bluetooth.BluetoothProfile.STATE_DISCONNECTED -> {
                val key = AudioDevices.btKey(type, address, name)
                Log.i(TAG, "BT disconnected: $key")
                suppressAddress = address.uppercase(java.util.Locale.US)
                suppressAllBluetooth = false
                suppressUntil = SystemClock.elapsedRealtime() + SUPPRESS_MS
                executor.execute {
                    reconcileNow(preferred = null, excludeKey = key, excludeBluetooth = false)
                    finish(onDone)
                    scheduleRetries()
                }
            }

            else -> finish(onDone)
        }
    }

    fun onBluetoothAdapterOff(onDone: (() -> Unit)? = null) {
        Log.i(TAG, "Bluetooth adapter off")
        suppressAddress = null
        suppressAllBluetooth = true
        suppressUntil = SystemClock.elapsedRealtime() + SUPPRESS_MS
        executor.execute {
            reconcileNow(preferred = null, excludeKey = null, excludeBluetooth = true)
            finish(onDone)
            scheduleRetries()
        }
    }

    private fun clearSuppression() {
        suppressAddress = null
        suppressAllBluetooth = false
        suppressUntil = 0L
    }

    /** Headset plug, USB attach/detach, boot completed, package replaced, etc. */
    fun onGenericDeviceEvent(reason: String, onDone: (() -> Unit)? = null) {
        Log.i(TAG, "generic device event: $reason")
        executor.execute {
            reconcileNow(preferred = null, excludeKey = null, excludeBluetooth = false)
            finish(onDone)
            scheduleRetries()
        }
    }

    /** Dynamic AudioDeviceCallback, active while the app process is alive. */
    private fun onAudioDevicesChanged(reason: String) {
        Log.i(TAG, "audio devices changed: $reason")
        executor.execute { reconcileNow(preferred = null, excludeKey = null, excludeBluetooth = false) }
        scheduleRetries()
    }

    private fun finish(onDone: (() -> Unit)?) {
        if (onDone != null) mainHandler.post { onDone() }
    }

    /**
     * AudioPolicy needs a moment after a connect/disconnect before getAudioDevicesForAttributes
     * settles on the new route. Re-evaluate a few times; already-correct writes are skipped.
     */
    private fun scheduleRetries() {
        mainHandler.post {
            retryRunnables.forEach { mainHandler.removeCallbacks(it) }
            retryRunnables.clear()
            for (delay in RETRY_DELAYS_MS) {
                val runnable = Runnable {
                    executor.execute { reconcileNow(preferred = null, excludeKey = null, excludeBluetooth = false) }
                }
                retryRunnables.add(runnable)
                mainHandler.postDelayed(runnable, delay)
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // User balance changes
    // ---------------------------------------------------------------------------------------

    /** Called on every slider tick and preset button. Persists immediately, applies async. */
    fun setBalanceFromUser(percent: Int) {
        val clamped = percent.coerceIn(-100, 100)
        val perDevice = store.perDevice
        val device = activeDeviceUi
        val key = if (perDevice) device?.key ?: "global" else "global"

        if (key == "global" || device == null) {
            store.globalPercent = clamped
        } else {
            store.saveProfile(device, clamped)
        }

        _state.update {
            it.copy(
                currentPercent = clamped,
                profiles = store.profiles(),
                perDevice = perDevice,
            )
        }
        enqueueUserWrite(clamped)
    }

    fun centerBalance() = setBalanceFromUser(0)

    fun nudgeBalance(deltaPercent: Int) {
        setBalanceFromUser(_state.value.currentPercent + deltaPercent)
    }

    private fun enqueueUserWrite(percent: Int) {
        var submit = false
        synchronized(writeLock) {
            pendingUserWrite = PendingWrite(percent, generation.get())
            if (!userDrainScheduled) {
                userDrainScheduled = true
                submit = true
            }
        }
        if (submit) executor.execute { drainUserWrites() }
    }

    /**
     * Drains only the newest pending slider value. With root fallback each su call costs
     * tens of milliseconds, so intermediate values are dropped instead of queued.
     */
    private fun drainUserWrites() {
        while (true) {
            val pending = synchronized(writeLock) {
                val next = pendingUserWrite
                pendingUserWrite = null
                if (next == null) userDrainScheduled = false
                next
            } ?: break

            if (pending.generation != generation.get()) continue
            applyToSystem(pending.percent)
        }
    }

    fun setPerDevice(enabled: Boolean) {
        executor.execute {
            if (store.perDevice == enabled) return@execute
            if (!enabled) {
                // Keep the balance the user currently sees as the single global balance.
                val current = _state.value.currentPercent
                store.perDevice = false
                store.globalPercent = current
                generation.incrementAndGet()
                synchronized(writeLock) { pendingUserWrite = null }
                currentKey = "global"
                applyToSystem(current)
                Log.i(TAG, "per-device disabled; global balance = $current%")
                _state.update {
                    it.copy(perDevice = false, currentPercent = current, profiles = store.profiles())
                }
            } else {
                store.perDevice = true
                Log.i(TAG, "per-device enabled")
                reconcileNow(preferred = null, excludeKey = null, excludeBluetooth = false)
            }
        }
    }

    fun deleteProfile(key: String) {
        executor.execute {
            store.deleteProfile(key)
            val wasCurrent = store.perDevice && key == currentKey
            if (wasCurrent) {
                generation.incrementAndGet()
                synchronized(writeLock) { pendingUserWrite = null }
                applyToSystem(0)
                Log.i(TAG, "deleted active profile $key; reset to 0%")
                _state.update {
                    it.copy(
                        currentPercent = 0,
                        profiles = store.profiles(),
                    )
                }
            } else {
                _state.update { it.copy(profiles = store.profiles()) }
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // Core reconcile / write logic (runs on balance-worker only)
    // ---------------------------------------------------------------------------------------

    private fun reconcileNow(
        preferred: AudioDeviceUi?,
        excludeKey: String?,
        excludeBluetooth: Boolean,
    ) {
        val perDevice = store.perDevice
        val device = resolveActiveUi(preferred, excludeKey, excludeBluetooth)
        val key = if (perDevice) device?.key ?: "global" else "global"
        val percent = if (key == "global") store.globalPercent else store.percentFor(key)

        device?.let { store.rememberDevice(it) }

        generation.incrementAndGet()
        synchronized(writeLock) { pendingUserWrite = null }
        currentKey = key
        activeDeviceUi = device

        val ok = applyToSystem(percent)
        Log.i(
            TAG,
            "reconcile -> key=$key device=${device?.name ?: "-"} percent=$percent% ok=$ok " +
                "(system=${writer.readSystemPercent()}%)",
        )
        _state.update {
            it.copy(
                currentPercent = percent,
                activeDevice = device,
                perDevice = perDevice,
                profiles = store.profiles(),
                lastError = if (ok) null else (it.lastError ?: app.getString(R.string.error_apply_generic)),
            )
        }
    }

    private fun resolveActiveUi(
        preferred: AudioDeviceUi?,
        excludeKey: String?,
        excludeBluetooth: Boolean,
    ): AudioDeviceUi? {
        // The broadcast knows the exact Bluetooth device that just connected, even before
        // AudioPolicy finishes moving the media route to it.
        if (preferred != null && !excludeBluetooth) return preferred

        val now = SystemClock.elapsedRealtime()
        val windowActive = now < suppressUntil
        val suppressAll = excludeBluetooth || (windowActive && suppressAllBluetooth)
        val suppressAddr = if (windowActive) suppressAddress else null

        fun AudioDeviceUi.isSuppressed(): Boolean {
            if (key == excludeKey) return true
            if (category != DeviceCategory.BLUETOOTH) return false
            if (suppressAll) return true
            val addr = suppressAddr ?: return false
            return key.endsWith(":$addr", ignoreCase = true)
        }

        // If nothing is suppressed, take whatever AudioPolicy considers current (even if the
        // device is not in the connected-outputs list yet).
        val current = AudioDevices.currentMediaDevice(app)?.let { AudioDevices.toUi(app, it) }
        val hasSuppression = excludeKey != null || suppressAll || suppressAddr != null
        if (current != null && (!hasSuppression || !current.isSuppressed())) return current

        if (hasSuppression) {
            val fallback = AudioDevices.bestConnectedExcluding(
                context = app,
                excludeKey = excludeKey,
                excludeBluetooth = suppressAll,
                excludeAddress = suppressAddr,
            )
            if (fallback != null) return AudioDevices.toUi(app, fallback)
        }
        return current
    }

    private fun applyToSystem(percent: Int): Boolean {
        val current = writer.readSystemPercent()
        if (current == percent) {
            lastWrittenPercent = percent
            lastWriteAt = SystemClock.uptimeMillis()
            return true
        }
        val mode = _state.value.accessMode
        if (mode == AccessMode.NONE) {
            // Do not fire a Magisk prompt on every device event; the user starts the
            // access flow explicitly from the card (retryAccess).
            Log.w(TAG, "write skipped for master_balance=${percent / 100f}: no access")
            return false
        }
        val preferRoot = mode == AccessMode.ROOT
        var ok = writer.write(percent, preferRoot)
        var usedRoot = preferRoot || !writer.hasDirectPermission
        if (!ok) {
            // Access may have changed under us (Magisk grant expired, permission revoked).
            val rootNow = writer.isRootAvailable(2_500L)
            if (rootNow) {
                ok = writer.write(percent, preferRoot = true)
                usedRoot = true
            }
            if (!ok) {
                val newMode = if (rootNow) AccessMode.ROOT else AccessMode.NONE
                _state.update {
                    it.copy(
                        accessMode = newMode,
                        lastError = app.getString(R.string.error_no_root_access),
                    )
                }
                Log.w(TAG, "write failed for master_balance=${percent / 100f} (mode=$mode -> $newMode)")
                return false
            }
        }
        lastWrittenPercent = percent
        lastWriteAt = SystemClock.uptimeMillis()
        Log.i(TAG, "wrote master_balance=${percent / 100f} (${if (usedRoot) "root" else "direct"})")
        _state.update {
            if (it.lastError != null) it.copy(lastError = null) else it
        }
        return true
    }

    /** Reacts to changes made outside the app (accessibility settings, adb, etc.). */
    private fun handleExternalSettingChange() {
        val percent = writer.readSystemPercent() ?: return
        val lw = lastWrittenPercent
        if (lw != null && lw == percent && SystemClock.uptimeMillis() - lastWriteAt < 2000L) return
        synchronized(writeLock) {
            if (pendingUserWrite != null || userDrainScheduled) return
        }

        val key = currentKey
        val device = activeDeviceUi
        if (key == "global" || device == null || !store.perDevice) {
            if (store.globalPercent != percent) store.globalPercent = percent
        } else if (store.percentFor(key) != percent) {
            store.saveProfile(device, percent)
        }
        Log.i(TAG, "external change -> $percent% (key=$key)")
        _state.update { it.copy(currentPercent = percent, profiles = store.profiles()) }
    }

    companion object {
        private const val TAG = "AudioBalance"
        private val RETRY_DELAYS_MS = longArrayOf(250L, 700L, 1600L, 3000L)
        private const val SUPPRESS_MS = 4_500L
    }
}
