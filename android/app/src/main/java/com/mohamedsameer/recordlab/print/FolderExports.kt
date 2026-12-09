package com.mohamedsameer.recordlab.print

import android.app.Activity
import android.content.Context
import android.content.IntentSender
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.mohamedsameer.recordlab.model.CloudDocument
import com.mohamedsameer.recordlab.model.Folder
import com.mohamedsameer.recordlab.model.J
import com.mohamedsameer.recordlab.model.LayoutMode
import com.mohamedsameer.recordlab.model.RepoError
import com.mohamedsameer.recordlab.model.SectionTemplate
import com.mohamedsameer.recordlab.model.layoutMode
import com.mohamedsameer.recordlab.model.template
import com.mohamedsameer.recordlab.services.Site
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Natural order, like localizedStandardCompare: "2" before "10". */
val naturalOrder = Comparator<String> { a, b ->
    val re = Regex("\\d+|\\D+")
    val x = re.findAll(a.lowercase()).map { it.value }.toList()
    val y = re.findAll(b.lowercase()).map { it.value }.toList()
    for (i in 0 until minOf(x.size, y.size)) {
        val p = x[i]; val q = y[i]
        val c = if (p[0].isDigit() && q[0].isDigit()) (p.toBigInteger().compareTo(q.toBigInteger())) else p.compareTo(q)
        if (c != 0) return@Comparator c
    }
    x.size - y.size
}

data class ExportEntry(val doc: CloudDocument, val subject: String?)

/** Many-file exports from Files: a zip of PDFs, a subject link and Google Drive backup. */
object FolderExports {
    private fun clean(s: String) = s.replace(Regex("""[<>:"/\\|?*]+"""), "").trim().ifEmpty { "untitled" }

    /** Exercise order, then title: how the web lists a subject's records for links and backups. */
    val byExercise = Comparator<CloudDocument> { a, b ->
        naturalOrder.compare(a.exercise, b.exercise).takeIf { it != 0 } ?: naturalOrder.compare(a.title, b.title)
    }

    /** Renders each file to PDF like the editor's Save PDF and zips them, one folder per subject. */
    suspend fun zip(activity: Activity, entries: List<ExportEntry>, name: String, font: String, progress: (Int, Int) -> Unit): File {
        val out = File(RecordExports.exportDir(activity), "${clean(name)}.zip")
        val used = HashSet<String>()
        val pdfs = mutableListOf<Pair<String, File>>()
        entries.forEachIndexed { i, e ->
            val pdf = RecordExports.pdf(activity, e.doc.data, font, "zip-${UUID.randomUUID()}.pdf")
            val sub = e.subject?.let { clean(it) }
            val base = RecordExports.fileName(e.doc.data, "pdf").removeSuffix(".pdf")
            val prefix = "${clean(name)}/" + (sub?.let { "$it/" } ?: "")
            var rel = "$prefix$base.pdf"
            var n = 2
            while (rel.lowercase() in used) { rel = "$prefix$base-$n.pdf"; n++ }
            used += rel.lowercase()
            pdfs += rel to pdf
            progress(i + 1, entries.size)
        }
        withContext(Dispatchers.IO) {
            ZipOutputStream(out.outputStream()).use { z ->
                for ((rel, f) in pdfs) { z.putNextEntry(ZipEntry(rel)); f.inputStream().use { it.copyTo(z) }; z.closeEntry(); f.delete() }
            }
        }
        return out
    }

    /** Publishes a snapshot of every record in the subject; the index doc is written last so a half-made link never opens. */
    suspend fun shareFolder(folder: Folder, documents: List<CloudDocument>, progress: (Int) -> Unit): String {
        val user = FirebaseAuth.getInstance().currentUser ?: throw RepoError("Sign in to share a folder.")
        if (documents.isEmpty()) throw RepoError("This folder is empty. Add a record first.")
        val shares = FirebaseFirestore.getInstance().collection("shares")
        val index = shares.document()
        val items = mutableListOf<Map<String, Any?>>()
        val written = mutableListOf<DocumentReference>()
        try {
            for (d in documents.sortedWith(byExercise)) {
                val ref = shares.document()
                ref.set(mapOf("userId" to user.uid, "title" to d.title, "data" to d.data.json.toAny(), "folderShareId" to index.id, "createdAt" to FieldValue.serverTimestamp())).await()
                written += ref
                items += mapOf("id" to ref.id, "title" to d.title, "exercise" to d.exercise, "date" to d.data["date"])
                progress(items.size)
            }
            index.set(
                mapOf(
                    "userId" to user.uid, "title" to folder.name, "kind" to "folder",
                    "data" to mapOf("name" to folder.name, "template" to folder.template?.json?.toAny(), "layoutMode" to folder.layoutMode.raw, "items" to items),
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
        } catch (e: Exception) {
            written.forEach { runCatching { it.delete().await() } }
            throw e
        }
        return "${Site.URL}/folder/${index.id}"
    }

    data class SharedItem(val id: String, val title: String, val exercise: String, val date: String)
    data class SharedFolder(val name: String, val template: SectionTemplate?, val layoutMode: LayoutMode, val items: List<SharedItem>)

    suspend fun loadFolderShare(id: String): SharedFolder {
        val snap = FirebaseFirestore.getInstance().collection("shares").document(id).get().await()
        val data = J.from(snap.get("data"))
        val raw = data["items"]?.array
        if (snap.getString("kind") != "folder" || raw == null) throw RepoError("This folder link is invalid or was removed.")
        return SharedFolder(
            name = data["name"]?.string?.ifEmpty { null } ?: "Shared folder",
            template = SectionTemplate.from(data["template"]),
            layoutMode = LayoutMode.of(data["layoutMode"]?.string) ?: LayoutMode.DEFAULT,
            items = raw.mapNotNull { i ->
                val iid = i["id"]?.string ?: return@mapNotNull null
                SharedItem(iid, i["title"]?.string ?: "Untitled", i["exercise"]?.string ?: "", i["date"]?.string ?: "")
            },
        )
    }
}

/** Launches Google consent screens; MainActivity registers it. */
object ConsentLauncher {
    var launch: ((IntentSender, (Boolean) -> Unit) -> Unit)? = null

    suspend fun run(sender: IntentSender): Boolean {
        val d = CompletableDeferred<Boolean>()
        val l = launch ?: throw RepoError("Unable to open Google sign-in.")
        withContext(Dispatchers.Main) { l(sender) { d.complete(it) } }
        return d.await()
    }
}

/** Google Drive with the narrow drive.file scope: RecordLab sees only what it creates. */
object DriveBackup {
    private const val SCOPE = "https://www.googleapis.com/auth/drive.file"
    private const val API = "https://www.googleapis.com/drive/v3"
    private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
    private var token: Pair<String, Long>? = null

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("recordlab", Context.MODE_PRIVATE)
    fun linked(ctx: Context, uid: String) = prefs(ctx).getBoolean("recordlab.drive.$uid", false)
    fun unlink(ctx: Context, uid: String) { token = null; prefs(ctx).edit().remove("recordlab.drive.$uid").apply() }

    /** Asks Google for Drive access (consent sheet the first time) and remembers the link. */
    suspend fun connect(activity: Activity, uid: String): String {
        val req = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()
        val client = Identity.getAuthorizationClient(activity)
        var result = client.authorize(req).await()
        if (result.hasResolution()) {
            if (!ConsentLauncher.run(result.pendingIntent!!.intentSender)) throw RepoError("Google Drive access wasn't granted.")
            result = client.authorize(req).await()
        }
        val t = result.accessToken ?: throw RepoError("Google Drive access wasn't granted.")
        token = t to System.currentTimeMillis() + 50 * 60_000
        prefs(activity).edit().putBoolean("recordlab.drive.$uid", true).apply()
        return t
    }

    private suspend fun ensureToken(activity: Activity, uid: String): String {
        token?.let { if (it.second > System.currentTimeMillis()) return it.first }
        return connect(activity, uid)
    }

    private suspend fun request(url: String, method: String = "GET", body: ByteArray? = null, type: String? = null, token: String): J =
        withContext(Dispatchers.IO) {
            val c = URL(url).openConnection() as HttpURLConnection
            c.requestMethod = if (method == "PATCH") "POST" else method
            if (method == "PATCH") c.setRequestProperty("X-HTTP-Method-Override", "PATCH")
            c.setRequestProperty("Authorization", "Bearer $token")
            type?.let { c.setRequestProperty("Content-Type", it) }
            if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body) } }
            val status = c.responseCode
            val text = (if (status in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: "{}"
            val json = runCatching { J.parse(text) }.getOrDefault(J.Obj(emptyMap()))
            if (status == 401) { DriveBackup.token = null; throw RepoError("Reconnect Google Drive to continue.") }
            if (status !in 200..299) {
                val err = json["error"]
                if (err?.get("errors")?.array?.firstOrNull()?.get("reason")?.string == "accessNotConfigured") {
                    throw RepoError("Turn on the Google Drive API for this project, then retry.")
                }
                throw RepoError(err?.get("message")?.string ?: "Google Drive error ($status).")
            }
            json
        }

    private fun q(s: String) = s.replace("\\", "\\\\").replace("'", "\\'")
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private suspend fun folder(name: String, parent: String?, token: String): String {
        val query = "name='${q(name)}' and mimeType='application/vnd.google-apps.folder' and trashed=false and '${parent ?: "root"}' in parents"
        request("$API/files?fields=files(id)&pageSize=1&q=${enc(query)}", token = token)["files"]?.array?.firstOrNull()?.get("id")?.string?.let { return it }
        var meta = J.of("name" to J.Str(name), "mimeType" to J.Str("application/vnd.google-apps.folder"))
        if (parent != null) meta = meta.with("parents", J.Arr(listOf(J.Str(parent))))
        return request("$API/files?fields=id", "POST", meta.stringify().toByteArray(), "application/json", token)["id"]?.string
            ?: throw RepoError("Unable to create the Drive folder.")
    }

    /** Puts a PDF in RecordLab/<subject>, replacing an earlier upload of the same name. */
    private suspend fun uploadPdf(file: File, name: String, subject: String?, token: String) {
        val root = folder("RecordLab", null, token)
        val parent = subject?.let { folder(it, root, token) } ?: root
        val existingId = request("$API/files?fields=files(id)&pageSize=1&q=${enc("name='${q(name)}' and trashed=false and '$parent' in parents")}", token = token)["files"]
            ?.array?.firstOrNull()?.get("id")?.string
        val meta = if (existingId == null) J.of("name" to J.Str(name), "parents" to J.Arr(listOf(J.Str(parent)))) else J.of("name" to J.Str(name))
        val boundary = "rl-${UUID.randomUUID()}"
        val body = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n".toByteArray() + meta.stringify().toByteArray() +
            "\r\n--$boundary\r\nContent-Type: application/pdf\r\n\r\n".toByteArray() + file.readBytes() + "\r\n--$boundary--\r\n".toByteArray()
        request("$UPLOAD${existingId?.let { "/$it" } ?: ""}?uploadType=multipart&fields=id", if (existingId == null) "POST" else "PATCH", body, "multipart/related; boundary=$boundary", token)
    }

    /** Renders each file to PDF and saves it in RecordLab/<subject> on Drive. Returns how many were saved. */
    suspend fun backUp(activity: Activity, entries: List<ExportEntry>, uid: String, font: String, progress: (Int, Int) -> Unit): Int {
        val token = ensureToken(activity, uid)
        var saved = 0
        for (e in entries) {
            val name = RecordExports.fileName(e.doc.data, "pdf")
            val pdf = RecordExports.pdf(activity, e.doc.data, font, "drive-${UUID.randomUUID()}.pdf")
            uploadPdf(pdf, name, e.subject, token)
            pdf.delete()
            saved++
            progress(saved, entries.size)
        }
        return saved
    }

    suspend fun folderUrl(activity: Activity, uid: String): String =
        "https://drive.google.com/drive/folders/${folder("RecordLab", null, ensureToken(activity, uid))}"
}

@Suppress("unused") private fun quote(s: String) = JSONObject.quote(s)
