package de.gymtracker.data

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Haptisches Feedback, z. B. wenn die Pause abgelaufen ist. */
@Singleton
class Haptics @Inject constructor(@ApplicationContext private val context: Context) {

    @Suppress("DEPRECATION")
    fun restFinished() {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (!vibrator.hasVibrator()) return
        vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 250, 120, 250), -1))
    }
}
