package com.dreamscoping.pocketlagoon.game

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

enum class HapticCue {
    UI_TAP,
    CAST_RELEASE,
    FISH_NIBBLE,
    FISH_BITE,
    HOOK_SET,
    REEL_TICK,
    FISH_SURGE,
    TENSION_WARNING,
    CATCH_SUCCESS,
    LINE_SNAP_OR_MISS
}

class HapticManager(context: Context) {

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.applicationContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.applicationContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    fun play(cue: HapticCue) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return

        val effect = when (cue) {
            HapticCue.UI_TAP ->
                VibrationEffect.createOneShot(14L, 70)

            HapticCue.CAST_RELEASE ->
                VibrationEffect.createOneShot(26L, 125)

            HapticCue.FISH_NIBBLE ->
                VibrationEffect.createWaveform(
                    longArrayOf(0L, 20L, 55L, 22L),
                    intArrayOf(0, 105, 0, 125),
                    -1
                )

            HapticCue.FISH_BITE ->
                VibrationEffect.createWaveform(
                    longArrayOf(0L, 65L, 45L, 95L),
                    intArrayOf(0, 215, 0, 255),
                    -1
                )

            HapticCue.HOOK_SET ->
                VibrationEffect.createOneShot(42L, 230)

            HapticCue.REEL_TICK ->
                VibrationEffect.createOneShot(10L, 50)

            HapticCue.FISH_SURGE ->
                VibrationEffect.createWaveform(
                    longArrayOf(0L, 50L, 35L, 55L),
                    intArrayOf(0, 185, 0, 220),
                    -1
                )

            HapticCue.TENSION_WARNING ->
                VibrationEffect.createOneShot(32L, 235)

            HapticCue.CATCH_SUCCESS ->
                VibrationEffect.createWaveform(
                    longArrayOf(0L, 28L, 50L, 42L, 50L, 82L),
                    intArrayOf(0, 120, 0, 175, 0, 245),
                    -1
                )

            HapticCue.LINE_SNAP_OR_MISS ->
                VibrationEffect.createOneShot(120L, 205)
        }

        runCatching {
            vib.vibrate(effect)
        }
    }
}
