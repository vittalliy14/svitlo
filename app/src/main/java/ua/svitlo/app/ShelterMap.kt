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
