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
    val targetDate: Long = 0 // 0 = каждый день, >0 = конкретный timestamp
)