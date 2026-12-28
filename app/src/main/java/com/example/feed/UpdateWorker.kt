package com.example.feed

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

/** Controllo leggero degli aggiornamenti, anche ad app chiusa. Non scarica l'APK. */
class UpdateWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        val context = applicationContext
        if (!Updates.isAutoEnabled(context)) return Result.success()
        val result = Updates.check(context)
        if (result is Updates.CheckResult.Available) {
            Updates.notifyAvailable(context, result.release)
        }
        return Result.success()
    }
}
