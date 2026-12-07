package com.example.medreminder

import com.example.medreminder.data.Reminder
import java.util.Calendar

enum class DoseStatus {
    /** Время приёма ещё не наступило. */
    UPCOMING,
    /** Человек нажал «Принял» после срабатывания. */
    TAKEN,
    /** Время наступило, но «Принял» не нажато. */
    MISSED
}

object ReminderStatus {
    /** Плановый приём, который уже мог наступить: дата напоминания или сегодняшнее время. */
    private fun dueMillis(r: Reminder): Long =
        if (r.targetDate > 0L) {
            AlarmScheduler.oneTimeTriggerMillis(r)
        } else {
            Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, r.hour)
                set(Calendar.MINUTE, r.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

    fun of(r: Reminder, now: Long = System.currentTimeMillis()): DoseStatus {
        // Ежедневное напоминание в день недели, который не выбран: сегодня приёма нет
        if (r.targetDate == 0L && !Weekdays.isOn(r.daysMask, Calendar.getInstance())) return DoseStatus.UPCOMING
        val due = dueMillis(r)
        if (r.lastTakenTimestamp >= due) return DoseStatus.TAKEN
        if (due > now) return DoseStatus.UPCOMING
        // Ежедневное напоминание создали уже после сегодняшнего времени приёма:
        // сегодня оно не срабатывало, это не пропуск.
        if (r.targetDate == 0L && r.createdAt > due) return DoseStatus.UPCOMING
        return DoseStatus.MISSED
    }
}
