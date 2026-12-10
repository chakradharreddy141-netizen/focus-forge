package com.focusforge.domain.timer

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

enum class AmbientSound(val label: String) {
    NONE("Off"),
    RAIN("Real Rain"),
    BROWN_NOISE("Ocean Waves"),
    FIREPLACE("Campfire"),
    FOREST_WIND("Wind & Chimes"),
    FOCUS_DRONE("432Hz Focus Pad"),
    WHITE_NOISE("Soft Desk Fan")
}

/**
 * Offline 44.1 kHz procedural audio synthesizer using Android AudioTrack.
 * Each mode synthesizes a genuinely distinct acoustic environment:
 * - Real Rain: Paul Kellet pink noise body, soft storm swells, and stochastic water droplet plinks
 * - Ocean Waves: slow 8-second asymmetrical surf envelopes modulating filtered waves + surf crest
 * - Campfire: warm hearth bass rumble + crisp popping wood embers
 * - Wind & Chimes: sweeping resonant wind + peaceful pentatonic chimes
 * - 432Hz Focus Pad: smooth multi-harmonic chord pad with gentle breathing modulation
 * - Soft Desk Fan: warm low-passed airflow with smooth cyclic blade cadence
 */
@Singleton
class AmbientSoundEngine @Inject constructor() {

    private val _activeSound = MutableStateFlow(AmbientSound.NONE)
    val activeSound: StateFlow<AmbientSound> = _activeSound

    private val _volume = MutableStateFlow(0.55f)
    val volume: StateFlow<Float> = _volume

    @Volatile
    private var playbackThread: Thread? = null

    @Volatile
    private var keepPlaying = false

    @Volatile
    private var currentVolume = 0.55f

    private val sfxExecutor = Executors.newSingleThreadExecutor()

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

    /**
     * Synthesizes a subtle 14ms mechanical split-flap leaf click with zero bundled files.
     */
    fun playFlipClick() {
        sfxExecutor.execute {
            runCatching {
                val sampleRate = 22050
                val count = (sampleRate * 0.016).toInt()
                val buf = ShortArray(count)
                var lp = 0.0
                for (i in 0 until count) {
                    val t = i.toDouble() / sampleRate
                    val env = exp(-t * 280.0)
                    val body = sin(2.0 * PI * 680.0 * t) * 0.55 + sin(2.0 * PI * 1450.0 * t) * 0.25
                    val snap = (Random.nextDouble() * 2.0 - 1.0) * 0.35
                    lp = lp * 0.55 + (body + snap) * 0.45
                    val s = tanh(lp * env * 0.9) * currentVolume.coerceAtLeast(0.25f) * 0.65
                    buf[i] = (s * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(buf.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(buf, 0, buf.size)
                track.play()
                Thread.sleep(45L)
                track.release()
            }
        }
    }

    private fun start(sound: AmbientSound) {
        _activeSound.value = sound
        keepPlaying = true

        playbackThread = Thread({
            val sampleRate = 44100
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(8192)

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
            val state = SynthState(sampleRate)
            var fadeGain = 0.0
            val fadeStep = 1.0 / (sampleRate * 0.25)

            runCatching {
                track.play()
                while (keepPlaying) {
                    val vol = currentVolume.toDouble()
                    for (i in buffer.indices) {
                        if (fadeGain < 1.0) fadeGain = (fadeGain + fadeStep).coerceAtMost(1.0)
                        val raw = state.nextSample(sound)
                        val shaped = tanh(raw * 1.15) * vol * fadeGain
                        buffer[i] = (shaped * Short.MAX_VALUE).toInt()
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

    private class SynthState(private val sr: Int) {
        // Paul Kellet Pink Noise state
        private var b0 = 0.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var b3 = 0.0
        private var b4 = 0.0
        private var b5 = 0.0
        private var b6 = 0.0

        private var lp1 = 0.0
        private var lp2 = 0.0
        private var bpPrev = 0.0
        private var hpPrev = 0.0
        private var prevIn = 0.0

        // LFO phases
        private var lfoA = 0.0
        private var lfoB = 0.0

        // Droplet / Crackle voice state
        private var burstFreq = 1200.0
        private var burstPhase = 0.0
        private var burstEnv = 0.0
        private var crackleEnv = 0.0

        // Chime voices (2 overlapping voices)
        private val chimeFreqs = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.0)
        private var chimePhase1 = 0.0
        private var chimeFreq1 = 523.25
        private var chimeEnv1 = 0.0
        private var samplesUntilChime = sr * 2

        // Harmonic pad oscillator phases
        private var p1 = 0.0
        private var p2 = 0.0
        private var p3 = 0.0
        private var p4 = 0.0

        private fun nextPink(): Double {
            val white = Random.nextDouble() * 2.0 - 1.0
            b0 = 0.99886 * b0 + white * 0.0555179
            b1 = 0.99332 * b1 + white * 0.0750759
            b2 = 0.96900 * b2 + white * 0.1538520
            b3 = 0.86650 * b3 + white * 0.3104856
            b4 = 0.55000 * b4 + white * 0.5329522
            b5 = -0.7616 * b5 - white * 0.0168980
            val pink = b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362
            b6 = white * 0.115926
            return (pink * 0.11).coerceIn(-1.0, 1.0)
        }

        fun nextSample(sound: AmbientSound): Double = when (sound) {
            AmbientSound.RAIN -> {
                val pink = nextPink()
                lp1 = lp1 * 0.68 + pink * 0.32
                val stormSwell = 0.78 + 0.22 * sin(lfoA) * (0.7 + 0.3 * sin(lfoB))
                lfoA += (2.0 * PI * 0.07) / sr
                lfoB += (2.0 * PI * 0.025) / sr

                // Random individual raindrop plinks & surface splashes
                if (burstEnv < 0.002 && Random.nextDouble() < 0.00045) {
                    burstFreq = 750.0 + Random.nextDouble() * 1650.0
                    burstEnv = 0.18 + Random.nextDouble() * 0.18
                    burstPhase = 0.0
                }
                val droplet = if (burstEnv > 0.001) {
                    val d = sin(burstPhase) * burstEnv
                    burstPhase += (2.0 * PI * burstFreq) / sr
                    burstEnv *= 0.9968
                    d
                } else 0.0

                (lp1 * 0.58 * stormSwell) + droplet
            }

            AmbientSound.BROWN_NOISE -> {
                // Ocean surf: deep rumble base + slow asymmetrical 8-second wave wash
                val white = Random.nextDouble() * 2.0 - 1.0
                val pink = nextPink()
                lp1 = (lp1 + 0.018 * white) / 1.018
                val deepSurf = (lp1 * 2.6).coerceIn(-0.9, 0.9)

                val waveCycle = (sin(lfoA) * 0.5 + 0.5).pow(1.65)
                val foamFilterAlpha = 0.06 + 0.38 * waveCycle
                lp2 = lp2 * (1.0 - foamFilterAlpha) + pink * foamFilterAlpha
                lfoA += (2.0 * PI * 0.115) / sr

                (deepSurf * (0.45 + 0.55 * waveCycle) * 0.72) + (lp2 * waveCycle * 0.58)
            }

            AmbientSound.FIREPLACE -> {
                // Campfire: warm <150Hz hearth rumble + sharp sporadic wood crackle snaps
                val pink = nextPink()
                lp1 = lp1 * 0.96 + pink * 0.04
                val shimmer = 0.8 + 0.2 * sin(lfoA)
                lfoA += (2.0 * PI * 1.4) / sr

                if (crackleEnv < 0.01 && Random.nextDouble() < 0.00022) {
                    crackleEnv = 0.45 + Random.nextDouble() * 0.45
                }
                val noiseBurst = (Random.nextDouble() * 2.0 - 1.0)
                val highPassSnap = noiseBurst - prevIn + 0.82 * hpPrev
                prevIn = noiseBurst
                hpPrev = highPassSnap.coerceIn(-1.5, 1.5)
                val crackle = if (crackleEnv > 0.005) {
                    val c = highPassSnap * crackleEnv * 0.42
                    crackleEnv *= 0.985
                    c
                } else 0.0

                (lp1 * 1.9 * shimmer) + crackle
            }

            AmbientSound.FOREST_WIND -> {
                // Sweeping resonant wind + soft peaceful pentatonic wind chimes
                val pink = nextPink()
                val gust = sin(lfoA) * 0.5 + 0.5
                val cutoff = 0.015 + 0.075 * gust
                lp1 += cutoff * (pink - lp1)
                lp2 += (cutoff * 0.85) * (lp1 - lp2)
                val wind = (lp1 - lp2 * 0.35) * (0.45 + 0.65 * gust)
                lfoA += (2.0 * PI * 0.09) / sr

                samplesUntilChime--
                if (samplesUntilChime <= 0) {
                    chimeFreq1 = chimeFreqs[Random.nextInt(chimeFreqs.size)]
                    chimeEnv1 = 0.24
                    chimePhase1 = 0.0
                    samplesUntilChime = (sr * (2.6 + Random.nextDouble() * 2.8)).toInt()
                }
                val chime = if (chimeEnv1 > 0.0008) {
                    val tone = (sin(chimePhase1) * 0.72 + sin(chimePhase1 * 2.0) * 0.18) * chimeEnv1
                    chimePhase1 += (2.0 * PI * chimeFreq1) / sr
                    chimeEnv1 *= 0.99988
                    tone
                } else 0.0

                (wind * 0.85) + chime
            }

            AmbientSound.FOCUS_DRONE -> {
                // Warm 432Hz chord pad: fundamental (108Hz), fifth (162Hz), 216Hz, 432Hz shimmer
                val breath = 0.72 + 0.28 * sin(lfoA)
                val subtleMotion = 1.0 + 0.002 * sin(lfoB)
                val base = (
                    sin(p1) * 0.32 +
                        sin(p2) * 0.22 +
                        sin(p3 * subtleMotion) * 0.16 +
                        sin(p4) * 0.08
                    )
                lp1 = lp1 * 0.92 + base * 0.08
                p1 += (2.0 * PI * 108.0) / sr
                p2 += (2.0 * PI * 162.0) / sr
                p3 += (2.0 * PI * 216.0) / sr
                p4 += (2.0 * PI * 432.0) / sr
                lfoA += (2.0 * PI * 0.12) / sr
                lfoB += (2.0 * PI * 0.35) / sr
                lp1 * breath * 0.95
            }

            AmbientSound.WHITE_NOISE -> {
                // Soft mechanical desk fan: filtered pink noise + quiet 110Hz motor purr
                val pink = nextPink()
                lp1 = lp1 * 0.84 + pink * 0.16
                bpPrev = sin(p1) * 0.035 + sin(p1 * 2.0) * 0.015
                p1 += (2.0 * PI * 98.0) / sr
                val flutter = 0.92 + 0.08 * sin(lfoA)
                lfoA += (2.0 * PI * 0.45) / sr
                (lp1 * 0.55 * flutter) + bpPrev
            }

            AmbientSound.NONE -> 0.0
        }
    }
}
