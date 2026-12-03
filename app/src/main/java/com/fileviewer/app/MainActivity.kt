package com.fileviewer.app
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import org.json.JSONArray
import org.json.JSONObject
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.net.URL

class MainActivity : Activity() {
  private lateinit var web: WebView
  private var pending: Intent? = null
  private var curUri: Uri? = null
  private var curMime = "application/octet-stream"

  inner class Bridge {
    @JavascriptInterface fun pickFile() {
      runOnUiThread {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "*/*"
        startActivityForResult(i, 1)
      }
    }
    @JavascriptInterface fun pickFolder() {
      runOnUiThread { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), 2) }
    }
    @JavascriptInterface fun openUri(u: String) { runOnUiThread { openDoc(Uri.parse(u)) } }
    @JavascriptInterface fun checkUpdate() {
      Thread {
        try {
          val j = JSONObject(URL("https://api.github.com/repos/agrim16/fileviewer/releases/latest").readText())
          val tag = j.getString("tag_name").removePrefix("v").toInt()
          @Suppress("DEPRECATION") val cur = packageManager.getPackageInfo(packageName, 0).versionCode
          val url = j.getJSONArray("assets").getJSONObject(0).getString("browser_download_url")
          if (tag > cur) runOnUiThread { web.evaluateJavascript("updateAvailable($tag,${JSONObject.quote(url)})", null) }
        } catch (e: Exception) {}
      }.start()
    }
    @JavascriptInterface fun installUpdate(u: String) {
      Thread {
        try {
          val f = File(cacheDir, "update.apk")
          URL(u).openStream().use { i -> f.outputStream().use { o -> i.copyTo(o) } }
          runOnUiThread {
            if (!packageManager.canRequestPackageInstalls()) {
              startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            } else {
              val uri = FileProvider.getUriForFile(this@MainActivity, "com.fileviewer.app.fileprovider", f)
              val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
              i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
              startActivity(i)
            }
          }
        } catch (e: Exception) {
          runOnUiThread { web.evaluateJavascript("alert('Update failed')", null) }
        }
      }.start()
    }
    @JavascriptInterface fun listDir(tree: String, id: String) {
      runOnUiThread { listDirInternal(Uri.parse(tree), id, false) }
    }
  }

  private fun serve(): WebResourceResponse? {
    val u = curUri ?: return null
    return try { WebResourceResponse(curMime, null, contentResolver.openInputStream(u)) } catch (e: Exception) { null }
  }

  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    val loader = WebViewAssetLoader.Builder()
      .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
      .addPathHandler("/file/", WebViewAssetLoader.PathHandler { _ -> serve() })
      .build()
    web = WebView(this)
    web.settings.javaScriptEnabled = true
    web.settings.domStorageEnabled = true
    web.settings.setSupportZoom(true)
    web.settings.builtInZoomControls = true
    web.settings.displayZoomControls = false
    web.settings.mediaPlaybackRequiresUserGesture = false
    web.addJavascriptInterface(Bridge(), "Android")
    web.webViewClient = object : WebViewClient() {
      override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? =
        loader.shouldInterceptRequest(r.url)
      override fun onPageFinished(v: WebView, u: String) {
        pending?.data?.let { openDoc(it) }
        pending = null
      }
    }
    setContentView(web)
    pending = intent
    web.loadUrl("https://appassets.androidplatform.net/assets/viewer/index.html")
  }

  override fun onNewIntent(i: Intent) { super.onNewIntent(i); i.data?.let { openDoc(it) } }

  override fun onBackPressed() {
    web.evaluateJavascript("goBack()") { r -> if (r != "true") finish() }
  }

  override fun onActivityResult(req: Int, res: Int, d: Intent?) {
    super.onActivityResult(req, res, d)
    val u = d?.data
    if (res != RESULT_OK || u == null) return
    try { contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: Exception) {}
    if (req == 1) openDoc(u) else listDirInternal(u, DocumentsContract.getTreeDocumentId(u), true)
  }

  private fun nameOf(u: Uri): String {
    try {
      contentResolver.query(u, null, null, null, null)?.use { c ->
        val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (c.moveToFirst() && i >= 0) return c.getString(i)
      }
    } catch (e: Exception) {}
    return u.lastPathSegment ?: "file"
  }

  private fun openDoc(u: Uri) {
    curUri = u
    curMime = contentResolver.getType(u) ?: "application/octet-stream"
    val j = JSONObject().put("name", nameOf(u)).put("mime", curMime).put("uri", u.toString())
    web.evaluateJavascript("openFile($j)", null)
  }

  private fun listDirInternal(tree: Uri, id: String, root: Boolean) {
    val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
    val arr = JSONArray()
    val cols = arrayOf(
      DocumentsContract.Document.COLUMN_DOCUMENT_ID,
      DocumentsContract.Document.COLUMN_DISPLAY_NAME,
      DocumentsContract.Document.COLUMN_MIME_TYPE)
    contentResolver.query(kids, cols, null, null, null)?.use { c ->
      while (c.moveToNext()) {
        val did = c.getString(0)
        val mime = c.getString(2) ?: ""
        arr.put(JSONObject()
          .put("id", did).put("name", c.getString(1)).put("mime", mime)
          .put("dir", mime == DocumentsContract.Document.MIME_TYPE_DIR)
          .put("uri", DocumentsContract.buildDocumentUriUsingTree(tree, did).toString()))
      }
    }
    web.evaluateJavascript(
      "showFolder($arr,${JSONObject.quote(tree.toString())},${JSONObject.quote(id)},$root)", null)
  }
}
