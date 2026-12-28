package com.example.feed

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Gestisce le notifiche delle notizie importanti: attivazione, frequenza, pianificazione e invio. */
object Notifier {

    const val CHANNEL_ID = "news"
    const val WORK_NAME = "news_check"

    /** Frequenze selezionabili, in minuti. Il minimo consentito da Android è 15. */
    val INTERVALS = listOf(15, 30, 60, 120)
    const val DEFAULT_INTERVAL = 30

    private const val PREFS = "settings"
    private const val KEY_ENABLED = "notifications"
    private const val KEY_INTERVAL = "notification_interval"
    private fun keySeen(context: Context) = "seen_links_" + Lang.effective(context)
    private const val KEY_LAST_CHECK = "last_check"

    /** Id della notifica di prova, separato da quelli delle notizie. */
    const val TEST_NOTIFICATION_ID = 999

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    fun interval(context: Context): Int = prefs(context).getInt(KEY_INTERVAL, DEFAULT_INTERVAL)

    /** Salva la frequenza; se le notifiche sono attive, ripianifica subito il controllo. */
    fun setInterval(context: Context, minutes: Int) {
        prefs(context).edit().putInt(KEY_INTERVAL, minutes).apply()
        if (isEnabled(context)) schedule(context)
    }

    fun enable(context: Context) {
        prefs(context).edit().putBoolean(KEY_ENABLED, true).apply()
        ensureChannel(context)
        schedule(context)
    }

    fun disable(context: Context) {
        prefs(context).edit().putBoolean(KEY_ENABLED, false).apply()
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    private fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<NewsWorker>(interval(context).toLong(), TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                Lang.text(context, R.string.notif_channel),
                NotificationManager.IMPORTANCE_DEFAULT
            )
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    /** Notizie già notificate o registrate, separate per lingua: cambiare lingua non notifica il passato. */
    fun seenLinks(context: Context): Set<String> =
        prefs(context).getStringSet(keySeen(context), emptySet()) ?: emptySet()

    fun saveSeen(context: Context, links: Set<String>) {
        prefs(context).edit().putStringSet(keySeen(context), links).apply()
    }

    /** Salva l'ora dell'ultimo controllo periodico, in millisecondi. */
    fun saveLastCheck(context: Context, millis: Long) {
        prefs(context).edit().putLong(KEY_LAST_CHECK, millis).apply()
    }

    /** Ora dell'ultimo controllo in formato leggibile, oppure "mai". */
    fun lastCheckLabel(context: Context): String {
        val millis = prefs(context).getLong(KEY_LAST_CHECK, 0L)
        if (millis == 0L) return Lang.text(context, R.string.last_check_never)
        val locale = if (Lang.effective(context) == Lang.IT) Locale.ITALIAN else Locale.ENGLISH
        return SimpleDateFormat("dd MMM · HH:mm", locale).format(Date(millis))
    }

    /** Invia una notifica di prova. Ritorna false se Android blocca le notifiche di Feed. */
    fun sendTest(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        ensureChannel(context)
        notify(
            context,
            NewsItem(
                title = Lang.text(context, R.string.notif_test_title),
                link = "https://github.com/gipasipoca-source/newsfeed",
                source = Lang.text(context, R.string.notif_test_source),
                imageUrl = "",
                published = "",
                category = ""
            ),
            TEST_NOTIFICATION_ID
        )
        return true
    }

    @SuppressLint("MissingPermission")
    fun notify(context: Context, item: NewsItem, id: Int) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return

        // La notifica apre l'articolo direttamente nell'app.
        val intent = Intent(context, ArticleActivity::class.java)
            .putExtra(ArticleActivity.EXTRA_URL, item.link)
            .putExtra(ArticleActivity.EXTRA_TITLE, item.source)
            .putExtra(ArticleActivity.EXTRA_HEADLINE, item.title)
            .putExtra(ArticleActivity.EXTRA_SUMMARY, item.summary)
        val pending = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_newspaper)
            .setContentTitle(item.source.ifEmpty { Lang.text(context, R.string.notif_default_title) })
            .setContentText(item.title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.title))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        manager.notify(id, notification)
    }
}
