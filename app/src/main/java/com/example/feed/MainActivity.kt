package com.example.feed

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.Xml
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale

data class NewsItem(
    val title: String,
    val link: String,
    val source: String,
    val imageUrl: String,
    val published: String
)

class MainActivity : AppCompatActivity() {

    // Fonti RSS. Aggiungi o rimuovi righe qui.
    private val feeds = listOf(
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
        "https://smartworld.it/feed"
    )

    private val userAgent = "Mozilla/5.0 (Linux; Android 14) FeedApp/1.2"
    private val imgRegex = Regex("<img[^>]+src=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)

    private val items = mutableListOf<NewsItem>()   // tutte le notizie caricate
    private val shown = mutableListOf<NewsItem>()   // notizie filtrate dalla ricerca
    private var currentQuery = ""
    private lateinit var adapter: NewsAdapter
    private lateinit var swipe: SwipeRefreshLayout
    private val mainHandler = Handler(Looper.getMainLooper())
    private val imageCache = HashMap<String, Bitmap>()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Il tema va impostato prima di creare la vista.
        ThemeSettings.apply(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        swipe = findViewById(R.id.swipe)
        swipe.setColorSchemeColors(ContextCompat.getColor(this, R.color.app_accent))
        swipe.setOnRefreshListener { loadFeeds() }

        val list = findViewById<ListView>(R.id.list)

        // Titolo e ricerca sono l'intestazione della lista: scorrono insieme alle notizie.
        val header = LayoutInflater.from(this).inflate(R.layout.header_main, list, false)
        list.addHeaderView(header, null, false)
        val search = header.findViewById<EditText>(R.id.search)
        val settingsButton = header.findViewById<TextView>(R.id.settings_button)

        adapter = NewsAdapter()
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ ->
            // La posizione include l'intestazione, quindi va sottratta.
            val index = position - list.headerViewsCount
            if (index in shown.indices) {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(shown[index].link)))
            }
        }

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilter(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        settingsButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        loadFeeds()
    }

    private fun loadFeeds() {
        swipe.isRefreshing = true
        Thread {
            val result = mutableListOf<NewsItem>()
            for (feed in feeds) {
                try {
                    result += parseFeed(feed)
                } catch (e: Exception) {
                    // Un feed che non risponde non blocca gli altri.
                }
            }
            runOnUiThread {
                items.clear()
                // Prima le notizie con foto: sortedByDescending è stabile, quindi l'ordine interno resta.
                items += result.sortedByDescending { it.imageUrl.isNotEmpty() }
                applyFilter(currentQuery)
                swipe.isRefreshing = false
                if (result.isEmpty()) {
                    Toast.makeText(this, "Nessuna notizia caricata", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun applyFilter(query: String) {
        currentQuery = query.trim()
        shown.clear()
        shown += items.filter {
            currentQuery.isEmpty() ||
                it.title.contains(currentQuery, ignoreCase = true) ||
                it.source.contains(currentQuery, ignoreCase = true)
        }
        adapter.notifyDataSetChanged()
    }

    private fun open(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        connection.setRequestProperty("User-Agent", userAgent)
        return connection
    }

    private fun parseFeed(feedUrl: String): List<NewsItem> {
        val connection = open(feedUrl)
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

    private fun loadImage(url: String, view: ImageView) {
        imageCache[url]?.let {
            view.setImageBitmap(it)
            return
        }
        Thread {
            val bitmap: Bitmap? = try {
                val connection = open(url)
                connection.inputStream.use { BitmapFactory.decodeStream(it) }
            } catch (e: Exception) {
                null
            }
            if (bitmap != null) {
                mainHandler.post {
                    imageCache[url] = bitmap
                    // La vista può essere stata riciclata per un'altra notizia.
                    if (view.tag == url) view.setImageBitmap(bitmap)
                }
            }
        }.start()
    }

    private fun formatDate(raw: String): String {
        if (raw.isEmpty()) return ""
        return try {
            val parsed = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.ENGLISH).parse(raw)
            SimpleDateFormat("dd MMM · HH:mm", Locale.ITALIAN).format(parsed!!)
        } catch (e: Exception) {
            raw.take(16)
        }
    }

    private inner class NewsAdapter : BaseAdapter() {
        override fun getCount(): Int = shown.size

        override fun getItem(position: Int): Any = shown[position]

        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView
                ?: LayoutInflater.from(this@MainActivity).inflate(R.layout.item_news, parent, false)
            val item = shown[position]

            view.findViewById<TextView>(R.id.title).text = item.title
            view.findViewById<TextView>(R.id.source).text = item.source
            view.findViewById<TextView>(R.id.time).text = formatDate(item.published)

            val image = view.findViewById<ImageView>(R.id.image)
            image.tag = item.imageUrl
            image.setImageBitmap(null)
            if (item.imageUrl.isEmpty()) {
                image.visibility = View.GONE
            } else {
                image.visibility = View.VISIBLE
                loadImage(item.imageUrl, image)
            }
            return view
        }
    }
}
