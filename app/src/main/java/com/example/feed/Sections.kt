package com.example.feed

import android.content.Context

/**
 * Sezioni mostrate nella barra in alto. "Tutti" è sempre presente.
 * L'utente può attivarle o disattivarle e riordinarle nella pagina "Sezioni e fonti".
 */
object Sections {

    /** Tutte le sezioni disponibili. Devono coincidere con i nomi usati in FeedParser.categoryOf. */
    val ALL = listOf("Attualità", "Cronaca", "Economia", "Tecnologia", "Sport", "Auto", "Gaming", "Cultura", "Cremona")

    private const val PREFS = "settings"
    private const val KEY_ENABLED = "sections"
    private const val KEY_ORDER = "section_order"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Ordine scelto dall'utente; le sezioni nuove finiscono in coda. */
    fun order(context: Context): List<String> {
        val saved = prefs(context).getString(KEY_ORDER, null)
            ?.split("|")
            ?.filter { it in ALL }
            .orEmpty()
        return saved + ALL.filter { it !in saved }
    }

    /** Sezioni attive, nell'ordine scelto dall'utente. Di default sono tutte attive. */
    fun enabled(context: Context): List<String> {
        val set = prefs(context).getStringSet(KEY_ENABLED, null)
        return order(context).filter { set == null || set.contains(it) }
    }

    fun isEnabled(context: Context, name: String): Boolean =
        prefs(context).getStringSet(KEY_ENABLED, null)?.contains(name) ?: true

    fun setEnabled(context: Context, name: String, on: Boolean) {
        val current = (prefs(context).getStringSet(KEY_ENABLED, null) ?: ALL.toSet()).toMutableSet()
        if (on) current.add(name) else current.remove(name)
        prefs(context).edit().putStringSet(KEY_ENABLED, current).apply()
    }

    /** Sposta una sezione di una posizione: delta -1 in su, +1 in giù. */
    fun move(context: Context, name: String, delta: Int) {
        val list = order(context).toMutableList()
        val from = list.indexOf(name)
        val to = from + delta
        if (from < 0 || to !in list.indices) return
        list[from] = list[to].also { list[to] = list[from] }
        prefs(context).edit().putString(KEY_ORDER, list.joinToString("|")).apply()
    }
}
