package com.example.feed

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/** Link di supporto: costanti in un unico punto. Si aprono sempre fuori dall'app, mai in WebView. */
object Support {

    const val PAYPAL_URL = "https://paypal.me/SimonePola92"
    const val KOFI_URL = "https://ko-fi.com/simonepola"

    /** Apre il link con l'app del servizio o il browser. Se non c'è nessuna app, avvisa. */
    fun open(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, Lang.text(context, R.string.no_app_for_link), Toast.LENGTH_LONG).show()
        }
    }
}
