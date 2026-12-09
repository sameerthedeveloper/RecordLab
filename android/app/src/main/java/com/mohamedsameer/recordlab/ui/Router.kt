package com.mohamedsameer.recordlab.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mohamedsameer.recordlab.model.CloudDocument
import com.mohamedsameer.recordlab.model.RecordPayload
import com.mohamedsameer.recordlab.services.AppModel
import java.util.UUID

/** A record open in the editor: its content, and the cloud file it saves back to (null until first save). */
data class EditorSession(val payload: RecordPayload, val docId: String?, val folderId: String?, val id: String = UUID.randomUUID().toString())

/** A record or subject someone shared from the web (`/editor?share=<id>`, `/folder/<id>`). */
sealed class SharedRef {
    data class Record(val id: String) : SharedRef()
    data class FolderLink(val id: String) : SharedRef()

    companion object {
        /** Web links, `recordlab://` links, or a bare id. */
        fun parse(text: String): SharedRef? {
            val raw = text.trim()
            if (raw.isEmpty()) return null
            val uri = runCatching { android.net.Uri.parse(raw) }.getOrNull()
            if (uri?.scheme == null) {
                return if (Regex("^[A-Za-z0-9_-]{8,}$").matches(raw)) Record(raw) else null
            }
            val parts = (listOfNotNull(uri.host) + uri.pathSegments).filter { it.isNotEmpty() }
            val i = parts.indexOf("folder")
            if (i >= 0 && i + 1 < parts.size) return FolderLink(parts[i + 1])
            uri.getQueryParameter("share")?.takeIf { it.isNotEmpty() }?.let { return Record(it) }
            val s = parts.indexOf("share")
            if (uri.scheme == "recordlab" && s >= 0 && s + 1 < parts.size) return Record(parts[s + 1])
            return null
        }
    }
}

class Router {
    enum class Tab { HOME, FILES, SETTINGS }

    var tab by mutableStateOf(Tab.HOME)
    var editor by mutableStateOf<EditorSession?>(null)
    /** Subject the Files tab should open on. */
    var filesFolder by mutableStateOf<String?>(null)
    var shared by mutableStateOf<SharedRef?>(null)
    var pasteLink by mutableStateOf(false)
    var signingIn by mutableStateOf(false)

    fun open(doc: CloudDocument) { editor = EditorSession(doc.data, doc.id, doc.folderId) }
    fun newRecord(model: AppModel, folderId: String? = null) { editor = EditorSession(model.newRecord(folderId), null, folderId) }
}
