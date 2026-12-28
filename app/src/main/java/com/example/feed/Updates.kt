package com.example.feed

import android.Manifest
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Aggiornamenti dell'app: controllo leggero sulle release GitHub, notifica una volta per versione,
 * download dell'APK con DownloadManager e installazione confermata dall'utente.
 */
object Updates {

    const val CHANNEL_ID = "updates"
    const val WORK_NAME = "update_check"
    const val EXTRA_SHOW_UPDATE = "show_update"
    private const val NOTIFICATION_ID = 2001
    private const val CHECK_INTERVAL_MIN = 60L
    private const val CHECK_FLEX_MIN = 15L
    private const val STALE_MS = 60 * 60 * 1000L
    private const val TIMEOUT_MS = 5_000

    private const val PREFS = "updates"
    private const val KEY_AUTO = "auto"
    private const val KEY_LAST_CHECK = "last_check"
    private const val KEY_STATUS = "status"
    private const val KEY_LATEST = "latest"
    private const val KEY_APK_NAME = "apk_name"
    private const val KEY_APK_SIZE = "apk_size"
    private const val KEY_APK_URL = "apk_url"
    private const val KEY_NOTES = "notes"
    private const val KEY_NOTIFIED = "notified"
    private const val KEY_DOWNLOAD_ID = "download_id"

    const val STATUS_NEVER = "never"
    const val STATUS_UP_TO_DATE = "up_to_date"
    const val STATUS_AVAILABLE = "available"
    const val STATUS_ERROR = "error"

    private const val REPO_API = "https://api.github.com/repos/gipasipoca-source/newsfeed/releases/latest"

    /** Release trovata su GitHub, con il solo APK. */
    data class Release(
        val version: String,
        val apkName: String,
        val apkSize: Long,
        val apkUrl: String,
        val notes: String
    )

    sealed class CheckResult {
        object UpToDate : CheckResult()
        data class Available(val release: Release) : CheckResult()
        object Error : CheckResult()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun currentVersion(): String = BuildConfig.VERSION_NAME

    /** Ora dell'ultimo controllo degli aggiornamenti, o "mai" nella lingua effettiva. */
    fun lastCheckLabel(context: Context): String {
        val millis = prefs(context).getLong(KEY_LAST_CHECK, 0L)
        if (millis == 0L) return Lang.text(context, R.string.last_check_never)
        val locale = if (Lang.effective(context) == Lang.IT) java.util.Locale.ITALIAN else java.util.Locale.ENGLISH
        return java.text.SimpleDateFormat("dd MMM · HH:mm", locale).format(java.util.Date(millis))
    }

    fun isAutoEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_AUTO, true)

    /** Attiva o spegne il controllo automatico. Acceso = lavoro ogni 60 minuti con flex di 15. */
    fun setAutoEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO, on).apply()
        if (on) schedule(context) else cancelSchedule(context)
    }

    /** Programma (o riprogramma) il controllo periodico, solo con rete disponibile. */
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<UpdateWorker>(
            CHECK_INTERVAL_MIN, TimeUnit.MINUTES,
            CHECK_FLEX_MIN, TimeUnit.MINUTES
        )
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    /** All'avvio: se il controllo automatico è attivo e non è ancora programmato, lo programma senza azzerarlo. */
    fun ensureScheduled(context: Context) {
        if (!isAutoEnabled(context)) return
        val request = PeriodicWorkRequestBuilder<UpdateWorker>(
            CHECK_INTERVAL_MIN, TimeUnit.MINUTES,
            CHECK_FLEX_MIN, TimeUnit.MINUTES
        )
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancelSchedule(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    /** All'avvio: se l'ultimo controllo è più vecchio di un'ora, ne parte uno subito. */
    fun checkIfStale(context: Context) {
        if (!isAutoEnabled(context)) return
        val last = prefs(context).getLong(KEY_LAST_CHECK, 0L)
        if (System.currentTimeMillis() - last < STALE_MS) return
        val request = OneTimeWorkRequestBuilder<UpdateWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }

    /**
     * Controllo leggero sull'API di GitHub. Salva lo stato per la schermata Impostazioni.
     * Errori di rete, 403 e 404 diventano STATUS_ERROR senza crash.
     */
    fun check(context: Context): CheckResult {
        val release = try {
            fetchLatest()
        } catch (e: Exception) {
            null
        }
        val result = when {
            release == null -> CheckResult.Error
            isNewer(release.version, currentVersion()) -> CheckResult.Available(release)
            else -> CheckResult.UpToDate
        }
        val editor = prefs(context).edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis())
        when (result) {
            is CheckResult.Available -> editor
                .putString(KEY_STATUS, STATUS_AVAILABLE)
                .putString(KEY_LATEST, result.release.version)
                .putString(KEY_APK_NAME, result.release.apkName)
                .putLong(KEY_APK_SIZE, result.release.apkSize)
                .putString(KEY_APK_URL, result.release.apkUrl)
                .putString(KEY_NOTES, result.release.notes)
            is CheckResult.UpToDate -> editor.putString(KEY_STATUS, STATUS_UP_TO_DATE)
            is CheckResult.Error -> editor.putString(KEY_STATUS, STATUS_ERROR)
        }
        editor.apply()
        return result
    }

    private fun fetchLatest(): Release? {
        val connection = (URL(REPO_API).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("User-Agent", "FeedApp/${currentVersion()}")
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        try {
            // 403 e 404 lanciano un'eccezione: diventano errore di controllo.
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name").removePrefix("v").removePrefix("V")
            if (tag.isEmpty()) return null
            val assets = json.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val name = asset.optString("name")
                val url = asset.optString("browser_download_url")
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                // Solo il repository ufficiale: l'URL deve puntare a GitHub.
                if (!(url.startsWith("https://github.com/") || url.startsWith("https://objects.githubusercontent.com/"))) continue
                return Release(
                    version = tag,
                    apkName = name,
                    apkSize = asset.optLong("size"),
                    apkUrl = url,
                    notes = json.optString("body")
                )
            }
            return null
        } finally {
            connection.disconnect()
        }
    }

    /** True se la versione [candidate] è più recente di [current]. Confronto semantico, ignora la v iniziale. */
    fun isNewer(candidate: String, current: String): Boolean {
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun parts(version: String): List<Int> =
        version.removePrefix("v").split(".").map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

    /** Stato salvato per la schermata Impostazioni. */
    data class Status(val status: String, val lastCheck: Long, val latest: String, val apkSize: Long, val notes: String)

    fun status(context: Context): Status {
        val p = prefs(context)
        return Status(
            status = p.getString(KEY_STATUS, STATUS_NEVER) ?: STATUS_NEVER,
            lastCheck = p.getLong(KEY_LAST_CHECK, 0L),
            latest = p.getString(KEY_LATEST, "") ?: "",
            apkSize = p.getLong(KEY_APK_SIZE, 0L),
            notes = p.getString(KEY_NOTES, "") ?: ""
        )
    }

    /** Release disponibile salvata dall'ultimo controllo, se c'è. */
    fun savedAvailable(context: Context): Release? {
        val p = prefs(context)
        if (p.getString(KEY_STATUS, "") != STATUS_AVAILABLE) return null
        return Release(
            version = p.getString(KEY_LATEST, "") ?: "",
            apkName = p.getString(KEY_APK_NAME, "") ?: "",
            apkSize = p.getLong(KEY_APK_SIZE, 0L),
            apkUrl = p.getString(KEY_APK_URL, "") ?: "",
            notes = p.getString(KEY_NOTES, "") ?: ""
        )
    }

    /** Notifica di sistema una sola volta per versione. */
    fun notifyAvailable(context: Context, release: Release) {
        val localized = Lang.wrap(context)
        if (prefs(context).getString(KEY_NOTIFIED, "") == release.version) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(context)
        // Il tocco apre Impostazioni con la finestra di aggiornamento.
        val intent = Intent(context, SettingsActivity::class.java)
            .putExtra(EXTRA_SHOW_UPDATE, true)
        val pending = PendingIntent.getActivity(
            context, NOTIFICATION_ID, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_newspaper)
            .setContentTitle(localized.getString(R.string.update_notif_title, release.version))
            .setContentText(localized.getString(R.string.update_notif_text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        prefs(context).edit().putString(KEY_NOTIFIED, release.version).apply()
    }

    /** Canale dedicato "Aggiornamenti", con il nome nella lingua effettiva. */
    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                Lang.text(context, R.string.update_channel),
                NotificationManager.IMPORTANCE_DEFAULT
            )
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    /** Avvia il download con DownloadManager e la sua notifica di sistema. */
    fun download(context: Context, release: Release) {
        val manager = context.getSystemService(DownloadManager::class.java)
        val request = DownloadManager.Request(Uri.parse(release.apkUrl))
            .setTitle("Feed ${release.version}")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, release.apkName)
        val id = manager.enqueue(request)
        prefs(context).edit().putLong(KEY_DOWNLOAD_ID, id).apply()
        Toast.makeText(context, Lang.text(context, R.string.update_downloading), Toast.LENGTH_LONG).show()
    }

    /** Il download è completato: se è quello di Feed, apre l'installer. */
    fun onDownloadComplete(context: Context, id: Long) {
        val p = prefs(context)
        if (id != p.getLong(KEY_DOWNLOAD_ID, -1L)) return
        val name = p.getString(KEY_APK_NAME, "") ?: ""
        if (name.isEmpty()) return
        install(context, name)
    }

    /** Installa l'APK con l'installer di sistema, tramite FileProvider. L'utente conferma sempre. */
    fun install(context: Context, apkName: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(context, Lang.text(context, R.string.update_unknown_sources), Toast.LENGTH_LONG).show()
            val settings = Intent(
                android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settings)
            return
        }
        val file = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), apkName)
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()
}
