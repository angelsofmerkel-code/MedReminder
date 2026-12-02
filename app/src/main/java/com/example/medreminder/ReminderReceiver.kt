package com.example.medreminder

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.medreminder.data.AppDatabase
import com.example.medreminder.data.Reminder
import kotlinx.coroutines.runBlocking

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderIds = intent.getLongArrayExtra("reminder_ids")
        val medicationsText = intent.getStringExtra("medications")

        if (reminderIds != null && medicationsText != null) {
            showReminder(context, reminderIds.toMutableList(), medicationsText)
        } else {
            val currentTime = java.util.Calendar.getInstance()
            val currentHour = currentTime.get(java.util.Calendar.HOUR_OF_DAY)
            val currentMinute = currentTime.get(java.util.Calendar.MINUTE)

            runBlocking {
                val db = AppDatabase.getDatabase(context)
                val allReminders = db.reminderDao().getAll()

                val matchingReminders = allReminders.filter { reminder ->
                    reminder.hour == currentHour &&
                            Math.abs(reminder.minute - currentMinute) <= 1
                }

                if (matchingReminders.isNotEmpty()) {
                    val medsList = matchingReminders.joinToString("\n\n") { reminder ->
                        "💊 ${reminder.medicationName}\n📋 ${reminder.dosage}"
                    }

                    val ids = matchingReminders.map { it.id }.toLongArray()
                    showReminder(context, ids.toMutableList(), medsList)
                }
            }
        }
    }

    private fun showReminder(context: Context, reminderIds: MutableList<Long>, medicationsText: String) {
        NotificationHelper.createChannel(context)

        val openIntent = PendingIntent.getActivity(
            context, 0,
            Intent(context, ReminderActivity::class.java).apply {
                putExtra("reminder_ids", reminderIds.toLongArray())
                putExtra("medications", medicationsText)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("⏰ Время принять лекарства!")
            .setContentText(medicationsText.take(100))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(openIntent)
            .setFullScreenIntent(openIntent, true)
            .setAutoCancel(false)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED
        ) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(999, notification)
        }

        val activityIntent = Intent(context, ReminderActivity::class.java).apply {
            putExtra("reminder_ids", reminderIds.toLongArray())
            putExtra("medications", medicationsText)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        context.startActivity(activityIntent)

        // 1. Переносим ежедневный будильник на ЗАВТРА (иначе он больше не сработает)
        // Берем первое напоминание для переноса (если их несколько, они все на одно время)
        val firstId = reminderIds.first()
        val db = AppDatabase.getDatabase(context)
        runBlocking {
            val rem = db.reminderDao().getAll().find { it.id == firstId }
            if (rem != null) {
                AlarmScheduler.schedule(context, rem)
            }
        }

        // 2. Ставим 15-минутный повтор (уникальный ID для каждого лекарства)
        val repeatTime = System.currentTimeMillis() + 15 * 60 * 1000
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager

        reminderIds.forEach { id ->
            val repeatIntent = Intent(context, ReminderReceiver::class.java).apply {
                putExtra("reminder_ids", longArrayOf(id))
                putExtra("medications", medicationsText) // В реальном приложении лучше брать из БД
            }
            // ID повтора = id лекарства + 10000, чтобы не пересекся с ежедневным
            val repeatPending = PendingIntent.getBroadcast(
                context, (id + 10000).toInt(),
                repeatIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.setExactAndAllowWhileIdle(
                android.app.AlarmManager.RTC_WAKEUP,
                repeatTime,
                repeatPending
            )
        }
    }
}