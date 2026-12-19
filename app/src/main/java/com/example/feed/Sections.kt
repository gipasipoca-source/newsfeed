package com.example.feed

import android.content.Context

/**
 * Sezioni mostrate nella barra in alto. "Tutti" è sempre presente;
 * le altre si possono attivare o disattivare nelle Impostazioni.
 */
object Sections {

    /** Tutte le sezioni disponibili, nell'ordine della barra. Devono coincidere con FeedParser.categoryOf. */
    val ALL = listOf("Attualità", "Cronaca", "Economia", "Tecnologia", "Sport", "Auto", "Gaming", "Cremona")

    private const val PREFS = "settings"
    private const val KEY = "sections"

    /** Sezioni attive, nell'ordine della barra. Di default sono tutte attive. */
    fun enabled(context: Context): List<String> {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY, null) ?: return ALL
        return ALL.filter { saved.contains(it) }
    }

    fun setEnabled(context: Context, name: String, on: Boolean) {
        val current = enabled(context).toMutableSet()
        if (on) current.add(name) else current.remove(name)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY, current)
            .apply()
    }
}
