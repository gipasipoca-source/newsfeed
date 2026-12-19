package com.example.feed

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Xml
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.Toast
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL

data class NewsItem(val title: String, val link: String)

class MainActivity : Activity() {

    // Fonti RSS. Aggiungi o rimuovi righe qui.
    private val feeds = listOf(
        "https://www.ansa.it/sito/ansait_rss.xml",
        "https://www.ilpost.it/feed/",
        "https://www.repubblica.it/rss/homepage/rss2.0.xml",
        "https://www.tuttoandroid.net/feed/"
    )

    private val items = mutableListOf<NewsItem>()
    private lateinit var adapter: ArrayAdapter<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val list = findViewById<ListView>(R.id.list)
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, ArrayList<String>())
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ ->
            val item = items.getOrNull(position) ?: return@setOnItemClickListener
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.link)))
        }

        loadFeeds()
    }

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
                adapter.clear()
                adapter.addAll(result.map { it.title })
                adapter.notifyDataSetChanged()
                if (result.isEmpty()) {
                    Toast.makeText(this, "Nessuna notizia caricata", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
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
                var inItem = false
                var currentTag = ""
                var title = ""
                var link = ""

                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            currentTag = parser.name
                            if (currentTag == "item" || currentTag == "entry") {
                                inItem = true
                                title = ""
                                link = ""
                            }
                            // Atom usa <link href="..."/>
                            if (inItem && currentTag == "link" && link.isEmpty()) {
                                parser.getAttributeValue(null, "href")?.let { link = it }
                            }
                        }
                        XmlPullParser.TEXT -> if (inItem) {
                            when (currentTag) {
                                "title" -> title += parser.text
                                "link" -> link += parser.text
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            if (parser.name == "item" || parser.name == "entry") {
                                if (title.isNotBlank() && link.isNotBlank()) {
                                    out.add(NewsItem(title.trim(), link.trim()))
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
