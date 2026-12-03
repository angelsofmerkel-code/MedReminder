package com.example.medreminder.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "medications")
data class Medication(
    @PrimaryKey val tradeName: String,
    val inn: String? = null,
    val dosageForm: String? = null,
    val indications: String? = null
)