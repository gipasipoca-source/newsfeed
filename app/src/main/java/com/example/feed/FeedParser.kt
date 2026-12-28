package com.example.feed

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL

data class NewsItem(
    val title: String,
    val link: String,
    val source: String,
    val imageUrl: String,
    val published: String,
    val category: String = ""
)

/** Legge i feed RSS/Atom e restituisce le notizie. Usato dall'app e dalle notifiche. */
object FeedParser {

    // Fonti RSS. Aggiungi o rimuovi righe qui.
    val feeds = listOf(
        "https://www.ilpost.it/feed/",
        "https://www.repubblica.it/rss/homepage/rss2.0.xml",
        "https://www.tuttoandroid.net/feed/",
        "https://www.ilfattoquotidiano.it/feed/",
        "https://www.liberoquotidiano.it/rss.xml",
        "https://www.corriere.it/dynamic-feed/rss/section/Politica.xml",
        "https://www.corriere.it/dynamic-feed/rss/section/Economia.xml",
        "https://www.corriere.it/dynamic-feed/rss/section/Sport.xml",
        "https://www.lastampa.it/rss/copertina.xml",
        "https://www.corrieredellosport.it/rss",
        "https://www.rainews.it/rss/sport",
        "https://multiplayer.it/feed/rss/articoli/",
        "https://www.ign.com/rss/v2/articles/feed",
        "https://hdblog.it/feed",
        "https://www.wired.it/feed/rss",
        "https://smartworld.it/feed",
        "https://www.ilsole24ore.com/rss/italia.xml",
        "https://tg24.sky.it/rss/tg24.xml",
        "https://it.motor1.com/rss/news/all",
        "https://www.quattroruote.it/rss",
        "https://www.alvolante.it/feed",
        "https://www.insella.it/feed/",
        "https://www.ansa.it/sito/ansait_rss.xml",
        "https://www.fanpage.it/feed/",
        "https://news.google.com/rss?hl=it&gl=IT&ceid=IT:it",
        "https://www.androidworld.it/feed/",
        "https://tech.fanpage.it/feed/",
        "https://www.gazzetta.it/rss/home.xml",
        "https://news.google.com/rss/search?q=moto+OR+motociclismo&hl=it&gl=IT&ceid=IT:it",
        "https://www.everyeye.it/feed/feed_news_rss.asp",
        "https://cinema.everyeye.it/feed/feed_news_rss.asp",
        "https://serial.everyeye.it/feed/feed_news_rss.asp",
        "https://www.rollingstone.it/feed/",
        "https://news.google.com/rss/search?q=scienza+OR+spazio+OR+astronomia&hl=it&gl=IT&ceid=IT:it"
    )

    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) FeedApp/1.4.2"
    private val imgRegex = Regex("<img[^>]+src=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)

    /** Sezione a cui appartiene ogni fonte, usata dalla barra delle sezioni. */
    fun categoryOf(url: String): String = when (url) {
        "https://www.ilpost.it/feed/",
        "https://www.lastampa.it/rss/copertina.xml",
        "https://www.liberoquotidiano.it/rss.xml",
        "https://www.corriere.it/dynamic-feed/rss/section/Politica.xml" -> "Attualità"
        "https://www.repubblica.it/rss/homepage/rss2.0.xml",
        "https://www.ilfattoquotidiano.it/feed/" -> "Cronaca"
        "https://www.corriere.it/dynamic-feed/rss/section/Economia.xml" -> "Economia"
        "https://www.tuttoandroid.net/feed/",
        "https://hdblog.it/feed",
        "https://www.wired.it/feed/rss",
        "https://smartworld.it/feed" -> "Tecnologia"
        "https://www.corriere.it/dynamic-feed/rss/section/Sport.xml",
        "https://www.corrieredellosport.it/rss",
        "https://www.rainews.it/rss/sport" -> "Sport"
        "https://multiplayer.it/feed/rss/articoli/",
        "https://www.ign.com/rss/v2/articles/feed" -> "Gaming"
        "https://tg24.sky.it/rss/tg24.xml" -> "Attualità"
        "https://www.ilsole24ore.com/rss/italia.xml" -> "Economia"
        "https://it.motor1.com/rss/news/all",
        "https://www.quattroruote.it/rss",
        "https://www.alvolante.it/feed",
        "https://www.insella.it/feed/" -> "Auto"
        "https://www.ansa.it/sito/ansait_rss.xml",
        "https://www.fanpage.it/feed/",
        "https://news.google.com/rss?hl=it&gl=IT&ceid=IT:it" -> "Attualità"
        "https://www.androidworld.it/feed/",
        "https://tech.fanpage.it/feed/" -> "Tecnologia"
        "https://www.gazzetta.it/rss/home.xml" -> "Sport"
        "https://news.google.com/rss/search?q=moto+OR+motociclismo&hl=it&gl=IT&ceid=IT:it" -> "Auto"
        "https://www.everyeye.it/feed/feed_news_rss.asp" -> "Gaming"
        "https://cinema.everyeye.it/feed/feed_news_rss.asp",
        "https://serial.everyeye.it/feed/feed_news_rss.asp",
        "https://www.rollingstone.it/feed/",
        "https://news.google.com/rss/search?q=scienza+OR+spazio+OR+astronomia&hl=it&gl=IT&ceid=IT:it" -> "Cultura"
        else -> ""
    }

    /** Google News mette la testata nel titolo ("Notizia - Testata"): la sposta nel campo fonte. */
    private fun splitSource(title: String, fallback: String): Pair<String, String> {
        val cut = title.lastIndexOf(" - ")
        if (cut <= 0 || cut >= title.length - 3) return title to fallback
        return title.substring(0, cut).trim() to title.substring(cut + 3).trim()
    }

    fun openConnection(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        connection.setRequestProperty("User-Agent", USER_AGENT)
        return connection
    }

    fun fetchFeed(feedUrl: String): List<NewsItem> {
        val connection = openConnection(feedUrl)
        try {
            connection.inputStream.use { stream ->
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(stream, null)

                val out = mutableListOf<NewsItem>()
                var feedTitle = ""
                var inItem = false
                var tag = ""
                var title = ""
                var link = ""
                var image = ""
                var published = ""
                var description = ""

                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            tag = parser.name
                            when {
                                tag == "item" || tag == "entry" -> {
                                    inItem = true
                                    title = ""
                                    link = ""
                                    image = ""
                                    published = ""
                                    description = ""
                                }
                                // Atom usa <link href="..."/>
                                inItem && tag == "link" && link.isEmpty() ->
                                    parser.getAttributeValue(null, "href")?.let { link = it }
                                // Immagini: media:content, media:thumbnail o enclosure
                                inItem && image.isEmpty() &&
                                    (tag == "media:content" || tag == "media:thumbnail" || tag == "enclosure") -> {
                                    val type = parser.getAttributeValue(null, "type") ?: ""
                                    val url = parser.getAttributeValue(null, "url") ?: ""
                                    if (url.isNotEmpty() && (type.isEmpty() || type.startsWith("image"))) {
                                        image = url
                                    }
                                }
                            }
                        }
                        XmlPullParser.TEXT -> {
                            val text = parser.text ?: ""
                            if (inItem) {
                                when (tag) {
                                    "title" -> title += text
                                    "link" -> link += text
                                    "pubDate", "published", "updated" -> published += text
                                    "description", "summary", "content", "content:encoded" ->
                                        description += text
                                }
                            } else if (tag == "title" && feedTitle.isEmpty()) {
                                // Il primo titolo fuori dagli item è il nome della testata.
                                feedTitle += text
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            if (parser.name == "item" || parser.name == "entry") {
                                if (title.isNotBlank() && link.isNotBlank()) {
                                    // Se il feed non ha un'immagine dedicata, cerca la prima <img> nel testo.
                                    if (image.isEmpty()) {
                                        image = imgRegex.find(description)?.groupValues?.get(1).orEmpty()
                                    }
                                    // Per Google News la testata è nel titolo, quindi si separa.
                                    val (cleanTitle, sourceName) = if (feedUrl.contains("news.google.com")) {
                                        splitSource(title.trim(), feedTitle.trim())
                                    } else {
                                        title.trim() to feedTitle.trim()
                                    }
                                    out.add(
                                        NewsItem(
                                            title = cleanTitle,
                                            link = link.trim(),
                                            source = sourceName,
                                            imageUrl = image.trim(),
                                            published = published.trim()
                                        )
                                    )
                                }
                                inItem = false
                            }
                        }
                    }
                    event = parser.next()
                }
                return out.take(20)
            }
        } finally {
            connection.disconnect()
        }
    }
}
