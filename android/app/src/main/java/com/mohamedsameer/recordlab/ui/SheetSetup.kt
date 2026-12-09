package com.mohamedsameer.recordlab.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BorderStyle
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.CropPortrait
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohamedsameer.recordlab.model.AppSettings
import com.mohamedsameer.recordlab.model.BorderLine
import com.mohamedsameer.recordlab.model.HeaderLineName
import com.mohamedsameer.recordlab.model.J
import com.mohamedsameer.recordlab.model.PageBorder
import com.mohamedsameer.recordlab.model.RecordPayload
import com.mohamedsameer.recordlab.model.SheetGeometry
import com.mohamedsameer.recordlab.model.applyFormat
import com.mohamedsameer.recordlab.model.clean
import com.mohamedsameer.recordlab.model.headerBorders
import com.mohamedsameer.recordlab.model.headerLayout
import com.mohamedsameer.recordlab.model.headerPreset
import com.mohamedsameer.recordlab.model.headerUnderline
import com.mohamedsameer.recordlab.model.pageBorder
import com.mohamedsameer.recordlab.model.pageSides
import com.mohamedsameer.recordlab.model.resetPageBorder
import com.mohamedsameer.recordlab.model.titlePos
import com.mohamedsameer.recordlab.model.withHeaderBorders
import com.mohamedsameer.recordlab.model.withHeaderKey
import com.mohamedsameer.recordlab.model.withHeaderUnderline
import com.mohamedsameer.recordlab.model.withPageBorder
import com.mohamedsameer.recordlab.model.withWatermark
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MIN_HEADER_WIDTH = 40.0

/** SheetSetup.tsx: format, heading table, page border and watermark, one panel at a time. */
@Composable
fun SheetSetupCard(payload: RecordPayload, onChange: (RecordPayload) -> Unit) {
    var tab by rememberSaveable { mutableStateOf("format") }
    val pb = payload.pageBorder
    val describeBorder = run {
        val sides = pageSides.map { pb.sides[it]!! }
        val insets = pageSides.map { pb.inset[it]!! }
        when {
            sides.none { it.isOn } -> "None"
            sides.any { it != sides[0] } || insets.any { it != insets[0] } -> "Custom"
            else -> "${sides[0].style.replaceFirstChar { it.uppercase() }} ${sides[0].width.clean()}px · ${insets[0].clean()}mm"
        }
    }
    val tabs = listOf(
        Tab("format", "Format", if (payload.isCollege) "College sheet" else "Standard", Icons.Outlined.CropPortrait),
        Tab("heading", "Heading", "Borders: ${payload.headerPreset}", Icons.Outlined.TableChart),
        Tab("border", "Border", describeBorder, Icons.Outlined.BorderStyle),
        Tab("watermark", "Watermark", if (payload.watermarkText.isEmpty()) "No register no. yet" else "${payload.watermark.size.toInt()}px · ${payload.watermark.opacity.toInt()}%", Icons.Outlined.Verified),
    )
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().softShadow(shape, 2.dp, 2.dp, 0.03f).clip(shape).background(Color.White).border(1.dp, Palette.line, shape).padding(16.dp).animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            T("Sheet setup", Typeface.display(17f))
            T("How the page looks when printed. Applies to this record.", Typeface.text(12f), Palette.inkSoft.copy(alpha = 0.8f))
        }
        tabs.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { t ->
                    val on = tab == t.id
                    val s = RoundedCornerShape(12.dp)
                    Column(
                        Modifier.weight(1f).heightIn(min = 50.dp).clip(s).background(if (on) Palette.accentSoft else Color.White)
                            .border(1.dp, if (on) Palette.accent.copy(alpha = 0.5f) else Palette.line, s).clickable { tab = t.id }.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    ) {
                        val c = if (on) Palette.accentInk else Palette.inkSoft
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(t.icon, null, tint = c, modifier = Modifier.size(14.dp))
                            T(t.label, Typeface.text(12.5f, FontWeight.SemiBold), c)
                        }
                        T(t.value, Typeface.text(11f), if (on) Palette.accentInk.copy(alpha = 0.8f) else Palette.inkSoft.copy(alpha = 0.65f), maxLines = 1)
                    }
                }
            }
        }
        Box(Modifier.padding(top = 2.dp)) {
            when (tab) {
                "format" -> FormatPanel(payload, onChange)
                "heading" -> HeadingPanel(payload, onChange)
                "border" -> PageBorderPanel(payload, onChange)
                else -> WatermarkPanel(payload, onChange)
            }
        }
    }
}

private data class Tab(val id: String, val label: String, val value: String, val icon: ImageVector)

// Shared controls

/** Accent-filled segmented choice on paper (SheetSetup's own segmented style). */
@Composable
fun AccentSegmented(options: List<Pair<String, String>>, selected: String?, modifier: Modifier = Modifier, disabled: Boolean = false, pick: (String) -> Unit) {
    val s = RoundedCornerShape(12.dp)
    Row(
        modifier.fillMaxWidth().alpha(if (disabled) 0.4f else 1f).clip(s).background(Palette.paper).border(1.dp, Palette.line, s).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { (id, label) ->
            val on = selected == id
            Box(
                Modifier.weight(1f).heightIn(min = 34.dp).clip(RoundedCornerShape(9.dp)).background(if (on) Palette.accent else Color.Transparent)
                    .clickable(enabled = !disabled) { pick(id) },
                contentAlignment = Alignment.Center,
            ) { T(label, Typeface.text(12f, FontWeight.SemiBold), if (on) Color.White else Palette.inkSoft, maxLines = 1) }
        }
    }
}

@Composable
private fun SubLabel(text: String) = T(text, Typeface.text(12f, FontWeight.SemiBold), Palette.inkSoft)

@Composable
private fun Inset(content: @Composable ColumnScope.() -> Unit) {
    val s = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().clip(s).background(Palette.paper.copy(alpha = 0.6f)).border(1.dp, Palette.line, s).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
private fun ValueSlider(label: String, value: String, number: Double, range: ClosedFloatingPointRange<Double>, step: Double = 1.0, modifier: Modifier = Modifier, enabled: Boolean = true, onChange: (Double) -> Unit) {
    val steps = (((range.endInclusive - range.start) / step).roundToInt() - 1).coerceIn(0, 200)
    Box(modifier.alpha(if (enabled) 1f else 0.4f)) {
        SliderRow(label, number.toFloat(), range.start.toFloat()..range.endInclusive.toFloat(), value, steps = steps) {
            if (enabled) onChange((Math.round(it / step) * step).coerceIn(range.start, range.endInclusive))
        }
    }
}

/** Swatches plus a custom colour well. */
@Composable
fun ColorRow(label: String, hex: String, onChange: (String) -> Unit) {
    var custom by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        SheetGeometry.swatches.forEach { c ->
            val on = hex.lowercase() == c
            Box(Modifier.size(34.dp).clip(CircleShape).clickable { onChange(c) }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(26.dp).softShadow(CircleShape, if (on) 3.dp else 1.dp, 0.dp, if (on) 0.3f else 0.15f, if (on) Palette.accent else Color.Black).clip(CircleShape).background(hexColor(c)).border(2.dp, if (on) Palette.accent else Color.White, CircleShape))
            }
        }
        Spacer(Modifier.weight(1f))
        ColorWell(label, hex) { onChange(it) }
    }
}

@Composable
fun ColorWell(label: String, hex: String, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(
        Modifier.size(30.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
            .clickable { open = true }.padding(5.dp),
    ) { Box(Modifier.fillMaxSize().clip(CircleShape).background(hexColor(hex)).border(1.5.dp, Color.White, CircleShape)) }
    if (open) ColorDialog(label, hex, { open = false }) { onChange(it); open = false }
}

private val paletteGrid = listOf(
    "#111827", "#374151", "#6b7280", "#9ca3af", "#d1d5db", "#ffffff",
    "#7f1d1d", "#b91c1c", "#ef4444", "#c2410c", "#f97316", "#facc15",
    "#14532d", "#15803d", "#22c55e", "#0f766e", "#14b8a6", "#06b6d4",
    "#1e3a8a", "#1d4ed8", "#3b82f6", "#6d28d9", "#a855f7", "#db2777",
)

@Composable
private fun ColorDialog(label: String, initial: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val valid = Regex("^#[0-9a-fA-F]{6}$").matches(text)
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Color.White,
        title = { Text(label, style = Typeface.display(20f)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                paletteGrid.chunked(6).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { c ->
                            Box(Modifier.size(32.dp).clip(CircleShape).background(hexColor(c)).border(if (c.equals(text, true)) 3.dp else 1.dp, if (c.equals(text, true)) Palette.accent else Palette.line, CircleShape).clickable { text = c })
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(if (valid) hexColor(text) else Color.Transparent).border(1.dp, Palette.line, RoundedCornerShape(8.dp)))
                    InputField(text, { text = it.trim().let { s -> if (s.startsWith("#")) s else "#$s" }.take(7) }, "#111827", Modifier.weight(1f), style = Typeface.mono(15f))
                }
            }
        },
        confirmButton = { TextButton({ onPick(text.lowercase()) }, enabled = valid) { Text("Use colour", style = Typeface.text(15f, FontWeight.SemiBold), color = Palette.accent) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel", style = Typeface.text(15f), color = Palette.inkSoft) } },
    )
}

private val penStyles = listOf("solid" to "Solid", "double" to "Double", "dashed" to "Dashed", "dotted" to "Dotted")

private fun DrawScope.borderLine(l: BorderLine, a: Offset, b: Offset, maxWidth: Float = 4f) {
    val w = minOf(maxWidth, l.width.toFloat()).dp.toPx()
    val c = hexColor(l.color)
    when (l.style) {
        "dashed" -> drawLine(c, a, b, w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * 3, w * 2)))
        "dotted" -> drawLine(c, a, b, w, cap = androidx.compose.ui.graphics.StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, w * 2)))
        "double" -> {
            val t = w / 3
            val vertical = a.x == b.x
            val d = if (vertical) Offset(t, 0f) else Offset(0f, t)
            drawLine(c, a - d, b - d, t); drawLine(c, a + d, b + d, t)
        }
        else -> drawLine(c, a, b, w)
    }
}

// Format

@Composable
fun FormatPanel(payload: RecordPayload, onChange: (RecordPayload) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(Triple("standard", "Standard", "Boxed heading table"), Triple("college", "College sheet", "Heading flush to the border")).forEach { (id, name, note) ->
                val active = payload["format"].ifEmpty { "standard" } == id
                val s = RoundedCornerShape(16.dp)
                Column(
                    Modifier.weight(1f).clip(s).background(if (active) Palette.accentSoft.copy(alpha = 0.4f) else Color.White)
                        .border(if (active) 2.dp else 1.dp, if (active) Palette.accent else Palette.line, s).pressable { onChange(payload.applyFormat(id)) }.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Box(Modifier.fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.Center) { FormatThumb(id == "college") }
                    T(name, Typeface.text(13f, FontWeight.Bold))
                    T(note, Typeface.text(11f), Palette.inkSoft.copy(alpha = 0.7f), maxLines = 2)
                }
            }
        }
        Note("College sheet puts EX / DATE and the title in a block that runs edge to edge across the top of page 1, like a printed lab sheet.")
    }
}

@Composable
private fun FormatThumb(college: Boolean) {
    Canvas(Modifier.size(60.dp, 84.dp).softShadow(RoundedCornerShape(3.dp), 1.dp, 1.dp, 0.08f, Color.Black)) {
        val r = CornerRadius(3.dp.toPx())
        drawRoundRect(Color.White, cornerRadius = r)
        drawRoundRect(Palette.line, cornerRadius = r, style = Stroke(1.dp.toPx()))
        val p = 4.dp.toPx()
        val ink5 = Palette.ink.copy(alpha = 0.5f); val ink6 = Palette.ink.copy(alpha = 0.6f)
        drawRect(ink5, Offset(p, p), Size(size.width - 2 * p, size.height - 2 * p), style = Stroke(1.dp.toPx()))
        if (college) {
            val h = 14.dp.toPx()
            drawLine(ink6, Offset(p + 15.dp.toPx(), p), Offset(p + 15.dp.toPx(), p + h), 1.dp.toPx())
            drawLine(ink6, Offset(p, p + h), Offset(size.width - p, p + h), 1.dp.toPx())
        } else {
            val x0 = p + 4.dp.toPx(); val y0 = p + 5.dp.toPx(); val h = 11.dp.toPx()
            drawRect(ink6, Offset(x0, y0), Size(size.width - 2 * x0, h), style = Stroke(1.dp.toPx()))
            drawLine(ink6, Offset(x0 + 13.dp.toPx(), y0), Offset(x0 + 13.dp.toPx(), y0 + h), 1.dp.toPx())
        }
        listOf(1f, 0.8f, 1f, 0.6f).forEachIndexed { i, w ->
            val y = p + 24.dp.toPx() + i * 5.dp.toPx()
            drawLine(Palette.ink.copy(alpha = 0.15f), Offset(p + 5.dp.toPx(), y), Offset(p + 5.dp.toPx() + 42.dp.toPx() * w, y), 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

// Heading

@Composable
fun HeadingPanel(payload: RecordPayload, onChange: (RecordPayload) -> Unit) {
    var pen by remember { mutableStateOf(BorderLine("solid", 1.0, "#111827")) }
    LaunchedEffect(Unit) { HeaderLineName.entries.mapNotNull { payload.headerBorders[it] }.firstOrNull { it.isOn }?.let { pen = it } }
    val penLine = pen.copy(width = if (pen.style == "double") maxOf(3.0, pen.width) else pen.width)

    val h = payload.headerLayout
    val width = (h["width"]?.number ?: SheetGeometry.CONTENT_WIDTH).coerceIn(MIN_HEADER_WIDTH, SheetGeometry.CONTENT_WIDTH)
    val maxX = maxOf(0.0, SheetGeometry.CONTENT_WIDTH - width)
    val x = (h["x"]?.number ?: 0.0).coerceIn(0.0, maxX)
    val (tx, ty) = payload.titlePos
    fun set(key: String, v: Double) = onChange(payload.withHeaderKey(key, J.num(v)))
    fun borders(change: (MutableMap<HeaderLineName, BorderLine>) -> Unit) {
        val b = payload.headerBorders.toMutableMap(); change(b); onChange(payload.withHeaderBorders(b))
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SubLabel("Move title text")
            AccentSegmented(listOf("0" to "Left", "50" to "Center", "100" to "Right"), listOf(0.0, 50.0, 100.0).firstOrNull { abs(tx - it) < 1 }?.toInt()?.toString()) { set("titleX", it.toDouble()) }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ValueSlider("Left to right", "${tx.roundToInt()}%", tx, 0.0..100.0, modifier = Modifier.weight(1f)) { set("titleX", it) }
                ValueSlider("Up / down", "${if (ty > 0) "+" else ""}${ty.clean()}mm", ty, -10.0..10.0, 0.5, Modifier.weight(1f)) { set("titleY", it) }
            }
            Note("Moves only the title text. Word snaps it to left, centre or right.")
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SubLabel("Move heading")
            val sel = when {
                maxX == 0.0 -> null
                abs(x) < 0.5 -> "l"
                abs(x - maxX / 2) < 0.5 -> "c"
                abs(x - maxX) < 0.5 -> "r"
                else -> null
            }
            AccentSegmented(listOf("l" to "Left", "c" to "Center", "r" to "Right"), sel, disabled = maxX == 0.0) { set("x", if (it == "l") 0.0 else if (it == "c") maxX / 2 else maxX) }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ValueSlider("Width", "${width.roundToInt()}mm", width, MIN_HEADER_WIDTH..SheetGeometry.CONTENT_WIDTH, modifier = Modifier.weight(1f)) { w ->
                    onChange(payload.withHeaderKey("width", J.num(w)).withHeaderKey("x", J.num(minOf(x, maxOf(0.0, SheetGeometry.CONTENT_WIDTH - w)))))
                }
                ValueSlider("Position", "${x.roundToInt()}mm", x, 0.0..maxOf(1.0, maxX), modifier = Modifier.weight(1f), enabled = maxX > 0) { set("x", it) }
            }
            Note("Narrow the table to slide it left or right. Works with no borders too.")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.width(170.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BorderDiagram(payload.headerBorders) { n -> borders { b -> val cur = b[n]!!; b[n] = if (cur.isOn && cur == penLine) BorderLine.off else penLine } }
                Note("Tap an edge to draw or erase it with the pen.")
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SubLabel("Setting")
                AccentSegmented(listOf("None" to "None", "Box" to "Box", "All" to "All"), payload.headerPreset) { kind ->
                    borders { b -> HeaderLineName.entries.forEach { n -> b[n] = if (kind == "All" || (kind == "Box" && n in HeaderLineName.outer)) penLine else BorderLine.off } }
                }
                Note(when (payload.headerPreset) { "Custom" -> "Custom: edges set one by one."; "None" -> "No lines around the table."; "Box" -> "Outer box only."; else -> "Box plus the two inside dividers." })
                SmallOutlineButton("Apply pen to all lines") { borders { b -> HeaderLineName.entries.forEach { n -> if (b[n]!!.isOn) b[n] = penLine } } }
            }
        }
        Inset {
            T("Pen", Typeface.mono(10.5f, FontWeight.Medium), Palette.accent)
            AccentSegmented(penStyles, pen.style) { pen = pen.copy(style = it) }
            ValueSlider("Thickness", "${penLine.width.clean()}px", pen.width, 0.5..4.0, 0.5) { pen = pen.copy(width = it) }
            ColorRow("Pen colour", pen.color) { pen = pen.copy(color = it) }
        }
        val (line, gap) = payload.headerUnderline
        Inset {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T("Line under heading", Typeface.mono(10.5f, FontWeight.Medium), Palette.accent)
                    Note("A full-width rule below the table, separate from its borders.")
                }
                ToggleRow("", line.isOn, Modifier.width(64.dp)) { on -> onChange(payload.withHeaderUnderline(line.copy(style = if (on) "solid" else "none"), gap)) }
            }
            if (line.isOn) {
                AccentSegmented(penStyles, line.style) { onChange(payload.withHeaderUnderline(line.copy(style = it), gap)) }
                ValueSlider("Thickness", "${line.width.clean()}px", line.width, 0.5..4.0, 0.5) { onChange(payload.withHeaderUnderline(line.copy(width = it), gap)) }
                ColorRow("Underline colour", line.color) { onChange(payload.withHeaderUnderline(line.copy(color = it), gap)) }
                ValueSlider("Space below the table", "${gap.clean()}mm", gap, 0.0..20.0, 0.5) { onChange(payload.withHeaderUnderline(line, it)) }
            }
        }
    }
}

@Composable
private fun SmallOutlineButton(label: String, icon: ImageVector? = null, onClick: () -> Unit) {
    val s = RoundedCornerShape(9.dp)
    Row(
        Modifier.clip(s).background(Color.White).border(1.dp, Palette.line, s).pressable(onClick = onClick).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        icon?.let { Icon(it, null, tint = Palette.inkSoft, modifier = Modifier.size(14.dp)) }
        T(label, Typeface.text(12f, FontWeight.SemiBold), Palette.inkSoft)
    }
}

/** The 28% / 72% two-cell title table; each edge is a hit zone. */
@Composable
private fun BorderDiagram(borders: Map<HeaderLineName, BorderLine>, toggle: (HeaderLineName) -> Unit) {
    val w = 140f; val h = 64f; val split = w * 0.28f
    val s = RoundedCornerShape(10.dp)
    Box(Modifier.clip(s).background(Color(0xFFFDFCF8)).border(1.dp, Palette.line, s).padding(15.dp)) {
        Box(Modifier.size(w.dp, h.dp)) {
            val label = TextStyle(fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Palette.inkSoft.copy(alpha = 0.4f), textAlign = TextAlign.Center)
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(split.dp).fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text("EX NO", style = label) }
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text("DATE", style = label) }
                }
                Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) { Text("TITLE", style = label.copy(fontSize = 9.sp)) }
            }
            Canvas(Modifier.fillMaxSize()) {
                fun line(n: HeaderLineName, a: Offset, b: Offset) {
                    val l = borders[n]!!
                    if (l.isOn) borderLine(l, a, b)
                    else drawLine(Color(0xFFD9D2BF), a, b, 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())))
                }
                val W = size.width; val H = size.height; val sp = split.dp.toPx()
                line(HeaderLineName.TOP, Offset(0f, 0f), Offset(W, 0f))
                line(HeaderLineName.BOTTOM, Offset(0f, H), Offset(W, H))
                line(HeaderLineName.LEFT, Offset(0f, 0f), Offset(0f, H))
                line(HeaderLineName.RIGHT, Offset(W, 0f), Offset(W, H))
                line(HeaderLineName.INSIDE_V, Offset(sp, 0f), Offset(sp, H))
                line(HeaderLineName.INSIDE_H, Offset(0f, H / 2), Offset(sp, H / 2))
            }
            @Composable
            fun Hit(n: HeaderLineName, x: Float, y: Float, hw: Float, hh: Float) =
                Box(Modifier.offset(x.dp, y.dp).size(hw.dp, hh.dp).clickable(indication = null, interactionSource = null) { toggle(n) })
            Hit(HeaderLineName.TOP, 0f, -11f, w, 22f)
            Hit(HeaderLineName.BOTTOM, 0f, h - 11, w, 22f)
            Hit(HeaderLineName.LEFT, -11f, 0f, 22f, h)
            Hit(HeaderLineName.RIGHT, w - 11, 0f, 22f, h)
            Hit(HeaderLineName.INSIDE_V, split - 11, 11f, 22f, h - 22)
            Hit(HeaderLineName.INSIDE_H, 11f, h / 2 - 11, split - 22, 22f)
        }
    }
}

// Page border

@Composable
fun PageBorderPanel(payload: RecordPayload, onChange: (RecordPayload) -> Unit) {
    val pb = payload.pageBorder
    val shown = pb.sides["top"]!!
    val mixed = pageSides.any { pb.sides[it] != shown }
    val insetMixed = pageSides.any { pb.inset[it] != pb.inset["top"] }
    val off = !shown.isOn
    fun setSide(change: (BorderLine) -> BorderLine) {
        val sides = pb.sides.mapValues { (_, l) -> change(l).let { if (it.style == "double") it.copy(width = maxOf(3.0, it.width)) else it } }
        onChange(payload.withPageBorder(pb.copy(sides = sides)))
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            PageThumb(shown, pb.inset["top"]!!, pb.radius)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SubLabel("Border around every page")
                Note(if (mixed) "Sides differ now. Changing anything here sets all four." else "Changes apply to all four sides.")
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SubLabel("Line style")
            AccentSegmented(BorderLine.styles.map { it to it.replaceFirstChar { c -> c.uppercase() } }, if (mixed) null else shown.style) { s -> setSide { it.copy(style = s) } }
        }
        Column(Modifier.alpha(if (off) 0.4f else 1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ValueSlider("Thickness", "${shown.width.clean()}px", shown.width, 0.5..6.0, 0.5, enabled = !off) { w -> setSide { it.copy(width = w) } }
            ColorRow("Border colour", shown.color) { c -> if (!off) setSide { it.copy(color = c) } }
        }
        ValueSlider("Distance from page edge", if (insetMixed) "mixed" else "${pb.inset["top"]!!.clean()}mm", pb.inset["top"]!!, 0.0..20.0, 0.5) { v ->
            onChange(payload.withPageBorder(pb.copy(inset = pageSides.associateWith { v })))
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ValueSlider("Corner radius", "${pb.radius.clean()}mm", pb.radius, 0.0..20.0) { r -> onChange(payload.withPageBorder(pb.copy(radius = r))) }
            Note("Word (.docx) can't round corners and caps the edge distance at about 11mm; the PDF follows exactly.")
        }
        SmallOutlineButton("Reset to default", Icons.Outlined.RestartAlt) { onChange(payload.resetPageBorder()) }
    }
}

@Composable
private fun PageThumb(line: BorderLine, inset: Double, radius: Double) {
    val mm = 84f / 210f
    Canvas(Modifier.size(84.dp, 118.dp).softShadow(RoundedCornerShape(2.dp), 1.dp, 1.dp, 0.08f, Color.Black)) {
        drawRoundRect(Color.White, cornerRadius = CornerRadius(2.dp.toPx()))
        drawRoundRect(Palette.line, cornerRadius = CornerRadius(2.dp.toPx()), style = Stroke(1.dp.toPx()))
        if (line.isOn) {
            val i = (inset.toFloat() * mm * 1.5f).dp.toPx()
            val w = minOf(2f, line.width.toFloat()).dp.toPx()
            val effect = when (line.style) {
                "dashed" -> PathEffect.dashPathEffect(floatArrayOf(w * 3, w * 2))
                "dotted" -> PathEffect.dashPathEffect(floatArrayOf(w, w * 1.5f))
                else -> null
            }
            drawRoundRect(hexColor(line.color), Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), CornerRadius((radius.toFloat() * mm * 1.5f).dp.toPx()), style = Stroke(w, pathEffect = effect))
            if (line.style == "double") {
                val j = i + w * 1.6f
                drawRoundRect(hexColor(line.color), Offset(j, j), Size(size.width - 2 * j, size.height - 2 * j), CornerRadius((radius.toFloat() * mm * 1.5f).dp.toPx()), style = Stroke(w / 2))
            }
        }
        listOf(44f, 33f, 22f).forEachIndexed { k, len ->
            val y = 24.dp.toPx() + k * 8.dp.toPx()
            val x0 = (size.width - 44.dp.toPx()) / 2
            drawLine(Palette.ink.copy(alpha = 0.1f), Offset(x0, y), Offset(x0 + len.dp.toPx(), y), 3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

// Watermark

@Composable
fun WatermarkPanel(payload: RecordPayload, onChange: (RecordPayload) -> Unit) {
    val w = payload.watermark
    val sample = payload.watermarkText.ifEmpty { "24007160106" }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val s = RoundedCornerShape(12.dp)
        Row(Modifier.fillMaxWidth().clip(s).background(Palette.paper.copy(alpha = 0.6f)).border(1.dp, Palette.line, s).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(120.dp, 170.dp).softShadow(RoundedCornerShape(3.dp), 1.dp, 1.dp, 0.08f, Color.Black).clip(RoundedCornerShape(3.dp)).background(Color.White).border(1.dp, Palette.line, RoundedCornerShape(3.dp)).clipToBounds(), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().padding(6.dp).border(1.dp, Palette.ink.copy(alpha = 0.3f)))
                Text(
                    sample, softWrap = false, maxLines = 1,
                    style = TextStyle(fontFamily = cssFamily(w.font), fontWeight = FontWeight.Bold, fontSize = maxOf(6.0, w.size * 120 / 794).sp, color = hexColor(w.color).copy(alpha = minOf(1f, (w.opacity / 100 * 1.6).toFloat()))),
                    modifier = Modifier.wrapContentSize(unbounded = true).rotate(w.rotation.toFloat()),
                )
            }
            Note("Your register number is printed faintly across every page. This is how it will sit on the sheet.", Modifier.weight(1f))
        }
        Labeled("Font family") {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.04f)).padding(horizontal = 4.dp)) {
                MenuPicker(AppSettings.fonts, w.font) { onChange(payload.withWatermark("font", J.Str(it))) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WmStepper("Size (px)", w.size, 20.0..200.0, 2.0, Modifier.weight(1f)) { onChange(payload.withWatermark("size", J.num(it))) }
            WmStepper("Rotation (°)", w.rotation, -180.0..180.0, 5.0, Modifier.weight(1f)) { onChange(payload.withWatermark("rotation", J.num(it))) }
        }
        ValueSlider("Opacity", "${w.opacity.toInt()}%", w.opacity, 1.0..50.0) { onChange(payload.withWatermark("opacity", J.num(it))) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            SubLabel("Color")
            Spacer(Modifier.weight(1f))
            ColorWell("Watermark colour", w.color) { onChange(payload.withWatermark("color", J.Str(it))) }
        }
    }
}

@Composable
private fun WmStepper(label: String, value: Double, range: ClosedFloatingPointRange<Double>, step: Double, modifier: Modifier, onChange: (Double) -> Unit) {
    Labeled(label, modifier) {
        val s = RoundedCornerShape(12.dp)
        Box(Modifier.fillMaxWidth().clip(s).background(Color.White).border(1.dp, Palette.line, s).padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
            Stepper(value.clean(), value.toInt(), range.start.toInt()..range.endInclusive.toInt(), step.toInt()) { onChange(it.toDouble().coerceIn(range)) }
        }
    }
}

/** CSS font stack to the nearest Android family. */
fun cssFamily(css: String): FontFamily = when {
    "Courier" in css -> FontFamily.Monospace
    "Times" in css || "Georgia" in css -> FontFamily.Serif
    else -> FontFamily.SansSerif
}
