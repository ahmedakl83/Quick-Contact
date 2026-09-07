package com.example.quickcontact

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.CombinedVibration
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

object AlertHelper {

    private const val TAG = "AlertHelper"

    fun notifyCallConnected(context: Context) {
        Log.d(TAG, "Triggering call connected notification (Tone + Vibration)")
        playToneAndNotification(context)
        vibrate(context)
    }

    private fun playToneAndNotification(context: Context) {
        try {
            // Play in-call tone through voice call stream (earpiece/headset)
            val voiceTone = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 100)
            voiceTone.startTone(ToneGenerator.TONE_PROP_ACK, 800)
        } catch (e: Exception) {
            Log.e(TAG, "Voice tone failed: ${e.message}")
        }

        try {
            // Also play alert through notification/music stream (loudspeaker/system)
            val notifTone = ToneGenerator(AudioManager.STREAM_MUSIC, 100)
            notifTone.startTone(ToneGenerator.TONE_PROP_BEEP2, 600)
        } catch (e: Exception) {
            Log.e(TAG, "Music tone failed: ${e.message}")
        }

        try {
            // Fallback system notification sound
            val notificationUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ringtone = RingtoneManager.getRingtone(context, notificationUri)
            ringtone?.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            ringtone?.play()
        } catch (e: Exception) {
            Log.e(TAG, "Ringtone playback error: ${e.message}")
        }
    }

    private fun vibrate(context: Context) {
        try {
            val pattern = longArrayOf(0, 350, 150, 350)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                val effect = VibrationEffect.createWaveform(pattern, -1)
                vibratorManager?.vibrate(CombinedVibration.createParallel(effect))

                // Fallback to default vibrator service if VibratorManager did not fire
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vibrator?.vibrate(effect)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                val effect = VibrationEffect.createWaveform(pattern, -1)
                vibrator?.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, -1)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Vibration error: ${e.message}")
        }
    }
}
