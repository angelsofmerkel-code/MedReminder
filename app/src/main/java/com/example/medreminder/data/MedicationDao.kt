package com.example.medreminder.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface MedicationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(medications: List<Medication>)

    @Query("DELETE FROM medications")
    suspend fun clear()

    @Query("SELECT * FROM medications")
    suspend fun getAll(): List<Medication>

    @Query("SELECT * FROM medications WHERE tradeName LIKE '%' || :query || '%' COLLATE NOCASE LIMIT 30")
    suspend fun search(query: String): List<Medication>

    @Query("SELECT * FROM medications WHERE tradeName = :name LIMIT 1")
    suspend fun getByName(name: String): Medication?

    @Query("SELECT COUNT(*) FROM medications")
    suspend fun count(): Int

    suspend fun replaceAll(medications: List<Medication>) { clear(); insertAll(medications) }
}