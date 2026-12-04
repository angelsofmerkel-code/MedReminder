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
    }

    override fun onReceive(context: Context, intent: Intent) {
        val ids = intent.getLongArrayExtra("reminder_ids")
        val text = intent.getStringExtra("medications")
        if (ids != null && text != null) {
            showReminder(context, ids.toMutableList(), text)
            return
        }

        val id = intent.getLongExtra("id", -1L)
        if (id < 0) return

        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getDatabase(appContext)
                val reminder = db.reminderDao().getById(id)
                if (reminder != null) {
                    val list = "💊 ${reminder.medicationName}\n📋 ${reminder.dosage}"
                    showReminder(appContext, mutableListOf(reminder.id), list)
                    // Одноразовые остаются в списке со статусом «Принято»,
                    // ежедневные ставятся на следующий день
                    if (reminder.targetDate == 0L) {
                        AlarmScheduler.schedule(appContext, reminder)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun showReminder(context: Context, ids: MutableList<Long>, text: String) {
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
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(999, n)
        }
        try { context.startActivity(actIntent) } catch (_: Exception) {}
        // Повторяем каждые 15 минут, пока пользователь не нажмёт «Принял»
        // (ReminderActivity.acceptAndClose отменяет этот будильник)
        AlarmScheduler.scheduleRepeat(context, ids.toLongArray(), text, REPEAT_DELAY_MS)
    }
}