package com.example.medreminder.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "reminders")
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicationName: String,
    val dosage: String,
    val hour: Int,
    val minute: Int,
    val targetDate: Long = 0,
    val lastTakenTimestamp: Long = 0,
    /** Когда напоминание создано (или у него изменилось время). 0 — неизвестно (старые записи). */
    val createdAt: Long = 0,
    /** Дни недели для ежедневного напоминания (бит 0 = пн ... бит 6 = вс). 127 = каждый день. */
    val daysMask: Int = 127
)