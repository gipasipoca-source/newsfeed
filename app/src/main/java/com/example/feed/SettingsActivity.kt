package com.example.feed

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.content.Intent
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.Toast
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat

class SettingsActivity : AppCompatActivity() {

    private lateinit var notifSwitch: SwitchCompat

    // Su Android 13 e successivi le notifiche richiedono il permesso.
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                Notifier.enable(this)
            } else {
                notifSwitch.isChecked = false
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeSettings.apply(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        findViewById<TextView>(R.id.back).setOnClickListener { finish() }
        ThemeSettings.styleTitle(this, findViewById(R.id.page_title))

        val group = findViewById<RadioGroup>(R.id.theme_group)
        val idByChoice = mapOf(
            ThemeSettings.CHOICE_LIGHT to R.id.radio_light,
            ThemeSettings.CHOICE_DARK to R.id.radio_dark,
            ThemeSettings.CHOICE_AUTO to R.id.radio_auto,
            ThemeSettings.CHOICE_AMOLED to R.id.radio_amoled,
            ThemeSettings.CHOICE_NEWSPAPER to R.id.radio_newspaper
        )

        // Imposta la scelta attuale prima di collegare il listener.
        group.check(idByChoice[ThemeSettings.get(this)] ?: R.id.radio_auto)

        group.setOnCheckedChangeListener { _, checkedId ->
            val choice = idByChoice.entries.firstOrNull { it.value == checkedId }?.key
                ?: ThemeSettings.CHOICE_AUTO
            ThemeSettings.set(this, choice)
            // Ricrea la schermata: onCreate applica il nuovo tema (anche AMOLED, che non cambia la modalità notte).
            recreate()
        }

        val intervalGroup = findViewById<RadioGroup>(R.id.interval_group)
        val idByInterval = mapOf(
            15 to R.id.radio_15,
            30 to R.id.radio_30,
            60 to R.id.radio_60,
            120 to R.id.radio_120
        )
        intervalGroup.check(idByInterval[Notifier.interval(this)] ?: R.id.radio_30)
        intervalGroup.setOnCheckedChangeListener { _, checkedId ->
            val minutes = idByInterval.entries.firstOrNull { it.value == checkedId }?.key
                ?: Notifier.DEFAULT_INTERVAL
            Notifier.setInterval(this, minutes)
        }

        // Città per la sezione locale: se piena sostituisce la posizione, se vuota è automatica.
        findViewById<EditText>(R.id.city_override).apply {
            setText(Local.override(this@SettingsActivity))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    Local.setOverride(this@SettingsActivity, s?.toString().orEmpty())
                }
            })
        }

        // Sezioni e fonti: si gestiscono nella loro pagina.
        findViewById<TextView>(R.id.open_sources).setOnClickListener {
            startActivity(Intent(this, SourcesActivity::class.java))
        }

        // Diagnostica: ora dell'ultimo controllo e notifica di prova.
        findViewById<TextView>(R.id.last_check).text = "Ultimo controllo: " + Notifier.lastCheckLabel(this)
        findViewById<TextView>(R.id.test_notif).setOnClickListener {
            if (!Notifier.sendTest(this)) {
                Toast.makeText(
                    this,
                    "Notifiche bloccate per Feed: attivale nelle impostazioni di Android",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        notifSwitch = findViewById(R.id.notif_switch)
        notifSwitch.isChecked = Notifier.isEnabled(this)
        notifSwitch.setOnCheckedChangeListener { _, checked ->
            if (checked) {
                val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                if (needsPermission) {
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    Notifier.enable(this)
                }
            } else {
                Notifier.disable(this)
            }
        }
    }
}
