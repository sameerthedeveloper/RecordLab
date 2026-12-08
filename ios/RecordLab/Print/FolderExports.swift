import Foundation
import UIKit
import FirebaseAuth
import FirebaseFirestore
import GoogleSignIn

/// Many-file exports from Files: a zip of PDFs (lib/downloadZip.ts), a subject link (lib/folderShare.ts)
/// and Google Drive backup (lib/googleDrive.ts).
enum FolderExports {
    private static func clean(_ s: String) -> String {
        let out = s.replacingOccurrences(of: #"[<>:"/\\|?*]+"#, with: "", options: .regularExpression).trimmingCharacters(in: .whitespaces)
        return out.isEmpty ? "untitled" : out
    }

    /// Exercise order, then title: how the web lists a subject's records for links and backups.
    static func byExercise(_ a: CloudDocument, _ b: CloudDocument) -> Bool {
        let c = a.exercise.localizedStandardCompare(b.exercise)
        if c != .orderedSame { return c == .orderedAscending }
        return a.title.localizedStandardCompare(b.title) == .orderedAscending
    }

    /// Renders each file to PDF like the editor's Save PDF and zips them, one folder per subject.
    static func zip(_ entries: [(doc: CloudDocument, subject: String?)], name: String, font: String,
                    progress: @escaping (Int, Int) -> Void) async throws -> URL {
        let root = FileManager.default.temporaryDirectory.appending(path: "zip-\(UUID().uuidString)")
        let dir = root.appending(path: clean(name))
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        var used = Set<String>()
        for (i, e) in entries.enumerated() {
            let pdf = try await PDFExporter.export(e.doc.data, font: font, title: e.doc.title)
            let sub = e.subject.map { clean($0) }
            let base = pdf.deletingPathExtension().lastPathComponent
            var rel = (sub.map { "\($0)/" } ?? "") + "\(base).pdf"
            var n = 2
            while used.contains(rel.lowercased()) { rel = (sub.map { "\($0)/" } ?? "") + "\(base)-\(n).pdf"; n += 1 }
            used.insert(rel.lowercased())
            let target = dir.appending(path: rel)
            try FileManager.default.createDirectory(at: target.deletingLastPathComponent(), withIntermediateDirectories: true)
            try? FileManager.default.removeItem(at: target)
            try FileManager.default.copyItem(at: pdf, to: target)
            progress(i + 1, entries.count)
        }
        // A coordinated read "for uploading" hands back the folder zipped by the system.
        var zipURL: URL?
        var coordError: NSError?
        var copyError: Error?
        NSFileCoordinator().coordinate(readingItemAt: dir, options: .forUploading, error: &coordError) { tmp in
            let out = root.appending(path: "\(clean(name)).zip")
            do { try FileManager.default.copyItem(at: tmp, to: out); zipURL = out } catch { copyError = error }
        }
        if let e = coordError ?? (copyError as NSError?) { throw e }
        guard let zipURL else { throw RepoError.message("Unable to create the zip.") }
        return zipURL
    }

    /// Publishes a snapshot of every record in the subject; the index doc is written last so a half-made link never opens.
    static func shareFolder(_ folder: Folder, documents: [CloudDocument], progress: @escaping (Int) -> Void) async throws -> URL {
        guard let user = Auth.auth().currentUser else { throw RepoError.message("Sign in to share a folder.") }
        if documents.isEmpty { throw RepoError.message("This folder is empty. Add a record first.") }
        let shares = Firestore.firestore().collection("shares")
        let index = shares.document()
        var items: [[String: Any]] = []
        var written: [DocumentReference] = []
        do {
            for d in documents.sorted(by: byExercise) {
                let ref = shares.document()
                try await ref.setData([
                    "userId": user.uid, "title": d.title, "data": d.data.json.any,
                    "folderShareId": index.documentID, "createdAt": FieldValue.serverTimestamp(),
                ])
                written.append(ref)
                items.append(["id": ref.documentID, "title": d.title, "exercise": d.exercise, "date": d.data["date"]])
                progress(items.count)
            }
            try await index.setData([
                "userId": user.uid, "title": folder.name, "kind": "folder",
                "data": [
                    "name": folder.name, "template": folder.template?.json.any ?? NSNull(),
                    "layoutMode": folder.layoutMode.rawValue, "items": items,
                ],
                "createdAt": FieldValue.serverTimestamp(),
            ])
        } catch {
            for ref in written { try? await ref.delete() }
            throw error
        }
        return Site.url.appending(path: "folder/\(index.documentID)")
    }

    struct SharedFolder {
        var name: String
        var template: SectionTemplate?
        var layoutMode: Folder.LayoutMode
        var items: [(id: String, title: String, exercise: String, date: String)]
    }

    static func loadFolderShare(id: String) async throws -> SharedFolder {
        let snap = try await Firestore.firestore().collection("shares").document(id).getDocument()
        guard snap.data()?["kind"] as? String == "folder", let data = snap.data()?["data"] as? [String: Any],
              let raw = data["items"] as? [[String: Any]] else {
            throw RepoError.message("This folder link is invalid or was removed.")
        }
        let json = JSONValue(any: data)
        return SharedFolder(
            name: (data["name"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "Shared folder",
            template: SectionTemplate(json: json["template"]),
            layoutMode: Folder.LayoutMode(rawValue: data["layoutMode"] as? String ?? "") ?? .default,
            items: raw.compactMap { i in
                guard let id = i["id"] as? String else { return nil }
                return (id, i["title"] as? String ?? "Untitled", i["exercise"] as? String ?? "", i["date"] as? String ?? "")
            }
        )
    }
}

/// Google Drive with the narrow drive.file scope: RecordLab sees only what it creates.
@MainActor
enum DriveBackup {
    static let scope = "https://www.googleapis.com/auth/drive.file"
    private static let api = "https://www.googleapis.com/drive/v3"
    private static let upload = "https://www.googleapis.com/upload/drive/v3/files"
    private static var token: (value: String, expires: Date)?

    static func linked(uid: String) -> Bool { UserDefaults.standard.bool(forKey: "recordlab.drive.\(uid)") }

    static func unlink(uid: String) {
        token = nil
        UserDefaults.standard.removeObject(forKey: "recordlab.drive.\(uid)")
    }

    private static var presenter: UIViewController? {
        var top = UIApplication.shared.connectedScenes.compactMap { ($0 as? UIWindowScene)?.keyWindow?.rootViewController }.first
        while let p = top?.presentedViewController { top = p }
        return top
    }

    /// Asks Google for Drive access (consent sheet the first time) and remembers the link.
    static func connect(uid: String, email: String?) async throws {
        guard let presenter else { throw RepoError.message("Unable to open Google sign-in.") }
        let user: GIDGoogleUser
        if let current = GIDSignIn.sharedInstance.currentUser, current.grantedScopes?.contains(scope) == true {
            user = try await current.refreshTokensIfNeeded()
        } else if let current = GIDSignIn.sharedInstance.currentUser {
            user = try await current.addScopes([scope], presenting: presenter).user
        } else {
            user = try await GIDSignIn.sharedInstance.signIn(withPresenting: presenter, hint: email, additionalScopes: [scope]).user
        }
        token = (user.accessToken.tokenString, user.accessToken.expirationDate ?? .now.addingTimeInterval(3000))
        UserDefaults.standard.set(true, forKey: "recordlab.drive.\(uid)")
    }

    private static func ensureToken(uid: String, email: String?) async throws -> String {
        if let token, token.expires > .now.addingTimeInterval(60) { return token.value }
        if let current = GIDSignIn.sharedInstance.currentUser, current.grantedScopes?.contains(scope) == true {
            let u = try await current.refreshTokensIfNeeded()
            token = (u.accessToken.tokenString, u.accessToken.expirationDate ?? .now.addingTimeInterval(3000))
            return u.accessToken.tokenString
        }
        try await connect(uid: uid, email: email)
        return token!.value
    }

    private static func request(_ url: String, method: String = "GET", body: Data? = nil, type: String? = nil, token: String) async throws -> [String: Any] {
        var req = URLRequest(url: URL(string: url)!)
        req.httpMethod = method
        req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        if let type { req.setValue(type, forHTTPHeaderField: "Content-Type") }
        req.httpBody = body
        let (data, res) = try await URLSession.shared.data(for: req)
        let json = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] ?? [:]
        let status = (res as? HTTPURLResponse)?.statusCode ?? 0
        if status == 401 { Self.token = nil; throw RepoError.message("Reconnect Google Drive to continue.") }
        if !(200..<300).contains(status) {
            let err = json["error"] as? [String: Any]
            let reason = ((err?["errors"] as? [[String: Any]])?.first?["reason"] as? String)
            if reason == "accessNotConfigured" { throw RepoError.message("Turn on the Google Drive API for this project, then retry.") }
            throw RepoError.message(err?["message"] as? String ?? "Google Drive error (\(status)).")
        }
        return json
    }

    private static func q(_ s: String) -> String { s.replacingOccurrences(of: "\\", with: "\\\\").replacingOccurrences(of: "'", with: "\\'") }
    private static func enc(_ s: String) -> String { s.addingPercentEncoding(withAllowedCharacters: .alphanumerics) ?? s }

    private static func folder(_ name: String, parent: String?, token: String) async throws -> String {
        let query = "name='\(q(name))' and mimeType='application/vnd.google-apps.folder' and trashed=false and '\(parent ?? "root")' in parents"
        let found = try await request("\(api)/files?fields=files(id)&pageSize=1&q=\(enc(query))", token: token)
        if let id = (found["files"] as? [[String: Any]])?.first?["id"] as? String { return id }
        var meta: [String: Any] = ["name": name, "mimeType": "application/vnd.google-apps.folder"]
        if let parent { meta["parents"] = [parent] }
        let made = try await request("\(api)/files?fields=id", method: "POST", body: try JSONSerialization.data(withJSONObject: meta), type: "application/json", token: token)
        guard let id = made["id"] as? String else { throw RepoError.message("Unable to create the Drive folder.") }
        return id
    }

    /// Puts a PDF in RecordLab/<subject>, replacing an earlier upload of the same name.
    private static func uploadPDF(_ file: URL, subject: String?, token: String) async throws {
        let root = try await folder("RecordLab", parent: nil, token: token)
        var parent = root
        if let subject { parent = try await folder(subject, parent: root, token: token) }
        let name = file.lastPathComponent
        let existing = try await request("\(api)/files?fields=files(id)&pageSize=1&q=\(enc("name='\(q(name))' and trashed=false and '\(parent)' in parents"))", token: token)
        let existingId = (existing["files"] as? [[String: Any]])?.first?["id"] as? String
        let meta: [String: Any] = existingId == nil ? ["name": name, "parents": [parent]] : ["name": name]
        let boundary = "rl-\(UUID().uuidString)"
        var body = Data()
        body.append("--\(boundary)\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n".data(using: .utf8)!)
        body.append(try JSONSerialization.data(withJSONObject: meta))
        body.append("\r\n--\(boundary)\r\nContent-Type: application/pdf\r\n\r\n".data(using: .utf8)!)
        body.append(try Data(contentsOf: file))
        body.append("\r\n--\(boundary)--\r\n".data(using: .utf8)!)
        _ = try await request("\(upload)\(existingId.map { "/\($0)" } ?? "")?uploadType=multipart&fields=id",
                              method: existingId == nil ? "POST" : "PATCH", body: body, type: "multipart/related; boundary=\(boundary)", token: token)
    }

    /// Renders each file to PDF and saves it in RecordLab/<subject> on Drive, in exercise order. Returns how many were saved.
    static func backUp(_ entries: [(doc: CloudDocument, subject: String?)], uid: String, email: String?, font: String,
                       progress: @escaping (Int, Int) -> Void) async throws -> Int {
        let token = try await ensureToken(uid: uid, email: email)
        var saved = 0
        for e in entries {
            let pdf = try await PDFExporter.export(e.doc.data, font: font, title: e.doc.title)
            try await uploadPDF(pdf, subject: e.subject, token: token)
            saved += 1
            progress(saved, entries.count)
        }
        return saved
    }

    static func folderURL(uid: String, email: String?) async throws -> URL {
        let token = try await ensureToken(uid: uid, email: email)
        let id = try await folder("RecordLab", parent: nil, token: token)
        return URL(string: "https://drive.google.com/drive/folders/\(id)")!
    }
}
