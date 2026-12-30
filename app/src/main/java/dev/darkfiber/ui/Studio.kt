package dev.darkfiber.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.*
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.darkfiber.R
import dev.darkfiber.core.Start
import dev.darkfiber.core.json
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap

/** The page needs what browsers have had since the spring of 2023. */
const val WEBVIEW_NEEDED = 111
/** The version of the browser inside Android, or null when it does not say. */
fun webViewVersion(): Int? = try { WebView.getCurrentWebViewPackage()?.versionName?.substringBefore('.')?.toIntOrNull() } catch (_: Exception) { null }

/**
 * Covise's own canvas, drawn by the browser that every Android phone has. The page and its fonts come from the app itself; it has no way to the network.
 * There is one, kept while the app lives, so that a running system is still running after a look into the handbook.
 */
@SuppressLint("StaticFieldLeak") object Studio {
    private const val HOME = "https://covise.invalid/studio/index.html"
    private var web: WebView? = null; private var wrap: MutableContextWrapper? = null; private var app: AppState? = null; private var dark = true; private var ready = false; private var next: String? = null
    private val main = Handler(Looper.getMainLooper()); private val kept = ConcurrentHashMap<String, String>()
    /** Counts up when the page has died and a new one is needed. */
    var life by mutableIntStateOf(0); private set
    private val ctx: Context? get() = wrap?.baseContext

    private class Shell { private fun a() = Studio.app!!
        @JavascriptInterface fun get(key: String): String = kept.getOrPut(key) { a().store.text("studio-$key").orEmpty() }
        @JavascriptInterface fun put(key: String, value: String) { kept[key] = value; a().store.text("studio-$key", value.ifEmpty { null }); if (key.startsWith("passed:") && value.isNotEmpty()) main.post { a().log("set", "studio-$key", "1") } }
        @JavascriptInterface fun share(name: String, text: String) { main.post { ctx?.let { share(it, text, name) } } }
        @JavascriptInterface fun copy(text: String) { main.post { ctx?.let { copy(it, text) } } }
        /** The clipboard may only be read on the main thread. */
        @JavascriptInterface fun paste(): String { val done = java.util.concurrent.CompletableFuture<String>(); main.post { done.complete(runCatching { ctx?.let { paste(it) } }.getOrNull().orEmpty()) }; return runCatching { done.get(2, java.util.concurrent.TimeUnit.SECONDS) }.getOrDefault("") }
        @JavascriptInterface fun handbook(page: String) { main.post { if (">" in page) a().nav.go(Route.Joined(page.substringBefore('>'), page.substringAfter('>'))) else a().nav.go(Route.Node(page)) } }
        @JavascriptInterface fun close() { main.post { a().nav.back() } }
        @JavascriptInterface fun start(): String { ready = true; return next.orEmpty().also { next = null } }
        @JavascriptInterface fun dark(): Boolean = Studio.dark }

    private fun reply(status: Int, type: String, data: java.io.InputStream) = WebResourceResponse(type, if (type.startsWith("font")) null else "utf-8", status, if (status == 200) "OK" else "Not found", emptyMap(), data)
    private class Files(val c: Context) : WebViewClient() {
        override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse { val u = r.url; val f = u.lastPathSegment.orEmpty(); if (u.host == "covise.invalid") when (f) {
                "index.html" -> return reply(200, "text/html", c.assets.open("studio/$f")); "studio.js" -> return reply(200, "text/javascript", c.assets.open("studio/$f")); "studio.css" -> return reply(200, "text/css", c.assets.open("studio/$f"))
                "archivo.ttf" -> return reply(200, "font/ttf", c.resources.openRawResource(R.font.archivo)); "mcode.ttf" -> return reply(200, "font/ttf", c.resources.openRawResource(R.font.mcode)) }
            return reply(404, "text/plain", ByteArrayInputStream(ByteArray(0))) }
        override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean { if (r.url.host != "covise.invalid") ctx?.let { browse(it, r.url.toString()) }; return true }
        override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean { drop(); life++; return true } }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface") fun view(c: Context, a: AppState, dark: Boolean): WebView { if (app !== a) { drop(); app = a; kept.clear() }; val old = web
        if (old != null) { wrap!!.baseContext = c; (old.parent as? ViewGroup)?.removeView(old); if (this.dark != dark) { this.dark = dark; ready = false; old.loadUrl(HOME) } else next?.let { s -> if (ready) { next = null; old.evaluateJavascript("window.__studioOpen(${json(s)})", null) } }; return old }
        this.dark = dark; val w = MutableContextWrapper(c); wrap = w; WebView.setWebContentsDebuggingEnabled(dev.darkfiber.BuildConfig.DEBUG)
        return WebView(w).also { web = it; it.settings.apply { javaScriptEnabled = true; allowFileAccess = false; allowContentAccess = false; textZoom = 100; setSupportZoom(false) }; it.isVerticalScrollBarEnabled = false; it.isHorizontalScrollBarEnabled = false; it.overScrollMode = WebView.OVER_SCROLL_NEVER; it.setBackgroundColor(if (dark) 0xFF121513.toInt() else 0xFFFFFFFF.toInt()); it.addJavascriptInterface(Shell(), "DarkFiber"); it.webViewClient = Files(c.applicationContext); it.loadUrl(HOME) } }
    /** What the canvas shows when it is opened next. */
    fun prepare(s: Start?) { next = s?.json() }
    /** Asks the page first: it may have a panel to close. */
    fun back(otherwise: () -> Unit) { val w = web; if (w == null || !ready) otherwise() else w.evaluateJavascript("window.__studioBack ? window.__studioBack() : false") { if (it != "true") otherwise() } }
    fun awake(on: Boolean) { if (on) web?.onResume() else web?.onPause() }
    fun release() { wrap?.let { it.baseContext = it.baseContext.applicationContext } }
    fun ask(js: String, f: (String) -> Unit) { web?.evaluateJavascript(js, f) ?: f("null") }
    private fun drop() { web?.let { (it.parent as? ViewGroup)?.removeView(it); it.destroy() }; web = null; ready = false }
}

/** Opens the canvas with something on it. */
fun AppState.canvas(s: Start? = null) { Studio.prepare(s); nav.go(Route.Canvas) }

@Composable fun CanvasScreen(a: AppState) { val c = LocalContext.current; val dark = when (a.theme) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }; val ground = if (dark) Color(0xFF121513) else Color.White; val v = remember { webViewVersion() }
    if (v != null && v < WEBVIEW_NEEDED) { val s = strand(3); Page({ TopRow(a, "Back", s.ink); H("The canvas needs a newer browser part", Type.poster.copy(fontSize = capped(44f, 1.1f)), s.ink, Modifier.padding(top = 24.dp)); T("Covise's canvas is drawn by Android System WebView. This phone has version $v, and the canvas needs $WEBVIEW_NEEDED. Update “Android System WebView” in the app store, then come back.", Type.body, s.ink, Modifier.padding(top = 14.dp, bottom = 22.dp)); Block("Find the update", fill = s.ink, color = s.color) { browse(c, "https://play.google.com/store/apps/details?id=com.google.android.webview") } }) { part { H("Until then", Type.h2, modifier = Modifier.padding(top = 26.dp)); T("The simple bench needs nothing. It has the same blocks and the same rules, without the live view.", Type.body, modifier = Modifier.padding(vertical = 10.dp)); Link("Open the simple bench") { a.nav.go(Route.Bench) } } }; return }
    val front = LocalInFront.current; val own = LocalLifecycleOwner.current; BarIcons(ground); BackHandler(front) { Studio.back { if (!a.nav.back()) a.nav.home() } }
    DisposableEffect(own, front) { val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME && front) Studio.awake(true) else if (e == Lifecycle.Event.ON_PAUSE) Studio.awake(false) }; own.lifecycle.addObserver(o); if (front) Studio.awake(true); onDispose { own.lifecycle.removeObserver(o); Studio.awake(false) } }
    DisposableEffect(Unit) { onDispose { Studio.release() } }
    Box(Modifier.fillMaxSize().background(ground).statusBarsPadding().navigationBarsPadding().imePadding()) { key(Studio.life, dark) { AndroidView({ x -> FrameLayout(x).apply { addView(Studio.view(x, a, dark), FrameLayout.LayoutParams(-1, -1)) } }, Modifier.fillMaxSize(), onRelease = { it.removeAllViews() }) } } }
