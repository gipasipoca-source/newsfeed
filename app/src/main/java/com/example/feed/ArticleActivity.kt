package com.example.feed

import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.view.View
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

/** Mostra un articolo dentro l'app, senza uscire verso il browser. */
class ArticleActivity : AppCompatActivity() {

    private var articleUrl = ""

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Lang.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeSettings.apply(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_article)

        val url = intent.getStringExtra(EXTRA_URL)
        if (url.isNullOrEmpty()) {
            finish()
            return
        }
        articleUrl = url

        findViewById<TextView>(R.id.back).setOnClickListener { finish() }
        findViewById<TextView>(R.id.article_title).apply {
            text = intent.getStringExtra(EXTRA_TITLE).orEmpty()
            ThemeSettings.styleTitle(this@ArticleActivity, this)
        }

        val web = findViewById<WebView>(R.id.web)
        val fallback = findViewById<View>(R.id.fallback)
        // Il pulsante apre l'articolo originale nel browser: nessun aggiramento di paywall o blocchi.
        findViewById<TextView>(R.id.open_original).setOnClickListener {
            Support.open(this, articleUrl)
        }

        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        // Con un WebViewClient la navigazione tra i link resta nella WebView.
        web.webViewClient = object : WebViewClient() {
            override fun onReceivedError(
                view: WebView, request: WebResourceRequest, error: WebResourceError
            ) {
                // Solo gli errori della pagina principale mostrano il messaggio di ripiego.
                if (request.isForMainFrame) showFallback(web, fallback)
            }

            override fun onReceivedHttpError(
                view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse
            ) {
                if (request.isForMainFrame && errorResponse.statusCode >= 400) showFallback(web, fallback)
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                fallback.visibility = View.GONE
            }
        }

        // Il tasto indietro torna alla pagina precedente dell'articolo, poi chiude la schermata.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (web.canGoBack()) web.goBack() else finish()
            }
        })

        web.loadUrl(url)
    }

    private fun showFallback(web: WebView, fallback: View) {
        web.stopLoading()
        fallback.visibility = View.VISIBLE
    }

    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_TITLE = "title"
    }
}
