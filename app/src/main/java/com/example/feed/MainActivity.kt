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
import java.text.SimpleDateFormat
import java.util.Locale

class MainActivity : AppCompatActivity() {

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
            for (feed in FeedParser.feeds) {
                try {
                    result += FeedParser.fetchFeed(feed)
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

    private fun loadImage(url: String, view: ImageView) {
        imageCache[url]?.let {
            view.setImageBitmap(it)
            return
        }
        Thread {
            val bitmap: Bitmap? = try {
                val connection = FeedParser.openConnection(url)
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
