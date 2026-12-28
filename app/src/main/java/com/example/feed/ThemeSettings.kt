package com.example.feed

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate

/**
 * Preferenza del tema:
 * - Chiaro: sempre chiaro.
 * - Scuro: sempre scuro.
 * - AMOLED: scuro con nero puro.
 * - Automatico (predefinito): segue il tema del sistema.
 * - Newspaper: carta e titoli serif; chiaro o scuro in base al sistema.
 */
object ThemeSettings {
    const val CHOICE_AUTO = 0
    const val CHOICE_LIGHT = 1
    const val CHOICE_DARK = 2
    const val CHOICE_AMOLED = 3
    const val CHOICE_NEWSPAPER = 4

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

    fun isNewspaper(context: Context): Boolean = get(context) == CHOICE_NEWSPAPER

    /** Applica il tema salvato. Va chiamato prima di setContentView. */
    fun apply(context: Context) {
        val choice = get(context)
        if (context is Activity) {
            val systemNight = (context.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            context.setTheme(
                when (choice) {
                    CHOICE_AMOLED -> R.style.Theme_Feed_Amoled
                    CHOICE_NEWSPAPER ->
                        if (systemNight) R.style.Theme_Feed_NewspaperDark else R.style.Theme_Feed_Newspaper
                    else -> R.style.Theme_Feed
                }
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

    /** Titoli in serif con il tema Newspaper, in sans-serif con gli altri temi. */
    fun styleTitle(context: Context, view: TextView, bold: Boolean = true) {
        val style = if (bold) Typeface.BOLD else Typeface.NORMAL
        val family = if (isNewspaper(context)) "serif" else "sans-serif"
        view.typeface = Typeface.create(family, style)
    }
}
