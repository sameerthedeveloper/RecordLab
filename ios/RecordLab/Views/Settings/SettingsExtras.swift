import SwiftUI

// MARK: - Settings as a record

extension AppSettings {
    /// The saved defaults shown as a record, so the editor's sheet panels (format, heading, border, watermark)
    /// edit Settings directly. Writing back copies only the parts that changed.
    var sheetPayload: RecordPayload {
        get {
            var p = RecordPayload.blank(rrn: rrn)
            if recordFormat != "standard" { p.applyFormat(recordFormat) }
            if let h = json["headerLayout"], case .object = h { p.headerLayout = h }
            if let b = json["pageBorder"], case .object = b { p.record["pageBorder"] = b }
            if case .object(let w)? = json["watermark"] {
                var merged = p.json["watermark"]?.object ?? [:]
                for (k, v) in w { merged[k] = v }
                p.json["watermark"] = .object(merged)
            }
            return p
        }
        set {
            let old = sheetPayload
            if newValue["format"] != old["format"] { recordFormat = newValue["format"].isEmpty ? "standard" : newValue["format"] }
            if newValue.headerLayout != old.headerLayout { json["headerLayout"] = newValue.headerLayout }
            if newValue.record["pageBorder"] != old.record["pageBorder"] { json["pageBorder"] = newValue.record["pageBorder"] ?? .null }
            if newValue.json["watermark"] != old.json["watermark"] { json["watermark"] = newValue.json["watermark"] ?? .null }
        }
    }
}

// MARK: - AI assistant

struct AISettingsPage: View {
    @Binding var draft: AppSettings
    @State private var directOn = false

    private var options: [(id: String, name: String, note: String, icon: String)] {
        var o: [(String, String, String, String)] = [
            ("prompt", "Copy prompt", "Copy a ready prompt into any AI chat, then paste its answer back.", "doc.on.clipboard"),
            ("import", "Paste & import", "Open straight on the box for an answer you already have.", "square.and.arrow.down"),
        ]
        if directOn { o.append(("direct", "Direct", "Write the record here with the built-in model.", "sparkles")) }
        return o
    }

    var body: some View {
        Block("Opens on", hint: "The tab the AI assistant starts on when you open it in the editor.") {
            VStack(spacing: 8) {
                ForEach(options, id: \.id) { o in
                    let on = draft.aiStart == o.id
                    Button { draft.aiStart = o.id } label: {
                        HStack(alignment: .top, spacing: 12) {
                            Image(systemName: o.icon).font(.system(size: 18)).foregroundStyle(on ? Palette.accent : Palette.inkSoft).frame(width: 24)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(o.name).font(Typeface.text(14, weight: .semibold)).foregroundStyle(Palette.ink)
                                Text(o.note).font(Typeface.text(12)).foregroundStyle(Palette.inkSoft).fixedSize(horizontal: false, vertical: true)
                            }
                            Spacer(minLength: 0)
                            Image(systemName: on ? "checkmark.circle.fill" : "circle").foregroundStyle(on ? Palette.accent : Palette.line)
                        }
                        .padding(12)
                        .multilineTextAlignment(.leading)
                        .background(on ? Palette.accentSoft.opacity(0.4) : .white, in: .rect(cornerRadius: 14, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(on ? Palette.accent : Palette.line, lineWidth: on ? 1.5 : 1))
                    }
                    .buttonStyle(.pressable)
                    .accessibilityAddTraits(on ? .isSelected : [])
                }
            }
        }
        .task { directOn = await AIService.directEnabled() }
    }
}

// MARK: - Subjects

struct SubjectsSettingsPage: View {
    @Environment(AppModel.self) private var model
    @State private var editing: Folder?
    @State private var applying = false

    private var mismatched: [(Folder, String)] {
        (model.folders ?? []).compactMap { f in
            guard f.layoutMode == .default, let s = SectionPreset.suggested(subject: f.name), s != "programming" else { return nil }
            return (f, s)
        }
    }

    var body: some View {
        Block("Record layout per subject", hint: "New records in a subject use its layout. Subjects that follow your default use Record sections.") {
            if let folders = model.folders, !folders.isEmpty {
                VStack(spacing: 0) {
                    ForEach(Array(folders.enumerated()), id: \.element.id) { i, f in
                        if i > 0 { DashedRule() }
                        Button { editing = f } label: {
                            HStack(spacing: 12) {
                                Image(systemName: "folder.fill").foregroundStyle(Palette.accent)
                                VStack(alignment: .leading, spacing: 1) {
                                    Text(f.name).font(Typeface.text(14, weight: .semibold)).foregroundStyle(Palette.ink).lineLimit(1)
                                    Text(f.layoutLabel).font(Typeface.text(12)).foregroundStyle(Palette.inkSoft)
                                }
                                Spacer()
                                Image(systemName: "chevron.right").font(.system(size: 12, weight: .bold)).foregroundStyle(Palette.inkSoft.opacity(0.4))
                            }
                            .padding(.vertical, 10)
                            .contentShape(.rect)
                        }
                        .buttonStyle(.plain)
                    }
                }
                if !mismatched.isEmpty {
                    Button {
                        applying = true
                        Task {
                            for (f, id) in mismatched {
                                if let t = SectionPreset.all.first(where: { $0.id == id })?.build?() {
                                    _ = await model.setFolderLayout(f, mode: .custom, template: t)
                                }
                            }
                            applying = false
                            model.show("Matched layouts to \(mismatched.count == 1 ? "1 subject" : "\(mismatched.count) subjects").")
                        }
                    } label: {
                        Label(applying ? "Matching…" : "Match layouts to subject names (\(mismatched.count))", systemImage: "wand.and.stars")
                            .font(Typeface.text(13, weight: .semibold)).frame(maxWidth: .infinity, minHeight: 40)
                    }
                    .buttonStyle(.primary)
                    .disabled(applying)
                }
            } else {
                Text("No subjects yet. Make one in Files to give it its own layout.")
                    .font(Typeface.text(13)).foregroundStyle(Palette.inkSoft)
            }
        }
        .sheet(item: $editing) { SubjectLayoutSheet(folder: $0).environment(model) }
    }
}

// MARK: - Account

struct AccountSettingsPage: View {
    @Environment(AppModel.self) private var model
    @Binding var draft: AppSettings
    @State private var signingIn = false

    var body: some View {
        if let u = model.user {
            Block("Signed in as") {
                HStack(spacing: 12) {
                    Avatar(user: u, size: 40)
                    VStack(alignment: .leading) {
                        Text(u.displayName ?? "Your account").font(Typeface.text(15, weight: .semibold)).foregroundStyle(Palette.ink)
                        if let e = u.email { Text(e).font(Typeface.text(12)).foregroundStyle(Palette.inkSoft) }
                    }
                    Spacer()
                    Button("Sign out", role: .destructive) { model.signOut() }.font(Typeface.text(13, weight: .semibold))
                }
            }
            if model.cloud && !u.isDemo {
                Divider()
                NameBlock(current: u.displayName ?? "")
            }
        } else {
            Block("Account") {
                Button { signingIn = true } label: {
                    Label("Sign in", systemImage: "person.crop.circle").font(Typeface.text(14, weight: .semibold)).padding(.horizontal, 18).frame(minHeight: 44)
                }
                .buttonStyle(.primary)
            }
            .sheet(isPresented: $signingIn) { SignInView() }
        }
        Divider()
        Block("Department", hint: "Used to word the AI prompt for your field. Type any department.") {
            InputField(placeholder: "e.g. Mechanical Engineering", text: Binding(get: { draft.department }, set: { draft.department = $0 }))
        }
        Divider()
        Block("Register number", hint: "Fills in on every new record and prints as the faint watermark. You can still change it on a single record in Record details.") {
            InputField(placeholder: "Enter your register number", text: Binding(get: { draft.rrn }, set: { draft.rrn = $0 }), keyboard: .numberPad)
        }
        if let u = model.user, model.cloud, !u.isDemo {
            Divider()
            CollegeBlock(email: u.email)
            Divider()
            PasswordBlock()
            Divider()
            ShareLinksBlock()
            Divider()
            DangerBlock()
        }
    }
}

private struct NameBlock: View {
    @Environment(AppModel.self) private var model
    let current: String
    @State private var name = ""
    @State private var busy = false

    var body: some View {
        Block("Your name", hint: "Shown on your account and in the greeting.") {
            HStack(spacing: 8) {
                InputField(placeholder: "Your name", text: $name)
                Button(busy ? "Saving…" : "Save") {
                    busy = true
                    Task {
                        do { try await AccountService.setDisplayName(name); model.refreshProfile(); model.show("Name saved.") }
                        catch { model.show(error.localizedDescription) }
                        busy = false
                    }
                }
                .font(Typeface.text(14, weight: .semibold))
                .padding(.horizontal, 14).frame(minHeight: 44)
                .buttonStyle(.primary)
                .disabled(busy || name.trimmingCharacters(in: .whitespaces).isEmpty || name == current)
            }
        }
        .onAppear { name = current }
    }
}

private struct CollegeBlock: View {
    @Environment(AppModel.self) private var model
    let email: String?
    @State private var college: AccountService.College?
    @State private var loaded = false
    @State private var entry = ""
    @State private var busy = false

    private var domain: String? { AccountService.domain(email) }

    var body: some View {
        Block("College", hint: hint) {
            if let college {
                HStack(spacing: 10) {
                    Image(systemName: "building.columns.fill").foregroundStyle(Palette.accent)
                    VStack(alignment: .leading, spacing: 1) {
                        Text(college.name).font(Typeface.text(14, weight: .semibold)).foregroundStyle(Palette.ink)
                        Text([college.domain, college.country].compactMap { $0 }.joined(separator: ", ")).font(Typeface.text(12)).foregroundStyle(Palette.inkSoft)
                    }
                }
            } else if !loaded {
                ProgressView().frame(maxWidth: .infinity, alignment: .leading)
            } else if let d = domain, AccountService.isEducational(d) {
                HStack(spacing: 8) {
                    InputField(placeholder: "Full college name", text: $entry)
                    Button(busy ? "Adding…" : "Add") {
                        busy = true
                        Task {
                            do { college = try await AccountService.saveCollege(email: email ?? "", name: entry); model.show("College added.") }
                            catch { model.show(error.localizedDescription) }
                            busy = false
                        }
                    }
                    .font(Typeface.text(14, weight: .semibold)).padding(.horizontal, 14).frame(minHeight: 44)
                    .buttonStyle(.primary).disabled(busy || entry.count < 3)
                }
            } else {
                Text("Not linked").font(Typeface.text(14)).foregroundStyle(Palette.inkSoft)
            }
        }
        .task {
            college = await AccountService.findCollege(email: email)
            loaded = true
        }
    }

    private var hint: String {
        guard let d = domain else { return "Sign in with your college email to link your college." }
        if AccountService.isPersonal(d) { return "A personal email (\(d)) isn't linked to a college. Sign in with your college email to link one." }
        if college == nil && loaded && AccountService.isEducational(d) { return "We don't know \(d) yet. Add your college so classmates find it too." }
        return "Found from your email domain."
    }
}

private struct PasswordBlock: View {
    @Environment(AppModel.self) private var model
    @State private var old = ""
    @State private var new = ""
    @State private var busy = false
    @State private var open = false

    var body: some View {
        Block("Password", hint: AccountService.usesPassword ? nil : "You sign in with \(AccountService.providers.joined(separator: ", ")). Email yourself a link to also add a password.") {
            if AccountService.usesPassword {
                if open {
                    VStack(spacing: 8) {
                        SecureField("Current password", text: $old).textContentType(.password).font(Typeface.text(16)).fieldBackground(focused: false)
                        SecureField("New password (6+ characters)", text: $new).textContentType(.newPassword).font(Typeface.text(16)).fieldBackground(focused: false)
                        HStack {
                            Button("Cancel") { open = false; old = ""; new = "" }.font(Typeface.text(14, weight: .semibold)).foregroundStyle(Palette.inkSoft)
                            Spacer()
                            Button(busy ? "Changing…" : "Change password") {
                                busy = true
                                Task {
                                    do { try await AccountService.changePassword(current: old, new: new); model.show("Password changed."); open = false; old = ""; new = "" }
                                    catch { model.show(error.localizedDescription) }
                                    busy = false
                                }
                            }
                            .font(Typeface.text(14, weight: .semibold)).padding(.horizontal, 14).frame(minHeight: 40)
                            .buttonStyle(.primary).disabled(busy || old.isEmpty || new.count < 6)
                        }
                    }
                } else {
                    HStack {
                        Button("Change password") { open = true }.font(Typeface.text(14, weight: .semibold))
                        Spacer()
                        Button("Email a reset link") { sendLink() }.font(Typeface.text(13)).foregroundStyle(Palette.inkSoft)
                    }
                }
            } else {
                Button("Email me a password link") { sendLink() }.font(Typeface.text(14, weight: .semibold))
            }
        }
    }

    private func sendLink() {
        Task {
            do { try await AccountService.emailPasswordLink(); model.show("Link sent. Check your email.") }
            catch { model.show(error.localizedDescription) }
        }
    }
}

private struct ShareLinksBlock: View {
    @Environment(AppModel.self) private var model
    @State private var links: [AccountService.ShareLink]?
    @State private var revoking: AccountService.ShareLink?

    var body: some View {
        Block("Share links", hint: "Anyone with a link can view that record or subject. Revoke a link to turn it off.") {
            if let links {
                if links.isEmpty {
                    Text("You haven't shared anything yet.").font(Typeface.text(13)).foregroundStyle(Palette.inkSoft)
                } else {
                    VStack(spacing: 0) {
                        ForEach(Array(links.enumerated()), id: \.element.id) { i, l in
                            if i > 0 { DashedRule() }
                            HStack(spacing: 10) {
                                Image(systemName: l.isFolder ? "folder" : "doc.text").foregroundStyle(Palette.accent).frame(width: 20)
                                VStack(alignment: .leading, spacing: 1) {
                                    Text(l.title).font(Typeface.text(13.5, weight: .semibold)).foregroundStyle(Palette.ink).lineLimit(1)
                                    if let d = l.createdAt { Text(d, format: .dateTime.day().month().year()).font(Typeface.text(11.5)).foregroundStyle(Palette.inkSoft) }
                                }
                                Spacer()
                                Button { UIPasteboard.general.url = l.url; model.show("Link copied.") } label: { Image(systemName: "link") }
                                    .accessibilityLabel("Copy link")
                                    .frame(width: 36, height: 36)
                                Button(role: .destructive) { revoking = l } label: { Image(systemName: "trash") }
                                    .accessibilityLabel("Revoke link")
                                    .frame(width: 36, height: 36)
                            }
                            .font(.system(size: 15))
                            .padding(.vertical, 6)
                        }
                    }
                }
            } else {
                ProgressView().frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .task { await load() }
        .confirmationDialog("Revoke this link?", isPresented: Binding(get: { revoking != nil }, set: { if !$0 { revoking = nil } }), titleVisibility: .visible, presenting: revoking) { l in
            Button("Revoke link", role: .destructive) {
                Task {
                    do { try await AccountService.revoke(l.id); model.show("Link revoked."); await load() }
                    catch { model.show(error.localizedDescription) }
                }
            }
        } message: { l in Text("\(l.title) stops opening for anyone who has the link.") }
    }

    private func load() async { links = (try? await AccountService.shareLinks()) ?? [] }
}

private struct DangerBlock: View {
    @Environment(AppModel.self) private var model
    enum Action: String, Identifiable { case reset, delete; var id: String { rawValue } }
    @State private var action: Action?

    var body: some View {
        Block("Danger zone", hint: "Reset clears your records, subjects, share links and settings but keeps the account. Delete removes the account too. Neither can be undone.") {
            HStack(spacing: 8) {
                Button { action = .reset } label: { Text("Reset account").frame(maxWidth: .infinity, minHeight: 42) }
                    .foregroundStyle(Color.red)
                    .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(Color.red.opacity(0.4)))
                Button { action = .delete } label: { Text("Delete account").frame(maxWidth: .infinity, minHeight: 42) }
                    .foregroundStyle(.white)
                    .background(Color.red, in: .rect(cornerRadius: 12))
            }
            .font(Typeface.text(14, weight: .semibold))
        }
        .sheet(item: $action) { DangerSheet(action: $0).environment(model).presentationDetents([.medium]) }
    }
}

private struct DangerSheet: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let action: DangerBlock.Action
    @State private var typed = ""
    @State private var password = ""
    @State private var busy = false
    @State private var error: String?

    private var word: String { action == .reset ? "RESET" : "DELETE" }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(action == .reset ? "Reset your account?" : "Delete your account?").font(Typeface.display(24)).foregroundStyle(Palette.ink)
            Text(action == .reset
                 ? "Every record, subject, share link and saved setting is removed. You stay signed in with an empty account."
                 : "Your account and everything in it is removed for good. You'll be signed out.")
                .font(Typeface.text(14)).foregroundStyle(Palette.inkSoft)
            InputField(placeholder: "Type \(word) to confirm", text: $typed)
                .textInputAutocapitalization(.characters)
            if AccountService.usesPassword {
                SecureField("Your password", text: $password).textContentType(.password).font(Typeface.text(16)).fieldBackground(focused: false)
            } else {
                Text("You'll pick your Google account again to confirm it's you.").font(Typeface.text(12)).foregroundStyle(Palette.inkSoft)
            }
            if let error { Text(error).font(Typeface.text(13)).foregroundStyle(.red) }
            Spacer(minLength: 0)
            Button {
                busy = true; error = nil
                Task {
                    do {
                        try await AccountService.verifyOwner(password: password)
                        if action == .reset {
                            try await AccountService.resetAccount()
                            model.show("Account reset.")
                        } else {
                            try await AccountService.deleteAccount()
                            model.signOut()
                            model.show("Account deleted.")
                        }
                        dismiss()
                    } catch { self.error = error.localizedDescription }
                    busy = false
                }
            } label: {
                Text(busy ? "Working…" : action == .reset ? "Reset account" : "Delete account")
                    .font(Typeface.text(15, weight: .semibold)).foregroundStyle(.white)
                    .frame(maxWidth: .infinity, minHeight: 48)
                    .background(Color.red.opacity(typed == word ? 1 : 0.35), in: .rect(cornerRadius: 14))
            }
            .disabled(busy || typed != word)
        }
        .padding(22)
    }
}
