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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {

    companion object {
        const val REPEAT_REQUEST_CODE = 99999
        const val REPEAT_DELAY_MS = 15 * 60 * 1000L
        const val NOTIFICATION_ID = 999
    }

    override fun onReceive(context: Context, intent: Intent) {
        val isRepeat = intent.getBooleanExtra("repeat", false)
        val id = intent.getLongExtra("id", -1L)
        if (!isRepeat && id < 0) return

        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AppDatabase.getDatabase(appContext).reminderDao()
                if (!isRepeat) {
                    val reminder = dao.getById(id) ?: return@launch
                    PendingDoses.add(appContext, id)
                    // Ежедневные ставятся на следующий день; одноразовые остаются в списке
                    if (reminder.targetDate == 0L) AlarmScheduler.schedule(appContext, reminder)
                }
                showPending(appContext)
            } finally {
                pending.finish()
            }
        }
    }

    /** Показывает ВСЕ ещё не подтверждённые приёмы одним сообщением и ставит повтор. */
    private suspend fun showPending(context: Context) {
        val dao = AppDatabase.getDatabase(context).reminderDao()
        val reminders = PendingDoses.ids(context)
            .mapNotNull { dao.getById(it) }
            .sortedWith(compareBy({ it.hour }, { it.minute }, { it.id }))
        // Удалённые пользователем напоминания из очереди убираем
        PendingDoses.retain(context, reminders.map { it.id }.toSet())

        if (reminders.isEmpty()) {
            AlarmScheduler.cancelRepeat(context)
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIFICATION_ID)
            return
        }

        val text = reminders.joinToString("\n\n") { "💊 ${it.medicationName}\n📋 ${it.dosage}" }
        showReminder(context, reminders.map { it.id }, text)
        // Повторяем каждые 15 минут, пока не нажато «Принял»
        AlarmScheduler.scheduleRepeat(context, REPEAT_DELAY_MS)
    }

    private fun showReminder(context: Context, ids: List<Long>, text: String) {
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
            .setContentTitle(if (ids.size > 1) "⏰ Пора принять лекарства (${ids.size})" else "⏰ Пора принять лекарства")
            .setContentText(text.replace("\n\n", " · ").replace("\n", " ").take(80))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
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
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIFICATION_ID, n)
        }
        try { context.startActivity(actIntent) } catch (_: Exception) {}
    }
}
