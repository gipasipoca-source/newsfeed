package com.example.feed

import android.content.Context
import android.content.SharedPreferences

/**
 * Sezioni mostrate nella barra in alto. "Tutti" è sempre presente.
 * L'utente può attivarle o disattivarle e riordinarle nella pagina "Sezioni e fonti".
 */
object Sections {

    /** Tutte le sezioni disponibili. Sono nomi interni in italiano: l'etichetta è localizzata da [labelOf]. */
    val ALL = listOf("Attualità", "Cronaca", "Economia", "Tecnologia", "Sport", "Auto", "Gaming", "Cultura", Local.KEY)

    private const val PREFS = "settings"
    private const val KEY_ENABLED = "sections"
    private const val KEY_ORDER = "section_order"
    private const val KEY_MIGRATED = "locale_migrated"
    private const val OLD_LOCAL = "Cremona"

    /**
     * Apre le preferenze e, una sola volta, converte la vecchia sezione "Cremona" in "locale",
     * mantenendo ordine e stato attivo/disattivo.
     */
    private fun prefs(context: Context): SharedPreferences {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!p.getBoolean(KEY_MIGRATED, false)) {
            val editor = p.edit()
            p.getString(KEY_ORDER, null)?.let {
                editor.putString(KEY_ORDER, it.replace(OLD_LOCAL, Local.KEY))
            }
            p.getStringSet(KEY_ENABLED, null)?.let { set ->
                editor.putStringSet(KEY_ENABLED, set.map { if (it == OLD_LOCAL) Local.KEY else it }.toSet())
            }
            editor.putBoolean(KEY_MIGRATED, true).apply()
        }
        return p
    }

    /** Testo di una sezione nella barra e nella pagina "Sezioni e fonti". */
    fun labelOf(context: Context, name: String): String {
        if (name == Local.KEY) return Local.label(context)
        val id = when (name) {
            "Attualità" -> R.string.cat_top
            "Cronaca" -> R.string.cat_crime
            "Economia" -> R.string.cat_business
            "Tecnologia" -> R.string.cat_tech
            "Sport" -> R.string.cat_sport
            "Auto" -> R.string.cat_auto
            "Gaming" -> R.string.cat_gaming
            "Cultura" -> R.string.cat_culture
            else -> null
        }
        return id?.let { Lang.text(context, it) } ?: name
    }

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
