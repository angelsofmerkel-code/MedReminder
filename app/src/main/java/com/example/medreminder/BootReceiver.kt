package com.example.medreminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.medreminder.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        NotificationHelper.createChannel(context)

        val pending = goAsync()
        val db = AppDatabase.getDatabase(context)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                db.reminderDao().getAll().forEach { AlarmScheduler.schedule(context, it) }
            } finally {
                pending.finish()
            }
        }
    }
}