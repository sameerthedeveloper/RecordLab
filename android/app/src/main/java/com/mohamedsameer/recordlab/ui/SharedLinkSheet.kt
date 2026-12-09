package com.mohamedsameer.recordlab.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mohamedsameer.recordlab.print.FolderExports
import com.mohamedsameer.recordlab.print.RecordExports
import com.mohamedsameer.recordlab.services.AppModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Open a shared record (as your own copy) or a shared subject's list. `ref == null` is the paste-a-link sheet. */
@Composable
fun SharedLinkSheet(model: AppModel, router: Router, ref: SharedRef?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var folder by remember { mutableStateOf<FolderExports.SharedFolder?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun openRecord(id: String) {
        busy = id
        try {
            if (!model.cloud) throw Exception("Shared links need the cloud build of Record Lab.")
            val payload = RecordExports.loadShared(id)
            onDismiss()
            delay(350)
            router.editor = EditorSession(payload, null, null)
            model.show("Opened a copy. Save it to keep it in your files.")
        } catch (e: Exception) { error = e.message }
        busy = null
    }

    suspend fun open(r: SharedRef) {
        error = null
        when (r) {
            is SharedRef.Record -> openRecord(r.id)
            is SharedRef.FolderLink -> {
                busy = r.id
                try {
                    if (!model.cloud) throw Exception("Shared links need the cloud build of Record Lab.")
                    folder = FolderExports.loadFolderShare(r.id)
                } catch (e: Exception) { error = e.message }
                busy = null
            }
        }
    }

    LaunchedEffect(ref) { ref?.let { open(it) } }

    Sheet(onDismiss, if (folder == null) "Open a shared link" else "Shared subject", fullHeight = ref != null) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val f = folder
            if (f != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Folder, null, tint = Palette.accent, modifier = Modifier.size(30.dp))
                    Column {
                        T(f.name, Typeface.display(24f))
                        T("${f.items.size} ${if (f.items.size == 1) "record" else "records"}", Typeface.text(13f), Palette.inkSoft)
                    }
                }
                Column(Modifier.fillMaxWidth().settingsCard()) {
                    f.items.forEachIndexed { i, item ->
                        if (i > 0) DashedRule()
                        Row(
                            Modifier.fillMaxWidth().clickable(enabled = busy == null) { scope.launch { openRecord(item.id) } }.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            T(item.exercise.ifEmpty { "–" }, Typeface.mono(13f, FontWeight.SemiBold), Palette.accent, Modifier.widthIn(min = 28.dp))
                            Column(Modifier.weight(1f)) {
                                T(item.title, Typeface.text(14f, FontWeight.SemiBold), maxLines = 2)
                                if (item.date.isNotEmpty()) T(item.date, Typeface.text(11.5f), Palette.inkSoft)
                            }
                            if (busy == item.id) CircularProgressIndicator(Modifier.size(18.dp), color = Palette.accent, strokeWidth = 2.dp)
                            else Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Palette.inkSoft.copy(alpha = 0.4f), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            } else if (ref != null && busy != null) {
                Centered(Modifier.fillMaxWidth().heightIn(min = 160.dp)) { CircularProgressIndicator(color = Palette.accent) }
            } else {
                T("Paste a Record Lab link a classmate sent you. A record opens as your own copy; a subject link lists its records.", Typeface.text(14f), Palette.inkSoft)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    InputField(text, { text = it }, "https://record-lab.vercel.app/…", Modifier.weight(1f), KeyboardType.Uri)
                    Box(
                        Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(Palette.accentSoft).clickable {
                            (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.let { text = it }
                        },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.ContentPaste, "Paste", tint = Palette.accentInk, modifier = Modifier.size(20.dp)) }
                }
                PrimaryButton({
                    val r = SharedRef.parse(text)
                    if (r == null) error = "That isn't a Record Lab share link." else scope.launch { open(r) }
                }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = busy == null && text.isNotEmpty()) {
                    Text(if (busy != null) "Opening…" else "Open link")
                }
            }
            error?.let {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, null, tint = Color.Red, modifier = Modifier.size(16.dp))
                    T(it, Typeface.text(13f), Color.Red)
                }
            }
        }
    }
}
