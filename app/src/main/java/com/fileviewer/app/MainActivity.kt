package com.fileviewer.app
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Base64
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader

class MainActivity : Activity() {
  private lateinit var web: WebView
  private var pending: Intent? = null
  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    val loader = WebViewAssetLoader.Builder()
      .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this)).build()
    web = WebView(this)
    web.settings.javaScriptEnabled = true
    web.settings.domStorageEnabled = true
    web.webViewClient = object : WebViewClient() {
      override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? =
        loader.shouldInterceptRequest(r.url)
      override fun onPageFinished(v: WebView, u: String) { pending?.let { open(it); pending = null } }
    }
    setContentView(web)
    pending = intent
    web.loadUrl("https://appassets.androidplatform.net/assets/viewer/index.html")
  }
  override fun onNewIntent(i: Intent) { super.onNewIntent(i); open(i) }
  private fun open(i: Intent) {
    val uri = i.data ?: return
    val mime = contentResolver.getType(uri) ?: ""
    val bytes = contentResolver.openInputStream(uri)?.readBytes() ?: return
    val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
    web.evaluateJavascript("openFile('$mime','$b64')", null)
  }
}
