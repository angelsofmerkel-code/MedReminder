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
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            CoroutineScope(Dispatchers.IO).launch {
                val reminders = AppDatabase.getDatabase(context).reminderDao().getAll()
                reminders.forEach { reminder ->
                    AlarmScheduler.schedule(context, reminder)
                }
            }
            HolidayScheduler.scheduleNextGreeting(context)
        }
    }
}