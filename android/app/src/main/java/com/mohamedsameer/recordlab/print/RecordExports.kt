package com.mohamedsameer.recordlab.print

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.print.PdfPrinter
import android.print.PrintManager
import android.util.Base64
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.core.content.FileProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.mohamedsameer.recordlab.model.J
import com.mohamedsameer.recordlab.model.RecordPayload
import com.mohamedsameer.recordlab.model.RepoError
import com.mohamedsameer.recordlab.services.Site
import com.mohamedsameer.recordlab.services.WebBridge
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Lays a record out with the web app's own pagination and print HTML (lib/paginate.ts,
 * lib/buildPrintHtml.ts) through the bridge, so preview, PDF and print match the web exactly.
 */
object RecordRenderer {
    data class Doc(val html: String, val pages: Int)

    private fun watermark(p: RecordPayload) = p.json["watermark"] ?: J.Obj(emptyMap())

    suspend fun printDocument(payload: RecordPayload, font: String): Doc {
        val r = WebBridge.call(
            "return RL.printDocument(record, watermark, font);",
            mapOf("record" to payload.record, "watermark" to watermark(payload), "font" to J.Str(font)),
        )
        val html = r["html"]?.string ?: throw RepoError("Unable to lay out the record.")
        return Doc(html, maxOf(1, r["pages"]?.number?.toInt() ?: 1))
    }

    /**
     * The print document dressed for the phone: grey desk, gaps and shadows between pages, page captions,
     * and each page scaled to fit the screen width.
     */
    fun previewHtml(html: String): String {
        val extra = """
        <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no">
        <style>
          html, body { background: #ecebe6 !important; -webkit-text-size-adjust: 100%; }
          .print-document { width: auto !important; display: flex; flex-direction: column; align-items: safe center; gap: 38px; padding: 20px 0 140px; }
          .a4-page { flex-shrink: 0; transform-origin: 0 0; box-shadow: 0 1px 2px rgba(28,43,51,.08), 0 18px 48px -18px rgba(28,43,51,.35); border-radius: 2px; }
          .rl-cap { position: absolute; left: 0; right: 0; bottom: -26px; text-align: center; font: 500 10.5px monospace; letter-spacing: .08em; color: #9a8f77; }
          .rl-wrap { position: relative; }
        </style>
        <script>
          addEventListener('DOMContentLoaded', () => {
            const pages = [...document.querySelectorAll('.a4-page')];
            pages.forEach((p, i) => {
              const w = document.createElement('div'); w.className = 'rl-wrap';
              p.replaceWith(w); w.appendChild(p);
              const c = document.createElement('div'); c.className = 'rl-cap'; c.textContent = `PAGE ${'$'}{i + 1} OF ${'$'}{pages.length}`; w.appendChild(c);
            });
            const fit = () => {
              const w = pages[0].offsetWidth, h = pages[0].offsetHeight;
              const z = (innerWidth - 28) / w;
              pages.forEach((p) => {
                p.style.transform = `scale(${'$'}{z})`;
                const wrap = p.parentElement; wrap.style.width = `${'$'}{w * z}px`; wrap.style.height = `${'$'}{h * z}px`;
              });
              document.documentElement.style.overflowX = z * w <= innerWidth ? 'hidden' : 'auto';
            };
            window.rlFit = fit; fit(); addEventListener('resize', fit);
          });
        </script>
        """.trimIndent()
        return html.replace("</head>", "$extra</head>")
    }
}

/** Every way a record leaves the editor, as on the web's File menu. */
object RecordExports {
    /** `record-lab-<title>-<rrn>.<ext>`, as buildFilename in app/editor/page.tsx. */
    fun fileName(p: RecordPayload, ext: String): String {
        fun slug(s: String) = s.trim().replace(Regex("[<>:\"/\\\\|?*]+"), "").replace(Regex("\\s+"), "-").lowercase()
        var name = "record-lab"
        if (p["title"].isNotBlank()) name += "-" + slug(p["title"])
        if (p["rrn"].isNotBlank()) name += "-" + slug(p["rrn"])
        return "$name.$ext"
    }

    fun exportDir(ctx: Context) = File(ctx.cacheDir, "exports").apply { mkdirs() }

    /** A4 PDF through Chromium's own print path, the same engine the web prints with. */
    @SuppressLint("SetJavaScriptEnabled")
    suspend fun pdf(activity: Activity, payload: RecordPayload, font: String, name: String = fileName(payload, "pdf")): File {
        val doc = RecordRenderer.printDocument(payload, font)
        val out = File(exportDir(activity), name)
        val web = WebView(activity)
        web.settings.javaScriptEnabled = true
        web.alpha = 0.01f
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        root.addView(web, 0, FrameLayout.LayoutParams(794, 1123))
        try {
            suspendCancellableCoroutine { c ->
                web.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        // Give layout and fonts a beat, then print.
                        view?.postDelayed({
                            PdfPrinter.print(web.createPrintDocumentAdapter(name), out) { err ->
                                if (err == null) c.resume(Unit) else c.resumeWithException(RepoError("Unable to make the PDF."))
                            }
                        }, 250)
                    }
                }
                web.loadDataWithBaseURL(Site.URL, doc.html, "text/html", "utf-8", null)
            }
        } finally {
            root.removeView(web)
            web.destroy()
        }
        return out
    }

    /** Hands the record to Android's print dialog. */
    @SuppressLint("SetJavaScriptEnabled")
    suspend fun print(activity: Activity, payload: RecordPayload, font: String) {
        val doc = RecordRenderer.printDocument(payload, font)
        val web = WebView(activity)
        web.settings.javaScriptEnabled = true
        suspendCancellableCoroutine { c ->
            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    val job = payload["title"].ifBlank { "Record" }
                    (activity.getSystemService(Context.PRINT_SERVICE) as PrintManager).print(job, web.createPrintDocumentAdapter(job), null)
                    c.resume(Unit)
                }
            }
            web.loadDataWithBaseURL(Site.URL, doc.html, "text/html", "utf-8", null)
        }
    }

    /** Word file from the web's own builder (lib/buildDocx.ts). */
    suspend fun docx(ctx: Context, payload: RecordPayload, font: String): File {
        val b64 = WebBridge.callString(
            "return await RL.docxBase64(record, watermark, font);",
            mapOf("record" to payload.record, "watermark" to (payload.json["watermark"] ?: J.Obj(emptyMap())), "font" to J.Str(font)),
        )
        if (b64.isEmpty()) throw RepoError("Unable to create the Word file.")
        return File(exportDir(ctx), fileName(payload, "docx")).apply { writeBytes(Base64.decode(b64, Base64.DEFAULT)) }
    }

    /** The work file (`.rlab.json`, docs/rlab-json-format.md). */
    fun rlab(ctx: Context, payload: RecordPayload): File =
        File(exportDir(ctx), fileName(payload, "rlab.json")).apply { writeText(org.json.JSONObject(payload.json.stringify()).toString(2)) }

    fun readRlab(ctx: Context, uri: Uri): RecordPayload {
        val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: throw RepoError("Unable to open that file.")
        val json = runCatching { J.parse(text) }.getOrElse { throw RepoError("That file isn't a Record Lab work file.") }
        // A bare record (older files) or the full payload.
        if (json["record"]?.isObj == true) return RecordPayload(json)
        if (json["title"] != null || json["aim"] != null) return RecordPayload.blank().withRecord(json)
        throw RepoError("That file isn't a Record Lab work file.")
    }

    fun share(ctx: Context, file: File, mime: String) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, file.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun shareText(ctx: Context, text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** A read-only snapshot anyone with the link can open (lib/shareLink.ts). */
    suspend fun shareLink(payload: RecordPayload): String {
        val user = FirebaseAuth.getInstance().currentUser ?: throw RepoError("Sign in to create a share link.")
        val ref = FirebaseFirestore.getInstance().collection("shares").document()
        ref.set(
            mapOf(
                "userId" to user.uid, "title" to payload["title"].trim().ifEmpty { "Untitled" },
                "data" to payload.json.toAny(), "createdAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
        return "${Site.URL}/editor?share=${ref.id}"
    }

    suspend fun loadShared(id: String): RecordPayload {
        val snap = FirebaseFirestore.getInstance().collection("shares").document(id).get().await()
        val data = J.from(snap.get("data"))
        if (data["record"] == null) throw RepoError("This share link is invalid or was removed.")
        return RecordPayload(data)
    }
}
