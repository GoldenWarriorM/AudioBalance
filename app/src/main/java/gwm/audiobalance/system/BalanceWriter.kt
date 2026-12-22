package gwm.audiobalance.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.util.Locale
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

enum class AccessMode {
    /** su works: every write goes through a persistent root shell. */
    ROOT,

    /**
     * Legacy path for Android versions where WRITE_SECURE_SETTINGS can still write
     * hidden settings directly. Android 16+ rejects "private" settings such as
     * master_balance with IllegalArgumentException, so this is only a fallback.
     */
    DIRECT,

    /** Neither root nor a usable direct permission. */
    NONE,
}

/**
 * Reads and writes Android's hidden master balance setting.
 *
 * AudioService observes Settings.System "master_balance" and forwards every change to
 * AudioFlinger.setMasterBalance() -> audio_utils::Balance, which scales the L/R channels
 * inside the system mixer. That is why there is no capture, no re-encoding and no latency.
 *
 * Note on Android 17: SettingsProvider rejects writes to master_balance through
 * ContentResolver even when WRITE_SECURE_SETTINGS is granted ("You cannot change private
 * secure settings"). The `settings` command running as root/shell is still allowed, so the
 * root shell is the primary and reliable write path.
 */
class BalanceWriter(private val context: Context) {
    private val directRejected = AtomicBoolean(false)

    val hasDirectPermission: Boolean
        get() = context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    fun readSystemPercent(): Int? = try {
        val value = Settings.System.getFloat(context.contentResolver, KEY_MASTER_BALANCE, 0f)
        if (value.isFinite()) (value * 100f).roundToInt().coerceIn(-100, 100) else null
    } catch (_: Throwable) {
        null
    }

    /**
     * Writes [percent] (-100..100). With [preferRoot] the persistent root shell is used;
     * otherwise a direct ContentResolver call is tried first and root is the fallback.
     */
    fun write(percent: Int, preferRoot: Boolean): Boolean {
        val clamped = percent.coerceIn(-100, 100)
        if (!preferRoot && hasDirectPermission && !directRejected.get()) {
            try {
                val ok = Settings.System.putFloat(
                    context.contentResolver,
                    KEY_MASTER_BALANCE,
                    clamped / 100f,
                )
                if (ok) return true
                Log.w(TAG, "direct putFloat returned false")
            } catch (t: Throwable) {
                Log.w(TAG, "direct putFloat rejected: ${t.javaClass.simpleName}: ${t.message}")
                directRejected.set(true)
            }
        }
        val value = String.format(Locale.US, "%.4f", clamped / 100f)
        val result = RootShell.runRoot("settings put system $KEY_MASTER_BALANCE $value", WRITE_TIMEOUT_MS)
        if (result == null) Log.w(TAG, "root write failed or timed out")
        return result != null
    }

    /** Checks whether `su` grants a root shell. May trigger a Magisk prompt. */
    fun isRootAvailable(timeoutMs: Long = ROOT_PROBE_TIMEOUT_MS): Boolean =
        RootShell.runRoot("id", timeoutMs)?.contains("uid=0") == true

    companion object {
        private const val TAG = "AudioBalanceWriter"
        const val KEY_MASTER_BALANCE = "master_balance"
        private const val WRITE_TIMEOUT_MS = 5_000L
        private const val ROOT_PROBE_TIMEOUT_MS = 20_000L
    }
}

/**
 * Root command runner.
 *
 * Keeps one `su` shell alive and sends commands to its stdin so repeated slider changes
 * do not pay the Magisk prompt / process spawn cost every time. `settings put` inside the
 * shell takes ~10 ms on the test device. If the shell dies or times out it is transparently
 * restarted on the next call.
 */
object RootShell {
    private val lock = Any()
    private var process: Process? = null
    private var input: BufferedWriter? = null
    private var queue: LinkedBlockingQueue<String>? = null
    private var alive = false

    private const val EOF = "\u0000__AB_EOF__"
    private const val MARK = "__AB_RC__"

    /** Returns trimmed stdout on exit code 0, or null on failure/timeout. */
    fun runRoot(command: String, timeoutMs: Long): String? = synchronized(lock) {
        if (!alive && !startLocked()) return null
        val q = queue ?: return null
        val w = input ?: return null
        return try {
            q.clear()
            w.write(command)
            w.write("; echo ")
            w.write(MARK)
            w.write("$?\n")
            w.flush()

            val out = StringBuilder()
            val deadline = System.nanoTime() + timeoutMs * 1_000_000L
            while (true) {
                val remaining = deadline - System.nanoTime()
                if (remaining <= 0) {
                    closeLocked()
                    return null
                }
                val line = q.poll(remaining, TimeUnit.NANOSECONDS)
                if (line == null) {
                    closeLocked()
                    return null
                }
                if (line == EOF) {
                    closeLocked()
                    return null
                }
                if (line.startsWith(MARK)) {
                    val rc = line.removePrefix(MARK).trim().toIntOrNull() ?: -1
                    return if (rc == 0) out.toString().trim() else null
                }
                if (out.isNotEmpty()) out.append('\n')
                out.append(line)
            }
            @Suppress("UNREACHABLE_CODE")
            null
        } catch (_: Throwable) {
            closeLocked()
            null
        }
    }

    /** Runs one isolated `su -c` command. Used only when the persistent shell is unsuitable. */
    fun runOnce(command: String, timeoutMs: Long): String? {
        var p: Process? = null
        return try {
            p = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            val output = StringBuilder()
            val reader = Thread {
                try {
                    p.inputStream.bufferedReader().use { br ->
                        var line = br.readLine()
                        while (line != null) {
                            if (output.isNotEmpty()) output.append('\n')
                            output.append(line)
                            line = br.readLine()
                        }
                    }
                } catch (_: Throwable) {
                    // Process destroyed on timeout.
                }
            }.apply {
                isDaemon = true
                start()
            }
            val finished = p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                p.destroyForcibly()
                return null
            }
            reader.join(400)
            if (p.exitValue() == 0) output.toString().trim() else null
        } catch (_: Throwable) {
            try {
                p?.destroyForcibly()
            } catch (_: Throwable) {
                // Ignore cleanup failures.
            }
            null
        }
    }

    private fun startLocked(): Boolean {
        closeLocked()
        return try {
            val p = ProcessBuilder("su", "-c", "sh").redirectErrorStream(true).start()
            val q = LinkedBlockingQueue<String>()
            Thread({
                try {
                    p.inputStream.bufferedReader().use { br ->
                        while (true) {
                            val line = br.readLine() ?: break
                            q.put(line)
                        }
                    }
                } catch (_: Throwable) {
                    // Stream closed after destroy.
                } finally {
                    try {
                        q.put(EOF)
                    } catch (_: Throwable) {
                        // Ignore.
                    }
                }
            }, "root-shell-reader").apply {
                isDaemon = true
                start()
            }
            val w = BufferedWriter(OutputStreamWriter(p.outputStream))
            w.write("exec 2>&1\n")
            w.flush()
            process = p
            input = w
            queue = q
            alive = true
            true
        } catch (_: Throwable) {
            closeLocked()
            false
        }
    }

    private fun closeLocked() {
        alive = false
        try {
            input?.close()
        } catch (_: Throwable) {
            // Ignore.
        }
        try {
            process?.destroy()
        } catch (_: Throwable) {
            // Ignore.
        }
        input = null
        process = null
        queue = null
    }
}
