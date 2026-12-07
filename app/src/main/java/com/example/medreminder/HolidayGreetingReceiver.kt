package com.example.medreminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class HolidayGreetingReceiver : BroadcastReceiver() {
    companion object {
        const val CHANNEL_ID = "holiday_greetings"
        const val NOTIFICATION_ID = 888

        fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Праздничные поздравления",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Тихие поздравления с праздниками"
                    enableVibration(false)
                    setSound(null, null)
                    setShowBadge(true)
                }
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(channel)
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        // Сначала планируем следующее срабатывание, иначе в первый же день
        // без праздника цепочка обрывалась бы навсегда
        HolidayScheduler.scheduleNextGreeting(context)

        val holiday = HolidayManager.currentHoliday() ?: return

        createChannel(context)

        val openIntent = PendingIntent.getActivity(
            context, 0,
            Intent(context, HolidayActivity::class.java).apply {
                putExtra("holiday_name", holiday.name)
                putExtra("holiday_phrase", holiday.phrase)
                putExtra("holiday_overlay", holiday.overlay)
                putExtra("holiday_color", holiday.color)
                putExtra("holiday_info", holiday.info)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("🎉 ${holiday.name}")
            .setContentText(holiday.phrase)
            .setStyle(NotificationCompat.BigTextStyle().bigText(holiday.phrase))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()

        if (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED
        ) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, notification)
        }
    }
}