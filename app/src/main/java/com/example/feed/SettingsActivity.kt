package com.example.feed

import android.os.Bundle
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class SettingsActivity : AppCompatActivity() {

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
    }
}
