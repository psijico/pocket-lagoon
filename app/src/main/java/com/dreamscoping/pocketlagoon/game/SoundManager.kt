package com.dreamscoping.pocketlagoon.game

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import com.dreamscoping.pocketlagoon.R

/**
 * Plays the game's sound effects (one per [HapticCue]) and the looping water ambience heard on
 * the Fish screen. All sounds are synthesized in-house (see res/raw).
 */
class SoundManager(context: Context) {

    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())

    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val soundIds: Map<Int, Int> = listOf(
        R.raw.sfx_tap, R.raw.sfx_cast, R.raw.sfx_plop, R.raw.sfx_nibble, R.raw.sfx_bite, R.raw.sfx_hook,
        R.raw.sfx_reel, R.raw.sfx_surge, R.raw.sfx_tension, R.raw.sfx_catch, R.raw.sfx_snap
    ).associateWith { pool.load(appContext, it, 1) }

    private var ambience: MediaPlayer? = null

    fun play(cue: HapticCue) {
        when (cue) {
            HapticCue.UI_TAP -> playRaw(R.raw.sfx_tap, 0.5f)
            HapticCue.CAST_RELEASE -> {
                playRaw(R.raw.sfx_cast, 0.7f)
                // The bobber lands a moment after the whoosh
                handler.postDelayed({ playRaw(R.raw.sfx_plop, 0.8f) }, PLOP_DELAY_MS)
            }
            HapticCue.FISH_NIBBLE -> playRaw(R.raw.sfx_nibble, 0.6f)
            HapticCue.FISH_BITE -> playRaw(R.raw.sfx_bite, 0.9f)
            HapticCue.HOOK_SET -> playRaw(R.raw.sfx_hook, 0.9f)
            HapticCue.REEL_TICK -> playRaw(R.raw.sfx_reel, 0.45f, rate = 0.95f + Math.random().toFloat() * 0.1f)
            HapticCue.FISH_SURGE -> playRaw(R.raw.sfx_surge, 0.75f)
            HapticCue.TENSION_WARNING -> playRaw(R.raw.sfx_tension, 0.55f)
            HapticCue.CATCH_SUCCESS -> playRaw(R.raw.sfx_catch, 0.8f)
            HapticCue.LINE_SNAP_OR_MISS -> playRaw(R.raw.sfx_snap, 0.75f)
        }
    }

    /** Water ambience runs only while the Fish screen is showing and sound is on. */
    fun setAmbienceActive(active: Boolean) {
        if (active) {
            if (ambience == null) {
                ambience = runCatching {
                    MediaPlayer.create(appContext, R.raw.amb_water)?.apply {
                        isLooping = true
                        setVolume(AMBIENCE_VOLUME, AMBIENCE_VOLUME)
                    }
                }.getOrNull()
            }
            ambience?.let { if (!it.isPlaying) it.start() }
        } else {
            ambience?.let { if (it.isPlaying) it.pause() }
        }
    }

    fun release() {
        handler.removeCallbacksAndMessages(null)
        ambience?.release()
        ambience = null
        pool.release()
    }

    private fun playRaw(resId: Int, volume: Float, rate: Float = 1f) {
        val id = soundIds[resId] ?: return
        pool.play(id, volume, volume, 1, 0, rate)
    }

    private companion object {
        const val PLOP_DELAY_MS = 430L
        const val AMBIENCE_VOLUME = 0.35f
    }
}
