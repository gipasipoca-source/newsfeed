package com.example.feed

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Foto per le notizie senza immagine nel feed (per esempio Google News).
 * Legge la pagina dell'articolo e cerca og:image, twitter:image, image_src o JSON-LD "image".
 * Niente cookie, niente login, niente paywall: solo l'inizio della pagina pubblica.
 * Risultati (anche i fallimenti) salvati per 7 giorni.
 */
object ArticleImages {

    private const val PREFS = "article_images"
    private const val TTL_MS = 7L * 24 * 60 * 60 * 1000
    private const val MAX_BYTES = 128 * 1024
    private const val TIMEOUT_MS = 5_000
    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    private val executor = Executors.newFixedThreadPool(4)
    private val pending = ConcurrentHashMap.newKeySet<String>()
    private val found = ConcurrentHashMap<String, String>()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val metaTag = Regex("<meta\\s[^>]*>", RegexOption.IGNORE_CASE)
    private val attr = Regex("(property|name|content)\\s*=\\s*[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE)
    private val linkImageSrc = Regex("<link[^>]+rel\\s*=\\s*[\"']image_src[\"'][^>]*>", RegexOption.IGNORE_CASE)
    private val href = Regex("href\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val jsonImage = Regex("\"image\"\\s*:\\s*(?:\\[\\s*)?\"([^\"]+)\"")
    private val numericEntity = Regex("&#(x?[0-9a-fA-F]+);")

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** URL della foto già nota per questo articolo, o null. */
    fun imageFor(context: Context, link: String): String? {
        found[link]?.let { return it }
        val saved = prefs(context).getString(link, null) ?: return null
        val parts = saved.split("|", limit = 2)
        val age = System.currentTimeMillis() - (parts.getOrNull(0)?.toLongOrNull() ?: 0L)
        val url = parts.getOrNull(1).orEmpty()
        return if (age < TTL_MS && url.isNotEmpty()) url else null
    }

    /** True se la foto è già stata cercata di recente (trovata o no). */
    private fun isKnown(context: Context, link: String): Boolean {
        val saved = prefs(context).getString(link, null) ?: return false
        val time = saved.substringBefore("|").toLongOrNull() ?: return false
        return System.currentTimeMillis() - time < TTL_MS
    }

    /**
     * Avvia la ricerca in background se serve. Quando trova una foto chiama [onReady] sul thread principale.
     * Non blocca la lista: la card resta di testo finché la foto non arriva.
     */
    fun request(context: Context, link: String, onReady: () -> Unit) {
        if (found.containsKey(link) || isKnown(context, link)) return
        if (!pending.add(link)) return
        val appContext = context.applicationContext
        executor.execute {
            val url = try {
                findImage(link)
            } catch (e: Exception) {
                null
            }
            prefs(appContext).edit()
                .putString(link, "${System.currentTimeMillis()}|${url.orEmpty()}")
                .apply()
            pending.remove(link)
            if (url != null) {
                found[link] = url
                mainHandler.post { onReady() }
            }
        }
    }

    private fun findImage(link: String): String? {
        val connection = (URL(link).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", BROWSER_UA)
            setRequestProperty("Accept", "text/html,application/xhtml+xml")
        }
        try {
            connection.connect()
            val base = connection.url
            // Google News a volte non reindirizza al sito della testata: senza quella pagina non si trova nulla.
            if (base.host.endsWith("google.com")) return null
            val html = connection.inputStream.use { readHead(it) }
            return extractImage(html, base.toString())
        } finally {
            connection.disconnect()
        }
    }

    /** Legge al massimo [MAX_BYTES] byte e li decodifica come UTF-8. */
    private fun readHead(input: java.io.InputStream): String {
        val buffer = ByteArray(MAX_BYTES)
        var total = 0
        while (total < MAX_BYTES) {
            val read = input.read(buffer, total, MAX_BYTES - total)
            if (read <= 0) break
            total += read
        }
        return String(buffer, 0, total, Charsets.UTF_8)
    }

    /** Primo candidato valido nell'ordine og, twitter, image_src, JSON-LD. Gli URL relativi diventano assoluti. */
    private fun extractImage(html: String, pageUrl: String): String? {
        val meta = mutableMapOf<String, String>()
        for (tag in metaTag.findAll(html)) {
            val attrs = attr.findAll(tag.value).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
            val key = attrs["property"] ?: attrs["name"] ?: continue
            val value = attrs["content"] ?: continue
            meta.putIfAbsent(key.lowercase(), value)
        }
        val candidates = mutableListOf(
            meta["og:image"], meta["og:image:secure_url"], meta["twitter:image"], meta["twitter:image:src"]
        )
        linkImageSrc.find(html)?.let { tag -> href.find(tag.value)?.let { candidates += it.groupValues[1] } }
        jsonImage.find(html)?.let { candidates += it.groupValues[1] }

        for (raw in candidates) {
            if (raw.isNullOrBlank()) continue
            val absolute = try {
                URI(pageUrl).resolve(decodeEntities(raw.trim())).toString()
            } catch (e: Exception) {
                continue
            }
            if (absolute.startsWith("http://") || absolute.startsWith("https://")) return absolute
        }
        return null
    }

    private fun decodeEntities(text: String): String {
        val named = text
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
        return numericEntity.replace(named) { match ->
            val code = match.groupValues[1]
            val value = if (code.startsWith("x", ignoreCase = true)) {
                code.substring(1).toIntOrNull(16)
            } else {
                code.toIntOrNull()
            }
            value?.let { String(Character.toChars(it)) } ?: match.value
        }
    }
}
