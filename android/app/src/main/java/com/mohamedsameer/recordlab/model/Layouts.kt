package com.mohamedsameer.recordlab.model

import com.mohamedsameer.recordlab.model.SectionDef.Kind

/** A record layout (lib/sections.ts SectionTemplate): the sections between the heading and the closing block. */
data class SectionTemplate(val sections: List<Section>, val resultTitle: String) {
    data class Section(val id: String, val title: String, val kind: Kind, val lines: Int? = null, val pairs: Int? = null)

    val json: J
        get() = J.of(
            "resultTitle" to J.Str(resultTitle),
            "sections" to J.Arr(sections.map { s ->
                var o = J.of("id" to J.Str(s.id), "title" to J.Str(s.title), "kind" to J.Str(s.kind.raw))
                if (s.kind == Kind.LINES) o = o.with("lines", J.num(s.lines ?: 20))
                if (s.kind == Kind.CODEOUTPUT && (s.pairs ?: 1) > 1) o = o.with("pairs", J.num(s.pairs!!))
                o
            }),
        )

    val summary: String get() = (sections.map { it.title } + resultTitle).joinToString(" · ")

    companion object {
        const val MAX_SECTIONS = 14
        const val MAX_LINES = 80

        val kindLabel = listOf(
            Kind.TEXT to "Text", Kind.CODE to "Code / table", Kind.OUTPUT to "Text + images",
            Kind.CODEOUTPUT to "Code + output", Kind.LINES to "Blank lines",
        )

        private var counter = 0
        fun newId(): String {
            counter += 1
            return "c_${System.currentTimeMillis().toString(36)}${counter.toString(36)}"
        }

        /** sanitizeTemplate: valid kinds, bounded sizes, unique ids, no empty titles. */
        fun from(json: J?): SectionTemplate? {
            val raw = json?.get("sections")?.array ?: return null
            val seen = HashSet<String>()
            val out = mutableListOf<Section>()
            for (s in raw.take(MAX_SECTIONS)) {
                if (!s.isObj) continue
                val kind = Kind.of(s["kind"]?.string)
                var id = s["id"]?.string ?: ""
                if (id.isEmpty() || id in seen) id = newId()
                seen += id
                val t = (s["title"]?.string ?: "").trim().take(60)
                val lines = if (kind == Kind.LINES) Math.round(s["lines"]?.number ?: 35.0).toInt().coerceIn(1, MAX_LINES) else null
                val pairs = if (kind == Kind.CODEOUTPUT) Math.round(s["pairs"]?.number ?: 1.0).toInt().coerceIn(1, 10) else null
                out += Section(id, t.ifEmpty { "Section" }, kind, lines, pairs?.takeIf { it > 1 })
            }
            val r = (json["resultTitle"]?.string ?: "").trim().take(40)
            return SectionTemplate(out, r.ifEmpty { "Result" })
        }
    }
}

/** Department starting points (SECTION_PRESETS). `build == null` is the original programming-lab layout. */
class SectionPreset(val id: String, val name: String, val note: String, val build: (() -> SectionTemplate)?) {
    companion object {
        private fun sec(title: String, kind: Kind = Kind.TEXT, lines: Int? = null) =
            SectionTemplate.Section(SectionTemplate.newId(), title, kind, lines)

        val all = listOf(
            SectionPreset("programming", "Programming lab", "CSE / IT: aim, algorithm, code, output, review questions", null),
            SectionPreset("aids", "AI & Data Science", "Aim, algorithm, program with its output straight after, result") {
                SectionTemplate(listOf(sec("Aim"), sec("Algorithm"), sec("Program", Kind.CODE), sec("Output", Kind.OUTPUT)), "Result")
            },
            SectionPreset("science", "Physics / Chemistry", "Apparatus, theory, procedure, observations, calculations") {
                SectionTemplate(listOf(sec("Aim"), sec("Apparatus required"), sec("Theory"), sec("Procedure"), sec("Observations", Kind.CODE), sec("Calculations", Kind.LINES, 25)), "Result")
            },
            SectionPreset("electronics", "Electronics / Electrical", "Components, circuit diagram, procedure, readings, calculation") {
                SectionTemplate(listOf(sec("Aim"), sec("Components required"), sec("Circuit diagram", Kind.OUTPUT), sec("Procedure"), sec("Tabulation", Kind.CODE), sec("Model calculation", Kind.LINES, 20)), "Result")
            },
            SectionPreset("mechanical", "Mechanical / Civil", "Apparatus, procedure, observation table, calculations, precautions") {
                SectionTemplate(listOf(sec("Aim"), sec("Apparatus"), sec("Procedure"), sec("Observation table", Kind.CODE), sec("Calculations", Kind.LINES, 25), sec("Precautions")), "Result")
            },
            SectionPreset("blank", "Start from scratch", "Aim, procedure, observations. Add your own") {
                SectionTemplate(listOf(sec("Aim"), sec("Procedure"), sec("Observations")), "Result")
            },
        )

        /** suggestPresetId: which preset fits a department (by keyword). */
        fun suggestedForDepartment(department: String): String? {
            val d = department.lowercase()
            if (d.isBlank()) return null
            val rules = listOf(
                "aids" to """(data science|artificial|\bai\b|\baids\b|\bai ?& ?ds\b|machine learning|deep learning)""",
                "programming" to """(computer|software|information tech|\bit\b|\bcse\b|cyber)""",
                "electronics" to """(electronic|electrical|\bece\b|\beee\b|instrument|communication)""",
                "mechanical" to """(mechanic|civil|automobile|aero|production|industrial|structural)""",
                "science" to """(physic|chemi|bio|material|environment|science)""",
            )
            return rules.firstOrNull { Regex(it.second).containsMatchIn(d) }?.first
        }

        /** suggestPresetForSubject: best fit from the subject name. */
        fun suggestedForSubject(name: String): String? {
            val n = name.lowercase()
            val hints = listOf(
                "aids" to """(data science|data analytics|data mining|big data|machine learning|deep learning|artificial|neural|\bai\b|\bml\b|\bnlp\b|computer vision|\bpandas\b|data visuali)""",
                "programming" to """(data struct|algorithm|programming|python|java\b|\bc\+\+|\bc lang|\boop|dbms|database|\bsql\b|operating system|computer network|\bweb\b|software|compiler|cyber|cloud|\bdsa\b|\bos\b)""",
                "electronics" to """(electronic|circuit|digital|analog|vlsi|microprocessor|microcontroller|embedded|signal|communication|electrical|machine|power system|control system|\bbeee\b|\bede\b|\bnetwork analysis)""",
                "mechanical" to """(mechanic|thermal|thermo|fluid|strength of material|manufactur|workshop|\bcivil\b|survey|concrete|structur|hydraulic|\bcad\b|\bcam\b|heat transfer|dynamics|automobile|material testing)""",
                "science" to """(physic|chemi|biolog|material science|environment|biochem|organic|inorganic|optics|quantum)""",
            )
            return hints.firstOrNull { Regex(it.second).containsMatchIn(n) }?.first
        }
    }
}

enum class LayoutMode(val raw: String) {
    DEFAULT("default"), PROGRAMMING("programming"), CUSTOM("custom");
    companion object { fun of(raw: String?) = entries.firstOrNull { it.raw == raw } }
}

val Folder.template: SectionTemplate? get() = SectionTemplate.from(raw["template"])

/** Older subjects only stored a template: one means custom, none means follow the default. */
val Folder.layoutMode: LayoutMode
    get() = LayoutMode.of(raw["layoutMode"]?.string) ?: if (template != null) LayoutMode.CUSTOM else LayoutMode.DEFAULT

val Folder.layoutLabel: String
    get() = when {
        layoutMode == LayoutMode.CUSTOM && template != null -> "Custom, ${template!!.sections.size} sections"
        layoutMode == LayoutMode.PROGRAMMING -> "Programming lab"
        else -> "Follows your default"
    }

/** effectiveLayout: its own, the original programming lab, or the default from Settings. */
fun Folder.effectiveLayout(default: SectionTemplate?): SectionTemplate? = when {
    layoutMode == LayoutMode.CUSTOM && template != null -> template
    layoutMode == LayoutMode.PROGRAMMING -> null
    else -> default
}

/** Settings > Record sections: the layout every new record starts with (null = programming lab). */
val AppSettings.defaultLayout: SectionTemplate? get() = SectionTemplate.from(json["defaultLayout"])
fun AppSettings.withDefaultLayout(t: SectionTemplate?) = with("defaultLayout", t?.json ?: J.Null)

/** applyTemplate: sections become the template's, values typed under the same ids are kept. */
fun RecordPayload.applyTemplate(template: SectionTemplate?): RecordPayload {
    var r = record
    if (!r.isObj) return this
    if (template != null) {
        r = r.with("sections", template.json["sections"]).with("result_title", J.Str(template.resultTitle))
        if (r["section_values"] == null) r = r.with("section_values", J.Obj(emptyMap()))
    } else {
        r = r.with("sections", null).with("result_title", null)
    }
    return withRecord(r)
}
