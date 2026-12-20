package com.bharti.pro.web

import android.annotation.SuppressLint
import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast

/** HTML ka print (Android print / PDF): WebView bina screen par dikhaye (Android docs wala tarika). */
object HtmlPrinter {
    private var keep: WebView? = null // print khatam hone tak WebView zinda rahe

    @SuppressLint("SetJavaScriptEnabled")
    fun print(ctx: Context, job: String, html: String, media: PrintAttributes.MediaSize = PrintAttributes.MediaSize.ISO_A4, base: String = "https://bhartikharghar-pixel.github.io/bharti/") {
        val w = WebView(ctx)
        w.settings.javaScriptEnabled = true
        w.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                try {
                    val pm = ctx.getSystemService(Context.PRINT_SERVICE) as PrintManager
                    pm.print(job, view.createPrintDocumentAdapter(job), PrintAttributes.Builder().setMediaSize(media).build())
                } catch (e: Exception) { Toast.makeText(ctx, "Print nahi hua: ${e.message}", Toast.LENGTH_LONG).show() }
            }
        }
        keep = w
        w.loadDataWithBaseURL(base, html, "text/html", "utf-8", null)
    }
}
