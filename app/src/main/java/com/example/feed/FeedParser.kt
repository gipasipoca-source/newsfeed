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
        "https://www.cremonaoggi.it/feed/",
        "https://www.laprovinciacr.it/feed/"
    )

    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) FeedApp/1.2"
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
        "https://www.cremonaoggi.it/feed/",
        "https://www.laprovinciacr.it/feed/" -> "Cremona"
        else -> ""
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
                                    out.add(
                                        NewsItem(
                                            title = title.trim(),
                                            link = link.trim(),
                                            source = feedTitle.trim(),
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
