package com.example.feed

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/** Pagina per riordinare e attivare le sezioni, e per scegliere le fonti singole. */
class SourcesActivity : AppCompatActivity() {

    private lateinit var content: LinearLayout
    private val density by lazy { resources.displayMetrics.density }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Lang.wrap(newBase))
    }

    override fun onResume() {
        super.onResume()
        // Se la città è cambiata nelle Impostazioni, l'etichetta della sezione si aggiorna subito.
        if (::content.isInitialized) redrawAll()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeSettings.apply(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sources)

        findViewById<TextView>(R.id.back).setOnClickListener { finish() }
        ThemeSettings.styleTitle(this, findViewById(R.id.page_title))
        content = findViewById(R.id.content)

        redrawAll()
    }

    /** Ridisegna tutta la pagina, così lo stato resta coerente dopo ogni modifica. */
    private fun redrawAll() {
        content.removeAllViews()
        drawSections()
        drawSources()
    }

    /** Sezioni: casella per attivarle e frecce per spostarle nella barra. */
    private fun drawSections() {
        addHeader(Lang.text(this, R.string.sources_sections_header))
        val card = addCard()
        for (name in Sections.order(this)) {
            val row = horizontalRow()
            row.addView(checkBox(Sections.labelOf(this, name), Sections.isEnabled(this, name)) { checked ->
                Sections.setEnabled(this, name, checked)
            }.apply { layoutParams = weightedParams() })
            row.addView(arrow("▲") {
                Sections.move(this, name, -1)
                redrawAll()
            })
            row.addView(arrow("▼") {
                Sections.move(this, name, 1)
                redrawAll()
            })
            card.addView(row)
        }
    }

    /** Fonti della lingua effettiva, raggruppate per sezione. I nomi delle testate non cambiano. */
    private fun drawSources() {
        addHeader(Lang.text(this, R.string.sources_header))
        val byCategory = Sources.catalog(this).groupBy { it.category }
        // Prima le sezioni nell'ordine scelto, poi eventuali fonti senza sezione.
        val groups = Sections.order(this) + (byCategory.keys - Sections.order(this).toSet())
        for (category in groups) {
            val sources = byCategory[category] ?: continue
            addSubHeader(Sections.labelOf(this, category).ifEmpty { Lang.text(this, R.string.sources_other) })
            val card = addCard()
            for (source in sources) {
                card.addView(checkBox(source.name, Sources.isEnabled(this, source.id)) { checked ->
                    Sources.setEnabled(this, source.id, checked)
                })
            }
        }
    }

    private fun addHeader(text: String) {
        content.addView(TextView(this).apply {
            this.text = text
            setTextColor(themeColor(R.attr.app_text))
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setPadding(pad(20), pad(24), pad(20), pad(8))
        })
    }

    private fun addSubHeader(text: String) {
        content.addView(TextView(this).apply {
            this.text = text
            setTextColor(themeColor(R.attr.app_muted))
            textSize = 14f
            setPadding(pad(20), pad(16), pad(20), pad(4))
        })
    }

    /** Scheda arrotondata che contiene le righe. */
    private fun addCard(): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.card_bg)
            clipToOutline = true
            setPadding(0, 0, 0, pad(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(pad(16), 0, pad(16), 0) }
        }
        content.addView(card)
        return card
    }

    private fun horizontalRow(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(pad(4), 0, pad(8), 0)
    }

    private fun checkBox(text: String, checked: Boolean, onChange: (Boolean) -> Unit): CheckBox =
        CheckBox(this).apply {
            this.text = text
            isChecked = checked
            minHeight = pad(52)
            setTextColor(themeColor(R.attr.app_text))
            textSize = 16f
            buttonTintList = ColorStateList.valueOf(themeColor(R.attr.app_accent))
            setOnCheckedChangeListener { _, isChecked -> onChange(isChecked) }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

    private fun arrow(symbol: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = symbol
        textSize = 18f
        setTextColor(themeColor(R.attr.app_muted))
        gravity = Gravity.CENTER
        setPadding(pad(12), pad(12), pad(12), pad(12))
        setOnClickListener(View.OnClickListener { onClick() })
    }

    private fun weightedParams() = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

    private fun pad(dp: Int): Int = (dp * density).toInt()

    private fun themeColor(attr: Int): Int {
        val value = TypedValue()
        theme.resolveAttribute(attr, value, true)
        return value.data
    }
}
