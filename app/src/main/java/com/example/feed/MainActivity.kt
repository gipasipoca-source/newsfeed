package com.example.feed

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.graphics.Typeface
import android.os.Looper
import android.util.TypedValue
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.view.Gravity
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
import org.json.JSONArray
import org.json.JSONObject

private const val ALL_CATEGORY = "Tutti"
/** Numero massimo di notizie salvate per l'uso offline. */
private const val CACHE_SIZE = 200
private const val KEY_CATEGORY = "selected_category"

class MainActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: Context) {
        // La lingua effettiva (automatica o scelta) vale per tutta la schermata.
        super.attachBaseContext(Lang.wrap(newBase))
    }

    private val items = mutableListOf<NewsItem>()   // tutte le notizie caricate
    private val shown = mutableListOf<NewsItem>()   // notizie filtrate dalla ricerca
    private var currentQuery = ""
    private var selectedCategory = ALL_CATEGORY
    private lateinit var categoriesRow: LinearLayout
    private lateinit var adapter: NewsAdapter
    private lateinit var swipe: SwipeRefreshLayout
    private val mainHandler = Handler(Looper.getMainLooper())
    private val imageCache = HashMap<String, Bitmap>()

    companion object {
        // Tiene notizie e meteo tra una ricreazione e l'altra (cambio tema, rotazione),
        // così non spariscono mentre l'app ricarica.
        private var lastItems: List<NewsItem> = emptyList()
        private var lastWeather: WeatherNow? = null
        private var lastCity: String? = null
        // Lingua con cui sono state caricate le notizie in memoria: non si mescolano lingue diverse.
        private var lastItemsLanguage = ""
    }
    private lateinit var weatherView: TextView
    private lateinit var weatherIconView: ImageView
    private lateinit var weatherTempView: TextView
    private var appliedTheme = -1
    private var appliedSections: List<String> = emptyList()
    private var appliedSources: List<String> = emptyList()
    private var appliedOverride = ""
    private var appliedLanguage = ""
    private lateinit var localHint: View
    private val cachePrefs by lazy { getSharedPreferences("cache", MODE_PRIVATE) }

    // Se l'utente concede la posizione, ricarica le notizie e il meteo della sua zona.
    private val locationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) loadFeeds()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Il tema va impostato prima di creare la vista.
        ThemeSettings.apply(this)
        appliedTheme = ThemeSettings.get(this)
        appliedLanguage = Lang.effective(this)
        appliedSections = Sections.enabled(this)
        appliedSources = Sources.activeFeeds(this)
        appliedOverride = Local.override(this)
        super.onCreate(savedInstanceState)
        // Dopo un cambio tema la schermata viene ricreata: ripristina la sezione scelta.
        savedInstanceState?.getString(KEY_CATEGORY)?.let { selectedCategory = it }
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
        // Messaggio della sezione locale, con le azioni per attivare la posizione o scrivere la città.
        localHint = header.findViewById(R.id.local_hint)
        header.findViewById<TextView>(R.id.local_enable_location).setOnClickListener {
            locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        header.findViewById<TextView>(R.id.local_open_settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        weatherView = header.findViewById(R.id.weather)
        weatherIconView = header.findViewById(R.id.weather_icon)
        weatherTempView = header.findViewById(R.id.weather_temp)
        ThemeSettings.styleTitle(this, header.findViewById(R.id.app_title))

        // Barra delle sezioni: una pillola per ogni categoria.
        categoriesRow = findViewById(R.id.categories)
        val density = resources.displayMetrics.density
        // Tutti più le sezioni attive scelte nelle Impostazioni.
        (listOf(ALL_CATEGORY) + Sections.enabled(this)).forEach { name ->
            val chip = TextView(this).apply {
                text = chipLabel(name)
                textSize = 15f
                tag = name
                val horizontal = (14 * density).toInt()
                val vertical = (10 * density).toInt()
                setPadding(horizontal, vertical, horizontal, vertical)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (4 * density).toInt() }
                setOnClickListener { selectCategory(name) }
            }
            categoriesRow.addView(chip)
        }
        updateChips()
        updateLocalHint()

        adapter = NewsAdapter()
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ ->
            // La posizione include l'intestazione, quindi va sottratta.
            val index = position - list.headerViewsCount
            if (index in shown.indices) {
                Personal.recordOpen(this, shown[index])
                startActivity(
                    Intent(this, ArticleActivity::class.java)
                        .putExtra(ArticleActivity.EXTRA_URL, shown[index].link)
                        .putExtra(ArticleActivity.EXTRA_TITLE, shown[index].source)
                        .putExtra(ArticleActivity.EXTRA_HEADLINE, shown[index].title)
                        .putExtra(ArticleActivity.EXTRA_SUMMARY, shown[index].summary)
                )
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

        // Mostra subito le notizie salvate, così la lista non resta vuota mentre si ricarica.
        items += loadCache().sortedByDescending { it.imageUrl.isNotEmpty() }
        applyFilter(currentQuery)

        // Mostra subito le notizie già caricate, poi aggiorna in background.
        if (lastItems.isNotEmpty() && lastItemsLanguage == appliedLanguage) {
            items += lastItems
            applyFilter(currentQuery)
        }
        if (lastCity != null || lastWeather != null) showWeather(lastCity, lastWeather)

        if (!hasLocationPermission()) {
            locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        // Controllo aggiornamenti: se l'ultimo è più vecchio di un'ora, ne parte uno in background.
        Updates.ensureScheduled(this)
        Updates.checkIfStale(this)
        loadFeeds()
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** Ultima posizione nota del telefono (senza Google Play Services). Null se non disponibile. */
    @SuppressLint("MissingPermission")
    private fun lastKnownLocation(): Location? {
        if (!hasLocationPermission()) return null
        val manager = getSystemService(LOCATION_SERVICE) as LocationManager
        return listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).mapNotNull {
            try {
                manager.getLastKnownLocation(it)
            } catch (e: Exception) {
                null
            }
        }.maxByOrNull { it.time }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_CATEGORY, selectedCategory)
    }

    override fun onResume() {
        super.onResume()
        // Se tema o sezioni sono cambiati nelle impostazioni, ricrea la schermata.
        // Con una città nuova nelle Impostazioni le notizie locali vanno ricaricate.
        if (ThemeSettings.get(this) != appliedTheme ||
            Sections.enabled(this) != appliedSections ||
            Sources.activeFeeds(this) != appliedSources ||
            Local.override(this) != appliedOverride ||
            Lang.effective(this) != appliedLanguage
        ) {
            recreate()
        }
    }

    private fun loadFeeds() {
        swipe.isRefreshing = true
        // Mostra subito le notizie salvate: il download aggiorna la lista quando arriva.
        val cached = loadCache()
        if (cached.isNotEmpty() && items.isEmpty()) {
            items += cached.sortedByDescending { it.imageUrl.isNotEmpty() }
            applyFilter(currentQuery)
            updateChips()
            updateLocalHint()
        }
        Thread {
            val fresh = mutableListOf<NewsItem>()
            // Feed scaricati in parallelo: uno lento o che non risponde non blocca gli altri.
            val pool = java.util.concurrent.Executors.newFixedThreadPool(8)
            val jobs = Sources.activeSources(this).map { source ->
                pool.submit<List<NewsItem>> {
                    try {
                        FeedParser.fetchSource(source)
                    } catch (e: Exception) {
                        emptyList()
                    }
                }
            }
            for (job in jobs) fresh += job.get()
            pool.shutdown()
            // Posizione: aggiorna la città rilevata, poi scarica le notizie locali della città.
            val location = lastKnownLocation()
            val geo = location?.let { cityAndProvince(it) }
            if (location != null) {
                Local.saveLocation(this, location.latitude, location.longitude, geo?.first, geo?.second)
            }
            val city = Local.currentCity(this)
            if (city != null) {
                fresh += fetchLocal(city, Local.province(this))
            }
            val merged = FeedParser.dedupe(fresh)
            val online = merged.isNotEmpty()
            // Con la connessione mostra le notizie appena scaricate e aggiorna la cache; senza, usa la cache.
            val result: List<NewsItem> = if (online) {
                saveCache(merged)
                merged
            } else {
                loadCache()
            }
            // Meteo: dalla posizione del telefono, o dall'ultima posizione nota. Senza nessuna, niente meteo.
            val lat = location?.latitude ?: Local.lastLatitude(this)
            val lon = location?.longitude ?: Local.lastLongitude(this)
            val weather = if (lat != null && lon != null) fetchWeather(lat, lon) else null
            runOnUiThread {
                if (city != null || weather != null) {
                    showWeather(city, weather)
                    lastCity = city
                    lastWeather = weather
                }
                items.clear()
                // Prima le notizie con foto: sortedByDescending è stabile, quindi l'ordine interno resta.
                items += result.sortedByDescending { it.imageUrl.isNotEmpty() }
                applyFilter(currentQuery)
                updateChips()
                updateLocalHint()
                lastItems = items.toList()
                lastItemsLanguage = appliedLanguage
                swipe.isRefreshing = false
                when {
                    result.isEmpty() -> Toast.makeText(this, R.string.toast_no_news, Toast.LENGTH_LONG).show()
                    !online -> Toast.makeText(this, R.string.toast_offline, Toast.LENGTH_LONG).show()
                    else -> Unit
                }
            }
        }.start()
    }

    /** Unisce le notizie appena scaricate alla cache e la salva, così restano disponibili offline. */
    private fun saveCache(fresh: List<NewsItem>) {
        val merged = (fresh + loadCache()).distinctBy { it.link }.take(CACHE_SIZE)
        val array = JSONArray()
        merged.forEach { item ->
            array.put(
                JSONObject()
                    .put("title", item.title)
                    .put("link", item.link)
                    .put("source", item.source)
                    .put("imageUrl", item.imageUrl)
                    .put("published", item.published)
                    .put("category", item.category)
                    .put("summary", item.summary)
            )
        }
        cachePrefs.edit().putString(cacheKey(), array.toString()).apply()
    }

    private fun loadCache(): List<NewsItem> {
        val raw = cachePrefs.getString(cacheKey(), null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                NewsItem(
                    title = o.getString("title"),
                    link = o.getString("link"),
                    source = o.getString("source"),
                    imageUrl = o.getString("imageUrl"),
                    published = o.getString("published"),
                    category = o.getString("category"),
                    summary = o.optString("summary", "")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Meteo attuale nella posizione indicata con Open-Meteo (gratuito, senza chiave).
     * Restituisce null se non c'è connessione.
     */
    private fun fetchWeather(lat: Double, lon: Double): WeatherNow? = try {
        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code"
        val body = FeedParser.openConnection(url).inputStream.bufferedReader().use { it.readText() }
        val current = JSONObject(body).getJSONObject("current")
        val temp = Math.round(current.getDouble("temperature_2m"))
        WeatherNow(current.getInt("weather_code"), temp.toString())
    } catch (e: Exception) {
        null
    }

    /** Città, icona e temperatura nell'intestazione. Senza un valore, la parte resta vuota. */
    private fun showWeather(city: String?, now: WeatherNow?) {
        weatherView.text = city.orEmpty()
        weatherView.visibility = if (city.isNullOrEmpty()) View.GONE else View.VISIBLE
        if (now != null) {
            weatherIconView.setImageResource(weatherIcon(now.code))
            weatherIconView.visibility = View.VISIBLE
            weatherTempView.text = "${now.temp}°"
        } else {
            weatherIconView.visibility = View.GONE
            weatherTempView.text = ""
        }
    }

    /** Icona vettoriale del meteo, in stile Google. Codici da Open-Meteo (WMO). */
    private fun weatherIcon(code: Int): Int = when (code) {
        0 -> R.drawable.ic_weather_sun
        1, 2 -> R.drawable.ic_weather_partly
        3 -> R.drawable.ic_weather_cloud
        45, 48 -> R.drawable.ic_weather_fog
        in 51..67, in 80..82 -> R.drawable.ic_weather_rain
        in 71..77, 85, 86 -> R.drawable.ic_weather_snow
        in 95..99 -> R.drawable.ic_weather_storm
        else -> R.drawable.ic_weather_cloud
    }

    private fun applyFilter(query: String) {
        currentQuery = query.trim()
        val matching = items.filter {
            (selectedCategory == ALL_CATEGORY || it.category == selectedCategory) &&
                (currentQuery.isEmpty() ||
                    it.title.contains(currentQuery, ignoreCase = true) ||
                    it.source.contains(currentQuery, ignoreCase = true))
        }
        shown.clear()
        // "Tutti" si mescola tra testate e categorie; le altre sezioni seguono il punteggio.
        shown += Personal.arrange(
            this,
            matching,
            mixed = selectedCategory == ALL_CATEGORY,
            locale = selectedCategory == Local.KEY
        )
        adapter.notifyDataSetChanged()
    }

    private fun selectCategory(name: String) {
        selectedCategory = name
        updateChips()
        updateLocalHint()
        applyFilter(currentQuery)
    }

    /** Mostra il messaggio della sezione locale solo se la città non è nota. */
    private fun updateLocalHint() {
        val show = selectedCategory == Local.KEY && Local.currentCity(this) == null
        localHint.visibility = if (show) View.VISIBLE else View.GONE
        localHint.findViewById<TextView>(R.id.local_enable_location).visibility =
            if (hasLocationPermission()) View.GONE else View.VISIBLE
    }

    /** Evidenzia la sezione scelta: sfondo a pillola e testo in grassetto. */
    private fun updateChips() {
        val textPrimary = themeColor(R.attr.app_segmented_text)
        val textMuted = themeColor(R.attr.app_segmented_muted)
        for (i in 0 until categoriesRow.childCount) {
            val chip = categoriesRow.getChildAt(i) as TextView
            val name = chip.tag as String
            // L'etichetta della sezione locale è la città, che può cambiare senza riavviare.
            chip.text = chipLabel(name)
            val selected = name == selectedCategory
            chip.setBackgroundResource(if (selected) R.drawable.chip_selected else 0)
            chip.setTextColor(if (selected) textPrimary else textMuted)
            chip.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    /** Testo di una pillola: icona, poi nome della sezione nella lingua effettiva. */
    private fun chipLabel(name: String): String {
        val label = if (name == ALL_CATEGORY) Lang.text(this, R.string.cat_all) else Sections.labelOf(this, name)
        return "${iconOf(name)}  $label"
    }

    /** Chiave della cache per lingua: le notizie in inglese e in italiano non si mescolano. */
    private fun cacheKey(): String = "items_" + Lang.effective(this)

    /** Icona di ogni sezione nella barra in basso. */
    private fun iconOf(name: String): String = when (name) {
        ALL_CATEGORY -> "📋"
        "Attualità" -> "📰"
        "Cronaca" -> "🚨"
        "Economia" -> "📈"
        "Tecnologia" -> "💻"
        "Sport" -> "⚽"
        "Auto" -> "🚗"
        "Gaming" -> "🎮"
        "Cultura" -> "🎭"
        Local.KEY -> "📍"
        else -> "•"
    }

    private fun themeColor(attr: Int): Int {
        val value = TypedValue()
        theme.resolveAttribute(attr, value, true)
        return value.data
    }

    /** Carica la foto in background. [key] è il link della notizia: serve a non mostrarla su una riga riciclata. */
    private fun loadImage(url: String, view: ImageView, key: String) {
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
                    if (view.tag == key) view.setImageBitmap(bitmap)
                }
            }
        }.start()
    }

    /** Comune e provincia dalle coordinate (Geocoder di Android). Null se non disponibile. */
    @Suppress("DEPRECATION")
    private fun cityAndProvince(location: Location): Pair<String?, String?>? = try {
        Geocoder(this, if (Lang.effective(this) == Lang.IT) Locale.ITALIAN else Locale.ENGLISH)
            .getFromLocation(location.latitude, location.longitude, 1)
            ?.firstOrNull()
            ?.let { address ->
                val city = address.locality ?: address.subAdminArea ?: address.adminArea
                city to (address.subAdminArea ?: address.adminArea)
            }
    } catch (e: Exception) {
        null
    }

    /**
     * Notizie locali da Google News sulla città. Se le notizie recenti sono meno di [Local.MIN_RECENT],
     * allarga la ricerca alla provincia. Scarta le notizie più vecchie di [Local.MAX_AGE_DAYS] giorni.
     * Ogni passo è protetto: un errore non blocca il resto.
     */
    private fun fetchLocal(city: String, province: String?): List<NewsItem> {
        val found = mutableListOf<NewsItem>()
        try {
            found += FeedParser.fetchFeed(Local.feedUrl(this, city))
        } catch (e: Exception) {
            // Ricerca della città non riuscita: si prova comunque con la provincia.
        }
        val recent = found.count { Dates.isRecent(it.published, Local.MAX_AGE_DAYS) }
        if (recent < Local.MIN_RECENT && !province.isNullOrBlank() && province != city) {
            try {
                found += FeedParser.fetchFeed(Local.feedUrl(this, province))
            } catch (e: Exception) {
                // Anche questa ricerca può fallire: restano le notizie già trovate.
            }
        }
        // Scarta le notizie troppo vecchie e i doppioni per link o titolo.
        val fresh = found.filterNot { Dates.isTooOld(it.published, Local.MAX_AGE_DAYS) }
        return FeedParser.dedupe(fresh).map { it.copy(category = Local.KEY) }
    }

    /** Data della card in ora di Roma; vuota se la data non si legge. */
    private fun formatDate(raw: String): String = Dates.label(this, raw)

    private inner class NewsAdapter : BaseAdapter() {
        override fun getCount(): Int = shown.size

        override fun getItem(position: Int): Any = shown[position]

        override fun getItemId(position: Int): Long = position.toLong()

        override fun getViewTypeCount(): Int = 2

        // Ogni quattro notizie: una grande con immagine, poi tre compatte.
        // La grande serve solo se c'è una foto: senza foto la notizia resta una card di testo compatta.
        override fun getItemViewType(position: Int): Int =
            if (position % 4 == 0 && effectiveImage(shown[position]) != null) 0 else 1

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val item = shown[position]
            val type = getItemViewType(position)
            // La vista riciclata va usata solo se è dello stesso tipo (grande o compatta).
            val view = if (convertView != null && convertView.tag == type) {
                convertView
            } else {
                val layout = if (type == 0) R.layout.item_news else R.layout.item_news_compact
                LayoutInflater.from(this@MainActivity).inflate(layout, parent, false).also { it.tag = type }
            }

            val titleView = view.findViewById<TextView>(R.id.title)
            titleView.text = item.title
            ThemeSettings.styleTitle(this@MainActivity, titleView)
            view.findViewById<TextView>(R.id.source).text = Sources.displayName(item.source)
            // L'ora compare solo se la data si legge: niente spazi vuoti.
            val timeView = view.findViewById<TextView>(R.id.time)
            val time = formatDate(item.published)
            timeView.text = time
            timeView.visibility = if (time.isEmpty()) View.GONE else View.VISIBLE

            // Preferito: cuore pieno se la notizia è salvata.
            val favorite = view.findViewById<TextView>(R.id.favorite_button)
            favorite.text = if (Personal.isFavorite(this@MainActivity, item)) "♥" else "♡"
            favorite.setOnClickListener {
                Personal.toggleFavorite(this@MainActivity, item)
                applyFilter(currentQuery)
            }
            view.findViewById<TextView>(R.id.share_button).setOnClickListener { shareItem(item) }
            view.findViewById<TextView>(R.id.menu_button).setOnClickListener { anchor ->
                showItemMenu(anchor, item)
            }

            // Foto dal feed, oppure dalla pagina dell'articolo se il feed non la contiene (es. Google News).
            val url = effectiveImage(item)
            if (url == null && item.imageUrl.isEmpty()) {
                ArticleImages.request(this@MainActivity, item.link) { adapter.notifyDataSetChanged() }
            }
            // Il tag è il link dell'articolo: una foto arrivata tardi non finisce su un'altra riga riciclata.
            val image = view.findViewById<ImageView>(R.id.image)
            image.tag = item.link
            image.setImageBitmap(null)
            if (url == null) {
                image.visibility = View.GONE
            } else {
                image.visibility = View.VISIBLE
                loadImage(url, image, item.link)
            }
            return view
        }
    }

    /** Foto della notizia: quella del feed, altrimenti quella trovata nella pagina dell'articolo. */
    private fun effectiveImage(item: NewsItem): String? =
        item.imageUrl.ifEmpty { null } ?: ArticleImages.imageFor(this, item.link)

    private fun shareItem(item: NewsItem) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "${item.title}\n${item.link}")
        }
        startActivity(Intent.createChooser(send, Lang.text(this, R.string.share)))
    }

    /** Menu della card: salva, condividi, non mi interessa, nascondi fonte. */
    private fun showItemMenu(anchor: View, item: NewsItem) {
        val popup = PopupMenu(this, anchor)
        val saved = Personal.isFavorite(this, item)
        popup.menu.add(0, 1, 0, Lang.text(this, if (saved) R.string.menu_unsave else R.string.menu_save))
        popup.menu.add(0, 2, 1, Lang.text(this, R.string.share))
        popup.menu.add(0, 3, 2, Lang.text(this, R.string.menu_not_interested))
        popup.menu.add(0, 4, 3, Lang.text(this, R.string.menu_hide_source, item.source))
        popup.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                1 -> {
                    Personal.toggleFavorite(this, item)
                    applyFilter(currentQuery)
                }
                2 -> shareItem(item)
                3 -> {
                    Personal.notInterested(this, item)
                    applyFilter(currentQuery)
                }
                4 -> {
                    Personal.hideSource(this, item.source)
                    applyFilter(currentQuery)
                }
            }
            true
        }
        popup.show()
    }
}
