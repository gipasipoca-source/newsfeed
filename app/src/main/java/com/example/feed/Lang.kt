package com.example.feed

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

/**
 * Lingua effettiva dell'app. È l'unica funzione usata da interfaccia, feed, notifiche, worker e lettore.
 * Automatico segue il telefono: italiano = it, qualsiasi altra lingua = en (fallback).
 * Italiano e English manuali restano salvati e forzano app e notizie.
 */
object Lang {

    const val AUTO = "auto"
    const val IT = "it"
    const val EN = "en"

    private const val PREFS = "settings"
    private const val KEY_MODE = "language_mode"

    fun mode(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MODE, AUTO) ?: AUTO

    fun setMode(context: Context, mode: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_MODE, mode).apply()
    }

    /** Lingua in uso: "it" oppure "en". */
    fun effective(context: Context): String = when (mode(context)) {
        IT -> IT
        EN -> EN
        // Si legge la lingua di sistema, non quella già applicata al contesto dell'app.
        else -> if (systemLanguage() == IT) IT else EN
    }

    private fun systemLanguage(): String =
        Resources.getSystem().configuration.locales.get(0).language

    /** Contesto con la lingua effettiva: va usato in attachBaseContext e nei worker. */
    fun wrap(base: Context): Context {
        val config = Configuration(base.resources.configuration)
        config.setLocale(Locale(effective(base)))
        return base.createConfigurationContext(config)
    }

    /** Testo localizzato, con la lingua effettiva anche fuori dalle Activity. */
    fun text(context: Context, id: Int): String = wrap(context).getString(id)

    fun text(context: Context, id: Int, vararg args: Any): String = wrap(context).getString(id, *args)
}
