package com.example.medreminder.repository

import android.content.Context
import com.example.medreminder.data.AppDatabase
import com.example.medreminder.data.DbMeta
import com.example.medreminder.data.Medication
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class MedicationRepository(private val context: Context) {
    private val db = AppDatabase.getDatabase(context)
    private val dao = db.medicationDao()
    private val metaDao = db.metaDao()
    private val remoteUrl = "https://huggingface.co/datasets/zxc0zxc0zxc/rupharm-9k/resolve/main/drugs_cleaned.csv"

    companion object {
        private const val KEY_LAST_UPDATE = "last_update_ts"
        private const val KEY_COUNT = "med_count"
        private const val REFRESH_DAYS = 30L
        /** Защита: если из сети пришло слишком мало строк, базу не затираем. */
        private const val MIN_VALID_ROWS = 1000
    }

    suspend fun search(query: String): List<Medication> = withContext(Dispatchers.IO) { dao.search(query) }
    suspend fun getMedication(name: String): Medication? = withContext(Dispatchers.IO) { dao.getByName(name) }
    suspend fun getCount(): Int = withContext(Dispatchers.IO) { dao.count() }

    suspend fun getLastUpdateDate(): String? = withContext(Dispatchers.IO) {
        val ts = metaDao.get(KEY_LAST_UPDATE)?.toLongOrNull() ?: return@withContext null
        SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(ts))
    }

    suspend fun needsRefresh(): Boolean = withContext(Dispatchers.IO) {
        val ts = metaDao.get(KEY_LAST_UPDATE)?.toLongOrNull() ?: return@withContext true
        TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - ts) >= REFRESH_DAYS
    }

    suspend fun loadDataFromLocalFile(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val input = context.resources.openRawResource(
                context.resources.getIdentifier("drugs_database", "raw", context.packageName)
            )
            val parsed = parseCsv(input)
            replaceAll(parsed)
            markUpdated()
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun updateDataFromNetwork(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val con = URL(remoteUrl).openConnection() as HttpURLConnection
            try {
                con.requestMethod = "GET"
                con.connectTimeout = 15000
                con.readTimeout = 60000
                if (con.responseCode != 200) {
                    return@withContext Result.failure(Exception("Server error: ${con.responseCode}"))
                }
                val incoming = parseCsv(con.inputStream)
                if (incoming.size < MIN_VALID_ROWS) {
                    return@withContext Result.failure(Exception("Слишком мало записей: ${incoming.size}"))
                }
                replaceAll(incoming)
                markUpdated()
                Result.success(Unit)
            } finally {
                con.disconnect()
            }
        } catch (e: Exception) { Result.failure(e) }
    }

    /** Очистка и вставка в одной транзакции: при сбое старые данные останутся. */
    private suspend fun replaceAll(items: List<Medication>) {
        db.withTransaction {
            dao.clear()
            dao.insertAll(items)
        }
    }

    private suspend fun markUpdated() {
        metaDao.put(DbMeta(KEY_LAST_UPDATE, System.currentTimeMillis().toString()))
        metaDao.put(DbMeta(KEY_COUNT, dao.count().toString()))
    }

    private fun parseCsv(input: java.io.InputStream): List<Medication> {
        val reader = BufferedReader(InputStreamReader(input, "UTF-8"))
        reader.readLine()
        val meds = mutableListOf<Medication>()
        var line: String?
        try {
            while (reader.readLine().also { line = it } != null) {
                val parts = splitCsvLine(line!!)
                val name = parts.getOrNull(0)?.trim()?.trim('"') ?: continue
                if (name.isBlank()) continue
                val indications = parts.getOrNull(1)?.trim()?.trim('"')
                meds.add(Medication(tradeName = name, indications = indications))
            }
        } finally { reader.close() }
        return meds
    }

    private fun splitCsvLine(line: String): List<String> {
        val res = mutableListOf<String>(); val cur = StringBuilder(); var q = false
        for (ch in line) when {
            ch == '"' -> q = !q
            ch == ',' && !q -> { res.add(cur.toString()); cur.clear() }
            else -> cur.append(ch)
        }
        res.add(cur.toString()); return res
    }
}