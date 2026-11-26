package com.focusforge.domain.timer

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

enum class AmbientSound(val label: String) {
    NONE("Off"),
    BROWN_NOISE("Brown Noise"),
    RAIN("Soft Rain"),
    WHITE_NOISE("White Noise"),
    FOCUS_DRONE("40Hz Focus Drone")
}

/**
 * Offline procedural audio synthesizer using Android AudioTrack.
 * Generates rain, brown noise, white noise, and harmonic focus drones
 * with zero bundled audio files or network usage.
 */
@Singleton
class AmbientSoundEngine @Inject constructor() {

    private val _activeSound = MutableStateFlow(AmbientSound.NONE)
    val activeSound: StateFlow<AmbientSound> = _activeSound

    private val _volume = MutableStateFlow(0.45f)
    val volume: StateFlow<Float> = _volume

    @Volatile
    private var playbackThread: Thread? = null

    @Volatile
    private var keepPlaying = false

    @Volatile
    private var currentVolume = 0.45f

    fun setVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        currentVolume = clamped
        _volume.value = clamped
    }

    fun selectSound(sound: AmbientSound) {
        if (sound == AmbientSound.NONE) {
            stop()
            return
        }
        if (_activeSound.value == sound && keepPlaying) return
        stop()
        start(sound)
    }

    private fun start(sound: AmbientSound) {
        _activeSound.value = sound
        keepPlaying = true

        playbackThread = Thread({
            val sampleRate = 22050
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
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
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: return@Thread

            val buffer = ShortArray(minBuf / 2)
            var brown = 0.0
            var rainFilter = 0.0
            var phase1 = 0.0
            var phase2 = 0.0
            var lfoPhase = 0.0

            runCatching {
                track.play()
                while (keepPlaying) {
                    val vol = currentVolume
                    for (i in buffer.indices) {
                        val sample = when (sound) {
                            AmbientSound.WHITE_NOISE -> (Random.nextDouble() * 2.0 - 1.0) * 0.25
                            AmbientSound.BROWN_NOISE -> {
                                val white = Random.nextDouble() * 2.0 - 1.0
                                brown = (brown + 0.03 * white) / 1.03
                                (brown * 2.2).coerceIn(-0.85, 0.85)
                            }
                            AmbientSound.RAIN -> {
                                val white = Random.nextDouble() * 2.0 - 1.0
                                rainFilter = rainFilter * 0.72 + white * 0.28
                                val lfo = 0.75 + 0.25 * sin(lfoPhase)
                                lfoPhase += (2.0 * PI * 0.12) / sampleRate
                                (rainFilter * 0.65 * lfo).coerceIn(-0.85, 0.85)
                            }
                            AmbientSound.FOCUS_DRONE -> {
                                // Warm 110Hz + 150Hz subtle 40Hz binaural-style beat modulation
                                val s1 = sin(phase1) * 0.30
                                val s2 = sin(phase2) * 0.22
                                val swell = 0.8 + 0.2 * sin(lfoPhase)
                                phase1 += (2.0 * PI * 110.0) / sampleRate
                                phase2 += (2.0 * PI * 150.0) / sampleRate
                                lfoPhase += (2.0 * PI * 0.15) / sampleRate
                                ((s1 + s2) * swell).coerceIn(-0.85, 0.85)
                            }
                            AmbientSound.NONE -> 0.0
                        }
                        buffer[i] = (sample * vol * Short.MAX_VALUE).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    }
                    track.write(buffer, 0, buffer.size)
                }
                track.stop()
                track.release()
            }
        }, "FocusForgeAudio").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        keepPlaying = false
        playbackThread?.interrupt()
        playbackThread = null
        _activeSound.value = AmbientSound.NONE
    }
}
