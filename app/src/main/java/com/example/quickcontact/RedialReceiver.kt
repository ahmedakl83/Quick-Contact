package com.example.quickcontact

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class RedialReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_CANCEL = "com.example.quickcontact.ACTION_CANCEL_REDIAL"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ACTION_CANCEL) {
            AutoRedialManager.instance?.cancelRedial()
        }
    }
}
