package com.example.feed

import android.content.Context
import java.net.URLEncoder

/**
 * Sezione locale. La chiave interna è fissa ("locale"); l'etichetta mostra la città.
 * La città è quella scritta a mano nelle Impostazioni, altrimenti quella rilevata dalla posizione.
 * L'ultima città e provincia rilevate sono salvate, così la sezione funziona anche senza posizione.
 */
object Local {

    /** Chiave stabile della sezione: non cambia mai, anche se cambia la città. */
    const val KEY = "locale"

    /** Se per la città restano meno di così tante notizie recenti, la ricerca si allarga alla provincia. */
    const val MIN_RECENT = 5

    /** Notizie locali più vecchie di così non vengono mostrate. */
    const val MAX_AGE_DAYS = 45

    private const val PREFS = "local"
    private const val KEY_OVERRIDE = "city_override"
    private const val KEY_CITY = "city"
    private const val KEY_PROVINCE = "province"
    private const val KEY_LAT = "lat"
    private const val KEY_LON = "lon"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Città scritta a mano nelle Impostazioni. Vuota = automatica. */
    fun override(context: Context): String = prefs(context).getString(KEY_OVERRIDE, "").orEmpty().trim()

    fun setOverride(context: Context, city: String) {
        prefs(context).edit().putString(KEY_OVERRIDE, city.trim()).apply()
    }

    /** Città in uso: quella scritta a mano, altrimenti l'ultima rilevata. Null se non è nota. */
    fun currentCity(context: Context): String? =
        override(context).ifEmpty { null } ?: prefs(context).getString(KEY_CITY, null)

    /** Provincia dell'ultima rilevazione automatica. */
    fun province(context: Context): String? =
        if (override(context).isNotEmpty()) null else prefs(context).getString(KEY_PROVINCE, null)

    /** Ultime coordinate note, usate per il meteo quando la posizione non è disponibile. */
    fun lastLatitude(context: Context): Double? =
        if (prefs(context).contains(KEY_LAT)) prefs(context).getFloat(KEY_LAT, 0f).toDouble() else null

    fun lastLongitude(context: Context): Double? =
        if (prefs(context).contains(KEY_LON)) prefs(context).getFloat(KEY_LON, 0f).toDouble() else null

    /** Salva l'ultima posizione e, se nota, città e provincia. Un valore nullo non cancella quello precedente. */
    fun saveLocation(context: Context, lat: Double, lon: Double, city: String?, province: String?) {
        val editor = prefs(context).edit()
            .putFloat(KEY_LAT, lat.toFloat())
            .putFloat(KEY_LON, lon.toFloat())
        if (!city.isNullOrBlank()) {
            editor.putString(KEY_CITY, city)
            if (province.isNullOrBlank()) editor.remove(KEY_PROVINCE) else editor.putString(KEY_PROVINCE, province)
        }
        editor.apply()
    }

    /** Etichetta della sezione: la città, oppure "Vicino a te" / "Near you" se non è nota. */
    fun label(context: Context): String =
        currentCity(context) ?: Lang.text(context, R.string.local_unknown)

    /**
     * Feed Google News di una ricerca nella lingua effettiva, con la query codificata.
     * In inglese si cercano solo fonti in inglese.
     */
    fun feedUrl(context: Context, query: String): String {
        val encoded = URLEncoder.encode(query, "UTF-8")
        return if (Lang.effective(context) == Lang.EN) {
            "https://news.google.com/rss/search?q=$encoded&hl=en-US&gl=US&ceid=US:en"
        } else {
            "https://news.google.com/rss/search?q=$encoded&hl=it&gl=IT&ceid=IT:it"
        }
    }
}
