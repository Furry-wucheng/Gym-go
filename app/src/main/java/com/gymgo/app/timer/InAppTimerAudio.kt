package com.gymgo.app.timer

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Self-contained in-app timer chime rendered directly via [AudioTrack] (`MODE_STATIC`).
 *
 * Avoids [android.media.RingtoneManager] / `MediaPlayer` / `content://` IPC and system
 * notification-channel sound hooks, which HyperOS 4 suppresses or stalls in the background.
 * Uses [AudioAttributes.USAGE_ALARM] so it plays even in vibrate/silent mode and gently
 * ducks background music via `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`.
 */
object InAppTimerAudio {
    private const val SAMPLE_RATE = 44_100
    private const val CHIME_DURATION_MS = 1_150L
    private const val RELEASE_DELAY_MS = CHIME_DURATION_MS + 250L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val activePlayback = AtomicReference<ActivePlayback?>(null)

    private val alarmAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }

    private val pcmSamples: ShortArray by lazy { synthesizeChimePcm() }

    private data class ActivePlayback(
        val track: AudioTrack,
        val audioManager: AudioManager?,
        val focusRequest: AudioFocusRequest?
    )

    fun playChime(context: Context): Boolean {
        return runCatching {
            val samples = pcmSamples
            val bufferBytes = samples.size * Short.SIZE_BYTES
            val track = AudioTrack.Builder()
                .setAudioAttributes(alarmAttributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            // In MODE_STATIC, track.state starts as STATE_NO_STATIC_DATA until write() succeeds.
            if (track.state == AudioTrack.STATE_UNINITIALIZED) {
                runCatching { track.release() }
                return false
            }

            val written = track.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
            if (written <= 0 || track.state != AudioTrack.STATE_INITIALIZED) {
                runCatching { track.release() }
                return false
            }

            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(alarmAttributes)
                .build()
            runCatching { audioManager?.requestAudioFocus(focusRequest) }

            val playback = ActivePlayback(track, audioManager, focusRequest)
            activePlayback.getAndSet(playback)?.let { cleanup(it) }

            track.play()
            scope.launch {
                delay(RELEASE_DELAY_MS)
                if (activePlayback.compareAndSet(playback, null)) {
                    cleanup(playback)
                }
            }
            true
        }.getOrDefault(false)
    }

    private fun cleanup(playback: ActivePlayback) {
        runCatching {
            if (playback.track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                playback.track.stop()
            }
        }
        runCatching { playback.track.release() }
        if (playback.focusRequest != null) {
            runCatching { playback.audioManager?.abandonAudioFocusRequest(playback.focusRequest) }
        }
    }

    /**
     * Synthesizes a soft, pleasant "ding-ding-ding" (C6 → E6 → G6) bell chime with
     * smooth exponential decay and moderate gain so it stays audible without being jarring.
     */
    private fun synthesizeChimePcm(): ShortArray {
        data class Note(val startMs: Int, val freqHz: Double, val decaySec: Double, val durationMs: Int, val gain: Double)
        val notes = listOf(
            Note(startMs = 0, freqHz = 1046.50, decaySec = 0.14, durationMs = 450, gain = 0.90),   // C6
            Note(startMs = 200, freqHz = 1318.51, decaySec = 0.14, durationMs = 450, gain = 0.95), // E6
            Note(startMs = 400, freqHz = 1567.98, decaySec = 0.24, durationMs = 700, gain = 1.00)  // G6
        )
        val totalSamples = (SAMPLE_RATE * CHIME_DURATION_MS).toInt() / 1000
        val mix = DoubleArray(totalSamples)
        val attackSamples = (SAMPLE_RATE * 5) / 1000 // 5ms soft attack (no click)

        for (note in notes) {
            val startIdx = (SAMPLE_RATE * note.startMs) / 1000
            val count = ((SAMPLE_RATE * note.durationMs) / 1000).coerceAtMost(totalSamples - startIdx)
            val twoPiF = 2.0 * PI * note.freqHz
            for (i in 0 until count) {
                val dt = i.toDouble() / SAMPLE_RATE
                val attack = if (i < attackSamples) i.toDouble() / attackSamples else 1.0
                val env = attack * exp(-dt / note.decaySec)
                val overtoneEnv = attack * exp(-dt / 0.05)
                val wave = 0.88 * env * sin(twoPiF * dt) +
                    0.12 * overtoneEnv * sin(2.0 * twoPiF * dt)
                mix[startIdx + i] += wave * note.gain
            }
        }

        val masterPeak = Short.MAX_VALUE * 0.26
        val output = ShortArray(totalSamples)
        for (i in 0 until totalSamples) {
            output[i] = (mix[i] * masterPeak)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return output
    }
}
