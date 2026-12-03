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
import kotlinx.coroutines.runBlocking

class ReminderReceiver : BroadcastReceiver() {

    // Явно объявляем константу, чтобы ReminderActivity её видел
    companion object {
        const val REPEAT_REQUEST_CODE = 99999
    }

    override fun onReceive(context: Context, intent: Intent) {
        val ids = intent.getLongArrayExtra("reminder_ids")
        val text = intent.getStringExtra("medications")

        if (ids != null && text != null) {
            launch(context, ids.toMutableList(), text, isRepeat = true)
            return
        }

        val cal = java.util.Calendar.getInstance()
        val h = cal.get(java.util.Calendar.HOUR_OF_DAY)
        val m = cal.get(java.util.Calendar.MINUTE)
        runBlocking {
            val all = AppDatabase.getDatabase(context).reminderDao().getAll()
            val match = all.filter { it.hour == h && kotlin.math.abs(it.minute - m) <= 1 }
            if (match.isNotEmpty()) {
                val list = match.joinToString("\n\n") { "💊 ${it.medicationName}\n📋 ${it.dosage}" }
                launch(context, match.map { it.id }.toLongArray().toMutableList(), list, isRepeat = false)
            }
        }
    }

    private fun launch(context: Context, ids: MutableList<Long>, text: String, isRepeat: Boolean) {
        NotificationHelper.createChannel(context)

        val actIntent = Intent(context, ReminderActivity::class.java).apply {
            putExtra("reminder_ids", ids.toLongArray())
            putExtra("medications", text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
        }

        val pi = PendingIntent.getActivity(context, 77777, actIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val n = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("⏰ Пора принять лекарства")
            .setContentText(text.take(80))
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .setOngoing(true)
            .setAutoCancel(false)
            .build()

        if (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED
        ) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(999, n)
        }

        try { context.startActivity(actIntent) } catch (_: Exception) {}

        if (!isRepeat) {
            runBlocking {
                val db = AppDatabase.getDatabase(context)
                val rem = db.reminderDao().getAll().find { it.id == ids.first() }
                if (rem != null) {
                    if (rem.targetDate > 0) {
                        // Одноразовое: удаляем после срабатывания
                        db.reminderDao().delete(rem)
                    } else {
                        // Повторяющееся: планируем на завтра
                        AlarmScheduler.schedule(context, rem)
                    }
                }
            }
        }

        // Ставим повтор через 15 минут, если это не повтор
        if (!isRepeat) {
            ids.forEach { id -> AlarmScheduler.scheduleRepeat(context, id, text, 15 * 60 * 1000L) }
        }
    }
}