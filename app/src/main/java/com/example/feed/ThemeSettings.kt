package com.example.feed

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

/**
 * Preferenza del tema:
 * - Chiaro: sempre chiaro.
 * - Scuro: sempre scuro.
 * - Automatico (predefinito): scuro, anche se il telefono è impostato su chiaro.
 */
object ThemeSettings {
    const val CHOICE_AUTO = 0
    const val CHOICE_LIGHT = 1
    const val CHOICE_DARK = 2

    private const val PREFS = "settings"
    private const val KEY = "theme_choice"

    fun get(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY, CHOICE_AUTO)

    fun set(context: Context, choice: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY, choice)
            .apply()
    }

    /** Applica il tema salvato. Va chiamato prima di setContentView. */
    fun apply(context: Context) {
        AppCompatDelegate.setDefaultNightMode(
            when (get(context)) {
                CHOICE_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                // Automatico e Scuro restano entrambi scuri, indipendentemente dal sistema.
                else -> AppCompatDelegate.MODE_NIGHT_YES
            }
        )
    }
}
