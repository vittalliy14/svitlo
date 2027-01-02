package ua.svitlo.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

/** A map website shown inside the app; [cookies] is where its data is kept. */
/** [script] is a file in assets that is run on the loaded page. */
private class Site(val url: String, val cookies: String, val script: String? = null)

private val NEPTUN = Site("https://neptun.in.ua/", "neptun_cookies", "neptun.js")
private val OFFICIAL = Site("https://map.ukrainealarm.com/", "map_cookies")

/** The "Карта тривог" screen: Neptun, the official map, or the short one drawn by the app. */
@Composable
fun AlarmsScreen(onThreats: () -> Unit) {
    val prefs = Store(LocalContext.current).prefs
    var tab by remember { mutableIntStateOf(prefs.getInt("map_tab", 0)) }
    Column(Modifier.fillMaxSize()) {
        Hero(3, Modifier.padding(horizontal = 8.dp), short = true)
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(R.string.map_neptun, R.string.map_official, R.string.map_simple).forEachIndexed { i, label ->
                FilterChip(
                    selected = tab == i,
                    onClick = { tab = i; prefs.edit().putInt("map_tab", i).apply() },
                    label = { Text(stringResource(label), maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        // Each site gets its own view.
        key(tab) {
            when (tab) {
                0 -> SiteMap(NEPTUN, onThreats)
                1 -> SiteMap(OFFICIAL, onThreats)
                else -> AlarmMapScreen(onThreats)
            }
        }
    }
}

/**
 * WebView writes cookies to disk with a delay and forgets the ones without an expiry date when the
 * app is closed, so the map's cookies are also kept in the app's settings.
 */
private fun saveCookies(ctx: Context, site: Site) {
    val manager = CookieManager.getInstance()
    Store(ctx).cookies.edit().putString(site.cookies, manager.getCookie(site.url).orEmpty()).apply()
    manager.flush()
}

private fun restoreCookies(ctx: Context, site: Site) {
    val manager = CookieManager.getInstance()
    val present = manager.getCookie(site.url).orEmpty().split("; ").map { it.substringBefore('=') }.toSet()
    Store(ctx).cookies.getString(site.cookies, "").orEmpty().split("; ")
        .filter { '=' in it && it.substringBefore('=') !in present }
        .forEach { manager.setCookie(site.url, "$it; Path=/; Secure; Max-Age=2592000") }
}

/** Signing in with Дія and similar links must reach the app that handles them. */
private fun openOutside(ctx: Context, url: Uri) {
    runCatching {
        val intent = if (url.scheme == "intent") Intent.parseUri(url.toString(), Intent.URI_INTENT_SCHEME).apply {
            // A page must not choose which component of an app gets started.
            addCategory(Intent.CATEGORY_BROWSABLE)
            component = null
            selector = null
            // Nor may it pass flags that would hand over access to the app's files.
            flags = 0
        } else Intent(Intent.ACTION_VIEW, url)
        ctx.startActivity(intent)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SiteMap(site: Site, onThreats: () -> Unit) {
    val ctx = LocalContext.current
    var view by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    // A page with a script stays covered until the script reports that it has finished.
    var ready by remember { mutableStateOf(site.script == null) }
    var load by remember { mutableIntStateOf(0) }
    LaunchedEffect(load) {
        if (site.script == null) return@LaunchedEffect
        // No longer than 15 seconds: a map without TV mode is better than no map.
        repeat(50) {
            delay(300)
            view?.evaluateJavascript("window.xsvitloReady === true") { if (it == "true") ready = true }
            if (ready) return@LaunchedEffect
        }
        ready = true
    }
    // The phone's Back returns from the sign-in pages to the map.
    BackHandler(enabled = canGoBack) { view?.goBack() }
    // Saves when the app is minimised or closed from the recent apps list.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) saveCookies(ctx, site)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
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
                        settings.allowContentAccess = false
                        // The map sites are never told where the phone is.
                        settings.setGeolocationEnabled(false)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val url = request.url
                                val web = url.scheme == "https" || url.scheme == "http"
                                if (web && url.host?.endsWith("diia.app") != true) return false
                                // A page must not start another app by itself, only after a tap.
                                if (request.hasGesture()) openOutside(context, url)
                                return true
                            }

                            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                if (site.script != null) { ready = false; load++ }
                            }

                            override fun onPageFinished(view: WebView, url: String?) {
                                saveCookies(context, site)
                                if (site.script != null && url?.startsWith(site.url) == true) view.evaluateJavascript(
                                    context.assets.open(site.script).bufferedReader().readText(), null
                                )
                            }

                            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                                canGoBack = view.canGoBack()
                            }
                        }
                        restoreCookies(context, site)
                        loadUrl(site.url)
                        view = this
                    }
                },
                onRelease = { saveCookies(it.context, site); it.destroy() }
            )
            if (!ready) Surface(Modifier.fillMaxSize()) {
                Column(verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.map_loading))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { view?.loadUrl(site.url) }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.refresh))
            }
            OutlinedButton(onClick = onThreats, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text(stringResource(R.string.threats))
            }
        }
    }
}
