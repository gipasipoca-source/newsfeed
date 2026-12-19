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
        "https://www.cremonaoggi.it/feed/" to "CremonaOggi",
        "https://www.laprovinciacr.it/feed/" to "La Provincia di Cremona"
    )

    private const val PREFS = "settings"
    private const val KEY_DISABLED = "disabled_sources"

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
