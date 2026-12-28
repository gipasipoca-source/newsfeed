package com.example.feed

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

/** Controlla periodicamente le fonti e notifica le notizie nuove e in evidenza. */
class NewsWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        val context = applicationContext
        if (!Notifier.isEnabled(context)) return Result.success()

        val seen = Notifier.seenLinks(context)
        val firstRun = seen.isEmpty()

        // Le prime notizie di ogni testata sono quelle in evidenza.
        val topStories = mutableListOf<NewsItem>()
        for (source in Sources.activeSources(context)) {
            try {
                topStories += FeedParser.fetchSource(source).take(TOP_PER_FEED)
            } catch (e: Exception) {
                // Un feed che non risponde non blocca gli altri.
            }
        }

        // Al primo controllo si registrano le notizie senza notificarle, per non inviarne troppe.
        if (!firstRun) {
            val fresh = unique.filter { it.link !in seen }
            fresh.take(MAX_PER_RUN).forEachIndexed { index, item ->
                Notifier.notify(context, item, NOTIFICATION_BASE_ID + index)
            }
        }

        // Dedup per URL e titolo: la stessa notizia da più fonti genera una sola notifica.
        val unique = FeedParser.dedupe(topStories)
        val updated = (seen.toList() + unique.map { it.link }).takeLast(MAX_SEEN).toSet()
        Notifier.saveSeen(context, updated)
        Notifier.saveLastCheck(context, System.currentTimeMillis())
        return Result.success()
    }

    companion object {
        private const val TOP_PER_FEED = 3
        private const val MAX_PER_RUN = 3
        private const val MAX_SEEN = 300
        private const val NOTIFICATION_BASE_ID = 1000
    }
}
