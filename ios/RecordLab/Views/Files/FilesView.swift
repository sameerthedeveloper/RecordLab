import SwiftUI

/// "My files" (DashboardModal, embedded on phones): subjects, search, sort, grid or list, and per-file actions.
struct FilesView: View {
    @Environment(AppModel.self) private var model
    @Environment(Router.self) private var router

    enum Sort: String, CaseIterable { case modified = "Last edited", exercise = "Exercise no.", name = "Name" }
    enum Layout: String { case grid, list }

    @State private var query = ""
    @State private var sort: Sort = .modified
    @AppStorage("files-view") private var layout: Layout = .grid
    @State private var renaming: CloudDocument?
    @State private var renameText = ""
    @State private var moving: MoveRequest?
    @State private var deleting: CloudDocument?
    @State private var selecting = false
    @State private var checked: Set<String> = []
    @State private var deletingChecked = false
    @State private var renamingFolder: Folder?
    @State private var folderName = ""
    @State private var deletingFolder: Folder?
    @State private var layoutFolder: Folder?
    @State private var busy: String?
    @State private var newSubject = false
    @State private var subjectName = ""
    @State private var signingIn = false

    private var folder: Folder? { model.folders?.first { $0.id == router.filesFolder } }

    private var visible: [CloudDocument] {
        var docs = model.documents ?? []
        if let id = router.filesFolder { docs = docs.filter { $0.folderId == id } }
        let q = query.trimmingCharacters(in: .whitespaces).lowercased()
        if !q.isEmpty {
            docs = docs.filter {
                $0.title.lowercased().contains(q) || $0.exercise.lowercased().contains(q) || $0.data.thumbText.lowercased().contains(q)
            }
        }
        switch sort {
        case .modified: return docs.sorted { $0.touched > $1.touched }
        case .name: return docs.sorted { $0.title.localizedStandardCompare($1.title) == .orderedAscending }
        case .exercise:
            return docs.sorted {
                let a = $0.exercise, b = $1.exercise
                let ha = a.contains(where: \.isNumber), hb = b.contains(where: \.isNumber)
                if ha != hb { return ha }
                if !ha { return $0.title.localizedStandardCompare($1.title) == .orderedAscending }
                return a.localizedStandardCompare(b) == .orderedAscending
            }
        }
    }

    private var groups: [(label: String, docs: [CloudDocument])] {
        guard sort == .modified else { return [("", visible)] }
        var out: [(String, [CloudDocument])] = []
        for d in visible {
            let age = Date.now.timeIntervalSince(d.touched)
            let label = age < 86400 ? "Today" : age < 7 * 86400 ? "Earlier this week" : "Older"
            if let i = out.firstIndex(where: { $0.0 == label }) { out[i].1.append(d) } else { out.append((label, [d])) }
        }
        return out.map { (label: $0.0, docs: $0.1) }
    }

    var body: some View {
        NavigationStack {
            ZStack {
                AppCanvas()
                content
            }
            .navigationTitle(folder?.name ?? "My files")
            .navigationBarTitleDisplayMode(.large)
            .toolbar {
                if folder != nil {
                    ToolbarItem(placement: .topBarLeading) {
                        Button { withAnimation(.snappy) { router.filesFolder = nil } } label: {
                            Label("All files", systemImage: "chevron.left")
                        }
                    }
                }
                if !(model.documents ?? []).isEmpty {
                    ToolbarItem(placement: .topBarTrailing) {
                        Button(selecting ? "Done" : "Select") {
                            withAnimation(.snappy) { selecting.toggle(); checked = [] }
                        }
                        .fontWeight(selecting ? .semibold : .regular)
                    }
                }
                if let folder, !selecting {
                    ToolbarItem(placement: .topBarTrailing) {
                        Menu { folderActions(folder) } label: { Label("Subject actions", systemImage: "ellipsis") }
                    }
                }
                if !selecting {
                    ToolbarItem(placement: .topBarTrailing) {
                        Button { router.newRecord(model, folderId: router.filesFolder) } label: {
                            Label("New record", systemImage: "square.and.pencil")
                        }
                        .disabled(model.user == nil)
                    }
                }
            }
            .searchable(text: $query, prompt: "Search by title, exercise or aim")
            .safeAreaInset(edge: .bottom) { if selecting { selectionBar } }
            .overlay(alignment: .bottom) { if let busy { BusyPill(text: busy).padding(.bottom, selecting ? 90 : 24) } }
        }
        .sheet(item: $moving) { req in MoveSheet(documents: req.documents) { checked = []; selecting = false } }
        .sheet(item: $layoutFolder) { f in SubjectLayoutSheet(folder: f) }
        .alert("Rename subject", isPresented: Binding(get: { renamingFolder != nil }, set: { if !$0 { renamingFolder = nil } })) {
            TextField("Subject name", text: $folderName)
            Button("Cancel", role: .cancel) {}
            Button("Rename") { if let f = renamingFolder { Task { _ = await model.renameFolder(f, to: folderName) } } }
        }
        .confirmationDialog(
            "Delete \(deletingFolder?.name ?? "")?",
            isPresented: Binding(get: { deletingFolder != nil }, set: { if !$0 { deletingFolder = nil } }),
            titleVisibility: .visible
        ) {
            Button("Delete subject", role: .destructive) {
                if let f = deletingFolder {
                    if router.filesFolder == f.id { router.filesFolder = nil }
                    Task { await model.deleteFolder(f) }
                }
            }
        } message: {
            Text("The subject goes away. Its files are kept and move back to All files.")
        }
        .confirmationDialog(
            "Delete \(checked.count) \(checked.count == 1 ? "file" : "files")?",
            isPresented: $deletingChecked, titleVisibility: .visible
        ) {
            Button("Delete", role: .destructive) {
                let docs = checkedDocs
                Task {
                    for d in docs { await model.delete(d) }
                    checked = []; selecting = false
                }
            }
        } message: {
            Text("This removes them from your account on every device. It can't be undone.")
        }
        .sheet(isPresented: $signingIn) { SignInView() }
        .alert("Rename file", isPresented: Binding(get: { renaming != nil }, set: { if !$0 { renaming = nil } })) {
            TextField("File name", text: $renameText)
            Button("Cancel", role: .cancel) {}
            Button("Rename") { if let d = renaming { Task { await model.rename(d, to: renameText) } } }
        }
        .alert("New subject", isPresented: $newSubject) {
            TextField("Data Structures", text: $subjectName)
            Button("Cancel", role: .cancel) {}
            Button("Add subject") { Task { _ = await model.createFolder(subjectName) } }
        } message: {
            Text("Files you move here stay in All files too.")
        }
        .confirmationDialog(
            "Delete \(deleting?.title ?? "")?",
            isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } }),
            titleVisibility: .visible
        ) {
            Button("Delete file", role: .destructive) { if let d = deleting { Task { await model.delete(d) } } }
        } message: {
            Text("This removes the record from your account on every device. It can't be undone.")
        }
    }

    // MARK: Content

    @ViewBuilder private var content: some View {
        if model.user == nil {
            empty(icon: "icloud", title: "Sign in to see your files", body: "Records you save to the cloud live here, on every device you sign in from.") {
                Button { signingIn = true } label: {
                    Label("Sign in", systemImage: "person.crop.circle").font(Typeface.text(14, weight: .semibold)).padding(.horizontal, 18).frame(minHeight: 44)
                }
                .buttonStyle(.primary)
            }
        } else if model.documents == nil {
            ScrollView { grid(placeholders: true) }
        } else if model.documents?.isEmpty == true {
            empty(icon: "doc.text", title: "No files yet", body: "Write a record and choose Save to cloud. It shows up here.") {
                Button { router.newRecord(model) } label: {
                    Label("New record", systemImage: "plus").font(Typeface.text(14, weight: .semibold)).padding(.horizontal, 18).frame(minHeight: 44)
                }
                .buttonStyle(.primary)
            }
        } else {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    controls
                    if folder == nil && query.isEmpty { subjectGrid }
                    if visible.isEmpty {
                        empty(icon: "magnifyingglass",
                              title: !query.isEmpty ? "Nothing matches \u{201C}\(query)\u{201D}" : "No files in this subject yet",
                              body: !query.isEmpty ? "Check the spelling or try the exercise number." : "Use \u{22EF} on a file, then Move to subject.") { EmptyView() }
                            .frame(minHeight: 260)
                    }
                    ForEach(groups, id: \.label) { g in
                        VStack(alignment: .leading, spacing: 8) {
                            if !g.label.isEmpty {
                                Text(g.label).font(Typeface.text(12, weight: .semibold)).foregroundStyle(Palette.inkSoft.opacity(0.8)).padding(.horizontal, 4)
                            }
                            if layout == .grid { grid(g.docs) } else { list(g.docs) }
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 32)
            }
            .scrollDismissesKeyboard(.immediately)
        }
    }

    private var controls: some View {
        HStack(spacing: 8) {
            Menu {
                Picker("Sort by", selection: $sort) {
                    ForEach(Sort.allCases, id: \.self) { s in Text(s.rawValue).tag(s) }
                }
            } label: {
                HStack(spacing: 6) {
                    Image(systemName: sort == .modified ? "clock" : sort == .exercise ? "number" : "textformat")
                    Text(sort.rawValue)
                }
                .font(Typeface.text(12, weight: .semibold))
                .foregroundStyle(Palette.inkSoft)
                .frame(maxWidth: .infinity, minHeight: 36)
                .background(.white.opacity(0.7), in: .capsule)
                .overlay(Capsule().strokeBorder(Palette.line))
            }
            .accessibilityLabel("Sorted by \(sort.rawValue). Change sort order")

            HStack(spacing: 0) {
                ForEach([Layout.grid, .list], id: \.self) { v in
                    Button { withAnimation(.snappy) { layout = v } } label: {
                        Image(systemName: v == .grid ? "square.grid.2x2" : "list.bullet")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(layout == v ? Palette.accentInk : Palette.inkSoft)
                            .frame(width: 44, height: 36)
                            .background(layout == v ? Palette.accentSoft : .clear)
                    }
                    .accessibilityLabel(v == .grid ? "Grid view" : "List view")
                    .accessibilityAddTraits(layout == v ? .isSelected : [])
                }
            }
            .background(.white.opacity(0.7))
            .clipShape(.capsule)
            .overlay(Capsule().strokeBorder(Palette.line))
        }
    }

    // MARK: Subjects

    private var subjectGrid: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("Subjects").font(Typeface.text(12, weight: .semibold)).foregroundStyle(Palette.inkSoft.opacity(0.8))
                Spacer()
                Button { subjectName = ""; newSubject = true } label: {
                    Label("New subject", systemImage: "folder.badge.plus").font(Typeface.text(12, weight: .semibold))
                }
            }
            .padding(.horizontal, 4)
            LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
                ForEach(model.folders ?? []) { f in
                    let n = model.documents?.filter { $0.folderId == f.id }.count ?? 0
                    let label = f.layoutMode == .default ? "" : " · \(f.layoutMode == .custom ? "custom layout" : "programming lab")"
                    Button { withAnimation(.snappy) { router.filesFolder = f.id } } label: {
                        HStack(spacing: 10) {
                            Image(systemName: "folder.fill")
                                .font(.system(size: 22))
                                .foregroundStyle(Palette.accentSoft)
                                .overlay { Image(systemName: "folder").font(.system(size: 22)).foregroundStyle(Palette.accent) }
                            VStack(alignment: .leading, spacing: 1) {
                                Text(f.name).font(Typeface.text(13, weight: .semibold)).foregroundStyle(Palette.ink).lineLimit(1)
                                Text("\(n) \(n == 1 ? "file" : "files")\(label)").lineLimit(1).font(Typeface.text(11)).foregroundStyle(Palette.inkSoft.opacity(0.7))
                            }
                            Spacer(minLength: 0)
                        }
                        .padding(.horizontal, 14)
                        .frame(minHeight: 56)
                        .background(Palette.paper, in: .rect(cornerRadius: 16, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(Palette.line))
                    }
                    .buttonStyle(.pressable)
                    .contextMenu { folderActions(f) }
                }
            }
        }
    }

    /// The subject menu: rename, layout, link, zip, Drive, delete.
    @ViewBuilder private func folderActions(_ f: Folder) -> some View {
        let docs = (model.documents ?? []).filter { $0.folderId == f.id }.sorted(by: FolderExports.byExercise)
        Button { folderName = f.name; renamingFolder = f } label: { Label("Rename", systemImage: "pencil") }
        Button { layoutFolder = f } label: { Label("Record layout", systemImage: "list.bullet.rectangle") }
        if model.cloud {
            Button { Task { await shareFolder(f, docs) } } label: { Label("Share link", systemImage: "link") }
        }
        Button { Task { await zip(docs, name: f.name) } } label: { Label("Download all as ZIP", systemImage: "archivebox") }
            .disabled(docs.isEmpty)
        if model.cloud {
            Button { Task { await drive(docs) } } label: { Label("Save to Google Drive", systemImage: "externaldrive.badge.icloud") }
                .disabled(docs.isEmpty)
        }
        Divider()
        Button(role: .destructive) { deletingFolder = f } label: { Label("Delete subject", systemImage: "trash") }
    }

    // MARK: Selection

    private var checkedDocs: [CloudDocument] { (model.documents ?? []).filter { checked.contains($0.id) }.sorted(by: FolderExports.byExercise) }

    private func toggle(_ id: String) {
        if checked.contains(id) { checked.remove(id) } else { checked.insert(id) }
    }

    private var selectionBar: some View {
        let ids = visible.map(\.id)
        let all = !ids.isEmpty && ids.allSatisfy(checked.contains)
        let none = checked.isEmpty
        return HStack(spacing: 6) {
            Button(all ? "Clear" : "All") { if all { checked.subtract(ids) } else { checked.formUnion(ids) } }
                .font(Typeface.text(14, weight: .semibold))
                .frame(minWidth: 48, minHeight: 44)
            Text(none ? "Select files" : "\(checked.count) selected")
                .font(Typeface.text(13)).foregroundStyle(Palette.inkSoft).frame(maxWidth: .infinity)
            barButton("archivebox", "Download ZIP") { Task { await zip(checkedDocs, name: zipName(checkedDocs)) } }
            if model.cloud { barButton("externaldrive.badge.icloud", "Save to Google Drive") { Task { await drive(checkedDocs) } } }
            barButton("folder", "Move to subject") { moving = MoveRequest(documents: checkedDocs) }
            barButton("trash", "Delete", tint: Palette.danger) { deletingChecked = true }
        }
        .disabled(busy != nil)
        .padding(.horizontal, 10)
        .padding(.vertical, 6)
        .glassEffect(.regular, in: .capsule)
        .padding(.horizontal, 12)
        .padding(.bottom, 8)
    }

    private func barButton(_ icon: String, _ label: String, tint: Color = Palette.ink, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon).font(.system(size: 17, weight: .medium)).foregroundStyle(checked.isEmpty ? Palette.inkSoft.opacity(0.35) : tint)
                .frame(width: 44, height: 44).contentShape(.rect)
        }
        .disabled(checked.isEmpty)
        .accessibilityLabel(label)
    }

    private func subject(of d: CloudDocument) -> String? { model.folders?.first { $0.id == d.folderId }?.name }

    private func zipName(_ docs: [CloudDocument]) -> String {
        let subjects = Set(docs.map { subject(of: $0) ?? "" })
        return subjects.count == 1 && !(subjects.first ?? "").isEmpty ? subjects.first! : "record-lab-files"
    }

    private func zip(_ docs: [CloudDocument], name: String) async {
        guard busy == nil, !docs.isEmpty else { return }
        busy = "Making PDFs, 0 of \(docs.count)"
        defer { busy = nil }
        do {
            let url = try await FolderExports.zip(docs.map { ($0, subject(of: $0)) }, name: name, font: model.settings.font) { done, total in
                Task { @MainActor in busy = "Making PDFs, \(done) of \(total)" }
            }
            presentShare(url)
            if selecting { checked = []; selecting = false }
        } catch {
            model.show(error.localizedDescription.isEmpty ? "Unable to create the zip." : error.localizedDescription)
        }
    }

    private func drive(_ docs: [CloudDocument]) async {
        guard let user = model.user, busy == nil, !docs.isEmpty else { return }
        busy = "Saving to Drive, 0 of \(docs.count)"
        defer { busy = nil }
        do {
            let n = try await DriveBackup.backUp(docs.map { ($0, subject(of: $0)) }, uid: user.uid, email: user.email, font: model.settings.font) { done, total in
                Task { @MainActor in busy = "Saving to Drive, \(done) of \(total)" }
            }
            model.show(n == 1 ? "Saved \"\(docs[0].title)\" to Google Drive." : "Saved \(n) files to Google Drive.")
            if selecting { checked = []; selecting = false }
        } catch {
            model.show(error.localizedDescription)
        }
    }

    private func shareFolder(_ f: Folder, _ docs: [CloudDocument]) async {
        guard busy == nil else { return }
        busy = "Sharing \(f.name)…"
        defer { busy = nil }
        do {
            let url = try await FolderExports.shareFolder(f, documents: docs) { done in
                Task { @MainActor in busy = "Sharing, \(done) of \(docs.count)" }
            }
            UIPasteboard.general.url = url
            model.show("Link copied. Anyone with it can view and copy the records.")
            presentShare(url)
        } catch {
            model.show(error.localizedDescription)
        }
    }

    // MARK: Files

    private func grid(_ docs: [CloudDocument] = [], placeholders: Bool = false) -> some View {
        LazyVGrid(columns: [GridItem(.flexible(), spacing: 14), GridItem(.flexible(), spacing: 14)], spacing: 14) {
            if placeholders {
                ForEach(0..<6, id: \.self) { _ in
                    RoundedRectangle(cornerRadius: 16, style: .continuous).fill(Palette.paper).frame(height: 212)
                        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(Palette.line))
                }
            } else {
                ForEach(docs) { d in
                    FileCard(document: d, checked: selecting ? checked.contains(d.id) : nil, menu: { menu(for: d) }) {
                        if selecting { toggle(d.id) } else { router.open(d) }
                    }
                }
            }
        }
        .padding(placeholders ? 16 : 0)
    }

    private func list(_ docs: [CloudDocument]) -> some View {
        VStack(spacing: 0) {
            ForEach(Array(docs.enumerated()), id: \.element.id) { i, d in
                if i > 0 { Rectangle().fill(Palette.line).frame(height: 1) }
                HStack(spacing: 12) {
                    Button { if selecting { toggle(d.id) } else { router.open(d) } } label: {
                        HStack(spacing: 12) {
                            Image(systemName: selecting ? (checked.contains(d.id) ? "checkmark.circle.fill" : "circle") : "doc.text")
                                .foregroundStyle(Palette.accent)
                            VStack(alignment: .leading, spacing: 1) {
                                Text(d.title).font(Typeface.text(14, weight: .semibold)).foregroundStyle(Palette.ink).lineLimit(1)
                                Text((d.exercise.isBlank ? "" : "Ex. \(d.exercise) · ") + relativeTime(d.updatedAt))
                                    .font(Typeface.text(12)).foregroundStyle(Palette.inkSoft.opacity(0.75))
                            }
                            Spacer(minLength: 0)
                        }
                        .contentShape(.rect)
                    }
                    .buttonStyle(.plain)
                    Menu { menu(for: d) } label: {
                        Image(systemName: "ellipsis").foregroundStyle(Palette.inkSoft).frame(width: 40, height: 44).contentShape(.rect)
                    }
                    .accessibilityLabel("More actions")
                }
                .padding(.leading, 14)
                .frame(minHeight: 58)
            }
        }
        .card()
    }

    @ViewBuilder private func menu(for d: CloudDocument) -> some View {
        Button { router.open(d) } label: { Label("Open in editor", systemImage: "square.and.pencil") }
        Button { renameText = d.title; renaming = d } label: { Label("Rename", systemImage: "pencil") }
        Button { moving = MoveRequest(documents: [d]) } label: { Label("Move to subject", systemImage: "folder") }
        Button { Task { await sharePDF(for: d, model: model) } } label: { Label("Download PDF", systemImage: "arrow.down.doc") }
        if model.cloud {
            Button { Task { await drive([d]) } } label: { Label("Save to Google Drive", systemImage: "externaldrive.badge.icloud") }
        }
        Button { withAnimation(.snappy) { selecting = true; checked = [d.id] } } label: { Label("Select", systemImage: "checkmark.circle") }
        Divider()
        Button(role: .destructive) { deleting = d } label: { Label("Delete", systemImage: "trash") }
    }

    private func empty<A: View>(icon: String, title: String, body: String, @ViewBuilder action: () -> A) -> some View {
        VStack(spacing: 10) {
            Image(systemName: icon).font(.system(size: 38, weight: .light)).foregroundStyle(Palette.accent.opacity(0.6))
            Text(title).font(Typeface.display(19)).foregroundStyle(Palette.ink).multilineTextAlignment(.center)
            Text(body).font(Typeface.text(14)).foregroundStyle(Palette.inkSoft.opacity(0.85)).multilineTextAlignment(.center).frame(maxWidth: 280)
            action().padding(.top, 4)
        }
        .padding(24)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

struct FileCard<M: View>: View {
    let document: CloudDocument
    /// nil outside select mode.
    var checked: Bool? = nil
    @ViewBuilder let menu: () -> M
    let open: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            Button(action: open) {
                FileThumb(document: document)
                    .frame(height: 160)
                    .frame(maxWidth: .infinity)
                    .background(Palette.paper.opacity(0.6))
                    .overlay(alignment: .topTrailing) {
                        if let checked {
                            Image(systemName: checked ? "checkmark.circle.fill" : "circle")
                                .font(.system(size: 24))
                                .foregroundStyle(checked ? Palette.accent : Palette.inkSoft.opacity(0.5))
                                .background(Circle().fill(.white).padding(2))
                                .padding(10)
                        }
                    }
            }
            .buttonStyle(.plain)
            .accessibilityAddTraits(checked == true ? .isSelected : [])
            Rectangle().fill(Palette.line).frame(height: 1)
            HStack(spacing: 8) {
                Image(systemName: "doc.text").font(.system(size: 14)).foregroundStyle(Palette.accent)
                VStack(alignment: .leading, spacing: 1) {
                    Text(document.title).font(Typeface.text(13, weight: .semibold)).foregroundStyle(Palette.ink).lineLimit(1)
                    Text("Edited \(relativeTime(document.updatedAt))").font(Typeface.text(11)).foregroundStyle(Palette.inkSoft.opacity(0.7)).lineLimit(1)
                }
                Spacer(minLength: 0)
                Menu { menu() } label: {
                    Image(systemName: "ellipsis").rotationEffect(.degrees(90)).foregroundStyle(Palette.inkSoft).frame(width: 36, height: 40).contentShape(.rect)
                }
                .accessibilityLabel("More actions")
            }
            .padding(.leading, 12)
            .padding(.vertical, 6)
        }
        .background(.white)
        .clipShape(.rect(cornerRadius: 16, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(checked == true ? Palette.accent : Palette.line, lineWidth: checked == true ? 2 : 1))
        .contextMenu { menu() } preview: { FileThumb(document: document).frame(width: 260, height: 360).background(Palette.paper) }
    }
}

/// "Move to subject" sheet (MoveToSubjectModal).
struct MoveRequest: Identifiable {
    let id = UUID()
    var documents: [CloudDocument]
}

struct MoveSheet: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let documents: [CloudDocument]
    var done: () -> Void = {}

    var body: some View {
        NavigationStack {
            List {
                row(nil, "No subject", "tray")
                ForEach(model.folders ?? []) { f in row(f.id, f.name, "folder") }
            }
            .navigationTitle(documents.count == 1 ? "Move to subject" : "Move \(documents.count) files")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } } }
        }
        .presentationDetents([.medium, .large])
    }

    private func row(_ id: String?, _ name: String, _ icon: String) -> some View {
        Button {
            Task { for d in documents { await model.move(d, to: id) } }
            done()
            dismiss()
        } label: {
            HStack {
                Label(name, systemImage: icon).foregroundStyle(Palette.ink)
                Spacer()
                if documents.allSatisfy({ $0.folderId == id }) { Image(systemName: "checkmark").foregroundStyle(Palette.accent) }
            }
        }
    }
}

/// Progress for long jobs (zip, Drive, links).
struct BusyPill: View {
    let text: String
    var body: some View {
        HStack(spacing: 10) {
            ProgressView().tint(Palette.accent)
            Text(text).font(Typeface.text(13, weight: .semibold)).foregroundStyle(Palette.ink).monospacedDigit()
        }
        .padding(.horizontal, 16).padding(.vertical, 10)
        .glassEffect(.regular, in: .capsule)
        .accessibilityElement(children: .combine)
    }
}
