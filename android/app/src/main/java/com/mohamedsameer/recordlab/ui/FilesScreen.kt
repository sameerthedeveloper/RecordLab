package com.mohamedsameer.recordlab.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddToDrive
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SortByAlpha
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mohamedsameer.recordlab.model.CloudDocument
import com.mohamedsameer.recordlab.model.Folder
import com.mohamedsameer.recordlab.model.LayoutMode
import com.mohamedsameer.recordlab.model.layoutMode
import com.mohamedsameer.recordlab.model.relativeTime
import com.mohamedsameer.recordlab.print.DriveBackup
import com.mohamedsameer.recordlab.print.ExportEntry
import com.mohamedsameer.recordlab.print.FolderExports
import com.mohamedsameer.recordlab.print.RecordExports
import com.mohamedsameer.recordlab.print.naturalOrder
import com.mohamedsameer.recordlab.services.AppModel
import kotlinx.coroutines.launch

private enum class Sort(val label: String) { MODIFIED("Last edited"), EXERCISE("Exercise no."), NAME("Name") }

/** "My files" (DashboardModal, embedded on phones): subjects, search, sort, grid or list, and per-file actions. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilesScreen(model: AppModel, router: Router, bottomInset: Dp) {
    val activity = LocalActivity.current
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("recordlab", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(Sort.MODIFIED) }
    var grid by remember { mutableStateOf(prefs.getString("files-view", "grid") == "grid") }
    var renaming by remember { mutableStateOf<CloudDocument?>(null) }
    var moving by remember { mutableStateOf<List<CloudDocument>?>(null) }
    var deleting by remember { mutableStateOf<CloudDocument?>(null) }
    var selecting by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(setOf<String>()) }
    var deletingChecked by remember { mutableStateOf(false) }
    var renamingFolder by remember { mutableStateOf<Folder?>(null) }
    var deletingFolder by remember { mutableStateOf<Folder?>(null) }
    var layoutFolder by remember { mutableStateOf<Folder?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var newSubject by remember { mutableStateOf(false) }

    val folder = model.folders?.firstOrNull { it.id == router.filesFolder }
    BackHandler(folder != null || selecting) { if (selecting) { selecting = false; checked = emptySet() } else router.filesFolder = null }

    val visible: List<CloudDocument> = run {
        var docs = model.documents.orEmpty()
        router.filesFolder?.let { id -> docs = docs.filter { it.folderId == id } }
        val q = query.trim().lowercase()
        if (q.isNotEmpty()) docs = docs.filter { q in it.title.lowercase() || q in it.exercise.lowercase() || q in it.data.thumbText.lowercase() }
        when (sort) {
            Sort.MODIFIED -> docs.sortedByDescending { it.touched }
            Sort.NAME -> docs.sortedWith(compareBy(naturalOrder) { it.title })
            Sort.EXERCISE -> docs.sortedWith { a, b ->
                val ha = a.exercise.any { it.isDigit() }; val hb = b.exercise.any { it.isDigit() }
                when {
                    ha != hb -> if (ha) -1 else 1
                    !ha -> naturalOrder.compare(a.title, b.title)
                    else -> naturalOrder.compare(a.exercise, b.exercise)
                }
            }
        }
    }
    val groups: List<Pair<String, List<CloudDocument>>> = if (sort != Sort.MODIFIED) listOf("" to visible) else {
        val now = System.currentTimeMillis()
        visible.groupBy { d ->
            val age = (now - d.touched) / 1000
            if (age < 86400) "Today" else if (age < 7 * 86400) "Earlier this week" else "Older"
        }.toList()
    }

    fun subjectOf(d: CloudDocument) = model.folders?.firstOrNull { it.id == d.folderId }?.name
    val checkedDocs = model.documents.orEmpty().filter { it.id in checked }.sortedWith(FolderExports.byExercise)
    fun endSelect() { checked = emptySet(); selecting = false }

    fun zip(docs: List<CloudDocument>, name: String) {
        val a = activity ?: return
        if (busy != null || docs.isEmpty()) return
        busy = "Making PDFs, 0 of ${docs.size}"
        scope.launch {
            try {
                val f = FolderExports.zip(a, docs.map { ExportEntry(it, subjectOf(it)) }, name, model.settings.font) { d, t -> busy = "Making PDFs, $d of $t" }
                RecordExports.share(a, f, "application/zip")
                if (selecting) endSelect()
            } catch (e: Exception) { model.show(e.message ?: "Unable to create the zip.") }
            busy = null
        }
    }

    fun drive(docs: List<CloudDocument>) {
        val a = activity ?: return
        val u = model.user ?: return
        if (busy != null || docs.isEmpty()) return
        busy = "Saving to Drive, 0 of ${docs.size}"
        scope.launch {
            try {
                val n = DriveBackup.backUp(a, docs.map { ExportEntry(it, subjectOf(it)) }, u.uid, model.settings.font) { d, t -> busy = "Saving to Drive, $d of $t" }
                model.show(if (n == 1) "Saved \"${docs[0].title}\" to Google Drive." else "Saved $n files to Google Drive.")
                if (selecting) endSelect()
            } catch (e: Exception) { model.show(e.message ?: "Google Drive error.") }
            busy = null
        }
    }

    fun shareFolder(f: Folder, docs: List<CloudDocument>) {
        val a = activity ?: return
        if (busy != null) return
        busy = "Sharing ${f.name}…"
        scope.launch {
            try {
                val url = FolderExports.shareFolder(f, docs) { d -> busy = "Sharing, $d of ${docs.size}" }
                (a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Record Lab link", url))
                model.show("Link copied. Anyone with it can view and copy the records.")
                RecordExports.shareText(a, url)
            } catch (e: Exception) { model.show(e.message ?: "Couldn't share.") }
            busy = null
        }
    }

    fun zipName(docs: List<CloudDocument>): String {
        val s = docs.map { subjectOf(it) ?: "" }.toSet()
        return if (s.size == 1 && s.first().isNotEmpty()) s.first() else "record-lab-files"
    }

    @Composable
    fun FolderMenu(f: Folder, expanded: Boolean, onClose: () -> Unit) {
        val docs = model.documents.orEmpty().filter { it.folderId == f.id }.sortedWith(FolderExports.byExercise)
        DropdownMenu(expanded, onClose, containerColor = Color.White) {
            MenuRow("Rename", Icons.Outlined.Edit) { onClose(); renamingFolder = f }
            MenuRow("Record layout", Icons.AutoMirrored.Outlined.ListAlt) { onClose(); layoutFolder = f }
            if (model.cloud) MenuRow("Share link", Icons.Outlined.Link) { onClose(); shareFolder(f, docs) }
            MenuRow("Download all as ZIP", Icons.Outlined.Archive, enabled = docs.isNotEmpty()) { onClose(); zip(docs, f.name) }
            if (model.cloud) MenuRow("Save to Google Drive", Icons.Outlined.AddToDrive, enabled = docs.isNotEmpty()) { onClose(); drive(docs) }
            HorizontalDivider(color = Palette.line)
            MenuRow("Delete subject", Icons.Outlined.Delete, danger = true) { onClose(); deletingFolder = f }
        }
    }

    @Composable
    fun FileMenu(d: CloudDocument, expanded: Boolean, onClose: () -> Unit) {
        DropdownMenu(expanded, onClose, containerColor = Color.White) {
            MenuRow("Open in editor", Icons.Outlined.EditNote) { onClose(); router.open(d) }
            MenuRow("Rename", Icons.Outlined.Edit) { onClose(); renaming = d }
            MenuRow("Move to subject", Icons.Outlined.Folder) { onClose(); moving = listOf(d) }
            MenuRow("Download PDF", Icons.Outlined.FileDownload) { onClose(); activity?.let { a -> scope.launch { sharePdf(a, d, model) } } }
            if (model.cloud) MenuRow("Save to Google Drive", Icons.Outlined.AddToDrive) { onClose(); drive(listOf(d)) }
            MenuRow("Select", Icons.Outlined.CheckCircleOutline) { onClose(); selecting = true; checked = setOf(d.id) }
            HorizontalDivider(color = Palette.line)
            MenuRow("Delete", Icons.Outlined.Delete, danger = true) { onClose(); deleting = d }
        }
    }

    Box(Modifier.fillMaxSize()) {
        AppCanvas()
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // Toolbar
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (folder != null) {
                    TextButton({ router.filesFolder = null }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, tint = Palette.accent, modifier = Modifier.size(18.dp))
                        Text(" All files", color = Palette.accent, style = Typeface.text(15f, FontWeight.Medium))
                    }
                }
                Spacer(Modifier.weight(1f))
                if (model.documents.orEmpty().isNotEmpty()) {
                    TextButton({ selecting = !selecting; checked = emptySet() }) {
                        Text(if (selecting) "Done" else "Select", color = Palette.accent, style = Typeface.text(15f, if (selecting) FontWeight.SemiBold else FontWeight.Normal))
                    }
                }
                if (folder != null && !selecting) {
                    var open by remember { mutableStateOf(false) }
                    Box {
                        IconButton({ open = true }) { Icon(Icons.Outlined.MoreHoriz, "Subject actions", tint = Palette.accent) }
                        FolderMenu(folder, open) { open = false }
                    }
                }
                if (!selecting) {
                    IconButton({ router.newRecord(model, router.filesFolder) }, enabled = model.user != null) {
                        Icon(Icons.Outlined.EditNote, "New record", tint = if (model.user != null) Palette.accent else Palette.inkSoft.copy(alpha = 0.4f))
                    }
                }
            }

            if (model.user == null) {
                Empty(Icons.Outlined.Cloud, "Sign in to see your files", "Records you save to the cloud live here, on every device you sign in from.") {
                    PrimaryButton({ router.signingIn = true }) {
                        Icon(Icons.Outlined.AccountCircle, null, Modifier.size(18.dp)); Text("Sign in", style = Typeface.text(14f, FontWeight.SemiBold))
                    }
                }
                return@Column
            }
            if (model.documents?.isEmpty() == true) {
                Title(folder?.name ?: "My files")
                Empty(Icons.Outlined.Description, "No files yet", "Write a record and choose Save to cloud. It shows up here.") {
                    PrimaryButton({ router.newRecord(model) }) {
                        Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Text("New record", style = Typeface.text(14f, FontWeight.SemiBold))
                    }
                }
                return@Column
            }

            LazyVerticalGrid(
                GridCells.Fixed(2),
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp + bottomInset + if (selecting) 72.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val full = GridItemSpan(2)
                item(span = { full }) { Title(folder?.name ?: "My files") }
                item(span = { full }) { SearchField(query) { query = it } }
                item(span = { full }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        var sortOpen by remember { mutableStateOf(false) }
                        Box(Modifier.weight(1f)) {
                            Row(
                                Modifier.fillMaxWidth().height(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.7f))
                                    .border(1.dp, Palette.line, CircleShape).clickable { sortOpen = true },
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            ) {
                                Icon(when (sort) { Sort.MODIFIED -> Icons.Outlined.Schedule; Sort.EXERCISE -> Icons.Outlined.Numbers; Sort.NAME -> Icons.Outlined.SortByAlpha }, null, tint = Palette.inkSoft, modifier = Modifier.size(15.dp))
                                T(sort.label, Typeface.text(12f, FontWeight.SemiBold), Palette.inkSoft)
                            }
                            DropdownMenu(sortOpen, { sortOpen = false }, containerColor = Color.White) {
                                Sort.entries.forEach { s ->
                                    DropdownMenuItem({ Text(s.label, style = Typeface.text(14f, if (s == sort) FontWeight.SemiBold else FontWeight.Normal)) }, { sort = s; sortOpen = false },
                                        trailingIcon = { if (s == sort) Icon(Icons.Filled.CheckCircle, null, tint = Palette.accent, modifier = Modifier.size(16.dp)) })
                                }
                            }
                        }
                        Row(Modifier.height(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.7f)).border(1.dp, Palette.line, CircleShape)) {
                            listOf(true, false).forEach { g ->
                                Box(
                                    Modifier.width(44.dp).height(36.dp).background(if (grid == g) Palette.accentSoft else Color.Transparent)
                                        .clickable { grid = g; prefs.edit().putString("files-view", if (g) "grid" else "list").apply() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(if (g) Icons.Outlined.GridView else Icons.AutoMirrored.Outlined.ViewList, if (g) "Grid view" else "List view",
                                        tint = if (grid == g) Palette.accentInk else Palette.inkSoft, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                    }
                }
                if (folder == null && query.isEmpty()) {
                    item(span = { full }) {
                        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            T("Subjects", Typeface.text(12f, FontWeight.SemiBold), Palette.inkSoft.copy(alpha = 0.8f), Modifier.weight(1f))
                            TextButton({ newSubject = true }) {
                                Icon(Icons.Outlined.CreateNewFolder, null, tint = Palette.accent, modifier = Modifier.size(16.dp))
                                Text(" New subject", style = Typeface.text(12f, FontWeight.SemiBold), color = Palette.accent)
                            }
                        }
                    }
                    items(model.folders.orEmpty(), key = { "f" + it.id }) { f ->
                        var open by remember { mutableStateOf(false) }
                        val n = model.documents?.count { it.folderId == f.id } ?: 0
                        val label = if (f.layoutMode == LayoutMode.DEFAULT) "" else " · " + if (f.layoutMode == LayoutMode.CUSTOM) "custom layout" else "programming lab"
                        Box {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).background(Palette.paper)
                                    .border(1.dp, Palette.line, RoundedCornerShape(16.dp))
                                    .combinedClickable(onLongClick = { open = true }) { router.filesFolder = f.id }
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Filled.Folder, null, tint = Palette.accent.copy(alpha = 0.85f), modifier = Modifier.size(24.dp))
                                Column(Modifier.weight(1f)) {
                                    T(f.name, Typeface.text(13f, FontWeight.SemiBold), maxLines = 1)
                                    T("$n ${if (n == 1) "file" else "files"}$label", Typeface.text(11f), Palette.inkSoft.copy(alpha = 0.7f), maxLines = 1)
                                }
                            }
                            FolderMenu(f, open) { open = false }
                        }
                    }
                }
                if (model.documents == null) {
                    items(6) { Box(Modifier.fillMaxWidth().height(212.dp).clip(RoundedCornerShape(16.dp)).background(Palette.paper).border(1.dp, Palette.line, RoundedCornerShape(16.dp))) }
                } else if (visible.isEmpty()) {
                    item(span = { full }) {
                        Box(Modifier.heightIn(min = 260.dp)) {
                            Empty(
                                Icons.Outlined.Search,
                                if (query.isNotEmpty()) "Nothing matches “$query”" else "No files in this subject yet",
                                if (query.isNotEmpty()) "Check the spelling or try the exercise number." else "Use ⋯ on a file, then Move to subject.",
                            ) {}
                        }
                    }
                }
                groups.forEach { (label, docs) ->
                    if (label.isNotEmpty()) item(span = { full }, key = "g$label") {
                        T(label, Typeface.text(12f, FontWeight.SemiBold), Palette.inkSoft.copy(alpha = 0.8f), Modifier.padding(horizontal = 4.dp))
                    }
                    if (grid) {
                        items(docs, key = { it.id }) { d ->
                            var open by remember { mutableStateOf(false) }
                            Box {
                                FileCard(d, if (selecting) d.id in checked else null, onMenu = { open = true }) {
                                    if (selecting) checked = if (d.id in checked) checked - d.id else checked + d.id else router.open(d)
                                }
                                Box(Modifier.align(Alignment.BottomEnd)) { FileMenu(d, open) { open = false } }
                            }
                        }
                    } else {
                        item(span = { full }, key = "list$label") {
                            Column(Modifier.fillMaxWidth().card()) {
                                docs.forEachIndexed { i, d ->
                                    if (i > 0) Rule()
                                    var open by remember { mutableStateOf(false) }
                                    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Row(
                                            Modifier.weight(1f).clickable {
                                                if (selecting) checked = if (d.id in checked) checked - d.id else checked + d.id else router.open(d)
                                            }.padding(start = 14.dp, top = 10.dp, bottom = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Icon(
                                                if (selecting) (if (d.id in checked) Icons.Filled.CheckCircle else Icons.Outlined.Circle) else Icons.Outlined.Description,
                                                null, tint = Palette.accent, modifier = Modifier.size(20.dp),
                                            )
                                            Column(Modifier.weight(1f)) {
                                                T(d.title, Typeface.text(14f, FontWeight.SemiBold), maxLines = 1)
                                                T((if (d.exercise.isBlank()) "" else "Ex. ${d.exercise} · ") + relativeTime(d.updatedAt), Typeface.text(12f), Palette.inkSoft.copy(alpha = 0.75f))
                                            }
                                        }
                                        Box {
                                            IconButton({ open = true }) { Icon(Icons.Outlined.MoreHoriz, "More actions", tint = Palette.inkSoft) }
                                            FileMenu(d, open) { open = false }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Selection bar
        AnimatedVisibility(selecting, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset), enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            val ids = visible.map { it.id }
            val all = ids.isNotEmpty() && ids.all { it in checked }
            val none = checked.isEmpty()
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth()
                    .softShadow(CircleShape, 18.dp, 8.dp, 0.2f).clip(CircleShape).background(Color.White.copy(alpha = 0.96f))
                    .border(1.dp, Color.Black.copy(alpha = 0.06f), CircleShape).padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton({ checked = if (all) checked - ids.toSet() else checked + ids }) {
                    Text(if (all) "Clear" else "All", style = Typeface.text(14f, FontWeight.SemiBold), color = Palette.accent)
                }
                T(if (none) "Select files" else "${checked.size} selected", Typeface.text(13f), Palette.inkSoft, Modifier.weight(1f), 1)
                val enabled = !none && busy == null
                BarButton(Icons.Outlined.Archive, "Download ZIP", enabled) { zip(checkedDocs, zipName(checkedDocs)) }
                if (model.cloud) BarButton(Icons.Outlined.AddToDrive, "Save to Google Drive", enabled) { drive(checkedDocs) }
                BarButton(Icons.Outlined.Folder, "Move to subject", enabled) { moving = checkedDocs }
                BarButton(Icons.Outlined.Delete, "Delete", enabled, Palette.danger) { deletingChecked = true }
            }
        }

        busy?.let { BusyPill(it, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + if (selecting) 90.dp else 24.dp)) }
    }

    // Dialogs and sheets
    moving?.let { docs -> MoveSheet(model, docs, onDismiss = { moving = null }) { endSelect() } }
    layoutFolder?.let { f -> SubjectLayoutSheet(model, f) { layoutFolder = null } }
    renamingFolder?.let { f -> PromptDialog("Rename subject", f.name, "Subject name", "Rename", onDismiss = { renamingFolder = null }) { scope.launch { model.renameFolder(f, it) } } }
    deletingFolder?.let { f ->
        ConfirmDialog("Delete ${f.name}?", "The subject goes away. Its files are kept and move back to All files.", "Delete subject", onDismiss = { deletingFolder = null }) {
            if (router.filesFolder == f.id) router.filesFolder = null
            scope.launch { model.deleteFolder(f) }
        }
    }
    if (deletingChecked) {
        val n = checked.size
        ConfirmDialog("Delete $n ${if (n == 1) "file" else "files"}?", "This removes them from your account on every device. It can't be undone.", "Delete", onDismiss = { deletingChecked = false }) {
            val docs = checkedDocs
            scope.launch { docs.forEach { model.delete(it) }; endSelect() }
        }
    }
    renaming?.let { d -> PromptDialog("Rename file", d.title, "File name", "Rename", onDismiss = { renaming = null }) { scope.launch { model.rename(d, it) } } }
    if (newSubject) PromptDialog("New subject", "", "Data Structures", "Add subject", "Files you move here stay in All files too.", onDismiss = { newSubject = false }) { scope.launch { model.createFolder(it) } }
    deleting?.let { d ->
        ConfirmDialog("Delete ${d.title}?", "This removes the record from your account on every device. It can't be undone.", "Delete file", onDismiss = { deleting = null }) {
            scope.launch { model.delete(d) }
        }
    }
}

@Composable
private fun Title(text: String) = T(text, Typeface.display(34f, tracking = -0.5f), modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.05f)).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, null, tint = Palette.inkSoft.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
        androidx.compose.foundation.text.BasicTextField(
            query, onChange, Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 12.dp), singleLine = true,
            textStyle = Typeface.text(15f).copy(color = Palette.ink), cursorBrush = androidx.compose.ui.graphics.SolidColor(Palette.accent),
            decorationBox = { inner -> Box { if (query.isEmpty()) T("Search by title, exercise or aim", Typeface.text(15f), Palette.inkSoft.copy(alpha = 0.55f)); inner() } },
        )
    }
}

@Composable
fun MenuRow(label: String, icon: ImageVector, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val c = if (danger) Palette.danger else Palette.ink
    DropdownMenuItem(
        text = { Text(label, style = Typeface.text(14f, FontWeight.Medium), color = if (enabled) c else Palette.inkSoft.copy(alpha = 0.4f)) },
        leadingIcon = { Icon(icon, null, tint = if (enabled) (if (danger) Palette.danger else Palette.inkSoft) else Palette.inkSoft.copy(alpha = 0.3f), modifier = Modifier.size(20.dp)) },
        onClick = onClick, enabled = enabled,
    )
}

@Composable
private fun BarButton(icon: ImageVector, label: String, enabled: Boolean, tint: Color = Palette.ink, onClick: () -> Unit) {
    IconButton(onClick, enabled = enabled) { Icon(icon, label, tint = if (enabled) tint else Palette.inkSoft.copy(alpha = 0.35f)) }
}

@Composable
fun Empty(icon: ImageVector, title: String, body: String, action: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp).padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = Palette.accent.copy(alpha = 0.6f), modifier = Modifier.size(40.dp))
        Text(title, style = Typeface.display(19f), color = Palette.ink, textAlign = TextAlign.Center)
        Text(body, style = Typeface.text(14f), color = Palette.inkSoft.copy(alpha = 0.85f), textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 280.dp))
        Box(Modifier.padding(top = 4.dp)) { action() }
    }
}

@Composable
private fun FileCard(document: CloudDocument, checked: Boolean?, onMenu: () -> Unit, open: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Color.White)
            .border(if (checked == true) 2.dp else 1.dp, if (checked == true) Palette.accent else Palette.line, shape),
    ) {
        Box(Modifier.fillMaxWidth().height(160.dp).background(Palette.paper.copy(alpha = 0.6f)).combinedClickableCompat(onLongClick = onMenu, onClick = open)) {
            FileThumb(document, Modifier.fillMaxSize())
            if (checked != null) {
                Icon(
                    if (checked) Icons.Filled.CheckCircle else Icons.Outlined.Circle, null,
                    tint = if (checked) Palette.accent else Palette.inkSoft.copy(alpha = 0.5f),
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(26.dp).clip(CircleShape).background(Color.White),
                )
            }
        }
        Rule()
        Row(Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Description, null, tint = Palette.accent, modifier = Modifier.size(16.dp))
            Column(Modifier.weight(1f)) {
                T(document.title, Typeface.text(13f, FontWeight.SemiBold), maxLines = 1)
                T("Edited ${relativeTime(document.updatedAt)}", Typeface.text(11f), Palette.inkSoft.copy(alpha = 0.7f), maxLines = 1)
            }
            Box(Modifier.size(36.dp, 40.dp).clickable(onClick = onMenu), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.MoreVert, "More actions", tint = Palette.inkSoft)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onLongClick: () -> Unit, onClick: () -> Unit) = combinedClickable(onLongClick = onLongClick, onClick = onClick)

/** "Move to subject" sheet (MoveToSubjectModal). */
@Composable
fun MoveSheet(model: AppModel, documents: List<CloudDocument>, onDismiss: () -> Unit, done: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    Sheet(onDismiss, if (documents.size == 1) "Move to subject" else "Move ${documents.size} files", fullHeight = false, background = { Box(Modifier.fillMaxSize().background(Palette.paper)) }) {
        Column(Modifier.padding(16.dp).fillMaxWidth().settingsCard()) {
            val rows = listOf<Pair<String?, String>>(null to "No subject") + model.folders.orEmpty().map { it.id to it.name }
            rows.forEachIndexed { i, (id, name) ->
                if (i > 0) DashedRule()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable {
                        scope.launch { documents.forEach { model.move(it, id) } }
                        done(); onDismiss()
                    }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(if (id == null) Icons.Outlined.Inbox else Icons.Outlined.Folder, null, tint = Palette.accent)
                    T(name, Typeface.text(15f), modifier = Modifier.weight(1f))
                    if (documents.all { it.folderId == id }) Icon(Icons.Filled.CheckCircle, null, tint = Palette.accent, modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** Progress for long jobs (zip, Drive, links). */
@Composable
fun BusyPill(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier.softShadow(CircleShape, 16.dp, 6.dp, 0.2f).clip(CircleShape).background(Color.White.copy(alpha = 0.96f))
            .border(1.dp, Color.Black.copy(alpha = 0.06f), CircleShape).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CircularProgressIndicator(Modifier.size(16.dp), color = Palette.accent, strokeWidth = 2.dp)
        T(text, Typeface.text(13f, FontWeight.SemiBold))
    }
}

@Suppress("unused") private fun unusedActivity(a: Activity) = a
