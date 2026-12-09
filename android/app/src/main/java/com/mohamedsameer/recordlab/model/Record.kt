package com.mohamedsameer.recordlab.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One custom-layout section (lib/sections.ts SectionDef). */
data class SectionDef(val id: String, val title: String, val kind: Kind, val lines: Int, val pairs: Int) {
    enum class Kind(val raw: String) {
        TEXT("text"), CODE("code"), OUTPUT("output"), CODEOUTPUT("codeoutput"), LINES("lines");
        companion object { fun of(raw: String?) = entries.firstOrNull { it.raw == raw } ?: TEXT }
    }

    /** Value ids of pair i: the first pair keeps the plain ids, so a single pair stores exactly as on the web. */
    fun pairIds(i: Int): Pair<String, String> = if (i == 0) id to "${id}__out" else "${id}__c$i" to "${id}__o$i"
    fun pairTitles(i: Int): Pair<String, String> = if (pairs == 1) title to "Output" else "$title ${i + 1}" to "Output ${i + 1}"

    companion object {
        fun from(j: J): SectionDef? {
            val id = j["id"]?.string ?: return null
            val title = j["title"]?.string ?: return null
            return SectionDef(
                id, title, Kind.of(j["kind"]?.string), (j["lines"]?.number ?: 8.0).toInt(),
                ((j["pairs"]?.number ?: 1.0).toInt()).coerceIn(1, 10),
            )
        }
    }
}

/** The `.rlab.json` payload: `{ version, record, watermark }` (docs/rlab-json-format.md). */
data class RecordPayload(val json: J) {
    val record: J get() = json["record"] ?: J.Obj(emptyMap())
    fun withRecord(r: J) = copy(json = json.with("record", r))
    fun setRec(key: String, value: J?) = withRecord(record.with(key, value))

    operator fun get(field: String): String = record[field]?.string ?: ""
    fun set(field: String, value: String) = setRec(field, J.Str(value))

    fun flag(field: String, default: Boolean): Boolean = record[field]?.bool ?: default
    fun setFlag(field: String, value: Boolean) = setRec(field, J.Bool(value))

    val manualLines: Int
        get() {
            val n = Math.round(record["manual_calculation_lines"]?.number ?: 35.0).toInt()
            return if (n <= 0) 35 else n.coerceIn(5, 80)
        }
    fun withManualLines(n: Int) = setRec("manual_calculation_lines", J.num(n.coerceIn(5, 80)))

    /** Custom layout sections; empty means the original programming-lab layout. */
    val sections: List<SectionDef> get() = record["sections"]?.array?.mapNotNull { SectionDef.from(it) } ?: emptyList()
    val isCustom: Boolean get() = sections.isNotEmpty()

    fun sectionValue(id: String): String = record["section_values"]?.get(id)?.string ?: ""
    fun withSectionValue(id: String, value: String): RecordPayload {
        val values = (record["section_values"] ?: J.Obj(emptyMap())).with(id, J.Str(value))
        return setRec("section_values", values)
    }

    /** "2026-12-08" prints as "08-12-2026", like formatDate in lib/escapeHtml.ts. */
    val printedDate: String
        get() {
            val p = this["date"].split("-")
            return if (p.size == 3 && p[0].length == 4) "${p[2]}-${p[1]}-${p[0]}" else this["date"]
        }

    val resultTitle: String get() = record["result_title"]?.string?.takeIf { it.isNotEmpty() } ?: "Result"
    val isCollege: Boolean get() = this["format"] == "college"
    val watermarkText: String get() = this["rrn"].trim()

    data class Watermark(val font: String, val size: Double, val rotation: Double, val opacity: Double, val color: String)

    val watermark: Watermark
        get() {
            val w = json["watermark"]
            return Watermark(
                w?.get("font")?.string ?: "Arial, sans-serif", w?.get("size")?.number ?: 72.0,
                w?.get("rotation")?.number ?: -45.0, w?.get("opacity")?.number ?: 10.0, w?.get("color")?.string ?: "#6b7280",
            )
        }

    /** First text a file shows on its thumbnail, whichever layout it uses. */
    val thumbText: String
        get() {
            if (isCustom) sections.firstOrNull { it.kind == SectionDef.Kind.TEXT && sectionValue(it.id).isNotBlank() }
                ?.let { return sectionValue(it.id).strippingHtml() }
            return this["aim"].strippingHtml()
        }

    val thumbCode: List<String>
        get() {
            val code = if (isCustom) sections.firstOrNull { it.kind == SectionDef.Kind.CODE || it.kind == SectionDef.Kind.CODEOUTPUT }
                ?.let { sectionValue(it.id) } ?: this["source_code"] else this["source_code"]
            return code.split("\n").take(5)
        }

    companion object {
        fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        fun blank(rrn: String = "", format: String = "standard"): RecordPayload {
            val record = J.of(
                "rrn" to J.Str(rrn), "exercise_number" to J.Str(""), "date" to J.Str(today()), "title" to J.Str(""),
                "aim" to J.Str(""), "algorithm" to J.Str(""), "source_code" to J.Str(""), "output" to J.Str(""),
                "output_images" to J.Arr(emptyList()), "review_questions" to J.Str(""), "review_questions_enabled" to J.Bool(true),
                "manual_calculation_enabled" to J.Bool(false), "result" to J.Str(""), "format" to J.Str(format),
                "headerLayout" to J.of("x" to J.num(0), "y" to J.num(0), "width" to J.num(176), "height" to J.num(21.2)),
            )
            val watermark = J.of(
                "font" to J.Str("Arial, sans-serif"), "size" to J.num(72), "rotation" to J.num(-45),
                "opacity" to J.num(10), "color" to J.Str("#6b7280"),
            )
            return RecordPayload(J.of("version" to J.num(1), "record" to record, "watermark" to watermark))
        }
    }
}

data class CloudDocument(
    val id: String,
    val title: String,
    val folderId: String?,
    val data: RecordPayload,
    val createdAt: Long?,
    val updatedAt: Long?,
) {
    val touched: Long get() = updatedAt ?: createdAt ?: System.currentTimeMillis()
    val exercise: String get() = data["exercise_number"]
}

data class Folder(val id: String, val name: String, val raw: J) {
    companion object {
        fun from(j: J): Folder? {
            val id = j["id"]?.string ?: return null
            val name = j["name"]?.string ?: return null
            return Folder(id, name, j)
        }

        fun create(id: String, name: String) = Folder(
            id, name,
            J.of("id" to J.Str(id), "name" to J.Str(name), "createdAt" to J.num(System.currentTimeMillis()), "layoutMode" to J.Str("default")),
        )
    }
}

/** Same clean-up as CloudFileViews.stripHtml, for text that came from a rich editor. */
fun String.strippingHtml(): String {
    var s = replace(Regex("</(p|div|li|h\\d)>", RegexOption.IGNORE_CASE), " ")
    s = s.replace(Regex("<[^>]+>"), "")
    s = s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
    return s.replace(Regex("\\s+"), " ").trim()
}

/** "Just now", "5 min ago", "3 h ago", weekday, then a date: CloudFileViews.relativeTime. */
fun relativeTime(millis: Long?): String {
    if (millis == null) return "Just now"
    val diff = (System.currentTimeMillis() - millis) / 1000
    return when {
        diff < 60 -> "Just now"
        diff < 3600 -> "${diff / 60} min ago"
        diff < 86400 -> "${diff / 3600} h ago"
        diff < 7 * 86400 -> SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(millis))
        else -> SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(millis))
    }
}

data class AppUser(
    val uid: String,
    val displayName: String?,
    val email: String?,
    val photoUrl: String? = null,
    val isDemo: Boolean = false,
) {
    val firstName: String?
        get() {
            val raw = displayName?.trim()?.split(" ")?.firstOrNull()?.takeIf { it.isNotEmpty() } ?: return null
            return raw.take(1).uppercase() + raw.drop(1).lowercase()
        }
    val initial: String get() = (displayName ?: email ?: "?").take(1).uppercase()
}

/** App preferences (lib/settings.ts). Held as JSON so keys only the web edits survive a save from the phone. */
data class AppSettings(val json: J = J.Obj(emptyMap())) {
    private fun str(key: String, fallback: String) = json[key]?.string ?: fallback
    private fun put(key: String, v: J?) = copy(json = json.with(key, v))

    val rrn get() = str("rrn", "")
    val department get() = str("department", "")
    val font get() = str("font", "Arial, sans-serif")
    val recordFormat get() = str("recordFormat", "standard")
    val uiStyle get() = str("uiStyle", "apple")
    val aiStart get() = str("aiStart", "prompt")

    fun withRrn(v: String) = put("rrn", J.Str(v))
    fun withDepartment(v: String) = put("department", J.Str(v.take(80)))
    fun withFont(v: String) = put("font", J.Str(v))
    fun withRecordFormat(v: String) = put("recordFormat", J.Str(v))
    fun withUiStyle(v: String) = put("uiStyle", J.Str(v))
    fun withAiStart(v: String) = put("aiStart", J.Str(v))
    fun with(key: String, v: J?) = put(key, v)

    val headerHeight: Double get() = json["headerLayout"]?.get("height")?.number ?: 21.2
    fun withHeaderHeight(v: Double): AppSettings {
        val h = json["headerLayout"]?.takeIf { it.isObj } ?: J.of("x" to J.num(0), "y" to J.num(0), "width" to J.num(176))
        return put("headerLayout", h.with("height", J.num(v)))
    }

    val fontLabel: String get() = fonts.firstOrNull { it.first == font }?.second ?: font

    companion object {
        val fonts = listOf(
            "Arial, sans-serif" to "Arial", "Calibri, sans-serif" to "Calibri", "'Times New Roman', serif" to "Times New Roman",
            "'Courier New', monospace" to "Courier New", "Georgia, serif" to "Georgia", "Impact, sans-serif" to "Impact",
            "'Trebuchet MS', sans-serif" to "Trebuchet MS", "Verdana, sans-serif" to "Verdana",
        )
    }
}

class RepoError(message: String) : Exception(message)

fun cleanSubjectName(raw: String, existing: List<Folder>): String {
    val name = raw.trim().replace(Regex("\\s+"), " ").take(60)
    if (name.isEmpty()) throw RepoError("Give the subject a name.")
    if (existing.any { it.name.equals(name, ignoreCase = true) }) throw RepoError("A subject with that name already exists.")
    return name
}
