package com.example.feed

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Date dei feed RSS e Atom. Google News scrive spesso "GMT", altri feed un offset (+0100) o ISO 8601 (Atom).
 * La card mostra un tempo relativo nelle prime ore ("2 ore fa" / "2h ago"), poi la data in ora di Roma.
 * Se l'ora è 00:00 UTC (data senza ora) mostra solo la data.
 */
object Dates {

    private val ROME: TimeZone = TimeZone.getTimeZone("Europe/Rome")
    private val UTC: TimeZone = TimeZone.getTimeZone("UTC")
    private const val MINUTE_MS = 60_000L
    private const val HOUR_MS = 60 * MINUTE_MS
    private const val DAY_MS = 24 * HOUR_MS

    private val PATTERNS = listOf(
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "EEE, dd MMM yyyy HH:mm:ss Z",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX"
    )

    /** Istante in millisecondi, o null se la data non si legge. */
    fun parse(raw: String): Long? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        for (pattern in PATTERNS) {
            try {
                val format = SimpleDateFormat(pattern, Locale.ENGLISH).apply {
                    isLenient = false
                    timeZone = UTC
                }
                return format.parse(text)?.time
            } catch (e: Exception) {
                // Formato non adatto: si prova il successivo.
            }
        }
        return null
    }

    /** Testo della data sulla card: tempo relativo nelle prime 24 ore, poi data. Vuoto se la data non si legge. */
    fun label(context: Context, raw: String): String {
        val millis = parse(raw) ?: return ""
        val age = System.currentTimeMillis() - millis
        return when {
            age < MINUTE_MS -> Lang.text(context, R.string.relative_now)
            age < HOUR_MS -> Lang.text(context, R.string.relative_minutes, (age / MINUTE_MS).toInt())
            age < DAY_MS -> Lang.text(context, R.string.relative_hours, (age / HOUR_MS).toInt())
            else -> formatDate(context, millis)
        }
    }

    /** Data assoluta in ora di Roma, nella lingua dell'app. */
    fun formatDate(context: Context, millis: Long): String {
        val utc = Calendar.getInstance(UTC).apply { timeInMillis = millis }
        val dateOnly = utc.get(Calendar.HOUR_OF_DAY) == 0 &&
            utc.get(Calendar.MINUTE) == 0 &&
            utc.get(Calendar.SECOND) == 0
        val italian = Lang.effective(context) == Lang.IT
        val pattern = when {
            dateOnly && italian -> "dd MMM yyyy"
            dateOnly -> "MMM d, yyyy"
            italian -> "dd MMM · HH:mm"
            else -> "MMM d · HH:mm"
        }
        val locale = if (italian) Locale.ITALIAN else Locale.ENGLISH
        return SimpleDateFormat(pattern, locale).apply { timeZone = ROME }.format(Date(millis))
    }

    /** True se la data si legge ed è più vecchia di [days] giorni. Una data illeggibile non scarta la notizia. */
    fun isTooOld(raw: String, days: Int, now: Long = System.currentTimeMillis()): Boolean {
        val millis = parse(raw) ?: return false
        return now - millis > days * DAY_MS
    }

    /** True se la data si legge ed è recente (entro [days] giorni). */
    fun isRecent(raw: String, days: Int, now: Long = System.currentTimeMillis()): Boolean {
        val millis = parse(raw) ?: return false
        return now - millis <= days * DAY_MS
    }
}
