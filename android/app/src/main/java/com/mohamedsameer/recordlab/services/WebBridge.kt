package com.mohamedsameer.recordlab.services

import android.annotation.SuppressLint
import android.app.Activity
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import com.mohamedsameer.recordlab.model.J
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** The web app's site: the AI endpoint and the code-runner workers live here. */
object Site {
    const val URL = "https://record-lab.vercel.app"
}

/**
 * A hidden web view whose page has the site's origin, so web-only logic (DOMParser parsing, pagination,
 * the Python / JavaScript runner workers) runs exactly as it does in the web app. The bundle is
 * ios/web/bridge.ts, built to assets/bridge.js.
 */
@SuppressLint("SetJavaScriptEnabled", "StaticFieldLeak")
object WebBridge {
    private var web: WebView? = null
    private var host: Activity? = null
    private var ready = CompletableDeferred<Unit>()
    private val pending = ConcurrentHashMap<String, CompletableDeferred<Result<String>>>()

    /** Called from MainActivity: the view has to sit in a window so pagination can measure text. */
    fun attach(activity: Activity) {
        if (host === activity && web != null) return
        host = activity
        web?.let { (it.parent as? ViewGroup)?.removeView(it); it.destroy() }
        ready = CompletableDeferred()
        val w = WebView(activity)
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.alpha = 0.01f
        w.isFocusable = false
        w.addJavascriptInterface(Native, "RLNative")
        w.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) { ready.complete(Unit) }
        }
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        root.addView(w, 0, FrameLayout.LayoutParams(400, 400))
        web = w
        val bundle = activity.assets.open("bridge.js").bufferedReader().use { it.readText() }.replace("</script", "<\\/script")
        w.loadDataWithBaseURL(Site.URL, "<!DOCTYPE html><html><head><meta charset=utf-8></head><body><script>$bundle</script></body></html>", "text/html", "utf-8", null)
    }

    private object Native {
        @JavascriptInterface fun resolve(id: String, json: String) { pending.remove(id)?.complete(Result.success(json)) }
        @JavascriptInterface fun reject(id: String, message: String) { pending.remove(id)?.complete(Result.failure(Exception(message))) }
    }

    /** Runs an async JS function body; each arg becomes a `const` of the same name. Returns the JSON result. */
    suspend fun call(body: String, args: Map<String, J> = emptyMap()): J {
        ready.await()
        val id = UUID.randomUUID().toString()
        val done = CompletableDeferred<Result<String>>()
        pending[id] = done
        val decls = args.entries.joinToString("") { "const ${it.key} = __a[${JSONObject.quote(it.key)}];" }
        val argJson = J.Obj(args).stringify()
        val script = """
            (async () => { const __a = $argJson; $decls
              return await (async () => { $body })(); })()
            .then((r) => RLNative.resolve(${JSONObject.quote(id)}, JSON.stringify(r === undefined ? null : r)),
                  (e) => RLNative.reject(${JSONObject.quote(id)}, String((e && e.message) || e)));
            void 0;
        """.trimIndent()
        withContext(Dispatchers.Main) { web?.evaluateJavascript(script, null) ?: throw RepoError("The record engine isn't ready.") }
        val text = done.await().getOrElse { throw RepoError(it.message ?: "Something went wrong.") }
        return J.parse(text)
    }

    suspend fun callString(body: String, args: Map<String, J> = emptyMap()): String = call(body, args).string ?: ""
}

typealias RepoError = com.mohamedsameer.recordlab.model.RepoError
