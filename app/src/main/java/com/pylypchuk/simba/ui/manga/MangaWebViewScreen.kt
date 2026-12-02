package com.pylypchuk.simba.ui.manga

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import com.pylypchuk.simba.R
import com.pylypchuk.simba.manga.Extensions
import com.pylypchuk.simba.manga.MangaRuntime
import eu.kanade.tachiyomi.source.online.HttpSource

/**
 * Сайт джерела у вбудованому браузері: тут можна пройти перевірку Cloudflare чи увійти —
 * кукі спільні з мережевим клієнтом розширень.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MangaWebViewScreen(url: String, sourceId: Long, onBack: () -> Unit) {
    var web by remember { mutableStateOf<WebView?>(null) }
    var title by remember { mutableStateOf(url) }
    var progress by remember { mutableIntStateOf(0) }
    val source = remember(sourceId) { Extensions.source(sourceId) as? HttpSource }

    BackHandler {
        val w = web
        if (w != null && w.canGoBack()) w.goBack() else onBack()
    }

    Scaffold(
        topBar = {
            MangaTopBar(title, onBack, subtitle = stringResource(R.string.m_webview_hint)) {
                IconButton(onClick = { web?.reload() }) { Icon(Icons.Filled.Refresh, stringResource(R.string.m_refresh)) }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.userAgentString = source?.headers?.get("User-Agent")
                            ?: MangaRuntime.network.defaultUserAgentProvider()
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView, url: String) {
                                title = view.title?.takeIf { it.isNotBlank() } ?: url
                                CookieManager.getInstance().flush()
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView, newProgress: Int) {
                                progress = newProgress
                            }
                        }
                        val headers = source?.headers?.toMultimap()?.mapValues { it.value.joinToString(",") }.orEmpty()
                        loadUrl(url, headers)
                        web = this
                    }
                },
                onRelease = { it.destroy() },
                modifier = Modifier.fillMaxSize(),
            )
            if (progress in 1..99) {
                LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter))
            }
        }
    }
}
