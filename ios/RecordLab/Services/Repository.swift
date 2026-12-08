import Foundation

struct AppUser: Equatable {
    var uid: String
    var displayName: String?
    var email: String?
    var photoURL: URL?
    var isDemo = false

    var firstName: String? {
        guard let raw = displayName?.split(separator: " ").first, !raw.isEmpty else { return nil }
        return raw.prefix(1).uppercased() + raw.dropFirst().lowercased()
    }

    var initial: String { String((displayName ?? email ?? "?").prefix(1)).uppercased() }
}

/// App preferences (lib/settings.ts). Held as JSON so keys only the web edits survive a save from the phone.
struct AppSettings: Equatable {
    var json: JSONValue = .object([:])

    private func str(_ key: String, _ fallback: String) -> String { json[key]?.string ?? fallback }

    var rrn: String { get { str("rrn", "") } set { json["rrn"] = .string(newValue) } }
    var department: String { get { str("department", "") } set { json["department"] = .string(String(newValue.prefix(80))) } }
    var font: String { get { str("font", "Arial, sans-serif") } set { json["font"] = .string(newValue) } }
    var recordFormat: String { get { str("recordFormat", "standard") } set { json["recordFormat"] = .string(newValue) } }
    var uiStyle: String { get { str("uiStyle", "apple") } set { json["uiStyle"] = .string(newValue) } }
    var aiStart: String { get { str("aiStart", "prompt") } set { json["aiStart"] = .string(newValue) } }

    var headerHeight: Double {
        get { json["headerLayout"]?["height"]?.number ?? 21.2 }
        set {
            var h = json["headerLayout"]?.object ?? ["x": .number(0), "y": .number(0), "width": .number(176)]
            h["height"] = .number(newValue)
            json["headerLayout"] = .object(h)
        }
    }

    static let fonts: [(value: String, label: String)] = [
        ("Arial, sans-serif", "Arial"), ("Calibri, sans-serif", "Calibri"), ("'Times New Roman', serif", "Times New Roman"),
        ("'Courier New', monospace", "Courier New"), ("Georgia, serif", "Georgia"), ("Impact, sans-serif", "Impact"),
        ("'Trebuchet MS', sans-serif", "Trebuchet MS"), ("Verdana, sans-serif", "Verdana"),
    ]

    var fontLabel: String { Self.fonts.first { $0.value == font }?.label ?? font }
}

/// Where records, subjects and settings live. Firestore in production; a local store for demo mode.
@MainActor
protocol Repository: AnyObject {
    func watchDocuments(uid: String, onChange: @escaping ([CloudDocument]) -> Void, onError: @escaping (Error) -> Void) -> () -> Void
    func watchFolders(uid: String, onChange: @escaping ([Folder]) -> Void) -> () -> Void
    func save(uid: String, payload: RecordPayload, title: String, folderId: String?) async throws -> String
    func update(id: String, payload: RecordPayload, title: String, folderId: String?) async throws
    func rename(id: String, title: String) async throws
    func move(id: String, folderId: String?) async throws
    func delete(id: String) async throws
    func createFolder(uid: String, name: String) async throws
    /// Read-modify-write of `users/{uid}.folders` in one transaction.
    func mutateFolders(uid: String, change: @escaping ([JSONValue]) throws -> [JSONValue]) async throws
    func loadSettings(uid: String) async throws -> AppSettings?
    func saveSettings(uid: String, settings: AppSettings) async throws
}

enum RepoError: LocalizedError {
    case message(String)
    var errorDescription: String? { if case .message(let m) = self { return m }; return nil }
}

func cleanSubjectName(_ raw: String, existing: [Folder]) throws -> String {
    let name = String(raw.trimmingCharacters(in: .whitespaces).replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression).prefix(60))
    if name.isEmpty { throw RepoError.message("Give the subject a name.") }
    if existing.contains(where: { $0.name.lowercased() == name.lowercased() }) {
        throw RepoError.message("A subject with that name already exists.")
    }
    return name
}
