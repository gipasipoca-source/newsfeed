package com.example.feed

import android.app.Activity
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

/**
 * Preferenza del tema:
 * - Chiaro: sempre chiaro.
 * - Scuro: sempre scuro.
 * - AMOLED: scuro con nero puro.
 * - Automatico (predefinito): segue il tema del sistema.
 */
object ThemeSettings {
    const val CHOICE_AUTO = 0
    const val CHOICE_LIGHT = 1
    const val CHOICE_DARK = 2
    const val CHOICE_AMOLED = 3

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
        val choice = get(context)
        if (context is Activity) {
            context.setTheme(
                if (choice == CHOICE_AMOLED) R.style.Theme_Feed_Amoled else R.style.Theme_Feed
            )
        }
        AppCompatDelegate.setDefaultNightMode(
            when (choice) {
                CHOICE_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                CHOICE_DARK, CHOICE_AMOLED -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }
}
