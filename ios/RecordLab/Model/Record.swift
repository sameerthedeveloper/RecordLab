import Foundation

/// One custom-layout section (lib/sections.ts SectionDef).
struct SectionDef: Identifiable, Equatable {
    enum Kind: String { case text, code, output, codeoutput, lines }
    var id: String
    var title: String
    var kind: Kind
    var lines: Int
    var pairs: Int

    init?(_ json: JSONValue) {
        guard let id = json["id"]?.string, let title = json["title"]?.string else { return nil }
        self.id = id
        self.title = title
        kind = Kind(rawValue: json["kind"]?.string ?? "") ?? .text
        lines = Int(json["lines"]?.number ?? 8)
        pairs = min(10, max(1, Int(json["pairs"]?.number ?? 1)))
    }

    /// Value ids of pair i: the first pair keeps the plain ids, so a single pair stores exactly as on the web.
    func pairIds(_ i: Int) -> (code: String, out: String) {
        i == 0 ? (id, "\(id)__out") : ("\(id)__c\(i)", "\(id)__o\(i)")
    }

    func pairTitles(_ i: Int) -> (code: String, out: String) {
        pairs == 1 ? (title, "Output") : ("\(title) \(i + 1)", "Output \(i + 1)")
    }
}

/// The `.rlab.json` payload: `{ version, record, watermark }` (docs/rlab-json-format.md).
struct RecordPayload: Equatable {
    var json: JSONValue

    static func blank(rrn: String = "", format: String = "standard") -> RecordPayload {
        let record: [String: JSONValue] = [
            "rrn": .string(rrn), "exercise_number": .string(""), "date": .string(Self.today()), "title": .string(""),
            "aim": .string(""), "algorithm": .string(""), "source_code": .string(""), "output": .string(""),
            "output_images": .array([]), "review_questions": .string(""), "review_questions_enabled": .bool(true),
            "manual_calculation_enabled": .bool(false), "result": .string(""), "format": .string(format),
            "headerLayout": .object(["x": .number(0), "y": .number(0), "width": .number(176), "height": .number(21.2)]),
        ]
        let watermark: [String: JSONValue] = [
            "font": .string("Arial, sans-serif"), "size": .number(72), "rotation": .number(-45),
            "opacity": .number(10), "color": .string("#6b7280"),
        ]
        return RecordPayload(json: .object(["version": .number(1), "record": .object(record), "watermark": .object(watermark)]))
    }

    static func today() -> String {
        let f = DateFormatter()
        f.dateFormat = "yyyy-MM-dd"
        return f.string(from: .now)
    }

    var record: JSONValue {
        get { json["record"] ?? .object([:]) }
        set { json["record"] = newValue }
    }

    subscript(field: String) -> String {
        get { record[field]?.string ?? "" }
        set { record[field] = .string(newValue) }
    }

    func flag(_ field: String, default value: Bool) -> Bool { record[field]?.bool ?? value }
    mutating func setFlag(_ field: String, _ value: Bool) { record[field] = .bool(value) }

    var manualLines: Int {
        get { let n = Int((record["manual_calculation_lines"]?.number ?? 35).rounded()); return n <= 0 ? 35 : min(80, max(5, n)) }
        set { record["manual_calculation_lines"] = .number(Double(min(80, max(5, newValue)))) }
    }

    /// Custom layout sections; empty means the original programming-lab layout.
    var sections: [SectionDef] { record["sections"]?.array?.compactMap(SectionDef.init) ?? [] }
    var isCustom: Bool { !sections.isEmpty }

    func sectionValue(_ id: String) -> String { record["section_values"]?[id]?.string ?? "" }
    mutating func setSectionValue(_ id: String, _ value: String) {
        var values = record["section_values"]?.object ?? [:]
        values[id] = .string(value)
        record["section_values"] = .object(values)
    }

    /// "2026-12-08" prints as "08-12-2026", like formatDate in lib/escapeHtml.ts.
    var printedDate: String {
        let parts = self["date"].split(separator: "-")
        guard parts.count == 3, parts[0].count == 4 else { return self["date"] }
        return "\(parts[2])-\(parts[1])-\(parts[0])"
    }

    var resultTitle: String { record["result_title"]?.string.flatMap { $0.isEmpty ? nil : $0 } ?? "Result" }
    var isCollege: Bool { self["format"] == "college" }
    var watermarkText: String { self["rrn"].trimmingCharacters(in: .whitespaces) }

    var watermark: (font: String, size: Double, rotation: Double, opacity: Double, color: String) {
        let w = json["watermark"]
        return (
            w?["font"]?.string ?? "Arial, sans-serif",
            w?["size"]?.number ?? 72,
            w?["rotation"]?.number ?? -45,
            w?["opacity"]?.number ?? 10,
            w?["color"]?.string ?? "#6b7280"
        )
    }

    /// First text and code a file shows on its thumbnail, whichever layout it uses.
    var thumbText: String {
        if isCustom, let s = sections.first(where: { $0.kind == .text && !sectionValue($0.id).isBlank }) {
            return sectionValue(s.id).strippingHTML
        }
        return self["aim"].strippingHTML
    }

    var thumbCode: [String] {
        let code: String
        if isCustom, let s = sections.first(where: { $0.kind == .code || $0.kind == .codeoutput }) {
            code = sectionValue(s.id)
        } else {
            code = self["source_code"]
        }
        return Array(code.components(separatedBy: "\n").prefix(5))
    }
}

struct CloudDocument: Identifiable, Equatable {
    var id: String
    var title: String
    var folderId: String?
    var data: RecordPayload
    var createdAt: Date?
    var updatedAt: Date?

    var touched: Date { updatedAt ?? createdAt ?? .now }
    var exercise: String { data["exercise_number"] }
}

struct Folder: Identifiable, Equatable {
    var id: String
    var name: String
    var raw: JSONValue

    init?(_ json: JSONValue) {
        guard let id = json["id"]?.string, let name = json["name"]?.string else { return nil }
        self.id = id
        self.name = name
        raw = json
    }

    init(id: String, name: String) {
        self.id = id
        self.name = name
        raw = .object(["id": .string(id), "name": .string(name), "createdAt": .number(Date.now.timeIntervalSince1970 * 1000), "layoutMode": .string("default")])
    }
}

extension String {
    var isBlank: Bool { trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }

    /// Same clean-up as CloudFileViews.stripHtml, for text that came from a rich editor.
    var strippingHTML: String {
        var s = replacingOccurrences(of: "</(p|div|li|h\\d)>", with: " ", options: [.regularExpression, .caseInsensitive])
        s = s.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
        s = s.replacingOccurrences(of: "&nbsp;", with: " ").replacingOccurrences(of: "&amp;", with: "&")
            .replacingOccurrences(of: "&lt;", with: "<").replacingOccurrences(of: "&gt;", with: ">")
        return s.replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression).trimmingCharacters(in: .whitespaces)
    }
}

/// "Just now", "5 min ago", "3 h ago", weekday, then a date: CloudFileViews.relativeTime.
func relativeTime(_ date: Date?) -> String {
    guard let date else { return "Just now" }
    let diff = Date.now.timeIntervalSince(date)
    if diff < 60 { return "Just now" }
    if diff < 3600 { return "\(Int(diff / 60)) min ago" }
    if diff < 86400 { return "\(Int(diff / 3600)) h ago" }
    if diff < 7 * 86400 { return date.formatted(.dateTime.weekday(.wide)) }
    return date.formatted(.dateTime.day().month(.abbreviated).year())
}
