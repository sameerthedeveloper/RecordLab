package com.mohamedsameer.recordlab.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mohamedsameer.recordlab.BuildConfig
import com.mohamedsameer.recordlab.model.AppSettings
import com.mohamedsameer.recordlab.model.LayoutMode
import com.mohamedsameer.recordlab.model.SectionPreset
import com.mohamedsameer.recordlab.model.defaultLayout
import com.mohamedsameer.recordlab.model.Folder
import com.mohamedsameer.recordlab.model.layoutLabel
import com.mohamedsameer.recordlab.model.layoutMode
import com.mohamedsameer.recordlab.model.sheetPayload
import com.mohamedsameer.recordlab.model.withDefaultLayout
import com.mohamedsameer.recordlab.model.withSheetPayload
import com.mohamedsameer.recordlab.services.AccountService
import com.mohamedsameer.recordlab.services.AppModel
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private enum class Page(val label: String, val icon: ImageVector) {
    ACCOUNT("Account", Icons.Outlined.AccountCircle),
    PLAN("Plan", Icons.Outlined.CreditCard),
    APPEARANCE("Appearance", Icons.Outlined.Palette),
    APP("App", Icons.Outlined.PhoneAndroid),
    AI("AI assistant", Icons.Outlined.AutoAwesome),
    RECORD("Record", Icons.Outlined.Description),
    HEADING("Heading", Icons.Outlined.TableChart),
    WATERMARK("Watermark", Icons.Outlined.WaterDrop),
    SECTIONS("Record sections", Icons.AutoMirrored.Outlined.ListAlt),
    SUBJECTS("Subjects", Icons.Outlined.Folder),
}

private val groups = listOf(
    "You" to listOf(Page.ACCOUNT, Page.PLAN),
    "How it looks" to listOf(Page.APPEARANCE, Page.APP, Page.AI),
    "Every new record" to listOf(Page.RECORD, Page.HEADING, Page.WATERMARK),
    "Layout" to listOf(Page.SECTIONS, Page.SUBJECTS),
)

private val styles = listOf(
    Triple("apple", "Modern", "Apple-style, clean, neutral"),
    Triple("soft", "Soft", "Warm, frosted, rounded"),
    Triple("material", "Material", "Tonal, flat, Android-like"),
    Triple("classic", "Classic", "Flat, crisp, original"),
)

/** Settings (SettingsModal `screen`): grouped index on graph paper; each row pushes a page. Edits are a draft until Save. */
@Composable
fun SettingsScreen(model: AppModel, bottomInset: Dp) {
    var draft by remember { mutableStateOf(model.settings) }
    LaunchedEffect(model.settings) { draft = model.settings }
    var page by rememberSaveable { mutableStateOf<Page?>(null) }
    val dirty = draft != model.settings
    BackHandler(page != null) { page = null }

    fun note(p: Page): String = when (p) {
        Page.ACCOUNT -> "Name, department and sign-in"
        Page.PLAN -> planNote(model)
        Page.APPEARANCE -> "${styles.firstOrNull { it.first == draft.uiStyle }?.second ?: "Modern"} interface on the web"
        Page.APP -> "Version and storage"
        Page.RECORD -> "${draft.fontLabel}, ${draft.recordFormat} format"
        Page.HEADING -> "Title table, ${fmt1(draft.headerHeight)} mm tall"
        Page.AI -> when (draft.aiStart) { "import" -> "Opens on Paste & import"; "direct" -> "Opens on Direct"; else -> "Opens on Copy prompt" }
        Page.WATERMARK -> if (draft.rrn.isEmpty()) "Add a register number to print it" else "Prints ${draft.rrn}, ${draft.sheetPayload.watermark.opacity.toInt()}% opacity"
        Page.SECTIONS -> draft.defaultLayout?.let { "Custom, ${it.sections.size} sections" } ?: "Programming lab"
        Page.SUBJECTS -> "${model.folders?.size ?: 0} subjects, layout for each"
    }

    Box(Modifier.fillMaxSize()) {
        GraphPaper()
        AnimatedContent(page, transitionSpec = {
            if (targetState != null) slideInHorizontally { it } togetherWith slideOutHorizontally { -it / 3 } + fadeOut()
            else slideInHorizontally { -it / 3 } + fadeIn() togetherWith slideOutHorizontally { it }
        }, label = "settings") { p ->
            Box(Modifier.fillMaxSize()) {
                GraphPaper()
                Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = bottomInset + if (dirty) 120.dp else 40.dp)) {
                    if (p == null) {
                        T("Settings", Typeface.display(38f, tracking = -0.6f), modifier = Modifier.padding(start = 4.dp, top = 12.dp))
                        T("Defaults for every new record", Typeface.text(13f), Palette.inkSoft, Modifier.padding(start = 4.dp, top = 6.dp, bottom = 24.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                            groups.forEach { (name, all) ->
                                val pages = all.filter { it != Page.PLAN || com.mohamedsameer.recordlab.RecordLabApp.instance.plans.enabled }
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    T(name, Typeface.italic(14f), Palette.inkSoft, Modifier.padding(horizontal = 4.dp))
                                    Column(Modifier.fillMaxWidth().settingsCard()) {
                                        pages.forEachIndexed { i, pg ->
                                            if (i > 0) DashedRule()
                                            SettingsRow(pg.label, note(pg), pg.icon) { page = pg }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Row(Modifier.height(48.dp).clip(CircleShape).clickable { page = null }.padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, tint = Palette.accent, modifier = Modifier.size(20.dp))
                            T(" Settings", Typeface.text(15f, FontWeight.Medium), Palette.accent)
                        }
                        T(p.label, Typeface.display(30f, tracking = -0.4f), modifier = Modifier.padding(horizontal = 4.dp))
                        T(note(p), Typeface.text(13f), Palette.inkSoft, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 14.dp))
                        Column(Modifier.fillMaxWidth().settingsCard().padding(16.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                            PageContent(model, p, draft) { draft = it }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(dirty, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            val s = RoundedCornerShape(18.dp)
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().softShadow(s, 20.dp, 12.dp, 0.3f).clip(s).background(Color.White).border(1.dp, Palette.line, s).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton({ draft = model.settings }) { Text("Discard", style = Typeface.text(14f, FontWeight.SemiBold), color = Palette.inkSoft) }
                PrimaryButton({ model.saveSettings(draft) }, Modifier.weight(1f)) { Text("Save settings") }
            }
        }
    }
}

private fun fmt1(d: Double) = if (d == Math.rint(d)) d.toLong().toString() else "%.1f".format(d)

/** Pressed rows tint and show an accent tick on the left edge. */
@Composable
private fun SettingsRow(label: String, note: String, icon: ImageVector, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(Modifier.fillMaxWidth().background(Palette.accentSoft.copy(alpha = if (pressed) 0.5f else 0f)).clickable(source, null, onClick = onClick)) {
        if (pressed) Box(Modifier.align(Alignment.CenterStart).padding(vertical = 12.dp).width(3.dp).height(42.dp).clip(CircleShape).background(Palette.accent))
        Row(Modifier.heightIn(min = 66.dp).padding(start = 20.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, null, tint = Palette.accent, modifier = Modifier.size(24.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                T(label, Typeface.display(18f))
                T(note, Typeface.text(12.5f), Palette.inkSoft, maxLines = 1)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Palette.inkSoft.copy(alpha = 0.4f), modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun Block(title: String, hint: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        T(title, Typeface.display(15f))
        content()
        hint?.let { T(it, Typeface.text(12f), Palette.inkSoft.copy(alpha = 0.75f)) }
    }
}

@Composable
private fun PageContent(model: AppModel, page: Page, draft: AppSettings, set: (AppSettings) -> Unit) {
    val sheet = draft.sheetPayload
    when (page) {
        Page.ACCOUNT -> AccountPage(model, draft, set)
        Page.PLAN -> PlanSettingsPage(model)
        Page.APPEARANCE -> Block("Interface style", "This app keeps its own look; the style applies to the web app on every device you sign in from.") {
            styles.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { (id, name, note) ->
                        val on = draft.uiStyle == id
                        val s = RoundedCornerShape(16.dp)
                        Column(
                            Modifier.weight(1f).clip(s).background(if (on) Palette.accentSoft.copy(alpha = 0.4f) else Color.White)
                                .border(if (on) 1.5.dp else 1.dp, if (on) Palette.accent else Palette.line, s).pressable { set(draft.withUiStyle(id)) }.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            StylePreview(id, Modifier.padding(bottom = 8.dp))
                            T(name, Typeface.text(13f, FontWeight.Bold))
                            T(note, Typeface.text(11f), Palette.inkSoft.copy(alpha = 0.75f), maxLines = 2)
                        }
                    }
                }
            }
        }
        Page.APP -> {
            Block("Version") { T(BuildConfig.VERSION_NAME, Typeface.text(15f)) }
            HorizontalDivider(color = Palette.line)
            Block("Where records are kept") {
                T(
                    if (model.cloud) "In your account, synced with the web app. Sign in on any device to open them."
                    else "Demo mode: records stay on this phone. Add google-services.json to the build to sync with your account.",
                    Typeface.text(14f), Palette.inkSoft,
                )
            }
        }
        Page.AI -> AIPage(draft, set)
        Page.RECORD -> {
            Block("Document font", "Used for the whole record in the preview and the PDF.") {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.04f)).padding(horizontal = 4.dp)) {
                    MenuPicker(AppSettings.fonts, draft.font) { set(draft.withFont(it)) }
                }
            }
            HorizontalDivider(color = Palette.line)
            Block("Record format") { FormatPanel(sheet) { set(draft.withSheetPayload(it)) } }
            HorizontalDivider(color = Palette.line)
            Block("Page border", "The frame drawn around every page.") { PageBorderPanel(sheet) { set(draft.withSheetPayload(it)) } }
        }
        Page.HEADING -> {
            Block("Title table height", "The box with the exercise number, date and title at the top of page one.") {
                Stepper("${fmt1(draft.headerHeight)} mm", draft.headerHeight.toInt(), 14..60) { set(draft.withHeaderHeight(it.toDouble())) }
            }
            HorizontalDivider(color = Palette.line)
            Block("Lines and title", "Tap a line in the diagram to restyle it.") { HeadingPanel(sheet) { set(draft.withSheetPayload(it)) } }
        }
        Page.WATERMARK -> WatermarkPanel(sheet) { set(draft.withSheetPayload(it)) }
        Page.SECTIONS -> Block("Default record sections", "Every new record starts with these sections, unless its subject has its own layout.") {
            SectionTemplateEditor(model, draft.defaultLayout) { set(draft.withDefaultLayout(it)) }
        }
        Page.SUBJECTS -> SubjectsPage(model)
    }
}

/** Miniature of each web interface style. */
@Composable
private fun StylePreview(id: String, modifier: Modifier = Modifier) {
    val rounded = id != "classic"
    val r = if (rounded) 10.dp else 5.dp
    val bg: Brush = when (id) {
        "soft" -> Brush.linearGradient(listOf(Palette.accentSoft, Palette.canvas, Palette.sage))
        "material" -> Brush.linearGradient(listOf(Color(0xFFF6EFE6), Color(0xFFF6EFE6)))
        "apple" -> Brush.linearGradient(listOf(Color(0xFFF5F5F7), Color(0xFFF5F5F7)))
        else -> Brush.linearGradient(listOf(Color(0xFFF3F4F6), Color(0xFFF3F4F6)))
    }
    Row(modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(if (rounded) 14.dp else 8.dp)).background(bg).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        Box(Modifier.width(40.dp).fillMaxHeight().then(if (rounded) Modifier.softShadow(RoundedCornerShape(r), 5.dp, 3.dp, 0.18f) else Modifier).clip(RoundedCornerShape(r)).background(Color.White).then(if (!rounded) Modifier.border(1.dp, Palette.line, RoundedCornerShape(r)) else Modifier))
        Column(
            Modifier.weight(1f).fillMaxHeight().then(if (rounded) Modifier.softShadow(RoundedCornerShape(r), 5.dp, 3.dp, 0.18f) else Modifier).clip(RoundedCornerShape(r)).background(Color.White).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom),
        ) {
            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Palette.ink.copy(alpha = 0.1f)))
            Box(Modifier.size(34.dp, 11.dp).clip(RoundedCornerShape(if (rounded) 6.dp else 3.dp)).background(Palette.accent))
        }
    }
}

@Composable
private fun AIPage(draft: AppSettings, set: (AppSettings) -> Unit) {
    var directOn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { directOn = com.mohamedsameer.recordlab.services.AIService.directEnabled() }
    val options = listOf(
        listOf("prompt", "Copy prompt", "Copy a ready prompt into any AI chat, then paste its answer back."),
        listOf("import", "Paste & import", "Open straight on the box for an answer you already have."),
    ) + if (directOn) listOf(listOf("direct", "Direct", "Write the record here with the built-in model.")) else emptyList()
    Block("Opens on", "The tab the AI assistant starts on when you open it in the editor.") {
        options.forEach { (id, name, note) ->
            val on = draft.aiStart == id
            val s = RoundedCornerShape(14.dp)
            Row(
                Modifier.fillMaxWidth().clip(s).background(if (on) Palette.accentSoft.copy(alpha = 0.4f) else Color.White)
                    .border(if (on) 1.5.dp else 1.dp, if (on) Palette.accent else Palette.line, s).pressable { set(draft.withAiStart(id)) }.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(when (id) { "prompt" -> Icons.Outlined.ContentPaste; "import" -> Icons.Outlined.FileDownload; else -> Icons.Outlined.AutoAwesome }, null, tint = if (on) Palette.accent else Palette.inkSoft, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    T(name, Typeface.text(14f, FontWeight.SemiBold))
                    T(note, Typeface.text(12f), Palette.inkSoft)
                }
                Icon(if (on) Icons.Filled.CheckCircle else Icons.Outlined.Circle, null, tint = if (on) Palette.accent else Palette.line, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun SubjectsPage(model: AppModel) {
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<Folder?>(null) }
    var applying by remember { mutableStateOf(false) }
    val folders = model.folders.orEmpty()
    val mismatched = folders.mapNotNull { f ->
        if (f.layoutMode != LayoutMode.DEFAULT) return@mapNotNull null
        val s = SectionPreset.suggestedForSubject(f.name) ?: return@mapNotNull null
        if (s == "programming") null else f to s
    }
    Block("Record layout per subject", "New records in a subject use its layout. Subjects that follow your default use Record sections.") {
        if (folders.isEmpty()) T("No subjects yet. Make one in Files to give it its own layout.", Typeface.text(13f), Palette.inkSoft)
        else {
            Column {
                folders.forEachIndexed { i, f ->
                    if (i > 0) DashedRule()
                    Row(Modifier.fillMaxWidth().clickable { editing = f }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Filled.Folder, null, tint = Palette.accent, modifier = Modifier.size(20.dp))
                        Column(Modifier.weight(1f)) {
                            T(f.name, Typeface.text(14f, FontWeight.SemiBold), maxLines = 1)
                            T(f.layoutLabel, Typeface.text(12f), Palette.inkSoft)
                        }
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Palette.inkSoft.copy(alpha = 0.4f), modifier = Modifier.size(18.dp))
                    }
                }
            }
            if (mismatched.isNotEmpty()) {
                PrimaryButton({
                    applying = true
                    scope.launch {
                        mismatched.forEach { (f, id) -> SectionPreset.all.firstOrNull { it.id == id }?.build?.invoke()?.let { model.setFolderLayout(f, LayoutMode.CUSTOM, it) } }
                        applying = false
                        model.show("Matched layouts to ${if (mismatched.size == 1) "1 subject" else "${mismatched.size} subjects"}.")
                    }
                }, Modifier.fillMaxWidth(), enabled = !applying) {
                    Icon(Icons.Outlined.AutoFixHigh, null, Modifier.size(16.dp))
                    Text(if (applying) "Matching…" else "Match layouts to subject names (${mismatched.size})", style = Typeface.text(13f, FontWeight.SemiBold))
                }
            }
        }
    }
    editing?.let { SubjectLayoutSheet(model, it) { editing = null } }
}

// Account

@Composable
private fun AccountPage(model: AppModel, draft: AppSettings, set: (AppSettings) -> Unit) {
    var signingIn by remember { mutableStateOf(false) }
    val u = model.user
    val full = u != null && model.cloud && !u.isDemo
    if (u != null) {
        Block("Signed in as") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(u, 40)
                Column(Modifier.weight(1f)) {
                    T(u.displayName ?: "Your account", Typeface.text(15f, FontWeight.SemiBold))
                    u.email?.let { T(it, Typeface.text(12f), Palette.inkSoft) }
                }
                TextButton({ model.signOut() }) { Text("Sign out", style = Typeface.text(13f, FontWeight.SemiBold), color = Palette.danger) }
            }
        }
        if (full) { HorizontalDivider(color = Palette.line); NameBlock(model, u.displayName ?: "") }
    } else {
        Block("Account") {
            PrimaryButton({ signingIn = true }) { Icon(Icons.Outlined.AccountCircle, null, Modifier.size(18.dp)); Text("Sign in", style = Typeface.text(14f, FontWeight.SemiBold)) }
        }
        if (signingIn) SignInSheet(model) { signingIn = false }
    }
    HorizontalDivider(color = Palette.line)
    Block("Department", "Used to word the AI prompt for your field. Type any department.") {
        InputField(draft.department, { set(draft.withDepartment(it)) }, "e.g. Mechanical Engineering", Modifier.fillMaxWidth())
    }
    HorizontalDivider(color = Palette.line)
    Block("Register number", "Fills in on every new record and prints as the faint watermark. You can still change it on a single record in Record details.") {
        InputField(draft.rrn, { set(draft.withRrn(it)) }, "Enter your register number", Modifier.fillMaxWidth(), KeyboardType.Number)
    }
    if (full) {
        HorizontalDivider(color = Palette.line); CollegeBlock(model, u!!.email)
        HorizontalDivider(color = Palette.line); PasswordBlock(model)
        HorizontalDivider(color = Palette.line); ShareLinksBlock(model)
        HorizontalDivider(color = Palette.line); DangerBlock(model)
    }
}

@Composable
private fun SmallPrimary(label: String, enabled: Boolean, onClick: () -> Unit) =
    PrimaryButton(onClick, enabled = enabled, padding = PaddingValues(horizontal = 14.dp)) { Text(label, style = Typeface.text(14f, FontWeight.SemiBold)) }

@Composable
private fun NameBlock(model: AppModel, current: String) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(current) }
    var busy by remember { mutableStateOf(false) }
    Block("Your name", "Shown on your account and in the greeting.") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            InputField(name, { name = it }, "Your name", Modifier.weight(1f))
            SmallPrimary(if (busy) "Saving…" else "Save", !busy && name.isNotBlank() && name != current) {
                busy = true
                scope.launch {
                    try { AccountService.setDisplayName(name); model.refreshProfile(); model.show("Name saved.") } catch (e: Exception) { model.show(e.message ?: "Couldn't save.") }
                    busy = false
                }
            }
        }
    }
}

@Composable
private fun CollegeBlock(model: AppModel, email: String?) {
    val scope = rememberCoroutineScope()
    var college by remember { mutableStateOf<AccountService.College?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var entry by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(email) { college = runCatching { AccountService.findCollege(email) }.getOrNull(); loaded = true }
    val d = AccountService.domain(email)
    val hint = when {
        d == null -> "Sign in with your college email to link your college."
        AccountService.isPersonal(d) -> "A personal email ($d) isn't linked to a college. Sign in with your college email to link one."
        college == null && loaded && AccountService.isEducational(d) -> "We don't know $d yet. Add your college so classmates find it too."
        else -> "Found from your email domain."
    }
    Block("College", hint) {
        val c = college
        when {
            c != null -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AccountBalance, null, tint = Palette.accent)
                Column {
                    T(c.name, Typeface.text(14f, FontWeight.SemiBold))
                    T(listOfNotNull(c.domain, c.country).joinToString(", "), Typeface.text(12f), Palette.inkSoft)
                }
            }
            !loaded -> CircularProgressIndicator(Modifier.size(20.dp), color = Palette.accent, strokeWidth = 2.dp)
            d != null && AccountService.isEducational(d) -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                InputField(entry, { entry = it }, "Full college name", Modifier.weight(1f))
                SmallPrimary(if (busy) "Adding…" else "Add", !busy && entry.length >= 3) {
                    busy = true
                    scope.launch {
                        try { college = AccountService.saveCollege(email ?: "", entry); model.show("College added.") } catch (e: Exception) { model.show(e.message ?: "Couldn't add it.") }
                        busy = false
                    }
                }
            }
            else -> T("Not linked", Typeface.text(14f), Palette.inkSoft)
        }
    }
}

@Composable
private fun PasswordBlock(model: AppModel) {
    val scope = rememberCoroutineScope()
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    fun sendLink() = scope.launch {
        try { AccountService.emailPasswordLink(); model.show("Link sent. Check your email.") } catch (e: Exception) { model.show(e.message ?: "Couldn't send it.") }
    }
    val uses = AccountService.usesPassword
    Block("Password", if (uses) null else "You sign in with ${AccountService.providers.joinToString(", ")}. Email yourself a link to also add a password.") {
        if (!uses) TextButton({ sendLink() }) { Text("Email me a password link", style = Typeface.text(14f, FontWeight.SemiBold), color = Palette.accent) }
        else if (open) {
            InputField(old, { old = it }, "Current password", Modifier.fillMaxWidth(), password = true)
            InputField(new, { new = it }, "New password (6+ characters)", Modifier.fillMaxWidth(), password = true)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton({ open = false; old = ""; new = "" }) { Text("Cancel", style = Typeface.text(14f, FontWeight.SemiBold), color = Palette.inkSoft) }
                Spacer(Modifier.weight(1f))
                SmallPrimary(if (busy) "Changing…" else "Change password", !busy && old.isNotEmpty() && new.length >= 6) {
                    busy = true
                    scope.launch {
                        try { AccountService.changePassword(old, new); model.show("Password changed."); open = false; old = ""; new = "" } catch (e: Exception) { model.show(e.message ?: "Couldn't change it.") }
                        busy = false
                    }
                }
            }
        } else Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton({ open = true }) { Text("Change password", style = Typeface.text(14f, FontWeight.SemiBold), color = Palette.accent) }
            Spacer(Modifier.weight(1f))
            TextButton({ sendLink() }) { Text("Email a reset link", style = Typeface.text(13f), color = Palette.inkSoft) }
        }
    }
}

@Composable
private fun ShareLinksBlock(model: AppModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var links by remember { mutableStateOf<List<AccountService.ShareLink>?>(null) }
    var revoking by remember { mutableStateOf<AccountService.ShareLink?>(null) }
    suspend fun load() { links = runCatching { AccountService.shareLinks() }.getOrDefault(emptyList()) }
    LaunchedEffect(Unit) { load() }
    Block("Share links", "Anyone with a link can view that record or subject. Revoke a link to turn it off.") {
        val l = links
        when {
            l == null -> CircularProgressIndicator(Modifier.size(20.dp), color = Palette.accent, strokeWidth = 2.dp)
            l.isEmpty() -> T("You haven't shared anything yet.", Typeface.text(13f), Palette.inkSoft)
            else -> Column {
                l.forEachIndexed { i, link ->
                    if (i > 0) DashedRule()
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(if (link.isFolder) Icons.Outlined.Folder else Icons.Outlined.Description, null, tint = Palette.accent, modifier = Modifier.size(20.dp))
                        Column(Modifier.weight(1f)) {
                            T(link.title, Typeface.text(13.5f, FontWeight.SemiBold), maxLines = 1)
                            link.createdAt?.let { T(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)), Typeface.text(11.5f), Palette.inkSoft) }
                        }
                        Box(Modifier.size(36.dp).clip(CircleShape).clickable {
                            (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Record Lab link", link.url))
                            model.show("Link copied.")
                        }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Link, "Copy link", tint = Palette.accent, modifier = Modifier.size(18.dp)) }
                        Box(Modifier.size(36.dp).clip(CircleShape).clickable { revoking = link }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Delete, "Revoke link", tint = Palette.danger, modifier = Modifier.size(18.dp)) }
                    }
                }
            }
        }
    }
    revoking?.let { link ->
        ConfirmDialog("Revoke this link?", "${link.title} stops opening for anyone who has the link.", "Revoke link", onDismiss = { revoking = null }) {
            scope.launch {
                try { AccountService.revoke(link.id); model.show("Link revoked."); load() } catch (e: Exception) { model.show(e.message ?: "Couldn't revoke it.") }
            }
        }
    }
}

@Composable
private fun DangerBlock(model: AppModel) {
    var action by remember { mutableStateOf<String?>(null) }
    Block("Danger zone", "Reset clears your records, subjects, share links and settings but keeps the account. Delete removes the account too. Neither can be undone.") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val s = RoundedCornerShape(12.dp)
            Box(Modifier.weight(1f).heightIn(min = 42.dp).clip(s).border(1.dp, Color.Red.copy(alpha = 0.4f), s).clickable { action = "reset" }, contentAlignment = Alignment.Center) {
                T("Reset account", Typeface.text(14f, FontWeight.SemiBold), Color.Red)
            }
            Box(Modifier.weight(1f).heightIn(min = 42.dp).clip(s).background(Color.Red).clickable { action = "delete" }, contentAlignment = Alignment.Center) {
                T("Delete account", Typeface.text(14f, FontWeight.SemiBold), Color.White)
            }
        }
    }
    action?.let { DangerSheet(model, it) { action = null } }
}

@Composable
private fun DangerSheet(model: AppModel, action: String, onDismiss: () -> Unit) {
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val word = if (action == "reset") "RESET" else "DELETE"
    var typed by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Sheet(onDismiss, fullHeight = false, background = { Box(Modifier.fillMaxSize().background(Color.White)) }) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            T(if (action == "reset") "Reset your account?" else "Delete your account?", Typeface.display(24f))
            T(
                if (action == "reset") "Every record, subject, share link and saved setting is removed. You stay signed in with an empty account."
                else "Your account and everything in it is removed for good. You'll be signed out.",
                Typeface.text(14f), Palette.inkSoft,
            )
            InputField(typed, { typed = it.uppercase() }, "Type $word to confirm", Modifier.fillMaxWidth())
            if (AccountService.usesPassword) InputField(password, { password = it }, "Your password", Modifier.fillMaxWidth(), password = true)
            else T("You'll pick your Google account again to confirm it's you.", Typeface.text(12f), Palette.inkSoft)
            error?.let { T(it, Typeface.text(13f), Color.Red) }
            val ready = typed == word && !busy
            Box(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(Color.Red.copy(alpha = if (typed == word) 1f else 0.35f)).clickable(enabled = ready) {
                    val a = activity ?: return@clickable
                    busy = true; error = null
                    scope.launch {
                        try {
                            AccountService.verifyOwner(a, password)
                            if (action == "reset") { AccountService.resetAccount(); model.show("Account reset.") }
                            else { AccountService.deleteAccount(); model.signOut(); model.show("Account deleted.") }
                            onDismiss()
                        } catch (e: Exception) { error = e.message }
                        busy = false
                    }
                },
                contentAlignment = Alignment.Center,
            ) { T(if (busy) "Working…" else if (action == "reset") "Reset account" else "Delete account", Typeface.text(15f, FontWeight.SemiBold), Color.White) }
        }
    }
}
