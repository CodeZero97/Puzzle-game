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
    var musicTrack: Int = 0
        set(value) {
            val clamped = value.coerceIn(0, 2)
            if (field != clamped) {
                field = clamped
                // إعادة تشغيل ناعمة لتطبيق المقطوعة الجديدة فوراً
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

    // 3 مقطوعات أمبينت فضائية طويلة وبطيئة بدون تكرار مزعج
    private fun getChordsForTrack(trackIndex: Int): Array<DoubleArray> {
        return when (trackIndex) {
            // 1. ضوء القمر (Moonlight Drift) - نغمات هادئة حالمة
            1 -> arrayOf(
                doubleArrayOf(146.83, 220.00, 261.63, 329.63), // Dm9
                doubleArrayOf(116.54, 174.61, 220.00, 293.66), // Bbmaj7
                doubleArrayOf(130.81, 196.00, 246.94, 329.63), // Cmaj7
                doubleArrayOf(110.00, 164.81, 196.00, 261.63)  // Am7
            )
            // 2. أفق الفجر (Calm Horizon) - هارموني دافئ ومفتوح
            2 -> arrayOf(
                doubleArrayOf(174.61, 261.63, 329.63, 392.00), // Fmaj9
                doubleArrayOf(164.81, 246.94, 293.66, 392.00), // Em7
                doubleArrayOf(146.83, 220.00, 261.63, 349.23), // Dm7
                doubleArrayOf(130.81, 196.00, 246.94, 293.66)  // Cmaj9
            )
            // 0. الفضاء العميق (Deep Space) - ترددات منخفضة واسعة ومريحة
            else -> arrayOf(
                doubleArrayOf(110.00, 164.81, 220.00, 329.63), // A open drone
                doubleArrayOf(98.00, 146.83, 220.00, 293.66),  // G sus2
                doubleArrayOf(87.31, 130.81, 196.00, 261.63),  // F maj9
                doubleArrayOf(130.81, 196.00, 246.94, 329.63)  // C maj7
            )
        }
    }

    private fun startMusicLoop() {
        if (musicRunning) return
        val selected = musicTrack
        musicRunning = true
        musicThread = thread(isDaemon = true, name = "NeonLoopSpaceMusic") {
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
                    .setBufferSizeInBytes(maxOf(minBuf, 4096))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                track.play()

                val chords = getChordsForTrack(selected)
                val chordDurationSec = 6.5 // كل كورد فضائي يدوم 6.5 ثوانٍ ويتداخل بنعومة
                val chordSamples = (sampleRate * chordDurationSec).toInt()
                val chunkSize = 1024
                val buffer = ShortArray(chunkSize)

                val phases = DoubleArray(4)
                val shimmerPhase = DoubleArray(1)
                var sampleIndex = 0L
                var chordIdx = 0
                var posInChord = 0

                while (musicRunning && isActive && musicEnabled && musicTrack == selected) {
                    val cur = chords[chordIdx % chords.size]
                    val next = chords[(chordIdx + 1) % chords.size]

                    var written = 0
                    while (written < chunkSize && musicRunning && isActive && musicEnabled && musicTrack == selected) {
                        val progress = posInChord.toDouble() / chordSamples
                        // تموج تنفسي بطيء جداً (LFO) كأنك تسبح في الفضاء
                        val tGlobal = sampleIndex.toDouble() / sampleRate
                        val breathe = 0.72 + 0.28 * sin(2.0 * PI * 0.08 * tGlobal)

                        // انتقال ناعم جداً بين الكورد الحالي والتالي في آخر 35%
                        val mix = if (progress > 0.65) (progress - 0.65) / 0.35 else 0.0
                        val smoothMix = mix * mix * (3.0 - 2.0 * mix)

                        var sum = 0.0
                        for (v in 0 until 4) {
                            val freq = cur[v] * (1.0 - smoothMix) + next[v] * smoothMix
                            phases[v] += 2.0 * PI * freq / sampleRate
                            if (phases[v] > 2.0 * PI) phases[v] -= 2.0 * PI
                            val voiceVol = when (v) {
                                0 -> 0.34 // باس عميق ناعم
                                1 -> 0.22
                                2 -> 0.17
                                else -> 0.13
                            }
                            sum += voiceVol * sin(phases[v])
                        }

                        // لمسة بريق فضائي خفيفة جداً نادراً ما تبرز
                        val shimmerFreq = cur[3] * 2.0
                        shimmerPhase[0] += 2.0 * PI * shimmerFreq / sampleRate
                        if (shimmerPhase[0] > 2.0 * PI) shimmerPhase[0] -= 2.0 * PI
                        val shimmerEnv = sin(PI * progress).let { it * it * it }
                        sum += 0.035 * shimmerEnv * sin(shimmerPhase[0])

                        val finalVal = sum * breathe * 0.24
                        buffer[written] = (finalVal.coerceIn(-0.85, 0.85) * Short.MAX_VALUE).toInt().toShort()

                        written++
                        sampleIndex++
                        posInChord++
                        if (posInChord >= chordSamples) {
                            posInChord = 0
                            chordIdx = (chordIdx + 1) % chords.size
                        }
                    }

                    if (written > 0) {
                        track.write(buffer, 0, written)
                    }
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

    // صوت نقرة ناعمة دافئة (تشبه قطرة ماء لطيفة)
    fun playTap() {
        if (!sfxEnabled) return
        playRichBuffer(0.11) { t ->
            val f = 360.0 + 140.0 * exp(-t * 35.0)
            val env = (1.0 - exp(-t * 140.0)) * exp(-t * 28.0)
            0.22 * env * sin(2.0 * PI * f * t)
        }
    }

    // صوت كريستالي مريح عند اتصال قطعة بنجاح
    fun playConnect() {
        if (!sfxEnabled) return
        playRichBuffer(0.45) { t ->
            val env1 = (1.0 - exp(-t * 90.0)) * exp(-t * 9.0)
            val env2 = if (t > 0.06) (1.0 - exp(-(t - 0.06) * 80.0)) * exp(-(t - 0.06) * 8.0) else 0.0
            0.16 * env1 * sin(2.0 * PI * 523.25 * t) +
                0.15 * env2 * sin(2.0 * PI * 783.99 * (t - 0.06))
        }
    }

    // لحن فوز غني وهادئ (هارب متصاعد بصدى طويل) عند إنهاء المرحلة
    fun playWin() {
        if (!sfxEnabled) return
        val freqs = doubleArrayOf(392.00, 493.88, 587.33, 783.99, 987.77) // Gmaj9 arpeggio
        val starts = doubleArrayOf(0.00, 0.09, 0.18, 0.28, 0.40)
        playRichBuffer(1.65) { t ->
            var sum = 0.0
            for (i in freqs.indices) {
                val dt = t - starts[i]
                if (dt >= 0.0) {
                    val env = (1.0 - exp(-dt * 55.0)) * exp(-dt * 3.1)
                    sum += 0.12 * env * sin(2.0 * PI * freqs[i] * dt)
                    sum += 0.03 * env * sin(2.0 * PI * freqs[i] * 2.0 * dt)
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
                    val v = synth(t).coerceIn(-0.92, 0.92)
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
                Thread.sleep((durationSec * 1000).toLong() + 180L)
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
