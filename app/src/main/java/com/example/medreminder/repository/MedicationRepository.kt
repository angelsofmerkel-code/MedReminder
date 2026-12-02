package com.example.medreminder.repository

import android.content.Context
import com.example.medreminder.data.AppDatabase
import com.example.medreminder.data.Medication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

class MedicationRepository(private val context: Context) {
    private val db = AppDatabase.getDatabase(context)
    private val dao = db.medicationDao()
    private val remoteUrl = "https://huggingface.co/datasets/zxc0zxc0zxc/rupharm-9k/resolve/main/drugs_cleaned.csv"

    suspend fun search(query: String): List<Medication> = withContext(Dispatchers.IO) { dao.search(query) }

    suspend fun loadDataFromLocalFile(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val inputStream = context.resources.openRawResource(context.resources.getIdentifier("drugs_database", "raw", context.packageName))
            parseAndSaveCsv(inputStream)
        } catch (e: Exception) { e.printStackTrace(); Result.failure(e) }
    }

    suspend fun updateDataFromNetwork(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val connection = URL(remoteUrl).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            if (connection.responseCode == 200) parseAndSaveCsv(connection.inputStream)
            else Result.failure(Exception("Server error: ${connection.responseCode}"))
        } catch (e: Exception) { e.printStackTrace(); Result.failure(e) }
    }

    private suspend fun parseAndSaveCsv(inputStream: java.io.InputStream): Result<Unit> {
        val reader = BufferedReader(InputStreamReader(inputStream, "UTF-8"))
        reader.readLine()
        val medications = mutableListOf<Medication>()
        var line: String?
        try {
            while (reader.readLine().also { line = it } != null) {
                val parts = line!!.replace(";", ",").split(",")
                if (parts.size >= 1) {
                    val tradeName = parts.getOrNull(0)?.trim()?.trim('"') ?: continue
                    val inn = parts.getOrNull(1)?.trim()?.trim('"')
                    val dosageForm = parts.getOrNull(2)?.trim()?.trim('"')
                    if (tradeName.isNotBlank()) medications.add(Medication(tradeName = tradeName, inn = inn, dosageForm = dosageForm))
                }
            }
        } finally {
            reader.close()
        }
        return if (medications.isNotEmpty()) { 
            dao.replaceAll(medications)
            Result.success(Unit) 
        } else { 
            Result.failure(Exception("Empty file")) 
        }
    }

    suspend fun getCount(): Int = withContext(Dispatchers.IO) { dao.count() }
}

