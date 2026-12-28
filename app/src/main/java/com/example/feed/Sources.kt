package com.example.feed

import android.content.Context

/**
 * Fonti singole: attivazione separata per lingua, catalogo della lingua effettiva.
 * I nomi delle testate restano invariati in tutte le lingue.
 */
object Sources {

    private const val PREFS = "settings"
    private const val KEY_OLD_DISABLED = "disabled_sources"

    private fun key(lang: String) = "disabled_sources_$lang"

    /**
     * Nome della testata da mostrare: tolto il suffisso dopo " - " (es. "ANSA - Cronaca" → "ANSA"),
     * senza domini ("repubblica.it" → "Repubblica") e senza ripetizioni tipo "ANSA ANSA".
     */
    fun displayName(raw: String): String {
        var base = raw.substringBefore(" - ").trim()
        val domain = Regex("^(?:www\\.)?([a-z0-9-]+)\\.(?:it|com|net|org|eu|tv)$", RegexOption.IGNORE_CASE)
        domain.find(base)?.let { m ->
            base = m.groupValues[1].replaceFirstChar { it.uppercaseChar() }
        }
        val n = base.length
        if (n % 2 == 1 && n >= 3) {
            val k = (n - 1) / 2
            if (base.substring(0, k) == base.substring(k + 1)) return base.substring(0, k).trim()
        } else if (n % 2 == 0 && n >= 2) {
            val h = n / 2
            if (base.substring(0, h) == base.substring(h)) return base.substring(0, h).trim()
        }
        return base
    }

    /** Fonti della lingua effettiva. */
    fun catalog(context: Context): List<Source> = Catalog.forLanguage(Lang.effective(context))

    fun isEnabled(context: Context, id: String): Boolean = !disabled(context).contains(id)

    fun setEnabled(context: Context, id: String, on: Boolean) {
        val current = disabled(context).toMutableSet()
        if (on) current.remove(id) else current.add(id)
        prefs(context).edit().putStringSet(key(Lang.effective(context)), current).apply()
    }

    /** Fonti attive della lingua effettiva. */
    fun activeSources(context: Context): List<Source> = catalog(context).filter { isEnabled(context, it.id) }

    /** Indirizzi delle fonti attive, da scaricare. */
    fun activeFeeds(context: Context): List<String> = activeSources(context).map { it.url }

    private fun disabled(context: Context): Set<String> {
        migrateOld(context)
        return prefs(context).getStringSet(key(Lang.effective(context)), null) ?: emptySet()
    }

    /** Vecchie scelte salvate per URL: diventano le scelte italiane con ID it_. */
    private fun migrateOld(context: Context) {
        val prefs = prefs(context)
        val old = prefs.getStringSet(KEY_OLD_DISABLED, null) ?: return
        val ids = old.mapNotNull { url -> Catalog.italian.firstOrNull { it.url == url }?.id }.toSet()
        prefs.edit()
            .putStringSet(key(Lang.IT), ids)
            .remove(KEY_OLD_DISABLED)
            .apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
