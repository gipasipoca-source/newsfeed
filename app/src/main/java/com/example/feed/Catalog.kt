package com.example.feed

/**
 * Catalogo delle fonti per lingua. Gli ID sono prefissati con la lingua (it_ / en_)
 * e le scelte attiva/disattiva si salvano separatamente per lingua.
 * La categoria è sempre il nome italiano interno: la barra la mostra nella lingua scelta.
 */
data class Source(val id: String, val url: String, val name: String, val category: String)

object Catalog {

    private fun src(lang: String, name: String, url: String, category: String) =
        Source(id = lang + "_" + slug(name), url = url, name = name, category = category)

    private fun slug(name: String): String =
        name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

    val italian: List<Source> = listOf(
        src("it", "Il Post", "https://www.ilpost.it/feed/", "Attualità"),
        src("it", "Repubblica", "https://www.repubblica.it/rss/homepage/rss2.0.xml", "Cronaca"),
        src("it", "TuttoAndroid", "https://www.tuttoandroid.net/feed/", "Tecnologia"),
        src("it", "Il Fatto Quotidiano", "https://www.ilfattoquotidiano.it/feed/", "Cronaca"),
        src("it", "Libero", "https://www.liberoquotidiano.it/rss.xml", "Attualità"),
        src("it", "Corriere · Politica", "https://www.corriere.it/dynamic-feed/rss/section/Politica.xml", "Attualità"),
        src("it", "Corriere · Economia", "https://www.corriere.it/dynamic-feed/rss/section/Economia.xml", "Economia"),
        src("it", "Corriere · Sport", "https://www.corriere.it/dynamic-feed/rss/section/Sport.xml", "Sport"),
        src("it", "La Stampa", "https://www.lastampa.it/rss/copertina.xml", "Attualità"),
        src("it", "Corriere dello Sport", "https://www.corrieredellosport.it/rss", "Sport"),
        src("it", "RaiNews Sport", "https://www.rainews.it/rss/sport", "Sport"),
        src("it", "Coming Soon", "https://www.comingsoon.it/feedrss/", "Cultura"),
        src("it", "Multiplayer.it", "https://multiplayer.it/feed/rss/articoli/", "Gaming"),
        src("it", "IGN", "https://www.ign.com/rss/v2/articles/feed", "Gaming"),
        src("it", "HDblog", "https://hdblog.it/feed", "Tecnologia"),
        src("it", "Wired Italia", "https://www.wired.it/feed/rss", "Tecnologia"),
        src("it", "SmartWorld", "https://smartworld.it/feed", "Tecnologia"),
        src("it", "Il Sole 24 Ore", "https://www.ilsole24ore.com/rss/italia.xml", "Economia"),
        src("it", "Sky TG24", "https://tg24.sky.it/rss/tg24.xml", "Attualità"),
        src("it", "Motor1", "https://it.motor1.com/rss/news/all", "Auto"),
        src("it", "Quattroruote", "https://www.quattroruote.it/rss", "Auto"),
        src("it", "Al Volante", "https://www.alvolante.it/feed", "Auto"),
        src("it", "In Sella", "https://www.insella.it/feed/", "Auto"),
        src("it", "ANSA", "https://www.ansa.it/sito/ansait_rss.xml", "Attualità"),
        src("it", "Fanpage", "https://www.fanpage.it/feed/", "Attualità"),
        src("it", "Google News", "https://news.google.com/rss?hl=it&gl=IT&ceid=IT:it", "Attualità"),
        src("it", "AndroidWorld", "https://www.androidworld.it/feed/", "Tecnologia"),
        src("it", "Fanpage Tech", "https://tech.fanpage.it/feed/", "Tecnologia"),
        src("it", "Gazzetta dello Sport", "https://www.gazzetta.it/rss/home.xml", "Sport"),
        src("it", "Google News Moto", "https://news.google.com/rss/search?q=moto+OR+motociclismo&hl=it&gl=IT&ceid=IT:it", "Auto"),
        src("it", "Everyeye", "https://www.everyeye.it/feed/feed_news_rss.asp", "Gaming"),
        src("it", "Everyeye Cinema", "https://cinema.everyeye.it/feed/feed_news_rss.asp", "Cultura"),
        src("it", "Everyeye Serie TV", "https://serial.everyeye.it/feed/feed_news_rss.asp", "Cultura"),
        src("it", "Rolling Stone Italia", "https://www.rollingstone.it/feed/", "Cultura"),
        src("it", "Google News Scienza", "https://news.google.com/rss/search?q=scienza+OR+spazio+OR+astronomia&hl=it&gl=IT&ceid=IT:it", "Cultura")
    )

    /** Fonti inglesi: solo inglesi, mai articoli italiani nel feed inglese. */
    val english: List<Source> = listOf(
        src("en", "Google News", "https://news.google.com/rss?hl=en-US&gl=US&ceid=US:en", "Attualità"),
        src("en", "BBC News", "https://feeds.bbci.co.uk/news/rss.xml", "Attualità"),
        src("en", "The Guardian International", "https://www.theguardian.com/international/rss", "Attualità"),
        src("en", "NPR News", "https://feeds.npr.org/1001/rss.xml", "Attualità"),
        src("en", "Al Jazeera English", "https://www.aljazeera.com/xml/rss/all.xml", "Attualità"),
        src("en", "BBC Technology", "https://feeds.bbci.co.uk/news/technology/rss.xml", "Tecnologia"),
        src("en", "The Verge", "https://www.theverge.com/rss/index.xml", "Tecnologia"),
        src("en", "Ars Technica", "https://feeds.arstechnica.com/arstechnica/index", "Tecnologia"),
        src("en", "TechCrunch", "https://techcrunch.com/feed/", "Tecnologia"),
        src("en", "Wired", "https://www.wired.com/feed/rss", "Tecnologia"),
        src("en", "BBC Sport", "https://feeds.bbci.co.uk/sport/rss.xml", "Sport"),
        src("en", "The Guardian Sport", "https://www.theguardian.com/sport/rss", "Sport"),
        src("en", "ESPN", "https://www.espn.com/espn/rss/news", "Sport"),
        src("en", "Sky Sports", "https://www.skysports.com/rss/12040", "Sport"),
        src("en", "Autocar", "https://www.autocar.co.uk/rss", "Auto"),
        src("en", "Motor1", "https://www.motor1.com/rss/news/all/", "Auto"),
        src("en", "RideApart", "https://www.rideapart.com/rss/articles/all", "Auto"),
        src("en", "IGN", "https://www.ign.com/rss/articles/feed", "Gaming"),
        src("en", "Eurogamer", "https://www.eurogamer.net/feed", "Gaming"),
        src("en", "PC Gamer", "https://www.pcgamer.com/feeds.xml", "Gaming"),
        src("en", "Polygon", "https://www.polygon.com/rss/index.xml", "Gaming"),
        src("en", "BBC Entertainment & Arts", "https://feeds.bbci.co.uk/news/entertainment_and_arts/rss.xml", "Cultura"),
        src("en", "The Guardian Culture", "https://www.theguardian.com/culture/rss", "Cultura"),
        src("en", "NPR Arts & Life", "https://feeds.npr.org/1008/rss.xml", "Cultura")
    )

    fun forLanguage(lang: String): List<Source> = if (lang == Lang.EN) english else italian
}
