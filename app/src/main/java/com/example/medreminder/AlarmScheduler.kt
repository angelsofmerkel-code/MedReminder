package com.example.medreminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.medreminder.data.Reminder
import java.util.Calendar

object AlarmScheduler {
    fun schedule(context: Context, reminder: Reminder) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("id", reminder.id)
        }
        val pending = PendingIntent.getBroadcast(
            context, reminder.id.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val calendar = Calendar.getInstance()

        if (reminder.targetDate > 0L) {
            calendar.timeInMillis = reminder.targetDate
            calendar.set(Calendar.HOUR_OF_DAY, reminder.hour)
            calendar.set(Calendar.MINUTE, reminder.minute)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
        } else {
            calendar.set(Calendar.HOUR_OF_DAY, reminder.hour)
            calendar.set(Calendar.MINUTE, reminder.minute)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            if (calendar.timeInMillis <= System.currentTimeMillis()) {
                calendar.add(Calendar.DAY_OF_YEAR, 1)
            }
            // Только выбранные дни недели: идём вперёд до первого подходящего дня
            var guard = 0
            while (!Weekdays.isOn(reminder.daysMask, calendar) && guard++ < 8) {
                calendar.add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        if (calendar.timeInMillis <= System.currentTimeMillis()) {
            return
        }

        try {
            if (reminder.targetDate > 0L) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pending)
            } else {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(calendar.timeInMillis, pending), pending)
            }
        } catch (_: SecurityException) {
            // Нет разрешения на точные будильники: ставим неточный, лучше так, чем упасть
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pending)
        }
    }

    /** Момент срабатывания одноразового напоминания (дата + часы и минуты). */
    fun oneTimeTriggerMillis(reminder: Reminder): Long =
        Calendar.getInstance().apply {
            timeInMillis = reminder.targetDate
            set(Calendar.HOUR_OF_DAY, reminder.hour)
            set(Calendar.MINUTE, reminder.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    fun cancel(context: Context, reminderId: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context, reminderId.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pending)
    }

    private fun repeatPending(context: Context): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("repeat", true)
        }
        return PendingIntent.getBroadcast(
            context, ReminderReceiver.REPEAT_REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Повторное напоминание через delayMs; показывает всё, что ещё не подтверждено. */
    fun scheduleRepeat(context: Context, delayMs: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = repeatPending(context)
        val at = System.currentTimeMillis() + delayMs
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    fun cancelRepeat(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(repeatPending(context))
    }
}
