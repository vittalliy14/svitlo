package ua.svitlo.app

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/** The free all-Ukraine map widget; it checks for changes by itself every 30 seconds while on screen. */
private const val MAP_HOST = "alerts.na-agency.com"
private const val MAP_URL = "https://$MAP_HOST/widget?type=ua&theme="

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AlarmMapScreen() {
    val url = MAP_URL + if (isSystemInDarkTheme()) "dark" else "light"
    var attempt by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (failed) Text(stringResource(R.string.map_failed), color = MaterialTheme.colorScheme.error)
        // A new attempt makes a new view, which loads the page again.
        key(attempt) {
            AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        webViewClient = object : WebViewClient() {
                            // Links that lead elsewhere open in the browser.
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                if (request.url.host == MAP_HOST && request.url.path == "/widget") return false
                                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                                return true
                            }

                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                if (request.isForMainFrame) failed = true
                            }
                        }
                        loadUrl(url)
                    }
                },
                onRelease = { it.destroy() }
            )
        }
        Text(stringResource(R.string.map_warning), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        val ctx = androidx.compose.ui.platform.LocalContext.current
        TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://$MAP_HOST"))) } }) {
            Text("Карта повітряних тривог — $MAP_HOST")
        }
        OutlinedButton(onClick = { failed = false; attempt++ }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.refresh))
        }
    }
}
