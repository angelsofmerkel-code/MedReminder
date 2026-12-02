package com.example.medreminder.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface MedicationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(medications: List<Medication>)

    @Query("SELECT * FROM medications WHERE tradeName LIKE '%' || :query || '%' OR inn LIKE '%' || :query || '%' LIMIT 50")
    suspend fun search(query: String): List<Medication>

    @Query("DELETE FROM medications")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM medications")
    suspend fun count(): Int

    @Transaction
    suspend fun replaceAll(medications: List<Medication>) {
        clearAll()
        insertAll(medications)
    }
}
