import UIKit
import FirebaseAuth
import FirebaseFirestore

/// Every way a record leaves the editor, as on the web's File menu.
@MainActor
enum RecordExports {
    /// `record-lab-<title>-<rrn>.<ext>`, as buildFilename in app/editor/page.tsx.
    static func fileName(_ payload: RecordPayload, ext: String) -> String {
        func slug(_ s: String) -> String {
            s.trimmingCharacters(in: .whitespaces)
                .replacingOccurrences(of: "[<>:\"/\\\\|?*]+", with: "", options: .regularExpression)
                .replacingOccurrences(of: "\\s+", with: "-", options: .regularExpression)
                .lowercased()
        }
        var name = "record-lab"
        if !payload["title"].isBlank { name += "-" + slug(payload["title"]) }
        if !payload["rrn"].isBlank { name += "-" + slug(payload["rrn"]) }
        return "\(name).\(ext)"
    }

    private static func temp(_ name: String) -> URL { FileManager.default.temporaryDirectory.appending(path: name) }

    /// Word file from the web's own builder (lib/buildDocx.ts).
    static func docx(_ payload: RecordPayload, font: String) async throws -> URL {
        let b64 = try await WebBridge.shared.call(
            "return await RL.docxBase64(record, watermark, font);",
            ["record": payload.record.any, "watermark": (payload.json["watermark"] ?? .object([:])).any, "font": font]
        ) as? String
        guard let b64, let data = Data(base64Encoded: b64) else { throw RepoError.message("Unable to create the Word file.") }
        let url = temp(fileName(payload, ext: "docx"))
        try data.write(to: url, options: .atomic)
        return url
    }

    /// The work file (`.rlab.json`, docs/rlab-json-format.md).
    static func rlab(_ payload: RecordPayload) throws -> URL {
        let enc = JSONEncoder()
        enc.outputFormatting = [.prettyPrinted, .sortedKeys]
        let url = temp(fileName(payload, ext: "rlab.json"))
        try enc.encode(payload.json).write(to: url, options: .atomic)
        return url
    }

    static func readRlab(_ url: URL) throws -> RecordPayload {
        let access = url.startAccessingSecurityScopedResource()
        defer { if access { url.stopAccessingSecurityScopedResource() } }
        let json = try JSONDecoder().decode(JSONValue.self, from: Data(contentsOf: url))
        // A bare record (older files) or the full payload.
        if json["record"]?.object != nil { return RecordPayload(json: json) }
        if json["title"] != nil || json["aim"] != nil {
            var p = RecordPayload.blank()
            p.record = json
            return p
        }
        throw RepoError.message("That file isn't a Record Lab work file.")
    }

    static func print(_ payload: RecordPayload, font: String) async throws {
        let url = try await PDFExporter.export(payload, font: font, title: payload["title"])
        let controller = UIPrintInteractionController.shared
        let info = UIPrintInfo.printInfo()
        info.outputType = .general
        info.jobName = payload["title"].isBlank ? "Record" : payload["title"]
        controller.printInfo = info
        controller.printingItem = url
        controller.present(animated: true)
    }

    /// A read-only snapshot anyone with the link can open (lib/shareLink.ts).
    static func shareLink(_ payload: RecordPayload) async throws -> URL {
        guard let user = Auth.auth().currentUser else { throw RepoError.message("Sign in to create a share link.") }
        let ref = Firestore.firestore().collection("shares").document()
        try await ref.setData([
            "userId": user.uid,
            "title": payload["title"].isBlank ? "Untitled" : payload["title"].trimmingCharacters(in: .whitespaces),
            "data": payload.json.any,
            "createdAt": FieldValue.serverTimestamp(),
        ])
        return Site.url.appending(path: "editor").appending(queryItems: [URLQueryItem(name: "share", value: ref.documentID)])
    }

    static func loadShared(id: String) async throws -> RecordPayload {
        let snap = try await Firestore.firestore().collection("shares").document(id).getDocument()
        guard let data = snap.data()?["data"] as? [String: Any], data["record"] != nil else {
            throw RepoError.message("This share link is invalid or was removed.")
        }
        return RecordPayload(json: JSONValue(any: data))
    }
}
