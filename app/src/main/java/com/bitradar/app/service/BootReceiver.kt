package com.bitradar.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.bitradar.app.data.PrefsManager

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == "android.intent.action.QUICKBOOT_POWERON") {
            val prefs = PrefsManager(context)
            if (prefs.liveNotificationEnabled) {
                TrafficMonitorService.start(context)
            }
        }
    }
}
