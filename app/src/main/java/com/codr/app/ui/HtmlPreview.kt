package com.codr.app.ui

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.codr.app.run.OutKind
import java.io.ByteArrayInputStream

/** Something to show in the preview. A new one is loaded even if it's the same text. [check] is JavaScript, see [checkedPage]. */
class Page(val html: String, val check: String? = null)

private const val SITE = "https://preview.codr.invalid/"

/** Wraps a fragment in a full page with a phone-friendly viewport. */
fun wrapHtml(code: String): String =
    if (code.contains("<html", ignoreCase = true)) code
    else "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"></head><body>$code</body></html>"

/** The page with an exercise's check at the end. Same as tools/web_host.js. */
fun checkedPage(page: Page): String {
    val html = wrapHtml(page.html)
    val check = page.check ?: return html
    val script = "<script>(() => { const done = (m) => CodrPage.checked(String(m)); let over = false;" +
        "const check = (ok, why) => { if (!ok) { over = true; done(why); throw new Error('codr-check'); } };" +
        "const wait = (ms) => new Promise((r) => setTimeout(r, ms)); const \$ = (s) => document.querySelector(s);" +
        "const css = (s, p) => { const e = typeof s === 'string' ? document.querySelector(s) : s; check(e, 'There is no ' + s + ' on the page'); return getComputedStyle(e).getPropertyValue(p); };" +
        "addEventListener('load', async () => { try { $check\n; done('ok'); } catch (e) { if (!over) done('Something is missing: ' + e.message); } }); })()</script>"
    val at = html.lastIndexOf("</body>", ignoreCase = true)
    return if (at < 0) html + script else html.substring(0, at) + script + html.substring(at)
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlPreview(page: Page, modifier: Modifier = Modifier, onChecked: (String) -> Unit = {}, onConsole: (OutKind, String) -> Unit) {
    val console by rememberUpdatedState(onConsole)
    val checked by rememberUpdatedState(onChecked)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        color = androidx.compose.ui.graphics.Color.White,
    ) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    addJavascriptInterface(object {
                        @JavascriptInterface
                        fun checked(result: String) { post { checked(result) } }
                    }, "CodrPage")
                    webChromeClient = object : WebChromeClient() {
                        override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                            if ("codr-check" in m.message()) return true
                            val error = m.messageLevel() == ConsoleMessage.MessageLevel.ERROR
                            val kind = if (error) OutKind.ERROR else if (m.messageLevel() == ConsoleMessage.MessageLevel.WARNING) OutKind.WARN else OutKind.OUT
                            console(kind, m.message() + if (error && m.lineNumber() > 1) " (line ${m.lineNumber()})" else "")
                            return true
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        // the page stays where it is: a form or link only says where it would have gone
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val url = request.url.toString()
                            if (url.startsWith("$SITE#")) return false
                            console(OutKind.INFO, "This would open " + Uri.decode(url.removePrefix(SITE).ifEmpty { "this page again" }.replace('+', ' ')))
                            return true
                        }

                        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                            val url = request.url.toString()
                            if (!url.startsWith(SITE)) return null
                            val name = request.url.path.orEmpty().trimStart('/')
                            // the pictures lessons use: cat.svg, tree.svg and ball.svg
                            val file = if (name.endsWith(".svg") && '/' !in name) runCatching { view.context.assets.open("web/$name") }.getOrNull() else null
                            return if (file != null) WebResourceResponse("image/svg+xml", null, file)
                            else WebResourceResponse("text/plain", null, 404, "Not found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                        }

                        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                            console(OutKind.ERROR, "Android closed the preview, probably because memory ran out. Go back and open this again.")
                            (view.parent as? android.view.ViewGroup)?.removeView(view)
                            view.destroy()
                            return true
                        }
                    }
                }
            },
            update = {
                if (it.tag !== page) {
                    it.tag = page
                    it.loadDataWithBaseURL(SITE, checkedPage(page), "text/html", "utf-8", null)
                }
            },
        )
    }
}
