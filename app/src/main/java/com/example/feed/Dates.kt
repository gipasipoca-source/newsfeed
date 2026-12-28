package com.example.feed

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Date dei feed RSS. Google News scrive spesso "GMT", altri feed un offset numerico (+0100):
 * entrambi vanno letti. La card mostra l'ora di Roma; se l'ora è 00:00 UTC (data senza ora)
 * mostra solo la data, per non far credere a orari finti uguali per tutte le notizie.
 */
object Dates {

    private val ROME: TimeZone = TimeZone.getTimeZone("Europe/Rome")
    private val UTC: TimeZone = TimeZone.getTimeZone("UTC")
    private const val DAY_MS = 24L * 60 * 60 * 1000
    private val PATTERNS = listOf("EEE, dd MMM yyyy HH:mm:ss zzz", "EEE, dd MMM yyyy HH:mm:ss Z")

    /** Istante in millisecondi, o null se la data non si legge. */
    fun parse(raw: String): Long? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        for (pattern in PATTERNS) {
            try {
                val format = SimpleDateFormat(pattern, Locale.ENGLISH).apply { isLenient = false }
                return format.parse(text)?.time
            } catch (e: Exception) {
                // Formato non adatto: si prova il successivo.
            }
        }
        return null
    }

    /** Testo della data sulla card, in ora di Roma. Vuoto se la data non si legge. */
    fun label(raw: String): String {
        val millis = parse(raw) ?: return ""
        val utc = Calendar.getInstance(UTC).apply { timeInMillis = millis }
        val dateOnly = utc.get(Calendar.HOUR_OF_DAY) == 0 &&
            utc.get(Calendar.MINUTE) == 0 &&
            utc.get(Calendar.SECOND) == 0
        val pattern = if (dateOnly) "dd MMM yyyy" else "dd MMM · HH:mm"
        return SimpleDateFormat(pattern, Locale.ITALIAN).apply { timeZone = ROME }.format(Date(millis))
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
