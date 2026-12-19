package com.focusforge.domain.timer

import android.content.Context
import android.media.AudioManager
import android.media.MediaPlayer
import com.focusforge.R
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

// Keep persisted identifiers so existing plans still resolve after upgrading.
enum class AmbientSound(val label: String, val recording: Int?) {
    NONE("Off", null),
    RAIN("Rainfall", R.raw.rain),
    BROWN_NOISE("Ocean waves", R.raw.waves),
    FIREPLACE("Fireplace", R.raw.fireplace),
    FOREST_WIND("Birdsong", R.raw.birds),
    FOCUS_DRONE("Summer night", R.raw.summer_night),
    WHITE_NOISE("Coffee shop", R.raw.coffee_shop)
}

@Singleton
class AmbientSoundEngine @Inject constructor(@ApplicationContext private val context: Context) {
    private val _activeSound = MutableStateFlow(AmbientSound.NONE)
    val activeSound: StateFlow<AmbientSound> = _activeSound
    private val _volume = MutableStateFlow(0.55f)
    val volume: StateFlow<Float> = _volume
    private var player: MediaPlayer? = null

    @Synchronized
    fun setVolume(vol: Float) {
        val gain = vol.coerceIn(0f, 1f)
        _volume.value = gain
        player?.setVolume(gain, gain)
    }

    @Synchronized
    fun selectSound(sound: AmbientSound) {
        if (sound == _activeSound.value) return
        stop()
        val raw = sound.recording ?: return
        try {
            val next = MediaPlayer.create(context, raw) ?: return
            player = next
            next.setOnErrorListener { failed, _, _ ->
                synchronized(this) { if (player === failed) stop() }
                true
            }
            next.isLooping = true
            next.setVolume(volume.value, volume.value)
            next.start()
            _activeSound.value = sound
        } catch (_: RuntimeException) {
            stop()
        }
    }

    fun playFlipClick() {
        context.getSystemService(AudioManager::class.java)?.playSoundEffect(AudioManager.FX_KEY_CLICK)
    }

    @Synchronized
    fun stop() {
        player?.release()
        player = null
        _activeSound.value = AmbientSound.NONE
    }
}
