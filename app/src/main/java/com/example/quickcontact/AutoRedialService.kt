package com.example.quickcontact

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

class AutoRedialService : Service() {

    companion object {
        const val CHANNEL_ID = "auto_redial_channel"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START_REDIAL = "com.example.quickcontact.ACTION_START_REDIAL"
        const val ACTION_UPDATE_COUNTDOWN = "com.example.quickcontact.ACTION_UPDATE_COUNTDOWN"
        const val ACTION_STOP_REDIAL = "com.example.quickcontact.ACTION_STOP_REDIAL"
        const val EXTRA_PHONE_NUMBER = "extra_phone_number"
        const val EXTRA_ATTEMPT = "extra_attempt"
        const val EXTRA_SECONDS = "extra_seconds"

        fun startService(context: Context, phoneNumber: String, attempt: Int, seconds: Int) {
            val intent = Intent(context, AutoRedialService::class.java).apply {
                action = ACTION_START_REDIAL
                putExtra(EXTRA_PHONE_NUMBER, phoneNumber)
                putExtra(EXTRA_ATTEMPT, attempt)
                putExtra(EXTRA_SECONDS, seconds)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
            }
        }

        fun updateCountdown(context: Context, attempt: Int, seconds: Int) {
            val intent = Intent(context, AutoRedialService::class.java).apply {
                action = ACTION_UPDATE_COUNTDOWN
                putExtra(EXTRA_ATTEMPT, attempt)
                putExtra(EXTRA_SECONDS, seconds)
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, AutoRedialService::class.java).apply {
                action = ACTION_STOP_REDIAL
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_REDIAL, ACTION_UPDATE_COUNTDOWN -> {
                val attempt = intent.getIntExtra(EXTRA_ATTEMPT, 1)
                val seconds = intent.getIntExtra(EXTRA_SECONDS, 10)
                val notification = buildNotification(attempt, seconds)

                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
                            } else {
                                0
                            }
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                } catch (_: Exception) {
                }
            }
            ACTION_STOP_REDIAL -> {
                try {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } catch (_: Exception) {
                }
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(attempt: Int, seconds: Int): Notification {
        val stopIntent = Intent(this, RedialReceiver::class.java).apply {
            action = RedialReceiver.ACTION_CANCEL
        }
        val stopPendingIntent = PendingIntent.getBroadcast(
            this, 0, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this, 0, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = if (seconds > 0) {
            "Redialing attempt $attempt of 5 in ${seconds}s..."
        } else {
            "Dialing attempt $attempt of 5..."
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.app_logo)
            .setContentTitle("Quick Contact - Auto Redial")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", stopPendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Auto Redial Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows Auto Redial countdown and status"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
