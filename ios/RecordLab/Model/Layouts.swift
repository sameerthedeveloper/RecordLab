import Foundation

/// A record layout (lib/sections.ts SectionTemplate): the sections between the heading and the closing block.
struct SectionTemplate: Equatable {
    struct Section: Identifiable, Equatable {
        var id: String
        var title: String
        var kind: SectionDef.Kind
        var lines: Int?
        var pairs: Int?
    }

    var sections: [Section]
    var resultTitle: String

    static let maxSections = 14
    static let maxLines = 80

    static let kindLabel: [(SectionDef.Kind, String)] = [
        (.text, "Text"), (.code, "Code / table"), (.output, "Text + images"), (.codeoutput, "Code + output"), (.lines, "Blank lines"),
    ]

    private static var counter = 0
    static func newId() -> String {
        counter += 1
        return "c_\(String(Int(Date.now.timeIntervalSince1970 * 1000), radix: 36))\(String(counter, radix: 36))"
    }

    /// sanitizeTemplate: valid kinds, bounded sizes, unique ids, no empty titles.
    init?(json: JSONValue?) {
        guard let json, let raw = json["sections"]?.array else { return nil }
        var seen = Set<String>()
        var out: [Section] = []
        for s in raw.prefix(Self.maxSections) {
            guard case .object = s else { continue }
            let kind = SectionDef.Kind(rawValue: s["kind"]?.string ?? "") ?? .text
            var id = s["id"]?.string ?? ""
            if id.isEmpty || seen.contains(id) { id = Self.newId() }
            seen.insert(id)
            let t = String((s["title"]?.string ?? "").trimmingCharacters(in: .whitespaces).prefix(60))
            let lines = kind == .lines ? min(Self.maxLines, max(1, Int((s["lines"]?.number ?? 35).rounded()))) : nil
            let pairs = kind == .codeoutput ? min(10, max(1, Int((s["pairs"]?.number ?? 1).rounded()))) : nil
            out.append(Section(id: id, title: t.isEmpty ? "Section" : t, kind: kind, lines: lines, pairs: pairs.flatMap { $0 > 1 ? $0 : nil }))
        }
        sections = out
        let r = String((json["resultTitle"]?.string ?? "").trimmingCharacters(in: .whitespaces).prefix(40))
        resultTitle = r.isEmpty ? "Result" : r
    }

    init(sections: [Section], resultTitle: String) {
        self.sections = sections
        self.resultTitle = resultTitle
    }

    var json: JSONValue {
        .object([
            "resultTitle": .string(resultTitle),
            "sections": .array(sections.map { s in
                var o: [String: JSONValue] = ["id": .string(s.id), "title": .string(s.title), "kind": .string(s.kind.rawValue)]
                if s.kind == .lines { o["lines"] = .number(Double(s.lines ?? 20)) }
                if s.kind == .codeoutput, let p = s.pairs, p > 1 { o["pairs"] = .number(Double(p)) }
                return .object(o)
            }),
        ])
    }

    var summary: String { sections.map(\.title).joined(separator: " · ") + " · \(resultTitle)" }
}

/// Department starting points (SECTION_PRESETS). `build == nil` is the original programming-lab layout.
struct SectionPreset: Identifiable {
    let id: String
    let name: String
    let note: String
    let build: (() -> SectionTemplate)?

    private static func sec(_ title: String, _ kind: SectionDef.Kind = .text, _ lines: Int? = nil) -> SectionTemplate.Section {
        .init(id: SectionTemplate.newId(), title: title, kind: kind, lines: lines)
    }

    static let all: [SectionPreset] = [
        .init(id: "programming", name: "Programming lab", note: "CSE / IT: aim, algorithm, code, output, review questions", build: nil),
        .init(id: "aids", name: "AI & Data Science", note: "Aim, algorithm, program with its output straight after, result") {
            .init(sections: [sec("Aim"), sec("Algorithm"), sec("Program", .code), sec("Output", .output)], resultTitle: "Result")
        },
        .init(id: "science", name: "Physics / Chemistry", note: "Apparatus, theory, procedure, observations, calculations") {
            .init(sections: [sec("Aim"), sec("Apparatus required"), sec("Theory"), sec("Procedure"), sec("Observations", .code), sec("Calculations", .lines, 25)], resultTitle: "Result")
        },
        .init(id: "electronics", name: "Electronics / Electrical", note: "Components, circuit diagram, procedure, readings, calculation") {
            .init(sections: [sec("Aim"), sec("Components required"), sec("Circuit diagram", .output), sec("Procedure"), sec("Tabulation", .code), sec("Model calculation", .lines, 20)], resultTitle: "Result")
        },
        .init(id: "mechanical", name: "Mechanical / Civil", note: "Apparatus, procedure, observation table, calculations, precautions") {
            .init(sections: [sec("Aim"), sec("Apparatus"), sec("Procedure"), sec("Observation table", .code), sec("Calculations", .lines, 25), sec("Precautions")], resultTitle: "Result")
        },
        .init(id: "blank", name: "Start from scratch", note: "Aim, procedure, observations. Add your own") {
            .init(sections: [sec("Aim"), sec("Procedure"), sec("Observations")], resultTitle: "Result")
        },
    ]

    /// suggestPresetId: which preset fits a department (by keyword).
    static func suggested(department: String) -> String? {
        let d = department.lowercased()
        if d.trimmingCharacters(in: .whitespaces).isEmpty { return nil }
        let rules: [(String, String)] = [
            ("aids", #"(data science|artificial|\bai\b|\baids\b|\bai ?& ?ds\b|machine learning|deep learning)"#),
            ("programming", #"(computer|software|information tech|\bit\b|\bcse\b|cyber)"#),
            ("electronics", #"(electronic|electrical|\bece\b|\beee\b|instrument|communication)"#),
            ("mechanical", #"(mechanic|civil|automobile|aero|production|industrial|structural)"#),
            ("science", #"(physic|chemi|bio|material|environment|science)"#),
        ]
        return rules.first { d.range(of: $0.1, options: .regularExpression) != nil }?.0
    }

    /// suggestPresetForSubject: best fit from the subject name.
    static func suggested(subject name: String) -> String? {
        let n = name.lowercased()
        let hints: [(String, String)] = [
            ("aids", #"(data science|data analytics|data mining|big data|machine learning|deep learning|artificial|neural|\bai\b|\bml\b|\bnlp\b|computer vision|\bpandas\b|data visuali)"#),
            ("programming", #"(data struct|algorithm|programming|python|java\b|\bc\+\+|\bc lang|\boop|dbms|database|\bsql\b|operating system|computer network|\bweb\b|software|compiler|cyber|cloud|\bdsa\b|\bos\b)"#),
            ("electronics", #"(electronic|circuit|digital|analog|vlsi|microprocessor|microcontroller|embedded|signal|communication|electrical|machine|power system|control system|\bbeee\b|\bede\b|\bnetwork analysis)"#),
            ("mechanical", #"(mechanic|thermal|thermo|fluid|strength of material|manufactur|workshop|\bcivil\b|survey|concrete|structur|hydraulic|\bcad\b|\bcam\b|heat transfer|dynamics|automobile|material testing)"#),
            ("science", #"(physic|chemi|biolog|material science|environment|biochem|organic|inorganic|optics|quantum)"#),
        ]
        return hints.first { n.range(of: $0.1, options: .regularExpression) != nil }?.0
    }
}

extension Folder {
    enum LayoutMode: String, CaseIterable { case `default`, programming, custom }

    var template: SectionTemplate? { SectionTemplate(json: raw["template"]) }

    /// Older subjects only stored a template: one means custom, none means follow the default.
    var layoutMode: LayoutMode {
        LayoutMode(rawValue: raw["layoutMode"]?.string ?? "") ?? (template != nil ? .custom : .default)
    }

    var layoutLabel: String {
        switch layoutMode {
        case .custom where template != nil: "Custom, \(template!.sections.count) sections"
        case .programming: "Programming lab"
        default: "Follows your default"
        }
    }

    /// effectiveLayout: its own, the original programming lab, or the default from Settings.
    func effectiveLayout(default d: SectionTemplate?) -> SectionTemplate? {
        if layoutMode == .custom, let template { return template }
        if layoutMode == .programming { return nil }
        return d
    }
}

extension AppSettings {
    /// Settings > Record sections: the layout every new record starts with (null = programming lab).
    var defaultLayout: SectionTemplate? {
        get { SectionTemplate(json: json["defaultLayout"]) }
        set { json["defaultLayout"] = newValue?.json ?? .null }
    }
}

extension RecordPayload {
    /// applyTemplate: sections become the template's, values typed under the same ids are kept.
    mutating func applyTemplate(_ template: SectionTemplate?) {
        guard var r = record.object else { return }
        if let template {
            r["sections"] = template.json["sections"]
            r["result_title"] = .string(template.resultTitle)
            if r["section_values"] == nil { r["section_values"] = .object([:]) }
        } else {
            r["sections"] = nil
            r["result_title"] = nil
        }
        record = .object(r)
    }
}
