package com.example.medreminder.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "medications")
data class Medication(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tradeName: String,
    val inn: String?,
    val dosageForm: String?
)
