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
    val category: String = "",
    // Testo breve, senza HTML, dalla descrizione del feed. Può essere vuoto.
    val summary: String = ""
)

/** Legge i feed RSS e Atom e restituisce le notizie. Usato dall'app e dalle notifiche. */
object FeedParser {

    private val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) FeedApp/${BuildConfig.VERSION_NAME}"
    private val imgRegex = Regex("<img[^>]+src=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)

    /** Google News mette la testata nel titolo ("Notizia - Testata"): la sposta nel campo fonte. */
    private fun splitSource(title: String, fallback: String): Pair<String, String> {
        val cut = title.lastIndexOf(" - ")
        if (cut <= 0 || cut >= title.length - 3) return title to fallback
        return title.substring(0, cut).trim() to title.substring(cut + 3).trim()
    }

    /** Toglie i tag HTML e le entità più comuni, accorcia a un riassunto di poche frasi. */
    fun plainText(html: String): String {
        val text = html
            .replace(Regex("<[^>]*>"), " ")
            .replace("&nbsp;", " ")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (text.length > 400) text.take(400).trimEnd() + "…" else text
    }

    fun openConnection(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        connection.setRequestProperty("User-Agent", USER_AGENT)
        return connection
    }

    /** Scarica una fonte del catalogo e assegna la sua categoria. */
    fun fetchSource(source: Source): List<NewsItem> =
        fetchFeed(source.url).map { it.copy(category = source.category) }

    /**
     * Notizie di un feed. Il nome della testata è quello del feed; per Google News è nel titolo.
     * Le date si leggono in qualunque formato ammesso da [Dates]; un'immagine può venire da
     * media:thumbnail, media:content, enclosure o dal primo <img> del testo.
     */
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
                                // Atom: <link href="..." rel="alternate"/>; si prende il primo collegamento utile.
                                inItem && tag == "link" && link.isEmpty() -> {
                                    val rel = parser.getAttributeValue(null, "rel") ?: "alternate"
                                    if (rel == "alternate") {
                                        parser.getAttributeValue(null, "href")?.let { link = it }
                                    }
                                }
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
                                    "description", "summary", "content", "content:encoded" -> description += text
                                }
                            } else if (tag == "title" && feedTitle.isEmpty()) {
                                feedTitle += text
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            if (parser.name == "item" || parser.name == "entry") {
                                if (title.isNotBlank() && link.isNotBlank()) {
                                    if (image.isEmpty()) {
                                        image = imgRegex.find(description)?.groupValues?.get(1).orEmpty()
                                    }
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
                                            published = published.trim(),
                                            summary = plainText(description)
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

    /** Toglie i doppioni per indirizzo e per titolo normalizzato (minuscole, solo lettere e cifre). */
    fun dedupe(items: List<NewsItem>): List<NewsItem> {
        val links = HashSet<String>()
        val titles = HashSet<String>()
        return items.filter { item ->
            val key = item.title.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "")
            val newLink = links.add(item.link.trim())
            val newTitle = key.isEmpty() || titles.add(key)
            newLink && newTitle
        }
    }
}
