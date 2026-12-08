package com.ufuk.cevirmen

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import org.json.JSONObject

// Baska bir uygulamada metin secip menuden "Cevir" denince acilan kucuk pencere.
// Metin degistirilebilir bir alandaysa "Yerlestir" ile ceviri secili metnin yerine yazilir.
class ProcessTextActivity : ComponentActivity() {

    private lateinit var web: WebView
    private var text: String = ""
    private var readOnly = true
    private var delivered = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
        readOnly = intent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false)
        if (text.isBlank()) {
            finish()
            return
        }

        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        // Yuvarlak koseler icin kapsayici
        val container = FrameLayout(this)
        container.setBackgroundResource(R.drawable.popup_bg)
        container.clipToOutline = true

        web = WebView(this)
        web.setBackgroundColor(Color.TRANSPARENT)
        container.addView(
            web,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        setContentView(container)

        // Ekranin altinda, tam genislikte, yuksekligin yaklasik %65'i kadar
        val height = (resources.displayMetrics.heightPixels * 0.65f).toInt()
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, height)
        window.setGravity(Gravity.BOTTOM)

        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.userAgentString = web.settings.userAgentString + " CevirmenApp/1"
        web.addJavascriptInterface(Bridge(), "CevirmenNative")

        web.webViewClient = object : WebViewClientCompat() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                loader.shouldInterceptRequest(request.url)

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (request.url.host == "appassets.androidplatform.net") return false
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, request.url))
                } catch (_: Exception) {
                }
                return true
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (delivered) return
                delivered = true
                web.evaluateJavascript(
                    "window.cevirmenSetText && window.cevirmenSetText(" + JSONObject.quote(text) + ")",
                    null
                )
            }
        }

        // Geri tusu: dil paneli aciksa onu kapatir, degilse pencereyi kapatir
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                web.evaluateJavascript("(window.cevirmenPopupBack && window.cevirmenPopupBack()) ? 'y' : 'n'") { r ->
                    if (r == null || !r.contains("y")) finish()
                }
            }
        })

        web.loadUrl("https://appassets.androidplatform.net/assets/index.html#popup")
    }

    inner class Bridge {
        private val clipboard: ClipboardManager
            get() = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

        @JavascriptInterface
        fun canReplace(): Boolean = !readOnly

        @JavascriptInterface
        fun replace(t: String) {
            runOnUiThread {
                setResult(android.app.Activity.RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, t))
                finish()
            }
        }

        @JavascriptInterface
        fun close() {
            runOnUiThread { finish() }
        }

        @JavascriptInterface
        fun paste(): String {
            return try {
                clipboard.primaryClip?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)?.coerceToText(this@ProcessTextActivity)?.toString() ?: ""
            } catch (_: Exception) {
                ""
            }
        }

        @JavascriptInterface
        fun copy(t: String) {
            try {
                clipboard.setPrimaryClip(ClipData.newPlainText("Çeviri", t))
            } catch (_: Exception) {
            }
        }

        // Kucuk pencerede durum cubugu yok; sadece arka plan
        @JavascriptInterface
        fun setDark(dark: Boolean) {
        }
    }
}
