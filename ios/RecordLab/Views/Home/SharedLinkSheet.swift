import SwiftUI

/// A record or subject someone shared from the web (`/editor?share=<id>`, `/folder/<id>`).
enum SharedRef: Equatable, Identifiable {
    case record(String)
    case folder(String)

    var id: String {
        switch self { case .record(let i): "r\(i)"; case .folder(let i): "f\(i)" }
    }

    /// Web links, `recordlab://` links, or a bare id.
    init?(_ text: String) {
        let raw = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !raw.isEmpty else { return nil }
        guard let url = URL(string: raw), url.scheme != nil else {
            guard raw.range(of: #"^[A-Za-z0-9_-]{8,}$"#, options: .regularExpression) != nil else { return nil }
            self = .record(raw); return
        }
        let parts = ([url.host() ?? ""] + url.pathComponents).filter { $0 != "/" && !$0.isEmpty }
        if let i = parts.firstIndex(of: "folder"), i + 1 < parts.count {
            self = .folder(parts[i + 1]); return
        }
        if let share = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems?.first(where: { $0.name == "share" })?.value, !share.isEmpty {
            self = .record(share); return
        }
        if url.scheme == "recordlab", let i = parts.firstIndex(of: "share"), i + 1 < parts.count {
            self = .record(parts[i + 1]); return
        }
        return nil
    }
}

struct SharedLinkSheet: View {
    @Environment(AppModel.self) private var model
    @Environment(Router.self) private var router
    @Environment(\.dismiss) private var dismiss
    @State var ref: SharedRef?
    @State private var text = ""
    @State private var folder: FolderExports.SharedFolder?
    @State private var busy: String?
    @State private var error: String?

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    if let folder { folderView(folder) } else { entry }
                    if let error {
                        Label(error, systemImage: "exclamationmark.triangle.fill")
                            .font(Typeface.text(13)).foregroundStyle(.red)
                    }
                }
                .padding(20)
            }
            .background { GraphPaper() }
            .navigationTitle(folder == nil ? "Open a shared link" : "Shared subject")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } } }
        }
        .task {
            if let ref { await open(ref) }
        }
    }

    private var entry: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Paste a Record Lab link a classmate sent you. A record opens as your own copy; a subject link lists its records.")
                .font(Typeface.text(14)).foregroundStyle(Palette.inkSoft)
            HStack(spacing: 8) {
                InputField(placeholder: "https://record-lab.vercel.app/…", text: $text, keyboard: .URL)
                PasteButton(payloadType: String.self) { s in if let first = s.first { text = first } }
                    .labelStyle(.iconOnly)
                    .buttonBorderShape(.roundedRectangle(radius: 12))
                    .tint(Palette.accent)
            }
            Button {
                guard let r = SharedRef(text) else { error = "That isn't a Record Lab share link."; return }
                Task { await open(r) }
            } label: {
                Text(busy != nil ? "Opening…" : "Open link").font(Typeface.text(15, weight: .semibold)).frame(maxWidth: .infinity, minHeight: 48)
            }
            .buttonStyle(.primary)
            .disabled(busy != nil || text.isEmpty)
        }
    }

    private func folderView(_ f: FolderExports.SharedFolder) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 12) {
                Image(systemName: "folder.fill").font(.system(size: 26)).foregroundStyle(Palette.accent)
                VStack(alignment: .leading, spacing: 2) {
                    Text(f.name).font(Typeface.display(24)).foregroundStyle(Palette.ink)
                    Text("\(f.items.count) \(f.items.count == 1 ? "record" : "records")").font(Typeface.text(13)).foregroundStyle(Palette.inkSoft)
                }
            }
            VStack(spacing: 0) {
                ForEach(Array(f.items.enumerated()), id: \.element.id) { i, item in
                    if i > 0 { DashedRule() }
                    Button { Task { await openRecord(item.id) } } label: {
                        HStack(spacing: 12) {
                            Text(item.exercise.isEmpty ? "–" : item.exercise)
                                .font(Typeface.mono(13, weight: .semibold)).foregroundStyle(Palette.accent).frame(minWidth: 28)
                            VStack(alignment: .leading, spacing: 1) {
                                Text(item.title).font(Typeface.text(14, weight: .semibold)).foregroundStyle(Palette.ink).lineLimit(2)
                                if !item.date.isEmpty { Text(item.date).font(Typeface.text(11.5)).foregroundStyle(Palette.inkSoft) }
                            }
                            Spacer()
                            if busy == item.id { ProgressView() } else {
                                Image(systemName: "chevron.right").font(.system(size: 12, weight: .bold)).foregroundStyle(Palette.inkSoft.opacity(0.4))
                            }
                        }
                        .padding(.horizontal, 14).padding(.vertical, 12)
                        .contentShape(.rect)
                    }
                    .buttonStyle(.plain)
                    .disabled(busy != nil)
                }
            }
            .settingsCard()
        }
    }

    private func open(_ r: SharedRef) async {
        error = nil
        switch r {
        case .record(let id): await openRecord(id)
        case .folder(let id):
            busy = id
            do { folder = try await FolderExports.loadFolderShare(id: id) } catch { self.error = error.localizedDescription }
            busy = nil
        }
    }

    private func openRecord(_ id: String) async {
        busy = id
        defer { busy = nil }
        do {
            let payload = try await RecordExports.loadShared(id: id)
            dismiss()
            try? await Task.sleep(for: .milliseconds(350))
            router.editor = EditorSession(payload: payload, docId: nil, folderId: nil)
            model.show("Opened a copy. Save it to keep it in your files.")
        } catch {
            self.error = error.localizedDescription
        }
    }
}
