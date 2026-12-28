package com.example.feed

import android.content.Context
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/**
 * Mostra il riassunto della notizia dentro l'app.
 * L'articolo completo si apre nel browser con il pulsante, così non si caricano pagine né annunci nell'app.
 */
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
        findViewById<TextView>(R.id.headline).text = intent.getStringExtra(EXTRA_HEADLINE).orEmpty()

        val summary = intent.getStringExtra(EXTRA_SUMMARY).orEmpty()
        findViewById<TextView>(R.id.summary_text).text =
            if (summary.isBlank()) getString(R.string.article_no_summary) else summary

        findViewById<TextView>(R.id.open_original).setOnClickListener {
            Support.open(this, articleUrl)
        }
    }

    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_TITLE = "title"
        const val EXTRA_HEADLINE = "headline"
        const val EXTRA_SUMMARY = "summary"
    }
}
