package com.example.feed

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Personalizzazione locale (nessun dato esce dal telefono):
 * preferiti (+3), notizie aperte (+1), "non mi interessa" (-5), fonti nascoste escluse.
 * In "Tutti" le notizie vengono anche mescolate tra testate e categorie.
 */
object Personal {

    private const val PREFS = "personal"
    private const val KEY_FAV = "favorites"
    private const val KEY_DISLIKE = "dislikes"
    private const val KEY_OPENED = "opened"
    private const val KEY_HIDDEN_SOURCES = "hidden_sources"
    private const val MAX_OPENED = 500

    /** Finestra per il mescolamento: massimo tre notizie della stessa categoria in queste ultime sei. */
    private const val MIX_WINDOW = 6
    private const val MAX_SAME_CATEGORY = 3

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun load(context: Context, key: String): Set<String> =
        prefs(context).getStringSet(key, emptySet())?.toSet() ?: emptySet()

    private fun save(context: Context, key: String, value: Set<String>) {
        prefs(context).edit().putStringSet(key, value).apply()
    }

    /** Varie testate Corriere (Politica, Economia, Sport) contano come una sola. */
    fun sourceKey(source: String): String = if (source.startsWith("Corriere")) "Corriere" else source

    fun isFavorite(context: Context, item: NewsItem): Boolean = load(context, KEY_FAV).contains(item.link)

    /** Attiva o disattiva il preferito. Ritorna il nuovo stato. */
    fun toggleFavorite(context: Context, item: NewsItem): Boolean {
        val favorites = load(context, KEY_FAV).toMutableSet()
        val nowFavorite = if (favorites.contains(item.link)) {
            favorites.remove(item.link)
            false
        } else {
            favorites.add(item.link)
            true
        }
        save(context, KEY_FAV, favorites)
        return nowFavorite
    }

    fun recordOpen(context: Context, item: NewsItem) {
        val opened = (load(context, KEY_OPENED) + item.link).take(MAX_OPENED).toSet()
        save(context, KEY_OPENED, opened)
    }

    fun notInterested(context: Context, item: NewsItem) {
        save(context, KEY_DISLIKE, load(context, KEY_DISLIKE) + item.link)
    }

    fun hideSource(context: Context, source: String) {
        save(context, KEY_HIDDEN_SOURCES, load(context, KEY_HIDDEN_SOURCES) + source)
    }

    /**
     * Ordina e filtra le notizie. Con [mixed] = true (sezione "Tutti") le mescola
     * tra testate e categorie e rimuove i duplicati per titolo simile.
     */
    fun arrange(context: Context, items: List<NewsItem>, mixed: Boolean): List<NewsItem> {
        val hidden = load(context, KEY_HIDDEN_SOURCES)
        val favorites = load(context, KEY_FAV)
        val dislikes = load(context, KEY_DISLIKE)
        val opened = load(context, KEY_OPENED)
        val now = System.currentTimeMillis()

        val visible = items.filter { it.source !in hidden && it.link !in dislikes }
        val scored = visible
            .map { it to score(it, favorites, opened, now) }
            .sortedByDescending { it.second }

        // Dal più punteggiato al meno: così, tra due duplicati, resta quello migliore.
        val unique = mutableListOf<Pair<NewsItem, Double>>()
        val tokenSets = mutableListOf<Set<String>>()
        for (pair in scored) {
            val tokens = tokensOf(pair.first.title)
            if (tokenSets.any { similar(it, tokens) }) continue
            unique += pair
            tokenSets += tokens
        }

        return if (mixed) mix(unique) else unique.map { it.first }
    }

    private fun score(item: NewsItem, favorites: Set<String>, opened: Set<String>, now: Long): Double {
        var s = 0.0
        if (favorites.contains(item.link)) s += 3
        if (opened.contains(item.link)) s += 1
        s += 2.0 * freshness(item.published, now)
        if (item.imageUrl.isNotEmpty()) s += 0.5
        if (item.category == "Attualità") s += 0.5
        return s
    }

    /** 1 per notizie di oggi, 0 dopo 36 ore o se la data non si legge. */
    private fun freshness(published: String, now: Long): Double {
        val millis = parseDate(published) ?: return 0.0
        val ageHours = (now - millis) / 3_600_000.0
        return (1.0 - ageHours / 36.0).coerceIn(0.0, 1.0)
    }

    private fun parseDate(raw: String): Long? = try {
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.ENGLISH).parse(raw)?.time
    } catch (e: Exception) {
        null
    }

    private fun tokensOf(title: String): Set<String> =
        title.lowercase(Locale.ITALIAN)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length > 2 }
            .toSet()

    /** Titoli simili: uguali come parole, o con la maggior parte delle parole in comune. */
    private fun similar(a: Set<String>, b: Set<String>): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        val common = a.intersect(b).size
        val union = a.union(b).size
        return common.toDouble() / union >= 0.6
    }

    /** Sceglie la notizia successiva rispettando: niente due dalla stessa testata di fila e max tre della stessa categoria. */
    private fun mix(ranked: List<Pair<NewsItem, Double>>): List<NewsItem> {
        val remaining = ranked.toMutableList()
        val picked = mutableListOf<NewsItem>()
        while (remaining.isNotEmpty()) {
            val pick = remaining.firstOrNull { fits(it.first, picked) } ?: remaining.first()
            picked += pick.first
            remaining.remove(pick)
        }
        return picked
    }

    private fun fits(item: NewsItem, picked: List<NewsItem>): Boolean {
        val source = sourceKey(item.source)
        val lastTwo = picked.takeLast(2)
        if (lastTwo.size == 2 && lastTwo.all { sourceKey(it.source) == source }) return false
        val window = picked.takeLast(MIX_WINDOW)
        return window.count { it.category == item.category } < MAX_SAME_CATEGORY
    }
}
