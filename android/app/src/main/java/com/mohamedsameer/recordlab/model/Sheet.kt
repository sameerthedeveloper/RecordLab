package com.mohamedsameer.recordlab.model

// Ports of lib/types.ts resolvers and lib/recordFormat.ts (iOS SheetSetup.swift model part).

/** One border line (HeaderLine / PageBorderSide). `style == "none"` means off. */
data class BorderLine(val style: String, val width: Double, val color: String) {
    val isOn: Boolean get() = style != "none"
    val json: J get() = J.of("style" to J.Str(style), "width" to J.num(width), "color" to J.Str(color))

    companion object {
        val styles = listOf("solid", "double", "dashed", "dotted", "none")
        val off = BorderLine("none", 1.0, "#111827")
        val solid = BorderLine("solid", 1.0, "#111827")

        /** resolveHeaderLine / resolveSide: invalid fields fall back to `base`; double lines never go under 3px. */
        fun resolve(json: J?, base: BorderLine, lo: Double, hi: Double): BorderLine {
            val s = json?.get("style")?.string
            val style = if (s != null && s in styles) s else base.style
            val raw = json?.get("width")?.number ?: base.width
            val width = (if (raw.isFinite()) raw else base.width).coerceIn(lo, hi)
            val c = json?.get("color")?.string ?: ""
            val color = if (Regex("^#[0-9a-fA-F]{6}$").matches(c)) c else base.color
            return BorderLine(style, if (style == "double") maxOf(3.0, width) else width, color)
        }
    }
}

enum class HeaderLineName(val raw: String) {
    TOP("top"), BOTTOM("bottom"), LEFT("left"), RIGHT("right"), INSIDE_H("insideH"), INSIDE_V("insideV");
    companion object {
        val outer = listOf(TOP, BOTTOM, LEFT, RIGHT)
        val inner = listOf(INSIDE_H, INSIDE_V)
    }
}

object SheetGeometry {
    const val CONTENT_WIDTH = 176.0
    const val PAD_X = 17.0
    const val PAD_Y = 18.0
    val swatches = listOf("#111827", "#c2410c", "#1d4ed8", "#15803d", "#6b7280")
}

data class PageBorder(val sides: Map<String, BorderLine>, val inset: Map<String, Double>, val radius: Double)

val pageSides = listOf("top", "right", "bottom", "left")

val RecordPayload.headerLayout: J
    get() = record["headerLayout"] ?: J.of("x" to J.num(0), "y" to J.num(0), "width" to J.num(176), "height" to J.num(21.2))

fun RecordPayload.withHeaderLayout(h: J) = setRec("headerLayout", h)
fun RecordPayload.withHeaderKey(key: String, v: J?) = withHeaderLayout(headerLayout.with(key, v))

/** resolveHeaderBorders: the legacy single-border fields are the base for every line. */
val RecordPayload.headerBorders: Map<HeaderLineName, BorderLine>
    get() {
        val h = headerLayout
        val base = BorderLine.resolve(
            J.of("style" to (h["borderStyle"] ?: J.Null), "width" to (h["borderWidth"] ?: J.Null), "color" to (h["borderColor"] ?: J.Null)),
            BorderLine.solid, 0.5, 4.0,
        )
        return HeaderLineName.entries.associateWith { BorderLine.resolve(h["borders"]?.get(it.raw), base, 0.5, 4.0) }
    }

fun RecordPayload.withHeaderBorders(b: Map<HeaderLineName, BorderLine>) =
    withHeaderKey("borders", J.Obj(b.entries.associate { it.key.raw to it.value.json }))

val RecordPayload.headerUnderline: Pair<BorderLine, Double>
    get() {
        val u = headerLayout["underline"]
        val line = BorderLine.resolve(u, BorderLine("none", 1.0, "#6b7280"), 0.5, 4.0)
        val gap = u?.get("gap")?.number ?: 4.0
        return line to (if (gap.isFinite()) gap else 4.0).coerceIn(0.0, 20.0)
    }

fun RecordPayload.withHeaderUnderline(line: BorderLine, gap: Double) = withHeaderKey("underline", line.json.with("gap", J.num(gap)))

/** resolveTitlePos: centre on the standard sheet, left on the college sheet. */
val RecordPayload.titlePos: Pair<Double, Double>
    get() {
        val h = headerLayout
        val x = h["titleX"]?.number?.coerceIn(0.0, 100.0) ?: if (isCollege) 0.0 else 50.0
        val y = h["titleY"]?.number?.coerceIn(-10.0, 10.0) ?: 0.0
        return x to y
    }

/** "None", "Box", "All" or "Custom" (describeHeaderBorders). */
val RecordPayload.headerPreset: String
    get() {
        val b = headerBorders
        val outerOn = HeaderLineName.outer.all { b[it]!!.isOn }
        val innerOn = HeaderLineName.inner.all { b[it]!!.isOn }
        val outerOff = HeaderLineName.outer.none { b[it]!!.isOn }
        val innerOff = HeaderLineName.inner.none { b[it]!!.isOn }
        return when {
            outerOff && innerOff -> "None"
            outerOn && innerOff -> "Box"
            outerOn && innerOn -> "All"
            else -> "Custom"
        }
    }

val RecordPayload.pageBorder: PageBorder
    get() {
        val pb = record["pageBorder"]
        val sides = pageSides.associateWith { BorderLine.resolve(pb?.get(it), BorderLine.solid, 0.5, 6.0) }
        val inset = pageSides.associateWith {
            val i = pb?.get("inset")?.get(it)?.number ?: 8.0
            (if (i.isFinite()) i else 8.0).coerceIn(0.0, 20.0)
        }
        val r = pb?.get("radius")?.number ?: 0.0
        return PageBorder(sides, inset, (if (r.isFinite()) r else 0.0).coerceIn(0.0, 20.0))
    }

fun RecordPayload.withPageBorder(b: PageBorder): RecordPayload {
    var obj = J.Obj(emptyMap()) as J
    pageSides.forEach { obj = obj.with(it, b.sides[it]!!.json) }
    obj = obj.with("inset", J.Obj(b.inset.mapValues { J.num(it.value) })).with("radius", J.num(b.radius))
    val p = setRec("pageBorder", obj)
    // The college heading block hugs the border: move it with it.
    return if (p.isCollege) p.collegeGeometry() else p
}

fun RecordPayload.resetPageBorder() = withPageBorder(
    PageBorder(pageSides.associateWith { BorderLine.solid }, pageSides.associateWith { 8.0 }, 0.0),
)

/** collegeGeometry: flush with the (variable) page border. */
private fun RecordPayload.collegeGeometry(): RecordPayload {
    val inset = pageBorder.inset
    return withHeaderLayout(
        headerLayout.with("x", J.num(inset["left"]!! - SheetGeometry.PAD_X))
            .with("y", J.num(inset["top"]!! - SheetGeometry.PAD_Y))
            .with("width", J.num(210 - inset["left"]!! - inset["right"]!!)),
    )
}

/** formatPatch: the format flag plus the heading geometry and borders that go with it. */
fun RecordPayload.applyFormat(format: String): RecordPayload {
    val underline = headerLayout["underline"]
    val p = setRec("format", J.Str(format))
    return if (format == "college") {
        val solid = BorderLine.solid.json
        val none = J.of("style" to J.Str("none"))
        p.withHeaderLayout(
            J.of(
                "x" to J.num(-9), "y" to J.num(-10), "width" to J.num(194), "height" to J.num(28),
                "borders" to J.of("top" to none, "left" to none, "right" to none, "insideH" to none, "bottom" to solid, "insideV" to solid),
                "underline" to none,
            ),
        ).collegeGeometry()
    } else {
        var h = J.of("x" to J.num(0), "y" to J.num(0), "width" to J.num(176), "height" to J.num(21.2))
        if (underline != null) h = h.with("underline", underline)
        p.withHeaderLayout(h)
    }
}

fun RecordPayload.withWatermark(key: String, value: J): RecordPayload =
    copy(json = json.with("watermark", (json["watermark"] ?: J.Obj(emptyMap())).with(key, value)))

/** Settings shown as a record, so the editor's sheet panels edit Settings directly. */
val AppSettings.sheetPayload: RecordPayload
    get() {
        var p = RecordPayload.blank(rrn)
        if (recordFormat != "standard") p = p.applyFormat(recordFormat)
        json["headerLayout"]?.takeIf { it.isObj }?.let { p = p.withHeaderLayout(it) }
        json["pageBorder"]?.takeIf { it.isObj }?.let { p = p.setRec("pageBorder", it) }
        json["watermark"]?.obj?.let { w ->
            val merged = (p.json["watermark"]?.obj ?: emptyMap()) + w
            p = p.copy(json = p.json.with("watermark", J.Obj(merged)))
        }
        return p
    }

/** Writing back copies only the parts that changed. */
fun AppSettings.withSheetPayload(new: RecordPayload): AppSettings {
    val old = sheetPayload
    var s = this
    if (new["format"] != old["format"]) s = s.withRecordFormat(new["format"].ifEmpty { "standard" })
    if (new.headerLayout != old.headerLayout) s = s.with("headerLayout", new.headerLayout)
    if (new.record["pageBorder"] != old.record["pageBorder"]) s = s.with("pageBorder", new.record["pageBorder"] ?: J.Null)
    if (new.json["watermark"] != old.json["watermark"]) s = s.with("watermark", new.json["watermark"] ?: J.Null)
    return s
}

fun Double.clean(): String = if (this == Math.rint(this)) toLong().toString() else "%.1f".format(this)
