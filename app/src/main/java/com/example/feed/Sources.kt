package com.example.feed

import android.content.Context

/**
 * Fonti singole: nome leggibile e possibilità di attivarle o disattivarle.
 * Gli indirizzi e le sezioni arrivano da FeedParser.
 */
object Sources {

    private val names = mapOf(
        "https://www.ilpost.it/feed/" to "Il Post",
        "https://www.repubblica.it/rss/homepage/rss2.0.xml" to "Repubblica",
        "https://www.tuttoandroid.net/feed/" to "TuttoAndroid",
        "https://www.ilfattoquotidiano.it/feed/" to "Il Fatto Quotidiano",
        "https://www.liberoquotidiano.it/rss.xml" to "Libero",
        "https://www.corriere.it/dynamic-feed/rss/section/Politica.xml" to "Corriere · Politica",
        "https://www.corriere.it/dynamic-feed/rss/section/Economia.xml" to "Corriere · Economia",
        "https://www.corriere.it/dynamic-feed/rss/section/Sport.xml" to "Corriere · Sport",
        "https://www.lastampa.it/rss/copertina.xml" to "La Stampa",
        "https://www.corrieredellosport.it/rss" to "Corriere dello Sport",
        "https://www.rainews.it/rss/sport" to "RaiNews Sport",
        "https://multiplayer.it/feed/rss/articoli/" to "Multiplayer.it",
        "https://www.ign.com/rss/v2/articles/feed" to "IGN",
        "https://hdblog.it/feed" to "HDblog",
        "https://www.wired.it/feed/rss" to "Wired Italia",
        "https://smartworld.it/feed" to "SmartWorld",
        "https://www.ilsole24ore.com/rss/italia.xml" to "Il Sole 24 Ore",
        "https://tg24.sky.it/rss/tg24.xml" to "Sky TG24",
        "https://it.motor1.com/rss/news/all" to "Motor1",
        "https://www.quattroruote.it/rss" to "Quattroruote",
        "https://www.alvolante.it/feed" to "Al Volante",
        "https://www.insella.it/feed/" to "In Sella",
        "https://www.ansa.it/sito/ansait_rss.xml" to "ANSA",
        "https://www.fanpage.it/feed/" to "Fanpage",
        "https://news.google.com/rss?hl=it&gl=IT&ceid=IT:it" to "Google News",
        "https://www.androidworld.it/feed/" to "AndroidWorld",
        "https://tech.fanpage.it/feed/" to "Fanpage Tech",
        "https://www.gazzetta.it/rss/home.xml" to "Gazzetta dello Sport",
        "https://news.google.com/rss/search?q=moto+OR+motociclismo&hl=it&gl=IT&ceid=IT:it" to "Google News Moto",
        "https://www.everyeye.it/feed/feed_news_rss.asp" to "Everyeye",
        "https://cinema.everyeye.it/feed/feed_news_rss.asp" to "Everyeye Cinema",
        "https://serial.everyeye.it/feed/feed_news_rss.asp" to "Everyeye Serie TV",
        "https://www.rollingstone.it/feed/" to "Rolling Stone Italia",
        "https://news.google.com/rss/search?q=scienza+OR+spazio+OR+astronomia&hl=it&gl=IT&ceid=IT:it" to "Google News Scienza"
    )

    private const val PREFS = "settings"
    private const val KEY_DISABLED = "disabled_sources"

    /**
     * Nome della testata da mostrare: tolto il suffisso dopo " - " (es. "ANSA - Cronaca" → "ANSA")
     * e senza ripetizioni del tipo "ANSA ANSA".
     */
    fun displayName(raw: String): String {
        var base = raw.substringBefore(" - ").trim()
        // Domini al posto del nome: "www.repubblica.it" → "Repubblica".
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

    fun nameOf(url: String): String = names[url] ?: url

    fun isEnabled(context: Context, url: String): Boolean =
        !disabled(context).contains(url)

    fun setEnabled(context: Context, url: String, on: Boolean) {
        val current = disabled(context).toMutableSet()
        if (on) current.remove(url) else current.add(url)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_DISABLED, current)
            .apply()
    }

    /** Indirizzi delle fonti attive, da scaricare. */
    fun activeFeeds(context: Context): List<String> =
        FeedParser.feeds.filter { isEnabled(context, it) }

    private fun disabled(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_DISABLED, null) ?: emptySet()
}
