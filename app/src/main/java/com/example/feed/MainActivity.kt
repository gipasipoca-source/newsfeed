package com.example.feed

import android.content.Context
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
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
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
        "https://www.ansa.it/sito/ansait_rss.xml",
        "https://www.ilpost.it/feed/",
        "https://www.repubblica.it/rss/homepage/rss2.0.xml",
        "https://www.tuttoandroid.net/feed/"
    )

    private val items = mutableListOf<NewsItem>()   // tutte le notizie caricate
    private val shown = mutableListOf<NewsItem>()   // notizie filtrate dalla ricerca
    private var currentQuery = ""
    private lateinit var adapter: NewsAdapter
    private val mainHandler = Handler(Looper.getMainLooper())
    private val imageCache = HashMap<String, Bitmap>()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Il tema va impostato prima di creare la vista.
        AppCompatDelegate.setDefaultNightMode(nightModeFor(savedThemeChoice()))
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val search = findViewById<EditText>(R.id.search)
        val list = findViewById<ListView>(R.id.list)
        val themeButton = findViewById<TextView>(R.id.theme_button)

        adapter = NewsAdapter()
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ ->
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(shown[position].link)))
        }

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilter(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        themeButton.setOnClickListener { showThemeDialog() }

        loadFeeds()
    }

    // --- Tema: chiaro, scuro o automatico (segue il sistema) ---

    private fun savedThemeChoice(): Int =
        getSharedPreferences("settings", Context.MODE_PRIVATE).getInt("theme_choice", 0)

    private fun nightModeFor(choice: Int): Int = when (choice) {
        1 -> AppCompatDelegate.MODE_NIGHT_NO      // chiaro
        2 -> AppCompatDelegate.MODE_NIGHT_YES     // scuro
        else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM // automatico
    }

    private fun showThemeDialog() {
        val labels = arrayOf("Chiaro", "Scuro", "Automatico")
        AlertDialog.Builder(this)
            .setTitle("Tema")
            .setSingleChoiceItems(labels, savedThemeChoice()) { dialog, which ->
                getSharedPreferences("settings", Context.MODE_PRIVATE)
                    .edit()
                    .putInt("theme_choice", which)
                    .apply()
                dialog.dismiss()
                // Cambiando la modalità l'activity viene ricreata con il nuovo tema.
                AppCompatDelegate.setDefaultNightMode(nightModeFor(which))
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    // --- Notizie ---

    private fun loadFeeds() {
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
                items += result
                applyFilter(currentQuery)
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

    private fun parseFeed(feedUrl: String): List<NewsItem> {
        val connection = URL(feedUrl).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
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
                                }
                            } else if (tag == "title" && feedTitle.isEmpty()) {
                                // Il primo titolo fuori dagli item è il nome della testata.
                                feedTitle += text
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            if (parser.name == "item" || parser.name == "entry") {
                                if (title.isNotBlank() && link.isNotBlank()) {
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
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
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
