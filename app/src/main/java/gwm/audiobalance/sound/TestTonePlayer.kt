package gwm.audiobalance.sound

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.sin

/**
 * Loops a quiet, perfectly centred stereo tone (identical samples in L and R).
 * Because it is ordinary media audio, it goes through the same AudioFlinger mixer
 * and the same master balance as every other app, so it is an honest way to tune
 * the balance by ear.
 */
class TestTonePlayer {
    private val running = AtomicBoolean(false)
    @Volatile private var thread: Thread? = null

    fun start() {
        if (!running.compareAndSet(false, true)) return
        thread = Thread({ playLoop() }, "audio-balance-test-tone").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running.set(false)
        val t = thread
        thread = null
        if (t != null && t !== Thread.currentThread()) {
            try {
                t.join(500)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
    }

    private fun playLoop() {
        val sampleRate = 48_000
        val frames = sampleRate // 1 second
        val buffer = ShortArray(frames * 2)

        // Every frequency has an integer number of cycles in one second, so the loop
        // point is seamless and produces no click.
        val frequencies = doubleArrayOf(220.0, 330.0, 440.0, 660.0)
        val amplitudes = doubleArrayOf(0.070, 0.040, 0.025, 0.012)
        for (i in 0 until frames) {
            var sample = 0.0
            for (k in frequencies.indices) {
                sample += amplitudes[k] * sin(2.0 * PI * frequencies[k] * i / sampleRate)
            }
            val value = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
            buffer[2 * i] = value
            buffer[2 * i + 1] = value
        }

        val minBufferBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufferSize = maxOf(minBufferBytes, buffer.size * 2)

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build(),
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Throwable) {
            running.set(false)
            return
        }

        try {
            track.play()
            while (running.get() && !Thread.currentThread().isInterrupted) {
                val written = track.write(buffer, 0, buffer.size, AudioTrack.WRITE_BLOCKING)
                if (written < 0) break
            }
        } catch (_: Throwable) {
            // Track stopped / audio server restarted: nothing useful to do here.
        } finally {
            try {
                track.pause()
                track.flush()
            } catch (_: Throwable) {
                // Ignore.
            }
            try {
                track.release()
            } catch (_: Throwable) {
                // Ignore.
            }
            running.set(false)
        }
    }
}
