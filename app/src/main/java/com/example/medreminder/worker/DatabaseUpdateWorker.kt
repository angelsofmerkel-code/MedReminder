package com.example.medreminder.worker
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.medreminder.repository.MedicationRepository
class DatabaseUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repository = MedicationRepository(applicationContext)
        return if (repository.updateDataFromNetwork().isSuccess) Result.success() else Result.retry()
    }
}
