package com.neonloop.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class SoundEngine {

    private val sampleRate = 22050

    @Volatile
    var musicEnabled: Boolean = true
        set(value) {
            field = value
            if (!value) stopMusicLoop() else if (isActive) startMusicLoop()
        }

    @Volatile
    var sfxEnabled: Boolean = true

    @Volatile
    private var isActive = false

    @Volatile
    private var musicRunning = false
    private var musicThread: Thread? = null

    fun resume() {
        isActive = true
        if (musicEnabled) startMusicLoop()
    }

    fun pause() {
        isActive = false
        stopMusicLoop()
    }

    fun release() {
        isActive = false
        stopMusicLoop()
    }

    // موسيقى خلفية هادئة (Ambient Pentatonic Loop) مولّدة برمجياً
    private fun startMusicLoop() {
        if (musicRunning) return
        musicRunning = true
        musicThread = thread(isDaemon = true, name = "NeonLoopMusic") {
            var track: AudioTrack? = null
            try {
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(maxOf(minBuf, sampleRate / 2))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                track.play()

                // سلّم خماسي هادئ ومريح
                val notes = doubleArrayOf(
                    261.63, 293.66, 329.63, 392.00, 440.00,
                    392.00, 329.63, 293.66,
                    220.00, 261.63, 329.63, 392.00,
                    246.94, 293.66, 349.23, 392.00
                )
                val stepSeconds = 0.48
                val stepSamples = (sampleRate * stepSeconds).toInt()
                val buffer = ShortArray(stepSamples)
                var idx = 0

                while (musicRunning && isActive && musicEnabled) {
                    val freq = notes[idx % notes.size]
                    val bass = if (idx % 8 == 0) freq * 0.5 else notes[(idx / 4 * 4) % notes.size] * 0.5
                    for (i in 0 until stepSamples) {
                        val t = i.toDouble() / sampleRate
                        val env = (1.0 - exp(-t * 18.0)) * exp(-t * 3.8)
                        val padEnv = 0.45 * exp(-t * 1.4)
                        val sample = (
                            0.10 * sin(2.0 * PI * freq * t) * env +
                            0.04 * sin(2.0 * PI * freq * 2.0 * t) * env +
                            0.07 * sin(2.0 * PI * bass * t) * padEnv
                        )
                        buffer[i] = (sample.coerceIn(-0.9, 0.9) * Short.MAX_VALUE).toInt().toShort()
                    }
                    track.write(buffer, 0, buffer.size)
                    idx++
                }
            } catch (_: Throwable) {
            } finally {
                try {
                    track?.stop()
                    track?.release()
                } catch (_: Throwable) {}
                musicRunning = false
            }
        }
    }

    private fun stopMusicLoop() {
        musicRunning = false
        musicThread?.interrupt()
        musicThread = null
    }

    fun playTap() {
        if (!sfxEnabled) return
        playToneSequence(doubleArrayOf(520.0), 0.055, 0.18)
    }

    fun playConnect() {
        if (!sfxEnabled) return
        playToneSequence(doubleArrayOf(659.25, 880.0), 0.075, 0.16)
    }

    fun playWin() {
        if (!sfxEnabled) return
        playToneSequence(doubleArrayOf(523.25, 659.25, 783.99, 1046.50), 0.12, 0.24)
    }

    private fun playToneSequence(freqs: DoubleArray, noteDuration: Double, volume: Double) {
        thread(isDaemon = true) {
            var track: AudioTrack? = null
            try {
                val perNote = (sampleRate * noteDuration).toInt()
                val total = perNote * freqs.size
                val samples = ShortArray(total)
                for ((n, f) in freqs.withIndex()) {
                    val start = n * perNote
                    for (i in 0 until perNote) {
                        val t = i.toDouble() / sampleRate
                        val env = (1.0 - exp(-t * 60.0)) * exp(-t * 14.0)
                        val v = volume * sin(2.0 * PI * f * t) * env
                        samples[start + i] = (v.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
                    }
                }
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(total * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep((noteDuration * freqs.size * 1000).toLong() + 140L)
            } catch (_: Throwable) {
            } finally {
                try {
                    track?.stop()
                    track?.release()
                } catch (_: Throwable) {}
            }
        }
    }
}
