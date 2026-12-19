package com.optimeas.opticloudsensor

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.optimeas.opticloudsensor.signin.BackArrow
import kotlinx.serialization.json.JsonPrimitive

/**
 * A page of the web application in a browser view of the app (see `docs/spec/favorites.md`, Opening a page). With
 * [session], the entries of the local storage that hand a second session of the user to the web application, the view
 * writes them before the scripts of the page run, only for the address of the web application, and only at the first
 * load. The view keeps no website data on the phone.
 */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(title: String, url: String, origin: String, session: Map<String, String>?, close: () -> Unit) {
    val context = LocalContext.current
    var current by remember { mutableStateOf(url) }
    var loading by remember { mutableStateOf(true) }
    var view by remember { mutableStateOf<WebView?>(null) }
    BackHandler {
        val web = view
        if (web != null && web.canGoBack()) web.goBack() else close()
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = close) { Icon(BackArrow, contentDescription = stringResource(R.string.back)) }
                },
                actions = {
                    TextButton(onClick = { openInSystemBrowser(context, current) }) { Text(stringResource(R.string.browser_open_outside)) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    clearWebsiteData()
                    // Lets Chrome inspect the page in debug builds.
                    if (BuildConfig.DEBUG) WebView.setWebContentsDebuggingEnabled(true)
                    WebView(viewContext).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        var handler: ScriptHandler? = null
                        if (session != null && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                            handler = WebViewCompat.addDocumentStartJavaScript(this, script(session), setOf(origin))
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                                loading = true
                                current = url
                            }

                            override fun onPageFinished(view: WebView, url: String) {
                                loading = false
                                current = url
                                // Only the first load gets the session.
                                handler?.remove()
                                handler = null
                            }

                            /** Without this, a crash of the page would end the app and with it transmission. */
                            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                                close()
                                return true
                            }

                            /** Other sites open in the browser of the system; frames inside a page stay in it. */
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                if (!request.isForMainFrame) return false
                                val target = request.url
                                if (target.scheme == "https" || target.scheme == "http") {
                                    if ("${target.scheme}://${target.authority}".equals(origin, ignoreCase = true)) return false
                                }
                                openInSystemBrowser(view.context, target.toString())
                                return true
                            }
                        }
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        // The web application takes its height from the view when it loads; a page loaded before the view
                        // has its size keeps a height of 0 and stays empty.
                        doOnLayout { loadUrl(url) }
                        view = this
                    }
                },
            )
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            view?.apply {
                stopLoading()
                clearCache(true)
                clearHistory()
                destroy()
            }
            clearWebsiteData()
        }
    }
}

/** Sets the entries of the local storage; each value is written as a JSON string. */
private fun script(session: Map<String, String>): String =
    session.entries.joinToString("\n") { (key, value) -> "localStorage.setItem(${JsonPrimitive(key)}, ${JsonPrimitive(value)});" }

/** Deletes what the browser views of the app have kept: local storage, cookies, and the cache. */
private fun clearWebsiteData() {
    WebStorage.getInstance().deleteAllData()
    CookieManager.getInstance().removeAllCookies(null)
    CookieManager.getInstance().flush()
}

fun openInSystemBrowser(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
