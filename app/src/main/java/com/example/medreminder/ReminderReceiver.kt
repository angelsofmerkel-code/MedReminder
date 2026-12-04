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

    companion object {
        const val REPEAT_REQUEST_CODE = 99999
    }

    override fun onReceive(context: Context, intent: Intent) {
        val ids = intent.getLongArrayExtra("reminder_ids")
        val text = intent.getStringExtra("medications")

        // Повтор через 15 минут — показываем готовый текст
        if (ids != null && text != null) {
            showReminder(context, ids.toMutableList(), text, isRepeat = true)
            return
        }

        // Первичное срабатывание — ищем напоминание
        val id = intent.getLongExtra("id", -1L)
        if (id < 0) return

        runBlocking {
            val db = AppDatabase.getDatabase(context)
            val all = db.reminderDao().getAll()

            if (id > 0) {
                // Если пришёл конкретный id — ищем только его (одноразовое напоминание)
                val reminder = all.find { it.id == id }
                if (reminder != null) {
                    val text = "💊 ${reminder.medicationName}\n📋 ${reminder.dosage}"
                    showReminder(context, mutableListOf(reminder.id), text, isRepeat = false)
                    // Удаляем одноразовое после показа
                    db.reminderDao().delete(reminder)
                }
            } else {
                // Ежедневное срабатывание — ищем все с совпадающим временем
                val cal = java.util.Calendar.getInstance()
                val h = cal.get(java.util.Calendar.HOUR_OF_DAY)
                val m = cal.get(java.util.Calendar.MINUTE)
                val match = all.filter { it.targetDate == 0L && it.hour == h && kotlin.math.abs(it.minute - m) <= 1 }
                if (match.isNotEmpty()) {
                    val list = match.joinToString("\n\n") { "💊 ${it.medicationName}\n📋 ${it.dosage}" }
                    val matchIds = match.map { it.id }.toLongArray().toMutableList()
                    showReminder(context, matchIds, list, isRepeat = false)
                    // Перепланируем ежедневные на завтра
                    match.forEach { rem ->
                        AlarmScheduler.schedule(context, rem)
                    }
                }
            }
        }
    }

    private fun showReminder(context: Context, ids: MutableList<Long>, text: String, isRepeat: Boolean) {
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
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .setOngoing(true)
            .setAutoCancel(false)
            .build()
        if (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(999, n)
        }
        try { context.startActivity(actIntent) } catch (_: Exception) {}
        // Повтор через 15 минут только для первичного срабатывания
        if (!isRepeat) {
            AlarmScheduler.scheduleRepeat(context, ids.toLongArray(), text, 15 * 60 * 1000L)
        }
    }
}