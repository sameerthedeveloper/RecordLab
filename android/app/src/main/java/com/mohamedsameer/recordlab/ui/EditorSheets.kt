package com.mohamedsameer.recordlab.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Terminal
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mohamedsameer.recordlab.model.J
import com.mohamedsameer.recordlab.model.RecordPayload
import com.mohamedsameer.recordlab.services.AIService
import com.mohamedsameer.recordlab.services.AppModel
import com.mohamedsameer.recordlab.services.WebBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

// Output images

/** One image in `record.output_images`. */
data class OutputImage(val json: J) {
    val id: Double get() = json["id"]?.number ?: 0.0
    val src: String get() = json["src"]?.string ?: ""
    val section: String? get() = json["section"]?.string
    val terminal: J? get() = json["terminal"]
}

val RecordPayload.outputImages: List<OutputImage> get() = record["output_images"]?.array?.map { OutputImage(it) } ?: emptyList()
fun RecordPayload.withOutputImages(list: List<OutputImage>) = setRec("output_images", J.Arr(list.map { it.json }))
fun RecordPayload.addImage(src: String, name: String, section: String?, terminal: J? = null): RecordPayload {
    var o = J.of("id" to J.num(System.currentTimeMillis() + Math.random()), "src" to J.Str(src), "name" to J.Str(name))
    if (section != null) o = o.with("section", J.Str(section))
    if (terminal != null) o = o.with("terminal", terminal)
    return withOutputImages(outputImages + OutputImage(o))
}

fun dataUrlBitmap(s: String): ImageBitmap? {
    val comma = s.indexOf(',').takeIf { it >= 0 } ?: return null
    return runCatching {
        val bytes = Base64.decode(s.substring(comma + 1), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()
}

@Composable
private fun rememberDataUrl(src: String): ImageBitmap? = remember(src) { dataUrlBitmap(src) }

/** Images under an output block: uploads and terminal screenshots, with add / edit / remove. */
@Composable
fun OutputImagesEditor(payload: RecordPayload, onChange: (RecordPayload) -> Unit, section: String?, firstBlock: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var terminal by remember { mutableStateOf<Pair<Boolean, OutputImage?>?>(null) }
    val images = payload.outputImages.filter { img -> section == null || img.section == section || (img.section == null && firstBlock) }

    // Keep the latest payload for async picks.
    val latest = androidx.compose.runtime.rememberUpdatedState(payload)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            var p = latest.value
            for (uri in uris) {
                val src = withContext(Dispatchers.IO) {
                    runCatching {
                        val bmp = context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
                        val scale = minOf(1f, 1800f / maxOf(bmp.width, bmp.height))
                        val out = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
                        val bytes = ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
                        "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
                    }.getOrNull()
                } ?: continue
                p = p.addImage(src, "photo.jpg", section)
            }
            onChange(p)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (images.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                images.forEach { img ->
                    var open by remember { mutableStateOf(false) }
                    Box {
                        rememberDataUrl(img.src)?.let {
                            Image(it, null, Modifier.size(120.dp, 90.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, Palette.line, RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                        }
                        Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(26.dp).clip(CircleShape).background(Palette.ink.copy(alpha = 0.7f)).clickable { open = true }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.MoreHoriz, "Image actions", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                        Box(Modifier.align(Alignment.TopEnd)) {
                            DropdownMenu(open, { open = false }, containerColor = Color.White) {
                                if (img.terminal != null) MenuRow("Edit terminal screenshot", Icons.Outlined.Terminal) { open = false; terminal = true to img }
                                MenuRow("Remove image", Icons.Outlined.Delete, danger = true) { open = false; onChange(payload.withOutputImages(payload.outputImages.filter { it.id != img.id })) }
                            }
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftPill("Add images", Icons.Outlined.AddPhotoAlternate, Palette.accentSoft, Palette.accentInk) {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            SoftPill("Terminal screenshot", Icons.Outlined.Terminal, Palette.accentSoft, Palette.accentInk) { terminal = true to null }
        }
    }
    terminal?.let { (_, editing) -> TerminalImageSheet(payload, onChange, section, editing) { terminal = null } }
}

/** Form section: small grey header over a white grouped card (iOS Form section). */
@Composable
fun FormSection(header: String? = null, footer: String? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        header?.let { T(it, Typeface.text(12f, FontWeight.SemiBold), Palette.inkSoft, Modifier.padding(horizontal = 6.dp)) }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, Palette.line, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 8.dp)) { content() }
        footer?.let { Note(it, Modifier.padding(horizontal = 6.dp)) }
    }
}

@Composable
private fun FormRowField(label: String, value: String, placeholder: String, onChange: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        T(label, Typeface.text(15f), modifier = Modifier.width(92.dp))
        InputField(value, onChange, placeholder, Modifier.weight(1f), style = Typeface.text(15f))
    }
}

/** "Terminal screenshot" (TerminalImageModal): draws the output as a terminal window with the web's renderer. */
@Composable
fun TerminalImageSheet(payload: RecordPayload, onChange: (RecordPayload) -> Unit, section: String?, editing: OutputImage?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("recordlab", Context.MODE_PRIVATE) }
    var platform by remember { mutableStateOf("macos") }
    var user by remember { mutableStateOf(prefs.getString("terminal.user", "student")!!) }
    var host by remember { mutableStateOf(prefs.getString("terminal.host", "lab-pc")!!) }
    var dir by remember { mutableStateOf(prefs.getString("terminal.dir", "record")!!) }
    var symbol by remember { mutableStateOf("%") }
    var commands by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    var dark by remember { mutableStateOf(true) }
    var windowBar by remember { mutableStateOf(true) }
    var endPrompt by remember { mutableStateOf(true) }
    var clearText by remember { mutableStateOf(true) }
    var src by remember { mutableStateOf("") }
    val platforms = listOf(Triple("macos", "macOS", "%"), Triple("linux", "Linux", "$"), Triple("cmd", "Windows CMD", ">"), Triple("powershell", "PowerShell", ">"))

    val options = J.of(
        "platform" to J.Str(platform), "user" to J.Str(user), "host" to J.Str(host), "dir" to J.Str(dir), "symbol" to J.Str(symbol),
        "commands" to J.Str(commands), "output" to J.Str(output), "theme" to J.Str(if (dark) "dark" else "light"),
        "windowBar" to J.Bool(windowBar), "endPrompt" to J.Bool(endPrompt),
    )

    LaunchedEffect(Unit) {
        val t = editing?.terminal
        if (t != null) {
            platform = t["platform"]?.string ?: platform; symbol = t["symbol"]?.string ?: symbol
            commands = t["commands"]?.string ?: ""; output = t["output"]?.string ?: ""
            dark = t["theme"]?.string != "light"; windowBar = t["windowBar"]?.bool ?: true; endPrompt = t["endPrompt"]?.bool ?: true
            return@LaunchedEffect
        }
        output = section?.let { payload.sectionValue(it) } ?: payload["output"]
        val code = runCatching { WebBridge.callString("return RL.runnableSource(RL.normalize(record));", mapOf("record" to payload.record)) }.getOrDefault("")
        commands = runCatching { WebBridge.callString("return RL.suggestCommands(RL.detectLanguage(code), code);", mapOf("code" to J.Str(code))) }.getOrDefault("")
    }
    LaunchedEffect(options) {
        delay(120)
        runCatching { WebBridge.callString("return RL.renderTerminalImage(o);", mapOf("o" to options)) }.getOrNull()?.let { src = it }
    }

    fun commit() {
        prefs.edit().putString("terminal.user", user).putString("terminal.host", host).putString("terminal.dir", dir).apply()
        if (editing != null) {
            onChange(payload.withOutputImages(payload.outputImages.map { if (it.id == editing.id) OutputImage(it.json.with("src", J.Str(src)).with("terminal", options)) else it }))
        } else {
            var p = payload.addImage(src, "terminal-output.png", section, options)
            if (clearText && section == null) p = p.set("output", "")
            onChange(p)
        }
        onDismiss()
    }

    Sheet(onDismiss, "Terminal screenshot", background = { Box(Modifier.fillMaxSize().background(Palette.canvas)) }, trailing = {
        TextButton(::commit, enabled = src.isNotEmpty()) { Text(if (editing == null) "Add" else "Update", style = Typeface.text(15f, FontWeight.SemiBold), color = if (src.isNotEmpty()) Palette.accent else Palette.inkSoft.copy(alpha = 0.4f)) }
    }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            FormSection {
                val bmp = rememberDataUrl(src)
                if (bmp != null) Image(bmp, "Terminal preview", Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.FillWidth)
                else Centered(Modifier.fillMaxWidth().height(120.dp)) { CircularProgressIndicator(color = Palette.accent) }
            }
            FormSection("Terminal") {
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    T("Terminal", Typeface.text(14.5f, FontWeight.Medium), modifier = Modifier.weight(1f))
                    MenuPicker(platforms.map { it.first to it.second }, platform) { p -> platform = p; symbol = platforms.first { it.first == p }.third }
                }
                HorizontalDivider(color = Palette.line)
                ToggleRow("Dark theme", dark) { dark = it }
                HorizontalDivider(color = Palette.line)
                ToggleRow("Window title bar", windowBar) { windowBar = it }
                HorizontalDivider(color = Palette.line)
                ToggleRow("End with an empty prompt", endPrompt) { endPrompt = it }
            }
            FormSection("Prompt") {
                FormRowField("User", user, "student") { user = it }
                if (platform == "macos" || platform == "linux") FormRowField("Host", host, "lab-pc") { host = it }
                FormRowField("Folder", dir, "record") { dir = it }
                FormRowField("Symbol", symbol, "%") { symbol = it }
            }
            FormSection("Commands (one per line)") { TextArea(commands, { commands = it }, "javac Main.java\njava Main", code = true, minLines = 2) }
            FormSection("Output") { TextArea(output, { output = it }, "What the program printed", code = true) }
            if (editing == null && section == null) FormSection { ToggleRow("Clear the OUTPUT text (it's in the picture now)", clearText) { clearText = it } }
            Spacer(Modifier.height(8.dp))
        }
    }
}

// Run the code

/** "Run the code" (RunCodeModal): runs the program for real and puts its output, and any graphs, in the record. */
@Composable
fun RunCodeSheet(model: AppModel, payload: RecordPayload, onChange: (RecordPayload) -> Unit, autoRun: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("recordlab", Context.MODE_PRIVATE) }
    var consent by remember { mutableStateOf(prefs.getBoolean("run-consent", false)) }
    var remoteUrl by remember { mutableStateOf(prefs.getString("run-remote", "")!!) }
    var showRunner by remember { mutableStateOf(false) }
    var language by remember { mutableStateOf("auto") }
    var code by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<J?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var replace by remember { mutableStateOf(true) }
    var useText by remember { mutableStateOf(true) }
    var useImages by remember { mutableStateOf(true) }
    val languages = listOf(
        Triple("auto", "Auto-detect", false), Triple("python", "Python", false), Triple("javascript", "JavaScript", false),
        Triple("web", "HTML / CSS / JS", false), Triple("c", "C", true), Triple("cpp", "C++", true), Triple("java", "Java", true),
    )
    val remote = if (language != "auto") languages.first { it.first == language }.third
    else code.contains("#include") || code.contains("System.out") || code.contains("public class")

    suspend fun run() {
        running = true; error = null
        try {
            result = WebBridge.call(
                "return await RL.run(language, code, stdin, remote);",
                mapOf("language" to J.Str(language), "code" to J.Str(code), "stdin" to J.Str(payload["program_input"]), "remote" to J.Str(remoteUrl)),
            )
        } catch (e: Exception) { error = e.message }
        running = false
    }

    LaunchedEffect(Unit) {
        code = runCatching { WebBridge.callString("return RL.runnableSource(RL.normalize(record));", mapOf("record" to payload.record)) }.getOrNull()?.ifEmpty { null } ?: payload["source_code"]
        if (autoRun && !remote) run()
    }

    Sheet(onDismiss, "Run the code", background = { Box(Modifier.fillMaxSize().background(Palette.canvas)) }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            FormSection(footer = "Python and JavaScript run on this phone. C, C++ and Java are compiled on an online runner.") {
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    T("Language", Typeface.text(14.5f, FontWeight.Medium), modifier = Modifier.weight(1f))
                    MenuPicker(languages.map { it.first to it.second }, language) { language = it }
                }
            }
            FormSection("Your code") { TextArea(code, { code = it }, "Your program", code = true, minLines = 6) }
            FormSection("Input", "What the program reads, one value per line.") {
                TextArea(payload["program_input"], { onChange(payload.set("program_input", it)) }, "5\n10", code = true, minLines = 2)
            }
            if (remote) {
                FormSection(footer = "Your code is sent to Judge0 to compile and run. Nothing else from the record is sent.") {
                    ToggleRow("Send this code to the online runner", consent) { consent = it; prefs.edit().putBoolean("run-consent", it).apply() }
                    HorizontalDivider(color = Palette.line)
                    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { showRunner = !showRunner }, verticalAlignment = Alignment.CenterVertically) {
                        T("Use a different runner", Typeface.text(14.5f, FontWeight.Medium), modifier = Modifier.weight(1f))
                        T(if (showRunner) "Hide" else "Show", Typeface.text(13f, FontWeight.SemiBold), Palette.accent)
                    }
                    if (showRunner) {
                        InputField(remoteUrl, { remoteUrl = it; prefs.edit().putString("run-remote", it).apply() }, "https://ce.judge0.com", Modifier.fillMaxWidth(), androidx.compose.ui.text.input.KeyboardType.Uri)
                        Note("Any Judge0-compatible server, for example your own.", Modifier.padding(vertical = 6.dp))
                    }
                }
            }
            PrimaryButton({ scope.launch { run() } }, Modifier.fillMaxWidth(), enabled = !running && code.isNotBlank() && (!remote || consent)) {
                if (running) CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp) else Icon(Icons.Outlined.PlayArrow, null, Modifier.size(18.dp))
                Text(if (running) "Running…" else "Run the code")
            }
            error?.let { T(it, Typeface.text(13f), Palette.danger) }
            result?.let { r ->
                val ok = r["ok"]?.bool ?: false
                val stdout = r["stdout"]?.string ?: ""
                val stderr = r["stderr"]?.string ?: ""
                val images = r["images"]?.array ?: emptyList()
                FormSection("Result") {
                    Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val c = if (ok) Color(0xFF15803D) else Palette.danger
                            Icon(if (ok) Icons.Filled.CheckCircle else Icons.Filled.Cancel, null, tint = c, modifier = Modifier.size(18.dp))
                            T(if (ok) "Ran successfully" else "The program ended with an error", Typeface.text(14f, FontWeight.SemiBold), c)
                        }
                        if (stdout.isNotEmpty()) T(stdout, Typeface.mono(12f))
                        if (stderr.isNotEmpty()) T(stderr, Typeface.mono(12f), Palette.danger)
                        if (stdout.isEmpty() && stderr.isEmpty() && ok) T("The program finished without printing anything.", Typeface.text(13f), Palette.inkSoft)
                        images.forEach { img -> img["dataUrl"]?.string?.let { rememberDataUrl(it) }?.let { Image(it, null, Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.FillWidth) } }
                    }
                }
                FormSection("Put in the record") {
                    ToggleRow("Output text", useText) { useText = it }
                    if (images.isNotEmpty()) { HorizontalDivider(color = Palette.line); ToggleRow("Graphs and images", useImages) { useImages = it } }
                    Segmented(listOf(true to "Replace what's there", false to "Add below"), replace, Modifier.padding(vertical = 8.dp)) { replace = it }
                    TextButton({
                        scope.launch {
                            try {
                                val out = WebBridge.call(
                                    "return RL.useRun(record, result, code, opts);",
                                    mapOf("record" to payload.record, "result" to r, "code" to J.Str(code),
                                        "opts" to J.of("replace" to J.Bool(replace), "text" to J.Bool(useText), "images" to J.Bool(useImages && images.isNotEmpty()))),
                                )
                                onChange(payload.withRecord(out))
                                model.show("Output captured from the real run.")
                                onDismiss()
                            } catch (e: Exception) { error = e.message }
                        }
                    }) { Text("Use this output", style = Typeface.text(15f, FontWeight.SemiBold), color = Palette.accent) }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

// AI

/** "AI prompt & import" (AiAssistantModal): Copy prompt, Paste & import, and Direct LLM. */
@Composable
fun AIAssistantSheet(model: AppModel, payload: RecordPayload, onChange: (RecordPayload) -> Unit, onDismiss: () -> Unit, onRunAfter: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = remember { context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager }
    var tab by remember { mutableStateOf("prompt") }
    var request by remember { mutableStateOf(AIService.Request(title = payload["title"])) }
    var answer by remember { mutableStateOf("") }
    var runAfter by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    var directOn by remember { mutableStateOf(false) }
    var generation by remember { mutableStateOf(0) }
    val programming = !payload.isCustom

    LaunchedEffect(Unit) {
        directOn = AIService.directEnabled()
        val start = model.settings.aiStart
        tab = if (start == "import") "import" else if (start == "direct" && directOn) "direct" else "prompt"
    }

    fun check(): Boolean {
        val missing = buildList {
            if (request.title.isBlank()) add("a title")
            if (programming && request.lang.isBlank()) add("a language")
            if (request.requirement.isBlank()) add(if (programming) "the problem" else "what the experiment covers")
        }
        if (missing.isEmpty()) { error = null; return true }
        error = "Add " + when (missing.size) { 1 -> missing[0]; 2 -> "${missing[0]} and ${missing[1]}"; else -> missing.dropLast(1).joinToString(", ") + ", and " + missing.last() } + "."
        return false
    }

    suspend fun importAnswer(text: String) {
        busy = true
        try {
            onChange(AIService.apply(text, request.title, payload, model.settings.department))
            model.show("Record filled in. Check it before you hand it in.")
            onDismiss()
            if (runAfter && programming) onRunAfter()
        } catch (e: Exception) { error = e.message }
        busy = false
    }

    @Composable
    fun Fields() {
        FormSection {
            FormRowField("Title", request.title, "Binary Search Tree") { request = request.copy(title = it) }
            HorizontalDivider(color = Palette.line)
            FormRowField(if (programming) "Language" else "Apparatus", request.lang, if (programming) "Python, C++" else "Optional: ammeter, voltmeter, 100 Ω") { request = request.copy(lang = it) }
            HorizontalDivider(color = Palette.line)
            Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                T(if (programming) "Problem / requirements" else "What the experiment covers", Typeface.text(15f))
                TextArea(request.requirement, { request = request.copy(requirement = it) }, if (programming) "Tree insertion, deletion and in-order traversal" else "Verify Ohm's law by plotting V against I for a fixed resistor", minLines = 2)
            }
            HorizontalDivider(color = Palette.line)
            Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                T("Custom instructions", Typeface.text(15f))
                TextArea(request.custom, { request = request.copy(custom = it) }, "Optional: keep the algorithm in Step 1 format, add viva questions", minLines = 2)
            }
        }
    }

    @Composable
    fun Secondary(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, onClick: () -> Unit) {
        Row(
            Modifier.heightIn(min = 48.dp).clip(CircleShape).background(Color.White).border(1.dp, Palette.line, CircleShape).pressable(onClick = onClick).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            icon?.let { Icon(it, null, tint = Palette.ink, modifier = Modifier.size(16.dp)) }
            T(label, Typeface.text(14f, FontWeight.SemiBold))
        }
    }

    Sheet({ generation++; onDismiss() }, "AI prompt & import", background = { Box(Modifier.fillMaxSize().background(Color(0xFFF3F2EE))) }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            val tabs = listOf("prompt" to "Copy prompt", "import" to "Paste & import") + if (directOn) listOf("direct" to "Direct LLM") else emptyList()
            Segmented(tabs, tab) { tab = it; error = null }
            if (programming) {
                Box(Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White).padding(horizontal = 14.dp, vertical = 6.dp)) {
                    ToggleRow("Run the program after importing", runAfter, note = "Captures the real output (and graphs) instead of the AI's sample output. You review it before it goes in.") { runAfter = it }
                }
            }
            error?.let {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFEF2F2)).border(1.dp, Color(0xFFFECACA), RoundedCornerShape(12.dp)).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.ErrorOutline, null, tint = Color(0xFFB91C1C), modifier = Modifier.size(18.dp))
                    T(it, Typeface.text(13f, FontWeight.Medium), Color(0xFFB91C1C))
                }
            }
            when (tab) {
                "prompt" -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Fields()
                    T("Copy the prompt into ChatGPT, Gemini or any AI chat. Then paste its whole answer in Paste & import.", Typeface.text(12f), Palette.inkSoft.copy(alpha = 0.8f))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton({
                            if (!check()) return@PrimaryButton
                            scope.launch {
                                try {
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Record Lab prompt", AIService.prompt(request, payload, model.settings.department)))
                                    copied = true; model.show("Prompt copied."); delay(2000); copied = false
                                } catch (e: Exception) { error = e.message }
                            }
                        }, Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Icon(if (copied) Icons.Outlined.Done else Icons.Outlined.ContentCopy, null, Modifier.size(18.dp)); Text(if (copied) "Copied" else "Copy prompt")
                        }
                        Secondary("Paste answer", null) { tab = "import" }
                    }
                }
                "import" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    T("Paste the AI's whole answer. Record Lab reads each section and fills in the record.", Typeface.text(13f), Palette.inkSoft)
                    Box(Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White).padding(4.dp)) {
                        TextArea(answer, { answer = it }, "Paste the HTML answer here", code = true, minLines = 8)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Secondary("Paste", Icons.Outlined.ContentPaste) { clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.let { answer = it } }
                        PrimaryButton({ scope.launch { importAnswer(answer) } }, Modifier.weight(1f).heightIn(min = 48.dp), enabled = answer.isNotBlank() && !busy) {
                            if (busy) CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                            else { Icon(Icons.Outlined.FileDownload, null, Modifier.size(18.dp)); Text("Import into record") }
                        }
                    }
                }
                else -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Fields()
                    T("Generates the record on Record Lab's AI and fills it in. Check it before you hand it in.", Typeface.text(12f), Palette.inkSoft.copy(alpha = 0.8f))
                    PrimaryButton({
                        if (!check()) return@PrimaryButton
                        val id = ++generation
                        scope.launch {
                            busy = true
                            try {
                                val text = AIService.generate(AIService.prompt(request, payload, model.settings.department))
                                if (generation == id) importAnswer(text)
                            } catch (e: Exception) { if (generation == id) error = e.message }
                            busy = false
                        }
                    }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy) {
                        if (busy) { CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp); Text("Generating…") }
                        else { Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp)); Text("Generate record") }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
