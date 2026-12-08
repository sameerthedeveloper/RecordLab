import SwiftUI
import FirebaseCore
import FirebaseAuth
import GoogleSignIn

/// The app's single source of truth: who is signed in, their records, subjects and settings.
@MainActor
@Observable
final class AppModel {
    /// True when a GoogleService-Info.plist is bundled; otherwise the app runs on the demo store.
    let cloud: Bool
    private let repo: Repository

    var user: AppUser?
    var authResolved = false
    var documents: [CloudDocument]?
    var folders: [Folder]?
    var settings = AppSettings()
    var toast: String?

    @ObservationIgnored private var stopDocs: (() -> Void)?
    @ObservationIgnored private var stopFolders: (() -> Void)?
    @ObservationIgnored private var authHandle: AuthStateDidChangeListenerHandle?
    @ObservationIgnored private var toastTask: Task<Void, Never>?

    init() {
        cloud = Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil
        if cloud {
            FirebaseApp.configure()
            repo = FirestoreRepository()
        } else {
            repo = LocalRepository()
        }
        if let data = UserDefaults.standard.data(forKey: "recordlab-settings-v1"),
           let json = try? JSONDecoder().decode(JSONValue.self, from: data) {
            settings = AppSettings(json: json)
        }
        startAuth()
    }

    // MARK: Auth

    private func startAuth() {
        guard cloud else {
            if UserDefaults.standard.bool(forKey: "demo-signed-in") { attach(Self.demoUser) }
            authResolved = true
            return
        }
        authHandle = Auth.auth().addStateDidChangeListener { [weak self] _, u in
            guard let self else { return }
            if let u {
                self.attach(AppUser(uid: u.uid, displayName: u.displayName, email: u.email, photoURL: u.photoURL))
            } else {
                self.detach()
            }
            self.authResolved = true
        }
    }

    /// After a profile change (display name) without a full re-attach.
    func refreshProfile() {
        guard cloud, let u = Auth.auth().currentUser, user?.uid == u.uid else { return }
        user?.displayName = u.displayName
    }

    private static let demoUser = AppUser(uid: "demo", displayName: "Demo Student", email: "Demo records on this phone", isDemo: true)

    private func attach(_ u: AppUser) {
        guard u != user else { return }
        user = u
        stopDocs?(); stopFolders?()
        documents = nil
        stopDocs = repo.watchDocuments(uid: u.uid, onChange: { [weak self] in self?.documents = $0 }, onError: { [weak self] _ in
            self?.documents = []
            self?.show("Unable to load your records. Check your connection.")
        })
        stopFolders = repo.watchFolders(uid: u.uid) { [weak self] in self?.folders = $0 }
        Task {
            if let cloudSettings = try? await repo.loadSettings(uid: u.uid) { applySettings(cloudSettings) }
        }
    }

    private func detach() {
        stopDocs?(); stopFolders?()
        user = nil
        documents = nil
        folders = nil
    }

    func signInWithGoogle() async throws {
        guard cloud else { return signInDemo() }
        guard let clientID = FirebaseApp.app()?.options.clientID,
              let root = UIApplication.shared.connectedScenes.compactMap({ ($0 as? UIWindowScene)?.keyWindow?.rootViewController }).first
        else { throw RepoError.message("Google sign-in isn't set up in this build.") }
        GIDSignIn.sharedInstance.configuration = GIDConfiguration(clientID: clientID)
        var top = root
        while let presented = top.presentedViewController { top = presented }
        let result = try await GIDSignIn.sharedInstance.signIn(withPresenting: top)
        guard let idToken = result.user.idToken?.tokenString else { throw RepoError.message("Google didn't return a sign-in token.") }
        let credential = GoogleAuthProvider.credential(withIDToken: idToken, accessToken: result.user.accessToken.tokenString)
        try await Auth.auth().signIn(with: credential)
    }

    func signIn(email: String, password: String) async throws {
        guard cloud else { return signInDemo() }
        try await Auth.auth().signIn(withEmail: email.trimmingCharacters(in: .whitespaces), password: password)
    }

    func createAccount(name: String, email: String, password: String) async throws {
        guard cloud else { return signInDemo() }
        let result = try await Auth.auth().createUser(withEmail: email.trimmingCharacters(in: .whitespaces), password: password)
        if !name.isBlank {
            let change = result.user.createProfileChangeRequest()
            change.displayName = name.trimmingCharacters(in: .whitespaces)
            try await change.commitChanges()
            attach(AppUser(uid: result.user.uid, displayName: change.displayName, email: result.user.email))
        }
    }

    func resetPassword(email: String) async throws {
        guard cloud else { return }
        try await Auth.auth().sendPasswordReset(withEmail: email.trimmingCharacters(in: .whitespaces))
    }

    func signInDemo() {
        UserDefaults.standard.set(true, forKey: "demo-signed-in")
        attach(Self.demoUser)
    }

    func signOut() {
        if cloud {
            GIDSignIn.sharedInstance.signOut()
            try? Auth.auth().signOut()
        } else {
            UserDefaults.standard.set(false, forKey: "demo-signed-in")
            detach()
        }
        show("Signed out.")
    }

    // MARK: Records

    /// handleNewRecord: the defaults from Settings (heading, border, format, watermark), then the subject's layout.
    func newRecord(in folderId: String? = nil) -> RecordPayload {
        var p = RecordPayload.blank(rrn: settings.rrn)
        let s = settings.json
        if let h = s["headerLayout"], case .object = h { p.headerLayout = h }
        if let b = s["pageBorder"], case .object = b { p.record["pageBorder"] = b }
        if settings.recordFormat != "standard" { p.applyFormat(settings.recordFormat) }
        if case .object(let w)? = s["watermark"] {
            var merged = p.json["watermark"]?.object ?? [:]
            for (k, v) in w { merged[k] = v }
            p.json["watermark"] = .object(merged)
        }
        let folder = folderId.flatMap { id in folders?.first { $0.id == id } }
        p.applyTemplate(folder.map { $0.effectiveLayout(default: settings.defaultLayout) } ?? settings.defaultLayout)
        return p
    }

    // MARK: Subjects

    func renameFolder(_ folder: Folder, to name: String) async -> Bool {
        guard let user else { return false }
        do {
            try await repo.mutateFolders(uid: user.uid) { raw in
                let clean = try cleanSubjectName(name, existing: raw.compactMap(Folder.init).filter { $0.id != folder.id })
                return raw.map { f in
                    guard f["id"]?.string == folder.id else { return f }
                    var n = f; n["name"] = .string(clean); return n
                }
            }
            show("Renamed to \(name.trimmingCharacters(in: .whitespaces)).")
            return true
        } catch {
            show(error.localizedDescription)
            return false
        }
    }

    /// Removes the subject; its files are kept and move back to All files.
    func deleteFolder(_ folder: Folder) async {
        guard let user else { return }
        await run("Deleted \(folder.name). Its files are in All files.") {
            for d in (self.documents ?? []) where d.folderId == folder.id {
                try await self.repo.move(id: d.id, folderId: nil)
            }
            try await self.repo.mutateFolders(uid: user.uid) { $0.filter { $0["id"]?.string != folder.id } }
        }
    }

    /// setFolderLayout: which layout new records in this subject start with.
    func setFolderLayout(_ folder: Folder, mode: Folder.LayoutMode, template: SectionTemplate?) async -> Bool {
        guard let user else { return false }
        let tpl = mode == .custom ? template : nil
        let finalMode: Folder.LayoutMode = mode == .custom && tpl == nil ? .default : mode
        do {
            try await repo.mutateFolders(uid: user.uid) { raw in
                raw.map { f in
                    guard f["id"]?.string == folder.id else { return f }
                    var n = f
                    n["template"] = tpl?.json ?? .null
                    n["layoutMode"] = .string(finalMode.rawValue)
                    return n
                }
            }
            show("Saved the layout for \"\(folder.name)\".")
            return true
        } catch {
            show("Couldn't save the layout. Check your connection.")
            return false
        }
    }

    /// Saves a record: creates it the first time, then updates the same file. Returns its id.
    @discardableResult
    func save(_ payload: RecordPayload, id: String?, folderId: String?) async throws -> String {
        guard let user else { throw RepoError.message("Sign in to save to the cloud.") }
        let title = payload["title"].isBlank ? "Untitled" : payload["title"]
        if let id {
            try await repo.update(id: id, payload: payload, title: title, folderId: folderId)
            return id
        }
        return try await repo.save(uid: user.uid, payload: payload, title: title, folderId: folderId)
    }

    func rename(_ doc: CloudDocument, to title: String) async {
        await run("Renamed.") { try await self.repo.rename(id: doc.id, title: title) }
    }

    func move(_ doc: CloudDocument, to folderId: String?) async {
        let name = folders?.first { $0.id == folderId }?.name
        await run(name.map { "Moved to \($0)." } ?? "Moved out of the subject.") { try await self.repo.move(id: doc.id, folderId: folderId) }
    }

    func delete(_ doc: CloudDocument) async {
        await run("Deleted \(doc.title).") { try await self.repo.delete(id: doc.id) }
    }

    func createFolder(_ name: String) async -> Bool {
        guard let user else { return false }
        do {
            try await repo.createFolder(uid: user.uid, name: name)
            show("Subject added.")
            return true
        } catch {
            show(error.localizedDescription)
            return false
        }
    }

    private func run(_ success: String, _ work: @escaping () async throws -> Void) async {
        do {
            try await work()
            show(success)
        } catch {
            show(error.localizedDescription)
        }
    }

    // MARK: Settings

    private func applySettings(_ s: AppSettings) {
        settings = s
        if let data = try? JSONEncoder().encode(s.json) { UserDefaults.standard.set(data, forKey: "recordlab-settings-v1") }
    }

    func saveSettings(_ s: AppSettings) {
        applySettings(s)
        guard let user else {
            return show("Settings saved on this device. Sign in to keep them with your account.")
        }
        Task {
            do {
                try await repo.saveSettings(uid: user.uid, settings: s)
                show("Settings saved.")
            } catch {
                show("Settings saved on this device, but couldn't sync to your account.")
            }
        }
    }

    // MARK: Toast

    func show(_ message: String) {
        toast = message
        toastTask?.cancel()
        toastTask = Task {
            try? await Task.sleep(for: .seconds(2.6))
            if !Task.isCancelled { toast = nil }
        }
    }
}
