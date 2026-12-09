package com.mohamedsameer.recordlab.ui

import com.mohamedsameer.recordlab.RecordLabApp
import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SlowMotionVideo
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.mohamedsameer.recordlab.model.J
import com.mohamedsameer.recordlab.model.RecordPayload
import com.mohamedsameer.recordlab.model.SectionDef
import com.mohamedsameer.recordlab.model.applyTemplate
import com.mohamedsameer.recordlab.model.defaultLayout
import com.mohamedsameer.recordlab.model.effectiveLayout
import com.mohamedsameer.recordlab.model.LayoutMode
import com.mohamedsameer.recordlab.model.layoutMode
import com.mohamedsameer.recordlab.print.RecordExports
import com.mohamedsameer.recordlab.print.RecordRenderer
import com.mohamedsameer.recordlab.services.AppModel
import com.mohamedsameer.recordlab.services.WebBridge
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** The editor on phones: slim top bar (back, Edit / Preview, AI, save/export), the form as accordions, and the A4 preview. */
@Composable
fun EditorScreen(model: AppModel, router: Router, session: EditorSession) {
    val activity = LocalActivity.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pristine = remember(session.id) { session.payload }
    var payload by remember(session.id) { mutableStateOf(session.payload) }
    var saved by remember(session.id) { mutableStateOf(if (session.docId == null) null else session.payload) }
    var docId by remember(session.id) { mutableStateOf(session.docId) }
    var folderId by remember(session.id) { mutableStateOf(session.folderId) }
    var preview by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }
    var signingIn by remember { mutableStateOf(false) }
    var paywall by remember { mutableStateOf<String?>(null) }
    var aiOpen by remember { mutableStateOf(false) }
    var run by remember { mutableStateOf<Boolean?>(null) } // null closed, else autoRun
    var menu by remember { mutableStateOf(false) }
    val dirty = payload != (saved ?: pristine)

    fun close() { router.editor = null }

    suspend fun save(): Boolean {
        if (model.user == null) { signingIn = true; return false }
        if (docId == null) planGate(RecordLabApp.instance.plans, model.documents?.size ?: 0)?.let { paywall = it; return false }
        saving = true
        return try {
            docId = model.save(payload, docId, folderId)
            saved = payload
            model.show("Saved to cloud.")
            true
        } catch (e: Exception) { model.show(e.message ?: "Couldn't save."); false } finally { saving = false }
    }

    fun work(name: String, job: suspend () -> Unit) {
        busy = name
        scope.launch {
            try { job() } catch (e: Exception) { model.show(e.message ?: "Something went wrong.") }
            busy = null
        }
    }

    fun exportPdf() = work("pdf") {
        val a = activity ?: return@work
        try { RecordExports.share(a, RecordExports.pdf(a, payload, model.settings.font), "application/pdf") }
        catch (_: Exception) { model.show("Unable to create the PDF.") }
    }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { payload = RecordExports.readRlab(context, uri); model.show("Opened the work file.") }
            .onFailure { model.show(it.message ?: "That file isn't a Record Lab work file.") }
    }

    BackHandler { if (dirty) confirmLeave = true else close() }

    Box(Modifier.fillMaxSize()) {
        GraphPaper()
        Column(Modifier.fillMaxSize()) {
            // MobileModeBar
            Column(Modifier.background(Palette.paper).statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.height(40.dp).clip(CircleShape).pressable { if (dirty) confirmLeave = true else close() }.padding(start = 6.dp, end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back to Home", tint = Palette.inkSoft, modifier = Modifier.size(20.dp))
                        T(" Home", Typeface.text(13f, FontWeight.SemiBold), Palette.inkSoft)
                    }
                    Spacer(Modifier.weight(1f))
                    Row(Modifier.clip(CircleShape).background(Palette.ink.copy(alpha = 0.06f)).padding(3.dp)) {
                        listOf(false to "Edit", true to "Preview").forEach { (p, label) ->
                            val on = preview == p
                            val bg by animateColorAsState(if (on) Color.White else Color.Transparent, label = "mode")
                            Row(
                                Modifier.heightIn(min = 34.dp).then(if (on) Modifier.softShadow(CircleShape, 3.dp, 1.dp, 0.1f, Color.Black) else Modifier)
                                    .clip(CircleShape).background(bg).clickable { preview = p }.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                val c = if (on) Palette.accent else Palette.inkSoft
                                Icon(if (p) Icons.Outlined.Visibility else Icons.Outlined.Edit, null, tint = c, modifier = Modifier.size(15.dp))
                                T(label, Typeface.text(13f, FontWeight.SemiBold), c)
                            }
                        }
                    }
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Palette.accentSoft).pressable { aiOpen = true }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.AutoAwesome, "Generate with AI", tint = Palette.accentInk, modifier = Modifier.size(18.dp))
                    }
                    Box {
                        PrimaryButton({ if (dirty) scope.launch { save() } else exportPdf() }, Modifier.size(40.dp), padding = PaddingValues(0.dp)) {
                            if (saving || busy != null) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            else Icon(if (dirty) Icons.Outlined.CloudUpload else Icons.Outlined.PictureAsPdf, if (dirty) "Save to cloud" else "Download PDF", Modifier.size(18.dp))
                        }
                    }
                    Box {
                        Box(Modifier.size(32.dp, 40.dp).clip(CircleShape).clickable { menu = true }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.MoreVert, "More actions", tint = Palette.inkSoft)
                        }
                        DropdownMenu(menu, { menu = false }, containerColor = Color.White) {
                            MenuRow(if (docId == null) "Save to cloud" else "Save changes", Icons.Outlined.CloudUpload) { menu = false; scope.launch { save() } }
                            MenuRow("Run the code", Icons.Outlined.PlayArrow) { menu = false; run = false }
                            HorizontalDivider(color = Palette.line)
                            MenuRow("PDF", Icons.Outlined.PictureAsPdf) { menu = false; exportPdf() }
                            MenuRow("Word (.docx)", Icons.Outlined.Description) {
                                menu = false
                                work("docx") { RecordExports.share(context, RecordExports.docx(context, payload, model.settings.font), "application/vnd.openxmlformats-officedocument.wordprocessingml.document") }
                            }
                            MenuRow("Print", Icons.Outlined.Print) { menu = false; work("print") { activity?.let { RecordExports.print(it, payload, model.settings.font) } } }
                            HorizontalDivider(color = Palette.line)
                            MenuRow("Share link", Icons.Outlined.Link) {
                                menu = false
                                if (model.user == null || !model.cloud) signingIn = true
                                else work("share") {
                                    val url = RecordExports.shareLink(payload)
                                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Record Lab link", url))
                                    model.show("Share link copied.")
                                    RecordExports.shareText(context, url)
                                }
                            }
                            MenuRow("Save work file (.rlab.json)", Icons.Outlined.Save) { menu = false; work("rlab") { RecordExports.share(context, RecordExports.rlab(context, payload), "application/json") } }
                            MenuRow("Open work file", Icons.Outlined.FileOpen) { menu = false; importer.launch(arrayOf("application/json", "application/octet-stream", "*/*")) }
                        }
                    }
                }
                Rule()
            }
            Crossfade(preview, Modifier.weight(1f), label = "panel") { p ->
                if (p) RecordPreview(payload, model.settings.font)
                else RecordForm(model, payload, { payload = it }, folderId, { id ->
                    folderId = id
                    // handleFolderChange: picking a subject also switches the record to its layout.
                    model.folders?.firstOrNull { it.id == id }?.let { f ->
                        payload = payload.applyTemplate(f.effectiveLayout(model.settings.defaultLayout))
                        if (f.layoutMode == LayoutMode.CUSTOM) model.show("Using the ${f.name} layout.")
                    }
                }) { run = false }
            }
        }
        ToastHost(model.toast, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp))
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false }, containerColor = Color.White,
            title = { Text("Leave without saving?", style = Typeface.display(20f)) },
            text = { T("Your changes to this record haven't been saved to the cloud.", Typeface.text(14f), Palette.inkSoft) },
            confirmButton = {
                TextButton({ confirmLeave = false; scope.launch { if (save()) close() } }) { Text("Save to cloud", style = Typeface.text(15f, FontWeight.SemiBold), color = Palette.accent) }
            },
            dismissButton = {
                TextButton({ confirmLeave = false; close() }) { Text("Discard changes", style = Typeface.text(15f), color = Palette.danger) }
            },
        )
    }
    if (signingIn) SignInSheet(model) { signingIn = false }
    paywall?.let { PlansSheet(model, it) { paywall = null } }
    if (aiOpen) AIAssistantSheet(model, payload, { payload = it }, onDismiss = { aiOpen = false }) { run = true }
    run?.let { auto -> RunCodeSheet(model, payload, { payload = it }, auto) { run = null } }
}

// Form

/** The record form (RecordEditorPanel): details, sheet setup, then each section in print order. */
@Composable
fun RecordForm(
    model: AppModel,
    payload: RecordPayload,
    onChange: (RecordPayload) -> Unit,
    folderId: String?,
    onFolder: (String?) -> Unit,
    onRun: () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(setOf("details")) }
    var generating by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    @Composable
    fun Section(id: String, title: String, index: String? = null, filled: Boolean, content: @Composable () -> Unit) =
        AccordionCard(title, index, filled, id in open, { open = if (id in open) open - id else open + id }, content)

    fun field(key: String): Pair<String, (String) -> Unit> = payload[key] to { v -> onChange(payload.set(key, v)) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 12.dp).padding(top = 12.dp, bottom = 48.dp).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Section("details", "Record details", filled = payload["title"].isNotBlank() || payload["exercise_number"].isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Labeled("Register number", Modifier.weight(1f)) { InputField(payload["rrn"], { onChange(payload.set("rrn", it)) }, "e.g. 24007160106", Modifier.fillMaxWidth(), KeyboardType.Number) }
                    Labeled("Exercise no.", Modifier.widthIn(max = 112.dp)) { InputField(payload["exercise_number"], { onChange(payload.set("exercise_number", it)) }, "Ex: 2", Modifier.fillMaxWidth(), KeyboardType.Number) }
                }
                Labeled("Date") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val fmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
                        val shown = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
                        val date = runCatching { fmt.parse(payload["date"]) }.getOrNull()
                        Box(
                            Modifier.clip(RoundedCornerShape(9.dp)).background(Color.Black.copy(alpha = 0.06f)).clickable {
                                val c = Calendar.getInstance().apply { date?.let { time = it } }
                                DatePickerDialog(context, { _, y, m, d ->
                                    onChange(payload.set("date", "%04d-%02d-%02d".format(y, m + 1, d)))
                                }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
                            }.padding(horizontal = 12.dp, vertical = 8.dp),
                        ) { T(date?.let { shown.format(it) } ?: "Pick a date", Typeface.text(15f), if (date == null) Palette.inkSoft else Palette.ink) }
                        Spacer(Modifier.weight(1f))
                        if (payload["date"].isBlank()) TextButton({ onChange(payload.set("date", RecordPayload.today())) }) { Text("Today", style = Typeface.text(13f, FontWeight.SemiBold), color = Palette.accent) }
                    }
                }
                Labeled("Title") { InputField(payload["title"], { onChange(payload.set("title", it)) }, "Binary search using recursion", Modifier.fillMaxWidth()) }
                if (model.user != null) {
                    Labeled("Subject") {
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.04f)).padding(horizontal = 4.dp)) {
                            MenuPicker(listOf<Pair<String?, String>>(null to "No subject") + model.folders.orEmpty().map { it.id to it.name }, folderId) { onFolder(it) }
                        }
                    }
                }
                if (!payload.isCustom) {
                    Column(Modifier.clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.03f)).padding(horizontal = 12.dp, vertical = 4.dp)) {
                        ToggleRow("Aim & algorithm", !payload.flag("hide_aim_algorithm", false), note = "Off prints both headings with blank space to write by hand. Text stays saved.") { onChange(payload.setFlag("hide_aim_algorithm", !it)) }
                        HorizontalDivider(color = Palette.line)
                        ToggleRow("Review questions", payload.flag("review_questions_enabled", true), note = "Print the questions and answers before the result.") { onChange(payload.setFlag("review_questions_enabled", it)) }
                        HorizontalDivider(color = Palette.line)
                        ToggleRow("Manual calculation", payload.flag("manual_calculation_enabled", false), note = "Blank ruled lines to work by hand, before the result.") { onChange(payload.setFlag("manual_calculation_enabled", it)) }
                    }
                }
            }
        }

        SheetSetupCard(payload, onChange)

        if (!payload.isCustom) {
            Section("aim", "Aim", "01", payload["aim"].isNotBlank()) { field("aim").let { (v, s) -> TextArea(v, s, "State what this experiment sets out to do.") } }
            Section("algorithm", "Algorithm", "02", payload["algorithm"].isNotBlank()) { field("algorithm").let { (v, s) -> TextArea(v, s, "Write the steps, one per line.") } }
            Section("code", "Source code", "03", payload["source_code"].isNotBlank()) { field("source_code").let { (v, s) -> TextArea(v, s, "Paste or type your program.", code = true) } }
            Section("output", "Output", "04", payload["output"].isNotBlank() || payload.outputImages.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    field("output").let { (v, s) -> TextArea(v, s, "Paste what the program printed.", code = true) }
                    SoftPill("Run the code", Icons.Outlined.PlayArrow, Palette.ink.copy(alpha = 0.06f), Palette.ink, onRun)
                    OutputImagesEditor(payload, onChange, null, true)
                }
            }
            if (payload.flag("review_questions_enabled", true)) {
                Section("review", "Review questions", filled = payload["review_questions"].isNotBlank()) { field("review_questions").let { (v, s) -> TextArea(v, s, "Write each question with its answer.") } }
            }
            if (payload.flag("manual_calculation_enabled", false)) {
                Section("manual", "Manual calculation", filled = false) {
                    Stepper("${payload.manualLines} lines", payload.manualLines, 5..80, 5) { onChange(payload.withManualLines(it)) }
                }
            }
        } else {
            val firstOutput = payload.sections.indexOfFirst { it.kind == SectionDef.Kind.OUTPUT || it.kind == SectionDef.Kind.CODEOUTPUT }
            payload.sections.forEachIndexed { i, s ->
                val index = "%02d".format(i + 1)
                fun sv(id: String): Pair<String, (String) -> Unit> = payload.sectionValue(id) to { v -> onChange(payload.withSectionValue(id, v)) }
                when (s.kind) {
                    SectionDef.Kind.LINES -> Section(s.id, s.title, index, false) { T("${s.lines} blank lines to write by hand.", Typeface.text(13f), Palette.inkSoft) }
                    SectionDef.Kind.CODEOUTPUT -> Section(s.id, s.title, index, payload.sectionValue(s.id).isNotBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            repeat(s.pairs) { p ->
                                val (codeId, outId) = s.pairIds(p)
                                val (codeTitle, outTitle) = s.pairTitles(p)
                                Labeled(codeTitle) { sv(codeId).let { (v, set) -> TextArea(v, set, "Type or paste. Spacing is kept.", code = true) } }
                                Labeled(outTitle) { sv(outId).let { (v, set) -> TextArea(v, set, "Paste what the program printed. Optional.", code = true) } }
                                OutputImagesEditor(payload, onChange, outId, i == firstOutput && p == 0)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                fun setPairs(n: Int) {
                                    val list = payload.record["sections"]?.array ?: return
                                    onChange(payload.setRec("sections", J.Arr(list.map { if (it["id"]?.string == s.id) it.with("pairs", J.num(n.coerceIn(1, 10))) else it })))
                                }
                                TextButton({ setPairs(s.pairs + 1) }, enabled = s.pairs < 10) {
                                    Icon(Icons.Outlined.Add, null, Modifier.size(16.dp), tint = Palette.accent); Text(" Add a program", style = Typeface.text(13f, FontWeight.SemiBold), color = Palette.accent)
                                }
                                if (s.pairs > 1) TextButton({ setPairs(s.pairs - 1) }) {
                                    Icon(Icons.Outlined.Remove, null, Modifier.size(16.dp), tint = Palette.danger); Text(" Remove last", style = Typeface.text(13f, FontWeight.SemiBold), color = Palette.danger)
                                }
                                Spacer(Modifier.weight(1f))
                                TextButton({
                                    generating = s.id
                                    scope.launch {
                                        val prefs = context.getSharedPreferences("recordlab", Context.MODE_PRIVATE)
                                        val identity = J.of(
                                            "user" to J.Str(prefs.getString("terminal.user", "student")!!),
                                            "host" to J.Str(prefs.getString("terminal.host", "lab-pc")!!),
                                            "dir" to J.Str(prefs.getString("terminal.dir", "record")!!),
                                        )
                                        try {
                                            val out = WebBridge.call(
                                                "return await RL.generateAll(record, id, remote, identity);",
                                                mapOf("record" to payload.record, "id" to J.Str(s.id), "remote" to J.Str(prefs.getString("run-remote", "") ?: ""), "identity" to identity),
                                            )
                                            val total = out["total"]?.number?.toInt() ?: 0
                                            val made = out["made"]?.number?.toInt() ?: 0
                                            val failed = out["failed"]?.number?.toInt() ?: 0
                                            if (total == 0) model.show("Add a program first.")
                                            else {
                                                out["record"]?.let { onChange(payload.withRecord(it)) }
                                                model.show(if (failed > 0) "Output made for $made of $total programs. $failed had errors." else "Output screenshots made for $made program${if (made == 1) "" else "s"}.")
                                            }
                                        } catch (_: Exception) { model.show("A program could not be run.") }
                                        generating = null
                                    }
                                }, enabled = generating == null) {
                                    if (generating == s.id) CircularProgressIndicator(Modifier.size(16.dp), color = Palette.accent, strokeWidth = 2.dp)
                                    else { Icon(Icons.Outlined.SlowMotionVideo, null, Modifier.size(16.dp), tint = Palette.accent); Text(" Run all", style = Typeface.text(13f, FontWeight.SemiBold), color = Palette.accent) }
                                }
                            }
                        }
                    }
                    SectionDef.Kind.OUTPUT -> Section(s.id, s.title, index, payload.sectionValue(s.id).isNotBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            sv(s.id).let { (v, set) -> TextArea(v, set, "Write this section.") }
                            OutputImagesEditor(payload, onChange, s.id, i == firstOutput)
                        }
                    }
                    else -> Section(s.id, s.title, index, payload.sectionValue(s.id).isNotBlank()) {
                        sv(s.id).let { (v, set) -> TextArea(v, set, if (s.kind == SectionDef.Kind.CODE) "Type or paste. Spacing is kept." else "Write this section.", code = s.kind == SectionDef.Kind.CODE) }
                    }
                }
            }
        }
        Section("result", if (payload.isCustom) payload.resultTitle else "Result", filled = payload["result"].isNotBlank()) {
            field("result").let { (v, s) -> TextArea(v, s, "Conclude in a sentence or two.") }
        }
    }
}

/** Folding card with a mono index, display title and a dot when it has content. */
@Composable
fun AccordionCard(title: String, index: String?, filled: Boolean, isOpen: Boolean, toggle: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val rot by animateFloatAsState(if (isOpen) 180f else 0f, label = "chev")
    Column(
        Modifier.fillMaxWidth().softShadow(shape, if (isOpen) 8.dp else 2.dp, 2.dp, if (isOpen) 0.06f else 0.03f)
            .clip(shape).background(Color.White).border(1.dp, if (isOpen) Color(0xB3EABF98) else Palette.line, shape),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = toggle).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            index?.let { T(it, Typeface.mono(11f, FontWeight.Medium), Palette.inkSoft.copy(alpha = 0.55f)) }
            T(title, Typeface.display(17f))
            if (filled) Box(Modifier.size(6.dp).clip(CircleShape).background(Palette.accent))
            Spacer(Modifier.weight(1f))
            Icon(Icons.Outlined.ExpandMore, if (isOpen) "Collapse" else "Expand", tint = Palette.inkSoft.copy(alpha = 0.6f), modifier = Modifier.size(20.dp).rotate(rot))
        }
        AnimatedVisibility(isOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) { content() }
        }
    }
}

/** Auto-growing text area (AutoTextarea). Code keeps spacing and turns off autocorrect. */
@Composable
fun TextArea(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, code: Boolean = false, minLines: Int = 3) {
    var focused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(if (focused) Color.White else Color.Black.copy(alpha = 0.04f), label = "area")
    val style: TextStyle = if (code) Typeface.mono(14f) else Typeface.text(16f)
    val shape = RoundedCornerShape(14.dp)
    BasicTextField(
        value, onChange,
        modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.clip(shape).background(bg)
            .border(1.dp, if (focused) Palette.accent.copy(alpha = 0.5f) else Color.Transparent, shape).padding(12.dp),
        textStyle = style.copy(color = Palette.ink),
        minLines = minLines,
        cursorBrush = SolidColor(Palette.accent),
        keyboardOptions = KeyboardOptions(capitalization = if (code) KeyboardCapitalization.None else KeyboardCapitalization.Sentences, autoCorrectEnabled = !code),
        decorationBox = { inner -> Box { if (value.isEmpty()) Text(placeholder, style = style.copy(color = Palette.inkSoft.copy(alpha = 0.55f))); inner() } },
    )
}

/** Soft capsule action (Run the code, Add images). */
@Composable
fun SoftPill(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, bg: Color, fg: Color, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 38.dp).clip(CircleShape).background(bg).pressable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
        T(label, Typeface.text(13f, FontWeight.SemiBold), fg)
    }
}

// Preview

/** The A4 preview: the web's own pages, fit to width, with zoom and a page count. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RecordPreview(payload: RecordPayload, font: String) {
    var html by remember { mutableStateOf<String?>(null) }
    var pages by remember { mutableStateOf(1) }
    var zoom by remember { mutableStateOf(1.0) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(payload, font) {
        delay(60)
        try {
            val doc = RecordRenderer.printDocument(payload, font)
            pages = doc.pages
            html = RecordRenderer.previewHtml(doc.html)
            failed = false
        } catch (_: Exception) { failed = true }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFFECEBE6))) {
        val h = html
        when {
            h != null -> AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.builtInZoomControls = false
                        setBackgroundColor(android.graphics.Color.rgb(236, 235, 230))
                        tag = arrayOf<Any?>(null, 1.0)
                    }
                },
                modifier = Modifier.fillMaxSize(),
                update = { web ->
                    @Suppress("UNCHECKED_CAST") val state = web.tag as Array<Any?>
                    if (state[0] != h) {
                        state[0] = h
                        val seeded = h.replaceFirst("<head>", "<head><script>window.RL_ZOOM = $zoom;</script>")
                        web.loadDataWithBaseURL("https://record-lab.vercel.app/", seeded, "text/html", "utf-8", null)
                    } else if (state[1] != zoom) {
                        web.evaluateJavascript("window.RL_ZOOM = $zoom; window.rlFit && rlFit();", null)
                    }
                    state[1] = zoom
                },
            )
            failed -> Centered(Modifier.fillMaxSize()) { T("Unable to lay out the preview.", Typeface.text(14f), Palette.inkSoft) }
            else -> Centered(Modifier.fillMaxSize()) { CircularProgressIndicator(color = Palette.accent) }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp).height(44.dp)
                .softShadow(CircleShape, 14.dp, 6.dp, 0.16f).clip(CircleShape).background(Color.White.copy(alpha = 0.92f))
                .border(1.dp, Color.Black.copy(alpha = 0.06f), CircleShape).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).clickable { zoom = maxOf(0.5, zoom - 0.25) }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.ZoomOut, "Zoom out", tint = Palette.ink, modifier = Modifier.size(20.dp)) }
            Box(Modifier.heightIn(min = 40.dp).widthIn(min = 48.dp).clip(CircleShape).clickable { zoom = 1.0 }, contentAlignment = Alignment.Center) {
                T(if (zoom == 1.0) "Fit" else "${(zoom * 100).toInt()}%", Typeface.mono(12f, FontWeight.Medium))
            }
            Box(Modifier.size(40.dp).clip(CircleShape).clickable { zoom = minOf(3.0, zoom + 0.25) }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.ZoomIn, "Zoom in", tint = Palette.ink, modifier = Modifier.size(20.dp)) }
            Box(Modifier.padding(horizontal = 6.dp).size(1.dp, 18.dp).background(Palette.line))
            T("$pages ${if (pages == 1) "page" else "pages"}", Typeface.text(12f, FontWeight.SemiBold), Palette.inkSoft, Modifier.padding(end = 8.dp))
        }
    }
}
