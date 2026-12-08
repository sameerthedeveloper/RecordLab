import Foundation
import UIKit
import FirebaseAuth
import FirebaseFirestore
import GoogleSignIn

/// Settings > Account on the web: display name, password, college, share links, reset and delete
/// (components/AccountSettings.tsx, lib/college.ts, lib/shareLink.ts, lib/accountReset.ts).
@MainActor
enum AccountService {
    private static var db: Firestore { Firestore.firestore() }
    private static var current: User {
        get throws {
            guard let u = Auth.auth().currentUser else { throw RepoError.message("Sign in first.") }
            return u
        }
    }

    static var usesPassword: Bool { Auth.auth().currentUser?.providerData.contains { $0.providerID == "password" } ?? false }
    static var providers: [String] {
        (Auth.auth().currentUser?.providerData ?? []).map { $0.providerID == "google.com" ? "Google" : $0.providerID == "password" ? "Email and password" : $0.providerID }
    }
    static var memberSince: Date? { Auth.auth().currentUser?.metadata.creationDate }

    // MARK: Name and password

    static func setDisplayName(_ raw: String) async throws {
        let name = String(raw.trimmingCharacters(in: .whitespaces).prefix(60))
        guard !name.isEmpty else { throw RepoError.message("Enter a name.") }
        let req = try current.createProfileChangeRequest()
        req.displayName = name
        try await req.commitChanges()
        try await current.reload()
    }

    static func changePassword(current old: String, new: String) async throws {
        let user = try current
        guard let email = user.email else { throw RepoError.message("This account has no email.") }
        guard new.count >= 6 else { throw RepoError.message("Use at least 6 characters.") }
        try await user.reauthenticate(with: EmailAuthProvider.credential(withEmail: email, password: old))
        try await user.updatePassword(to: new)
    }

    static func emailPasswordLink() async throws {
        guard let email = try current.email else { throw RepoError.message("This account has no email.") }
        try await Auth.auth().sendPasswordReset(withEmail: email)
    }

    // MARK: College

    struct College: Codable { var name: String; var domain: String; var source: String; var country: String? }

    private static let personal: Set<String> = [
        "gmail.com", "googlemail.com", "yahoo.com", "yahoo.in", "yahoo.co.in", "outlook.com", "hotmail.com", "live.com", "msn.com",
        "icloud.com", "me.com", "proton.me", "protonmail.com", "rediffmail.com", "aol.com", "zoho.com", "gmx.com", "mail.com",
    ]

    static func domain(_ email: String?) -> String? {
        guard let d = email?.split(separator: "@").last.map({ $0.trimmingCharacters(in: .whitespaces).lowercased() }), !d.isEmpty, email?.contains("@") == true else { return nil }
        return d
    }

    static func isPersonal(_ d: String) -> Bool { personal.contains(d) }
    static func isEducational(_ d: String) -> Bool {
        !isPersonal(d) && (d.range(of: #"(^|\.)(edu|ac)(\.|$)"#, options: .regularExpression) != nil || d.hasSuffix(".education"))
    }

    private static func candidates(_ d: String) -> [String] {
        let labels = d.split(separator: ".").map(String.init)
        return (0..<max(0, labels.count - 1)).map { labels[$0...].joined(separator: ".") }
    }

    private static let cacheKey = "recordlab.college"
    private static func cached(_ d: String) -> College? {
        guard let data = UserDefaults.standard.data(forKey: cacheKey),
              let all = try? JSONDecoder().decode([String: College].self, from: data) else { return nil }
        return all[d]
    }
    private static func cache(_ c: College) {
        var all = (UserDefaults.standard.data(forKey: cacheKey)).flatMap { try? JSONDecoder().decode([String: College].self, from: $0) } ?? [:]
        all[c.domain] = c
        if let data = try? JSONEncoder().encode(all) { UserDefaults.standard.set(data, forKey: cacheKey) }
    }

    /// Cache, then colleges other students entered (Firestore), then the open university-domains list.
    static func findCollege(email: String?) async -> College? {
        guard let d = domain(email), !isPersonal(d) else { return nil }
        if let c = cached(d) { return c }
        for cand in candidates(d) {
            if let name = try? await db.collection("colleges").document(cand).getDocument().data()?["name"] as? String, !name.isEmpty {
                let c = College(name: name, domain: d, source: "community"); cache(c); return c
            }
        }
        let list = URL(string: "https://cdn.jsdelivr.net/gh/Hipo/university-domains-list@master/world_universities_and_domains.json")!
        if let (data, _) = try? await URLSession.shared.data(from: list),
           let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] {
            for cand in candidates(d) {
                if let hit = arr.first(where: { ($0["domains"] as? [String])?.contains { $0.lowercased() == cand } == true }) {
                    let c = College(name: hit["name"] as? String ?? cand, domain: d, source: "list", country: hit["country"] as? String)
                    cache(c); return c
                }
            }
        }
        return nil
    }

    static func saveCollege(email: String, name raw: String) async throws -> College {
        let uid = try current.uid
        guard let d = domain(email), isEducational(d) else {
            throw RepoError.message("Only a college email (like name@college.edu or name@college.ac.in) can add a college.")
        }
        let name = raw.trimmingCharacters(in: .whitespaces).replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression)
        guard (3...120).contains(name.count) else { throw RepoError.message("Enter the full college name (3 to 120 characters).") }
        do {
            try await db.collection("colleges").document(d).setData(["name": name, "domain": d, "createdBy": uid, "createdAt": FieldValue.serverTimestamp()])
        } catch {
            if let existing = try? await db.collection("colleges").document(d).getDocument().data()?["name"] as? String, !existing.isEmpty {
                return College(name: existing, domain: d, source: "community")
            }
            throw error
        }
        let c = College(name: name, domain: d, source: "community")
        cache(c)
        return c
    }

    // MARK: Share links

    struct ShareLink: Identifiable { var id: String; var title: String; var url: URL; var isFolder: Bool; var createdAt: Date? }

    /// The user's own links, newest first. A folder link's per-record snapshots are managed through the folder link.
    static func shareLinks() async throws -> [ShareLink] {
        let uid = try current.uid
        let snap = try await db.collection("shares").whereField("userId", isEqualTo: uid).getDocuments()
        return snap.documents
            .filter { $0.data()["folderShareId"] == nil }
            .map { d in
                let folder = d.data()["kind"] as? String == "folder"
                let url = folder ? Site.url.appending(path: "folder/\(d.documentID)")
                    : Site.url.appending(path: "editor").appending(queryItems: [URLQueryItem(name: "share", value: d.documentID)])
                return ShareLink(id: d.documentID, title: d.data()["title"] as? String ?? "Untitled", url: url, isFolder: folder,
                                 createdAt: (d.data()["createdAt"] as? Timestamp)?.dateValue())
            }
            .sorted { ($0.createdAt ?? .distantFuture) > ($1.createdAt ?? .distantFuture) }
    }

    static func revoke(_ id: String) async throws {
        let uid = try current.uid
        let items = try await db.collection("shares").whereField("userId", isEqualTo: uid).whereField("folderShareId", isEqualTo: id).getDocuments()
        for d in items.documents { try await d.reference.delete() }
        try await db.collection("shares").document(id).delete()
    }

    // MARK: Reset and delete

    /// Layer one: prove it's the owner. Password accounts re-enter it; Google accounts pick Google again.
    static func verifyOwner(password: String) async throws {
        let user = try current
        if usesPassword, let email = user.email {
            guard !password.isEmpty else { throw RepoError.message("Enter your password.") }
            try await user.reauthenticate(with: EmailAuthProvider.credential(withEmail: email, password: password))
            return
        }
        var top = UIApplication.shared.connectedScenes.compactMap { ($0 as? UIWindowScene)?.keyWindow?.rootViewController }.first
        while let p = top?.presentedViewController { top = p }
        guard let top else { throw RepoError.message("Unable to open Google sign-in.") }
        let result = try await GIDSignIn.sharedInstance.signIn(withPresenting: top, hint: user.email, additionalScopes: nil)
        guard let idToken = result.user.idToken?.tokenString else { throw RepoError.message("Google did not confirm the account.") }
        try await user.reauthenticate(with: GoogleAuthProvider.credential(withIDToken: idToken, accessToken: result.user.accessToken.tokenString))
    }

    private static func refs(_ path: String, _ field: String, _ uid: String) async throws -> [DocumentReference] {
        try await db.collection(path).whereField(field, isEqualTo: uid).getDocuments().documents.map(\.reference)
    }

    private static func deleteAll(_ refs: [DocumentReference]) async throws {
        for chunk in stride(from: 0, to: refs.count, by: 400) {
            let batch = db.batch()
            refs[chunk..<min(refs.count, chunk + 400)].forEach { batch.deleteDocument($0) }
            try await batch.commit()
        }
    }

    /// Records, share links, hand-ins, subjects and saved settings.
    private static func wipe(_ uid: String) async throws {
        try await deleteAll(
            try await refs("documents", "userId", uid) + (try await refs("shares", "userId", uid))
                + (try await refs("submissions", "studentUid", uid)) + [db.collection("users").document(uid)]
        )
        for k in UserDefaults.standard.dictionaryRepresentation().keys where k.hasPrefix("recordlab") {
            UserDefaults.standard.removeObject(forKey: k)
        }
    }

    static func resetAccount() async throws { try await wipe(try current.uid) }

    static func deleteAccount() async throws {
        let user = try current
        try await wipe(user.uid)
        try await deleteAll(try await refs("classes", "facultyUid", user.uid) + [
            db.collection("facultyRequests").document(user.uid), db.collection("welcomes").document(user.uid),
            db.collection("profiles").document(user.uid),
        ])
        try await user.delete()
    }
}
