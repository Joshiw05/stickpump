package de.gymtracker.data

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator

fun Haptics(context: Context): Haptics = AndroidHaptics(context)

private class AndroidHaptics(private val context: Context) : Haptics {

    @Suppress("DEPRECATION")
    override fun restFinished() {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (!vibrator.hasVibrator()) return
        vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 250, 120, 250), -1))
    }
}
