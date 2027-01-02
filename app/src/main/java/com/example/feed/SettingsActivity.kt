package com.example.feed

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.Locale

/**
 * Impostazioni in ordine: lingua, tema, notifiche, aggiornamenti, sezioni e fonti, città, supporto.
 * Tutti i selettori sono segmentati (SegmentedSelector), nessun RadioButton o interruttore.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var content: LinearLayout
    private val density by lazy { resources.displayMetrics.density }
    private var checking = false
    // Il permesso notifiche va chiesto a Android 13 e successivi, e solo quando l'utente attiva una funzione.
    private var newsAfterPermission = false
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (newsAfterPermission) {
                newsAfterPermission = false
                if (granted) Notifier.enable(this) else Notifier.disable(this)
            }
            redraw()
        }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Lang.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeSettings.apply(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        findViewById<TextView>(R.id.back).setOnClickListener { finish() }
        ThemeSettings.styleTitle(this, findViewById(R.id.page_title))
        content = findViewById(R.id.content)
        redraw()

        // Dalla notifica di aggiornamento si apre la finestra con versione, dimensione e note.
        if (intent.getBooleanExtra(Updates.EXTRA_SHOW_UPDATE, false)) {
            Updates.savedAvailable(this)?.let { showUpdateDialog(it) }
        }
    }

    override fun onResume() {
        super.onResume()
        // Lo stato delle notifiche di sistema può essere cambiato nelle impostazioni di Android.
        if (::content.isInitialized) redraw()
    }

    private fun redraw() {
        content.removeAllViews()
        addLanguageSection()
        addThemeSection()
        addNewsSection()
        addUpdatesSection()
        addSupportSection()
        addSourcesSection()
        addCitySection()
    }

    // --- Lingua -------------------------------------------------------------------------------

    private fun addLanguageSection() {
        sectionLabel(getString(R.string.language_label))
        val card = card()
        segmented(
            card,
            listOf(
                SegmentOption(Lang.AUTO, getString(R.string.language_auto)),
                SegmentOption(Lang.IT, getString(R.string.language_it)),
                SegmentOption(Lang.EN, getString(R.string.language_en))
            ),
            Lang.mode(this)
        ) { choice -> changeLanguage(choice) }
        addText(card, getString(R.string.language_hint), muted = true, size = 13f, topPad = 10)
    }

    /** Applica subito la lingua: ricrea la schermata, ricarica le notizie, riprogramma notifiche e controlli. */
    private fun changeLanguage(choice: String) {
        if (choice == Lang.mode(this)) return
        Lang.setMode(this, choice)
        Notifier.ensureChannel(this)
        Updates.ensureChannel(this)
        if (Notifier.isEnabled(this)) Notifier.setInterval(this, Notifier.interval(this))
        if (Updates.isAutoEnabled(this)) Updates.schedule(this)
        recreate()
    }

    // --- Tema ----------------------------------------------------------------------------------

    private fun addThemeSection() {
        sectionLabel(getString(R.string.section_theme))
        val card = card()
        val options = mutableListOf(
            SegmentOption(ThemeSettings.CHOICE_AUTO, getString(R.string.theme_auto), 1f, 0),
            SegmentOption(ThemeSettings.CHOICE_LIGHT, getString(R.string.theme_light), 1f, 0),
            SegmentOption(ThemeSettings.CHOICE_DARK, getString(R.string.theme_dark), 1f, 0)
        )
        if (ThemeSettings.dynamicAvailable()) {
            options.add(SegmentOption(ThemeSettings.CHOICE_DYNAMIC, getString(R.string.theme_dynamic), 1f, 1))
        }
        options.add(SegmentOption(ThemeSettings.CHOICE_AMOLED, getString(R.string.theme_amoled), 1f, 1))
        options.add(SegmentOption(ThemeSettings.CHOICE_NEWSPAPER, getString(R.string.theme_newspaper), 2f, 2))
        segmented(
            card,
            options,
            ThemeSettings.get(this)
        ) { choice ->
            ThemeSettings.set(this, choice)
            // Ricreare la schermata applica il tema, anche AMOLED che non cambia la modalità notte.
            recreate()
        }
        addText(card, getString(R.string.theme_hint), muted = true, size = 13f, topPad = 10)
    }

    // --- Notifiche -----------------------------------------------------------------------------

    private fun addNewsSection() {
        sectionLabel(getString(R.string.notifications_title))
        val card = card()
        addText(card, getString(R.string.notifications_desc), muted = true, size = 13f)

        val enabled = Notifier.isEnabled(this)
        segmented(
            card,
            listOf(
                SegmentOption(true, getString(R.string.notif_on), 1f, 0),
                SegmentOption(false, getString(R.string.notif_off), 1f, 0)
            ),
            enabled
        ) { on ->
            if (on) {
                if (!askNotificationPermission(forNews = true)) redraw()
            } else {
                Notifier.disable(this)
                redraw()
            }
        }

        addText(card, getString(R.string.notif_interval_title), muted = true, size = 14f, topPad = 18)
        segmented(
            card,
            listOf(
                SegmentOption(15, getString(R.string.interval_15), 1f, 0),
                SegmentOption(30, getString(R.string.interval_30), 1f, 0),
                SegmentOption(60, getString(R.string.interval_60), 1f, 0),
                SegmentOption(120, getString(R.string.interval_120), 1f, 0)
            ),
            Notifier.interval(this),
            enabled = enabled
        ) { minutes ->
            Notifier.setInterval(this, minutes)
            redraw()
        }

        if (!notificationsAllowed()) addBlockedNotice(card, R.string.notif_blocked)
        addText(card, getString(R.string.last_check_format, Notifier.lastCheckLabel(this)), muted = true, size = 13f, topPad = 14)
        pillButton(card, getString(R.string.test_notif)) {
            if (!Notifier.sendTest(this)) {
                Toast.makeText(this, R.string.notif_blocked, Toast.LENGTH_LONG).show()
            }
        }
    }

    // --- Aggiornamenti -------------------------------------------------------------------------

    private fun addUpdatesSection() {
        sectionLabel(getString(R.string.updates_title))
        val card = card()
        addText(card, getString(R.string.update_current, Updates.currentVersion()), size = 15f)

        val status = Updates.status(this)
        val statusLine = when {
            checking -> getString(R.string.update_checking)
            status.status == Updates.STATUS_UP_TO_DATE -> getString(R.string.update_status_uptodate)
            status.status == Updates.STATUS_AVAILABLE -> getString(R.string.update_status_available, status.latest)
            status.status == Updates.STATUS_ERROR -> getString(R.string.update_status_error)
            else -> ""
        }
        if (statusLine.isNotEmpty()) addText(card, statusLine, muted = true, size = 14f, topPad = 6)
        addText(card, getString(R.string.last_check_format, Updates.lastCheckLabel(this)), muted = true, size = 13f, topPad = 4)

        pillButton(card, getString(R.string.update_check_button)) { checkUpdatesNow() }
        if (status.status == Updates.STATUS_AVAILABLE) {
            Updates.savedAvailable(this)?.let { release ->
                pillButton(card, getString(R.string.update_dialog_download)) { showUpdateDialog(release) }
            }
        }

        addText(card, getString(R.string.update_auto_title), size = 15f, topPad = 18)
        segmented(
            card,
            listOf(
                SegmentOption(true, getString(R.string.notif_on), 1f, 0),
                SegmentOption(false, getString(R.string.notif_off), 1f, 0)
            ),
            Updates.isAutoEnabled(this)
        ) { on ->
            Updates.setAutoEnabled(this, on)
            if (!on || !askNotificationPermission(forNews = false)) redraw()
        }

        if (!notificationsAllowed()) addBlockedNotice(card, R.string.update_perm_denied)
    }

    /** Controllo manuale: mostra il caricamento, poi l'esito; se c'è una versione nuova apre la finestra. */
    private fun checkUpdatesNow() {
        if (checking) return
        checking = true
        redraw()
        Thread {
            val result = Updates.check(this)
            runOnUiThread {
                checking = false
                redraw()
                if (result is Updates.CheckResult.Available) {
                    askNotificationPermission(forNews = false)
                    showUpdateDialog(result.release)
                }
            }
        }.start()
    }

    /** Finestra dell'aggiornamento: versione, dimensione e note in testo semplice. Scaricare è una scelta dell'utente. */
    private fun showUpdateDialog(release: Updates.Release) {
        val megabytes = String.format(Locale.getDefault(), "%.1f", release.apkSize / 1024.0 / 1024.0)
        val message = getString(R.string.update_dialog_size, megabytes) + "\n\n" + plainText(release.notes)
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.update_dialog_title, release.version))
            .setMessage(message)
            .setPositiveButton(R.string.update_dialog_download) { _, _ -> startDownload(release) }
            .setNegativeButton(R.string.update_dialog_close, null)
            .show()
    }

    private fun startDownload(release: Updates.Release) {
        // Senza il permesso di installare, Updates guida alle impostazioni giuste; poi l'utente riprova.
        if (!Updates.canInstall(this)) {
            Updates.install(this, release.apkName)
            return
        }
        Updates.download(this, release)
    }

    /** Toglie il markdown più evidente dalle note di release, lasciando il testo. */
    private fun plainText(notes: String): String =
        notes.replace(Regex("(?m)^#+\\s*"), "")
            .replace(Regex("[*`]"), "")
            .replace(Regex("\\[([^\\]]+)\\]\\([^)]+\\)"), "$1")
            .trim()

    // --- Sezioni e fonti -----------------------------------------------------------------------

    private fun addSourcesSection() {
        sectionLabel(getString(R.string.top_bar_title))
        val card = card()
        addText(card, getString(R.string.sources_open), size = 16f, topPad = 0).apply {
            minHeight = pad(48)
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener { startActivity(Intent(this@SettingsActivity, SourcesActivity::class.java)) }
            background = rippleBackground()
        }
    }

    // --- Città -----------------------------------------------------------------------------------

    private fun addCitySection() {
        sectionLabel(getString(R.string.city_title))
        val card = card()
        addText(card, getString(R.string.city_desc), muted = true, size = 13f)
        val input = EditText(this).apply {
            hint = getString(R.string.city_hint)
            setText(Local.override(this@SettingsActivity))
            setTextColor(themeColor(R.attr.app_text))
            setHintTextColor(themeColor(R.attr.app_muted))
            textSize = 16f
            setPadding(pad(4), pad(12), pad(4), pad(12))
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                Local.setOverride(this@SettingsActivity, s?.toString().orEmpty())
            }
        })
        card.addView(input)
    }

    // --- Supporto --------------------------------------------------------------------------------

    private fun addSupportSection() {
        sectionLabel(getString(R.string.support_title))
        val card = card()
        card.gravity = Gravity.CENTER_HORIZONTAL
        // Come la sezione donazioni di Voltly: titolo, testo e due pulsanti affiancati.
        card.addView(TextView(this).apply {
            text = getString(R.string.support_heading)
            gravity = Gravity.CENTER
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(themeColor(R.attr.app_text))
        })
        card.addView(TextView(this).apply {
            text = getString(R.string.support_body)
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(themeColor(R.attr.app_muted))
            setPadding(0, pad(8), 0, 0)
        })
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = pad(16) }
        }
        row.addView(supportButton(getString(R.string.support_paypal)) {
            Support.open(this, Support.PAYPAL_URL)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = pad(6) })
        row.addView(supportButton(getString(R.string.support_kofi)) {
            Support.open(this, Support.KOFI_URL)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = pad(6) })
        card.addView(row)
    }

    private fun supportButton(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        gravity = Gravity.CENTER
        minHeight = pad(52)
        textSize = 16f
        setTypeface(null, Typeface.BOLD)
        setTextColor(themeColor(R.attr.app_segmented_text))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = pad(12).toFloat()
            setColor(themeColor(R.attr.app_segmented_selected))
        }
        setOnClickListener { onClick() }
    }

    private fun supportRow(parent: LinearLayout, title: String, subtitle: String, onClick: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            minimumHeight = pad(56)
            setPadding(0, pad(10), 0, pad(10))
            background = rippleBackground()
            setOnClickListener { onClick() }
        }
        row.addView(TextView(this).apply {
            text = title
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(themeColor(R.attr.app_text))
        })
        row.addView(TextView(this).apply {
            text = subtitle
            textSize = 13f
            setTextColor(themeColor(R.attr.app_muted))
        })
        parent.addView(row)
    }

    // --- Elementi comuni --------------------------------------------------------------------------

    private fun notificationsAllowed(): Boolean = NotificationManagerCompat.from(this).areNotificationsEnabled()

    /**
     * Chiede il permesso di notifiche solo quando l'utente attiva una funzione.
     * Ritorna true se il permesso è stato richiesto: in quel caso la schermata si aggiorna dopo la risposta.
     */
    private fun askNotificationPermission(forNews: Boolean): Boolean {
        val needed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needed) {
            newsAfterPermission = forNews
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return true
        }
        if (forNews) Notifier.enable(this)
        return false
    }

    /** Avviso con il pulsante per aprire le impostazioni di notifica di Android. */
    private fun addBlockedNotice(parent: LinearLayout, messageRes: Int) {
        addText(parent, getString(messageRes), muted = true, size = 13f, topPad = 14)
        pillButton(parent, getString(R.string.open_notif_settings)) {
            val intent = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, packageName)
            startActivity(intent)
        }
    }

    private fun sectionLabel(text: String) {
        content.addView(TextView(this).apply {
            this.text = text
            setTextColor(themeColor(R.attr.app_muted))
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(pad(28), pad(24), pad(28), pad(8))
        })
    }

    /** Scheda con sfondo, bordi da 24dp e padding interno da 20dp. */
    private fun card(): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(this@SettingsActivity, R.drawable.settings_card_bg)
            setPadding(pad(20), pad(20), pad(20), pad(20))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(pad(16), 0, pad(16), 0) }
        }
        content.addView(card)
        return card
    }

    private fun addText(
        parent: LinearLayout,
        value: String,
        muted: Boolean = false,
        size: Float = 15f,
        topPad: Int = 0
    ): TextView {
        val view = TextView(this).apply {
            text = value
            textSize = size
            setTextColor(themeColor(if (muted) R.attr.app_muted else R.attr.app_text))
            setPadding(0, pad(topPad), 0, 0)
        }
        parent.addView(view)
        return view
    }

    /** Pulsante a pillola, pieno come il segmento selezionato. */
    private fun pillButton(parent: LinearLayout, label: String, onClick: () -> Unit) {
        val button = TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            minHeight = pad(48)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(themeColor(R.attr.app_segmented_text))
            setPadding(pad(20), 0, pad(20), 0)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = pad(100).toFloat()
                setColor(themeColor(R.attr.app_segmented_selected))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = pad(12) }
            setOnClickListener { onClick() }
        }
        parent.addView(button)
    }

    private fun <T> segmented(
        parent: LinearLayout,
        options: List<SegmentOption<T>>,
        selected: T?,
        enabled: Boolean = true,
        onSelect: (T) -> Unit
    ) {
        parent.addView(SegmentedSelector.build(this, options, selected, enabled, onSelect).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        })
    }

    private fun rippleBackground(): android.graphics.drawable.Drawable? {
        val attrs = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
        val drawable = attrs.getDrawable(0)
        attrs.recycle()
        return drawable
    }

    private fun pad(dp: Int): Int = (dp * density).toInt()

    private fun themeColor(attr: Int): Int {
        val value = TypedValue()
        theme.resolveAttribute(attr, value, true)
        return value.data
    }
}
