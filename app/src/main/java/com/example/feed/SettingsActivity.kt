package com.example.feed

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.RadioGroup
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

        val group = findViewById<RadioGroup>(R.id.theme_group)
        val idByChoice = mapOf(
            ThemeSettings.CHOICE_LIGHT to R.id.radio_light,
            ThemeSettings.CHOICE_DARK to R.id.radio_dark,
            ThemeSettings.CHOICE_AUTO to R.id.radio_auto
        )

        // Imposta la scelta attuale prima di collegare il listener.
        group.check(idByChoice[ThemeSettings.get(this)] ?: R.id.radio_auto)

        group.setOnCheckedChangeListener { _, checkedId ->
            val choice = idByChoice.entries.firstOrNull { it.value == checkedId }?.key
                ?: ThemeSettings.CHOICE_AUTO
            ThemeSettings.set(this, choice)
            // Cambiando il tema l'activity viene ricreata con i nuovi colori.
            ThemeSettings.apply(this)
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
