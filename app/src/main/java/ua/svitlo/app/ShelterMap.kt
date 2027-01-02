package ua.svitlo.app

import android.annotation.SuppressLint
import android.content.Intent
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/** The map library and the tiles are asked for in the name of the project's own address. */
private const val BASE = "https://vittalliy14.github.io/svitlo/"

/** Shelters marked in OpenStreetMap, around the centre of the chosen region at first. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ShelterMap(region: String, attempt: Int, modifier: Modifier) {
    val (lat, lon) = CENTRES[REGIONS.indexOf(region)]
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                )
                settings.javaScriptEnabled = true
                settings.allowFileAccess = false
                settings.userAgentString = settings.userAgentString + " XSvitlo (github.com/vittalliy14/svitlo)"
                // Links such as "Маршрут" open in the maps app.
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                        return true
                    }
                }
            }
        },
        update = { web ->
            // Loaded once, and again only when asked to.
            if (web.tag != attempt) {
                web.tag = attempt
                val page = web.context.assets.open("shelters.html").bufferedReader().readText()
                web.loadDataWithBaseURL("$BASE#lat=$lat&lon=$lon", page, "text/html", "utf-8", null)
            }
        },
        onRelease = { it.destroy() }
    )
}

/** A shelter map made by someone else, shown as a web page. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ShelterSite(url: String, attempt: Int, modifier: Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                )
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.allowFileAccess = false
                // Web pages stay here; routes, phone numbers and app links go to their apps.
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val to = request.url
                        if (to.scheme == "https" && !to.path.orEmpty().startsWith("/maps/dir")) return false
                        if (to.scheme in listOf("https", "http", "geo", "tel"))
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, to)) }
                        return true
                    }
                }
            }
        },
        update = { web ->
            if (web.tag != url + attempt) {
                web.tag = url + attempt
                web.loadUrl(url)
            }
        },
        onRelease = { it.destroy() }
    )
}
