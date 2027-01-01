package ua.svitlo.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

private const val OFFICIAL_MAP = "https://map.ukrainealarm.com/"

/** The "Карта тривог" screen: the official map, or the simple one drawn by the app. */
@Composable
fun AlarmsScreen() {
    var simple by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(false to R.string.map_official, true to R.string.map_simple).forEach { (value, label) ->
                FilterChip(
                    selected = simple == value, onClick = { simple = value },
                    label = { Text(stringResource(label)) }, modifier = Modifier.weight(1f)
                )
            }
        }
        if (simple) AlarmMapScreen() else OfficialMap()
    }
}

/** Signing in with Дія and similar links must reach the app that handles them. */
private fun openOutside(ctx: Context, url: Uri) {
    runCatching {
        val intent = if (url.scheme == "intent") Intent.parseUri(url.toString(), Intent.URI_INTENT_SCHEME).apply {
            // A page must not choose which component of an app gets started.
            addCategory(Intent.CATEGORY_BROWSABLE)
            component = null
            selector = null
        } else Intent(Intent.ACTION_VIEW, url)
        ctx.startActivity(intent)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun OfficialMap() {
    val ctx = LocalContext.current
    var view by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    // The phone's Back returns from the sign-in pages to the map.
    BackHandler(enabled = canGoBack) { view?.goBack() }

    Column(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f),
            factory = { context ->
                WebView(context).apply {
                    // Without an explicit size the page sees a window of zero height and draws no map.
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
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val url = request.url
                            val web = url.scheme == "https" || url.scheme == "http"
                            if (web && url.host?.endsWith("diia.app") != true) return false
                            openOutside(context, url)
                            return true
                        }

                        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                            canGoBack = view.canGoBack()
                        }
                    }
                    loadUrl(OFFICIAL_MAP)
                    view = this
                }
            },
            onRelease = { CookieManager.getInstance().flush(); it.destroy() }
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { view?.loadUrl(OFFICIAL_MAP) }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.refresh))
            }
            OutlinedButton(onClick = { openOutside(ctx, Uri.parse(OFFICIAL_MAP)) }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.map_browser))
            }
        }
    }
}
