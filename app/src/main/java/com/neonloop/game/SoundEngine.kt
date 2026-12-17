package com.neonloop.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

class SoundEngine {

    private val sampleRate = 44100

    @Volatile
    var musicEnabled: Boolean = true
        set(value) {
            field = value
            if (!value) stopMusicLoop() else if (isActive) startMusicLoop()
        }

    @Volatile
    var sfxEnabled: Boolean = true

    @Volatile
    var musicTrack: Int = 0
        set(value) {
            val clamped = value.coerceIn(0, 5)
            if (field != clamped) {
                field = clamped
                if (musicRunning) {
                    stopMusicLoop()
                    if (isActive && musicEnabled) startMusicLoop()
                }
            }
        }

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

    private fun getPadChords(trackIndex: Int): Array<DoubleArray> {
        return when (trackIndex) {
            // 1. ضوء القمر (Dm -> Bb -> C -> Am)
            1 -> arrayOf(
                doubleArrayOf(73.42, 146.83, 220.00, 261.63),
                doubleArrayOf(58.27, 116.54, 174.61, 220.00),
                doubleArrayOf(65.41, 130.81, 196.00, 246.94),
                doubleArrayOf(55.00, 110.00, 164.81, 261.63)
            )
            // 2. أفق الفجر (Fmaj9 -> Em7 -> Dm9 -> Cmaj7)
            2 -> arrayOf(
                doubleArrayOf(87.31, 130.81, 196.00, 261.63),
                doubleArrayOf(82.41, 123.47, 196.00, 246.94),
                doubleArrayOf(73.42, 110.00, 174.61, 261.63),
                doubleArrayOf(65.41, 130.81, 196.00, 246.94)
            )
            // 3. السديم البنفسجي (Ebmaj7 -> Cm9 -> Ab -> Bb)
            3 -> arrayOf(
                doubleArrayOf(77.78, 116.54, 155.56, 233.08),
                doubleArrayOf(65.41, 130.81, 155.56, 233.08),
                doubleArrayOf(51.91, 103.83, 155.56, 196.00),
                doubleArrayOf(58.27, 116.54, 174.61, 233.08)
            )
            // 4. مطر النجوم (Am7 -> Fmaj7 -> Cmaj7 -> Em7)
            4 -> arrayOf(
                doubleArrayOf(55.00, 110.00, 164.81, 220.00),
                doubleArrayOf(87.31, 130.81, 164.81, 220.00),
                doubleArrayOf(65.41, 130.81, 164.81, 196.00),
                doubleArrayOf(82.41, 123.47, 164.81, 196.00)
            )
            // 5. صمت المدار (Open Fifth Drone عميق وهادئ جداً)
            5 -> arrayOf(
                doubleArrayOf(55.00, 82.41, 110.00, 164.81),
                doubleArrayOf(49.00, 73.42, 110.00, 146.83),
                doubleArrayOf(43.65, 65.41, 98.00, 130.81),
                doubleArrayOf(55.00, 82.41, 123.47, 164.81)
            )
            // 0. الفضاء العميق (Voyager / Sci-Fi Cosmos)
            else -> arrayOf(
                doubleArrayOf(65.41, 98.00, 155.56, 233.08),
                doubleArrayOf(51.91, 103.83, 155.56, 196.00),
                doubleArrayOf(58.27, 116.54, 174.61, 233.08),
                doubleArrayOf(65.41, 130.81, 155.56, 233.08)
            )
        }
    }

    private fun warmWave(phase: Double): Double {
        val s = sin(phase)
        val tri = (2.0 / PI) * asin(s)
        return 0.68 * s + 0.32 * tri
    }

    private fun startMusicLoop() {
        if (musicRunning) return
        val selected = musicTrack
        musicRunning = true
        musicThread = thread(isDaemon = true, name = "NeonLoopCosmicSynth") {
            var track: AudioTrack? = null
            try {
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                val bufBytes = maxOf(minBuf * 2, 16384)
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
                    .setBufferSizeInBytes(bufBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                track.play()

                val chords = getPadChords(selected)
                val chordDurationSec = if (selected == 5) 12.0 else 10.0
                val fadeSec = 4.2
                val chordSamples = (sampleRate * chordDurationSec).toInt()
                val fadeStartSample = (sampleRate * (chordDurationSec - fadeSec)).toInt()
                val fadeSamples = (sampleRate * fadeSec).toInt()

                val chunkSize = 2048
                val buffer = ShortArray(chunkSize)

                val curPhases = DoubleArray(4)
                val nextPhases = DoubleArray(4)
                var chordIdx = 0
                var posInChord = 0
                var totalSamples = 0L

                var lpPad = 0.0
                var lpAir = 0.0
                var lpAir2 = 0.0
                val rng = Random(42 + selected)

                val cutoff = when (selected) {
                    0 -> 0.045
                    1 -> 0.060
                    2 -> 0.072
                    3 -> 0.052
                    4 -> 0.055
                    else -> 0.036
                }
                val airCutoff = if (selected == 4) 0.045 else 0.015
                val airGain = when (selected) {
                    4 -> 0.19 // مطر ناعم مفلتر
                    0 -> 0.09 // هواء كوني خفيف
                    3 -> 0.07
                    else -> 0.04
                }

                while (musicRunning && isActive && musicEnabled && musicTrack == selected) {
                    for (i in 0 until chunkSize) {
                        val cur = chords[chordIdx % chords.size]
                        val next = chords[(chordIdx + 1) % chords.size]

                        var curSum = 0.0
                        for (v in 0 until 4) {
                            curPhases[v] += 2.0 * PI * cur[v] / sampleRate
                            if (curPhases[v] > 2.0 * PI) curPhases[v] -= 2.0 * PI
                            val gain = when (v) { 0 -> 0.42; 1 -> 0.24; 2 -> 0.18; else -> 0.14 }
                            curSum += gain * warmWave(curPhases[v])
                        }

                        var padSample = curSum
                        if (posInChord >= fadeStartSample) {
                            val linear = (posInChord - fadeStartSample).toDouble() / fadeSamples
                            val sCurve = linear * linear * (3.0 - 2.0 * linear)

                            var nextSum = 0.0
                            for (v in 0 until 4) {
                                nextPhases[v] += 2.0 * PI * next[v] / sampleRate
                                if (nextPhases[v] > 2.0 * PI) nextPhases[v] -= 2.0 * PI
                                val gain = when (v) { 0 -> 0.42; 1 -> 0.24; 2 -> 0.18; else -> 0.14 }
                                nextSum += gain * warmWave(nextPhases[v])
                            }
                            padSample = curSum * (1.0 - sCurve) + nextSum * sCurve
                        }

                        lpPad += cutoff * (padSample - lpPad)

                        val white = rng.nextDouble() * 2.0 - 1.0
                        lpAir += airCutoff * (white - lpAir)
                        lpAir2 += airCutoff * (lpAir - lpAir2)
                        val air = lpAir2 * airGain

                        val tSec = totalSamples.toDouble() / sampleRate
                        val masterIn = 1.0 - exp(-tSec * 0.9)

                        val mixed = tanh((lpPad * 0.42 + air) * masterIn) * 0.72
                        buffer[i] = (mixed * Short.MAX_VALUE).toInt().toShort()

                        totalSamples++
                        posInChord++
                        if (posInChord >= chordSamples) {
                            posInChord = 0
                            chordIdx = (chordIdx + 1) % chords.size
                            for (v in 0 until 4) {
                                curPhases[v] = nextPhases[v]
                                nextPhases[v] = 0.0
                            }
                        }
                    }

                    track.write(buffer, 0, chunkSize)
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
        playRichBuffer(0.09) { t ->
            val f = 320.0 + 100.0 * exp(-t * 40.0)
            val env = (1.0 - exp(-t * 160.0)) * exp(-t * 32.0)
            0.20 * env * sin(2.0 * PI * f * t)
        }
    }

    fun playConnect() {
        if (!sfxEnabled) return
        playRichBuffer(0.55) { t ->
            val env1 = (1.0 - exp(-t * 85.0)) * exp(-t * 6.5)
            val env2 = if (t > 0.08) (1.0 - exp(-(t - 0.08) * 85.0)) * exp(-(t - 0.08) * 6.0) else 0.0
            0.13 * env1 * sin(2.0 * PI * 466.16 * t) +
                0.12 * env2 * sin(2.0 * PI * 698.46 * (t - 0.08))
        }
    }

    fun playWin() {
        if (!sfxEnabled) return
        val freqs = doubleArrayOf(311.13, 392.00, 466.16, 622.25, 783.99)
        val starts = doubleArrayOf(0.00, 0.12, 0.24, 0.36, 0.50)
        playRichBuffer(2.1) { t ->
            var sum = 0.0
            for (i in freqs.indices) {
                val dt = t - starts[i]
                if (dt >= 0.0) {
                    val env = (1.0 - exp(-dt * 40.0)) * exp(-dt * 2.2)
                    sum += 0.10 * env * sin(2.0 * PI * freqs[i] * dt)
                    sum += 0.02 * env * sin(2.0 * PI * freqs[i] * 2.0 * dt)
                }
            }
            sum
        }
    }

    private fun playRichBuffer(durationSec: Double, synth: (Double) -> Double) {
        thread(isDaemon = true) {
            var track: AudioTrack? = null
            try {
                val total = (sampleRate * durationSec).toInt()
                val samples = ShortArray(total)
                for (i in 0 until total) {
                    val t = i.toDouble() / sampleRate
                    val v = tanh(synth(t) * 1.1) * 0.85
                    samples[i] = (v * Short.MAX_VALUE).toInt().toShort()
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
                Thread.sleep((durationSec * 1000).toLong() + 200L)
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
