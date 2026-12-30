package com.example.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Handles the Play -> Loading music and the smooth "тинь-тинь-тинь" descending fade-out chime.
 * Uses zero-dependency stereo PCM synthesis via AudioTrack so the APK always plays smoothly
 * without missing raw assets or reflection warnings.
 */
class MusicManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playJob: Job? = null
    private var chimeJob: Job? = null
    private var audioTrack: AudioTrack? = null

    @Volatile var isMuted: Boolean = false
    @Volatile private var masterVolume: Float = 0.85f
    @Volatile private var stopRequested: Boolean = false

    fun startLoadingMusic() {
        stopAllImmediately()
        if (isMuted) return
        stopRequested = false
        masterVolume = 0.85f

        playJob = scope.launch {
            val sampleRate = 22050
            val bufSamples = 1024
            val track = createAudioTrack(sampleRate, bufSamples * 2) ?: return@launch
            audioTrack = track
            val pcm = ShortArray(bufSamples)

            // Cheerful Ukrainian road-trip melody frequencies (Hz)
            val melody = floatArrayOf(
                392.00f, 440.00f, 493.88f, 587.33f, 493.88f, 440.00f, 392.00f, 329.63f,
                392.00f, 493.88f, 587.33f, 659.25f, 587.33f, 493.88f, 440.00f, 440.00f
            )
            val bass = floatArrayOf(
                196.00f, 196.00f, 146.83f, 146.83f, 164.81f, 164.81f, 130.81f, 130.81f
            )
            val beatDur = 0.24f
            var time = 0.0
            val dt = 1.0 / sampleRate
            var phaseLead = 0.0
            var phaseBass = 0.0
            var phasePad = 0.0

            try {
                track.play()
                while (isActive && !stopRequested) {
                    val vol = if (isMuted) 0f else masterVolume
                    for (i in 0 until bufSamples) {
                        val stepFloat = time / beatDur
                        val stepIdx = stepFloat.toInt()
                        val localBeat = (stepFloat - stepIdx).toFloat()

                        val leadFreq = melody[stepIdx % melody.size]
                        val bassFreq = bass[(stepIdx / 2) % bass.size]
                        val padFreq = leadFreq * 0.5f

                        phaseLead += 2.0 * PI * leadFreq * dt
                        phaseBass += 2.0 * PI * bassFreq * dt
                        phasePad += 2.0 * PI * padFreq * dt

                        val leadEnv = exp(-localBeat * 4.8f) * (1f - exp(-localBeat * 60f))
                        val bassEnv = exp(-localBeat * 3.0f)

                        val lead = (sin(phaseLead) * 0.72 + sin(phaseLead * 2.0) * 0.20 + sin(phaseLead * 3.0) * 0.08) * leadEnv
                        val bassS = (sin(phaseBass) * 0.8 + sin(phaseBass * 2.0) * 0.2) * bassEnv
                        val padS = sin(phasePad) * 0.22
                        val kick = if (stepIdx % 2 == 0) {
                            sin(2.0 * PI * (60.0 + 90.0 * exp(-localBeat * 22.0)) * localBeat) * exp(-localBeat * 14.0) * 0.35
                        } else 0.0

                        val sample = (lead * 0.36 + bassS * 0.30 + padS * 0.16 + kick) * vol
                        pcm[i] = (sample.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
                        time += dt
                    }
                    var offset = 0
                    while (offset < bufSamples && isActive && !stopRequested) {
                        val written = track.write(pcm, offset, bufSamples - offset, AudioTrack.WRITE_NON_BLOCKING)
                        if (written < 0) break
                        if (written == 0) {
                            delay(10L)
                        } else {
                            offset += written
                        }
                    }
                }
            } catch (_: Throwable) {
                // Safe stop when paused or audio released
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.release()
                }
                if (audioTrack === track) audioTrack = null
            }
        }
    }

    /**
     * Smoothly fades the loading music down from loud to zero and plays a sparkling
     * descending "тинь-тинь-тинь" cadence (E5 -> C5 -> G4) as the village welcome finishes!
     */
    fun finishWithFadeOutChime() {
        chimeJob?.cancel()
        chimeJob = scope.launch {
            val startVol = masterVolume
            val fadeSteps = 18
            for (i in 1..fadeSteps) {
                val t = i.toFloat() / fadeSteps
                masterVolume = startVol * (1f - t) * (1f - t)
                delay(55L)
            }
            stopRequested = true
            if (!isMuted) {
                playDescendingChime()
            }
        }
    }

    private suspend fun playDescendingChime() {
        val sampleRate = 22050
        val totalDur = 1.65f
        val totalSamples = (sampleRate * totalDur).toInt()
        val track = createAudioTrack(sampleRate, totalSamples * 2) ?: return
        val pcm = ShortArray(totalSamples)

        // Three descending bell notes: тинь (E5) -> тинь (C5) -> тинь (G4) tapering from loud to soft!
        val notes = listOf(
            Triple(0.00f, 659.25f, 0.90f),
            Triple(0.32f, 523.25f, 0.62f),
            Triple(0.66f, 392.00f, 0.38f)
        )

        for (i in 0 until totalSamples) {
            val t = i.toFloat() / sampleRate
            var mix = 0.0
            for ((start, freq, amp) in notes) {
                val local = t - start
                if (local >= 0f) {
                    val env = exp(-local * 4.4f) * (1f - exp(-local * 140f))
                    val bell = sin(2.0 * PI * freq * local) * 0.72 +
                        sin(2.0 * PI * freq * 2.0 * local) * 0.20 +
                        sin(2.0 * PI * freq * 3.01 * local) * 0.08
                    mix += bell * env * amp
                }
            }
            pcm[i] = ((mix * 0.68).coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
        }

        try {
            track.play()
            var offset = 0
            while (offset < totalSamples && !isMuted) {
                val written = track.write(pcm, offset, totalSamples - offset, AudioTrack.WRITE_NON_BLOCKING)
                if (written < 0) break
                if (written == 0) {
                    delay(12L)
                } else {
                    offset += written
                }
            }
            delay(180L)
        } catch (_: Throwable) {
        } finally {
            runCatching {
                track.pause()
                track.flush()
                track.release()
            }
        }
    }

    private fun createAudioTrack(sampleRate: Int, minBytesFallback: Int): AudioTrack? {
        return try {
            val minSize = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minSize <= 0) return null
            val bufferSize = minSize.coerceAtLeast(minBytesFallback)
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (t: Throwable) {
            Log.w("MusicManager", "AudioTrack creation failed", t)
            null
        }
    }

    fun toggleMute() {
        isMuted = !isMuted
    }

    fun stopAllImmediately() {
        stopRequested = true
        val activeTrack = audioTrack
        audioTrack = null
        if (activeTrack != null) {
            runCatching { activeTrack.pause() }
        }
        chimeJob?.cancel()
        playJob?.cancel()
        chimeJob = null
        playJob = null
    }

    fun release() {
        stopAllImmediately()
    }
}
