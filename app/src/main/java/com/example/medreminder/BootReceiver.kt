package com.example.medreminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.medreminder.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    private val actions = setOf(
        Intent.ACTION_BOOT_COMPLETED,
        Intent.ACTION_MY_PACKAGE_REPLACED,
        "android.intent.action.QUICKBOOT_POWERON",
        "com.htc.intent.action.QUICKBOOT_POWERON"
    )

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in actions) return
        val appContext = context.applicationContext
        HolidayScheduler.scheduleNextGreeting(appContext)

        // goAsync, чтобы система не убила процесс до того, как будильники переставятся
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                AppDatabase.getDatabase(appContext).reminderDao().getAll()
                    .forEach { AlarmScheduler.schedule(appContext, it) }
            } finally {
                pending.finish()
            }
        }
    }
}
