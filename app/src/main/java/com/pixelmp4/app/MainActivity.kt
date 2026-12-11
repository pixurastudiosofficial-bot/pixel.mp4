package com.pixelmp4.app

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.widget.Toast
import android.app.Activity
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var web: WebView
    private val executor = Executors.newFixedThreadPool(4)
    private val allowedSearchHosts = setOf(
        "archive.org", "www.archive.org", "youtube.googleapis.com",
        "inv.nadeko.net", "invidious.nerdvpn.de",
        "yt.chocolatemoo53.com", "invidious.tiekoetter.com"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        setContentView(web)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = true
        web.settings.allowContentAccess = true
        web.settings.mediaPlaybackRequiresUserGesture = true
        web.webChromeClient = WebChromeClient()
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                if (uri.scheme == "file" && uri.path?.startsWith("/android_asset/") == true) return false
                if (uri.scheme == "https" || uri.scheme == "http") {
                    startActivity(Intent(Intent.ACTION_VIEW, uri))
                }
                return true
            }
        }
        web.addJavascriptInterface(PixelBridge(this, web), "PixelNative")
        web.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            enqueueDownload(url, null, mimeType)
        }
        web.loadUrl("file:///android_asset/index.html")
    }

    inner class PixelBridge(private val context: Context, private val view: WebView) {
        @JavascriptInterface
        fun download(rawUrl: String, fileName: String, mime: String): Boolean {
            return try { enqueueDownload(rawUrl, fileName, mime); true }
            catch (_: Exception) { false }
        }

        @JavascriptInterface
        fun requestJson(rawUrl: String, callbackId: String) {
            executor.execute {
                var connection: HttpURLConnection? = null
                try {
                    val uri = Uri.parse(rawUrl)
                    val host = uri.host?.lowercase() ?: throw IllegalArgumentException("Geçersiz sunucu")
                    if (uri.scheme != "https" || allowedSearchHosts.none { host == it || host.endsWith(".$it") }) {
                        throw SecurityException("Bu arama sunucusuna izin verilmiyor")
                    }
                    connection = URL(rawUrl).openConnection() as HttpURLConnection
                    connection.connectTimeout = 7000
                    connection.readTimeout = 9000
                    connection.requestMethod = "GET"
                    connection.setRequestProperty("Accept", "application/json")
                    connection.setRequestProperty("User-Agent", "PixelMp4-Android/1.0")
                    val code = connection.responseCode
                    if (code !in 200..299) throw IllegalStateException("HTTP $code")
                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    callback(callbackId, true, body)
                } catch (e: Exception) {
                    callback(callbackId, false, e.message ?: "Ağ isteği başarısız")
                } finally { connection?.disconnect() }
            }
        }

        private fun callback(id: String, ok: Boolean, body: String) {
            val idJs = JSONObject.quote(id)
            val bodyJs = JSONObject.quote(body)
            view.post {
                view.evaluateJavascript(
                    "(function(){var c=window.__pixelNativeCallbacks&&window.__pixelNativeCallbacks[$idJs];if(c){delete window.__pixelNativeCallbacks[$idJs];c($ok,$bodyJs);}})();",
                    null
                )
            }
        }
    }

    private fun enqueueDownload(rawUrl: String, suggestedName: String?, mime: String?) {
        val uri = Uri.parse(rawUrl)
        require(uri.scheme == "https") { "Güvenlik için yalnızca HTTPS bağlantıları indirilebilir" }
        val host = uri.host?.lowercase().orEmpty()
        require(host.isNotBlank()) { "Geçersiz adres" }
        // This app downloads direct media files and openly downloadable archive files only.
        require(host != "youtube.com" && !host.endsWith(".youtube.com") &&
                host != "youtu.be" && host != "googlevideo.com" && !host.endsWith(".googlevideo.com")) {
            "YouTube akışları doğrudan indirme için desteklenmiyor. YouTube'un resmî çevrimdışı özelliğini kullan."
        }
        val request = DownloadManager.Request(uri)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, sanitizeName(suggestedName ?: uri.lastPathSegment ?: "pixel-media"))
            .setTitle(sanitizeName(suggestedName ?: uri.lastPathSegment ?: "Pixel.mp4 medya"))
            .setDescription("Pixel.mp4 tarafından indiriliyor")
        if (!mime.isNullOrBlank()) request.setMimeType(mime)
        val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        manager.enqueue(request)
        runOnUiThread { Toast.makeText(this, "İndirme Android İndirme Yöneticisi'ne eklendi", Toast.LENGTH_SHORT).show() }
    }

    private fun sanitizeName(value: String): String = value.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(140)

    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        executor.shutdownNow()
        if (::web.isInitialized) web.destroy()
        super.onDestroy()
    }
}
