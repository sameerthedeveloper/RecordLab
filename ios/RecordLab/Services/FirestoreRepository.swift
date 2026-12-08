import Foundation
import FirebaseFirestore

/// Same collections and fields as lib/firestoreService.ts and lib/folderService.ts:
/// `documents/{id}` owned by `userId`, subjects in `users/{uid}.folders`, settings in `users/{uid}.settings`.
@MainActor
final class FirestoreRepository: Repository {
    private var db: Firestore { Firestore.firestore() }

    private static func json(_ any: Any?) -> JSONValue {
        switch any {
        case let t as Timestamp: return .number(t.dateValue().timeIntervalSince1970 * 1000)
        case let a as [Any]: return .array(a.map { json($0) })
        case let o as [String: Any]: return .object(o.mapValues { json($0) })
        default: return JSONValue(any: any)
        }
    }

    private static func document(_ snap: QueryDocumentSnapshot) -> CloudDocument {
        let d = snap.data()
        return CloudDocument(
            id: snap.documentID,
            title: d["title"] as? String ?? "Untitled",
            folderId: d["folderId"] as? String,
            data: RecordPayload(json: json(d["data"])),
            createdAt: (d["createdAt"] as? Timestamp)?.dateValue(),
            updatedAt: (d["updatedAt"] as? Timestamp)?.dateValue()
        )
    }

    func watchDocuments(uid: String, onChange: @escaping ([CloudDocument]) -> Void, onError: @escaping (Error) -> Void) -> () -> Void {
        let reg = db.collection("documents")
            .whereField("userId", isEqualTo: uid)
            .order(by: "createdAt", descending: true)
            .addSnapshotListener { snap, err in
                if let err { onError(err); return }
                onChange(snap?.documents.map(Self.document) ?? [])
            }
        return { reg.remove() }
    }

    func watchFolders(uid: String, onChange: @escaping ([Folder]) -> Void) -> () -> Void {
        let reg = db.collection("users").document(uid).addSnapshotListener { snap, _ in
            let raw = Self.json(snap?.data()?["folders"]).array ?? []
            onChange(raw.compactMap(Folder.init).sorted { $0.name.localizedStandardCompare($1.name) == .orderedAscending })
        }
        return { reg.remove() }
    }

    func save(uid: String, payload: RecordPayload, title: String, folderId: String?) async throws -> String {
        let ref = db.collection("documents").document()
        try await ref.setData([
            "userId": uid,
            "puterUserId": NSNull(),
            "puterUsername": NSNull(),
            "title": title.isBlank ? "Untitled" : title.trimmingCharacters(in: .whitespaces),
            "folderId": folderId as Any? ?? NSNull(),
            "data": payload.json.any,
            "createdAt": FieldValue.serverTimestamp(),
            "updatedAt": FieldValue.serverTimestamp(),
        ])
        return ref.documentID
    }

    func update(id: String, payload: RecordPayload, title: String, folderId: String?) async throws {
        try await db.collection("documents").document(id).updateData([
            "title": title.isBlank ? "Untitled" : title.trimmingCharacters(in: .whitespaces),
            "folderId": folderId as Any? ?? NSNull(),
            "data": payload.json.any,
            "updatedAt": FieldValue.serverTimestamp(),
        ])
    }

    func rename(id: String, title: String) async throws {
        try await db.collection("documents").document(id).updateData([
            "title": title.isBlank ? "Untitled" : title.trimmingCharacters(in: .whitespaces),
            "updatedAt": FieldValue.serverTimestamp(),
        ])
    }

    func move(id: String, folderId: String?) async throws {
        try await db.collection("documents").document(id).updateData(["folderId": folderId as Any? ?? NSNull()])
    }

    func delete(id: String) async throws {
        try await db.collection("documents").document(id).delete()
    }

    func createFolder(uid: String, name: String) async throws {
        let ref = db.collection("users").document(uid)
        _ = try await db.runTransaction { tx, errorPointer in
            do {
                let snap = try tx.getDocument(ref)
                let raw = Self.json(snap.data()?["folders"]).array ?? []
                let clean = try cleanSubjectName(name, existing: raw.compactMap(Folder.init))
                let folder = Folder(id: String(UUID().uuidString.lowercased().prefix(12)), name: clean)
                tx.setData(["folders": JSONValue.array(raw + [folder.raw]).any], forDocument: ref, merge: true)
            } catch {
                errorPointer?.pointee = error as NSError
            }
            return nil
        }
    }

    func mutateFolders(uid: String, change: @escaping ([JSONValue]) throws -> [JSONValue]) async throws {
        let ref = db.collection("users").document(uid)
        _ = try await db.runTransaction { tx, errorPointer in
            do {
                let snap = try tx.getDocument(ref)
                let next = try change(Self.json(snap.data()?["folders"]).array ?? [])
                tx.setData(["folders": JSONValue.array(next).any], forDocument: ref, merge: true)
            } catch {
                errorPointer?.pointee = error as NSError
            }
            return nil
        }
    }

    func loadSettings(uid: String) async throws -> AppSettings? {
        let snap = try await db.collection("users").document(uid).getDocument()
        let s = Self.json(snap.data()?["settings"])
        guard case .object = s else { return nil }
        return AppSettings(json: s)
    }

    func saveSettings(uid: String, settings: AppSettings) async throws {
        try await db.collection("users").document(uid).setData(
            ["settings": settings.json.any, "settingsUpdatedAt": FieldValue.serverTimestamp()],
            merge: true
        )
    }
}
