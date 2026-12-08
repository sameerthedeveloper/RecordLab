import SwiftUI

/// The editor on phones: a slim top bar (back to Home, Edit / Preview), the record form as
/// accordion sections on graph paper, and the A4 preview. Save to cloud lives in the bar.
struct EditorView: View {
    @Environment(AppModel.self) private var model
    @Environment(Router.self) private var router
    @Environment(\.dismiss) private var dismiss

    @State private var payload: RecordPayload
    @State private var saved: RecordPayload?
    /// What a new record started as: leaving it untouched needs no warning.
    private let pristine: RecordPayload
    @State private var docId: String?
    @State private var folderId: String?
    @State private var panel: Panel = .edit
    @State private var saving = false
    @State private var exporting = false
    @State private var confirmLeave = false
    @State private var signingIn = false
    @State private var aiOpen = false
    @State private var runSheet: RunRequest?
    @State private var importing = false
    @State private var busy: String?
    @State private var paywall: String?
    @Environment(SubscriptionStore.self) private var store

    struct RunRequest: Identifiable { let id = UUID(); var auto: Bool }

    enum Panel: String { case edit = "Edit", preview = "Preview" }

    init(session: EditorSession) {
        _payload = State(initialValue: session.payload)
        _saved = State(initialValue: session.docId == nil ? nil : session.payload)
        pristine = session.payload
        _docId = State(initialValue: session.docId)
        _folderId = State(initialValue: session.folderId)
    }

    private var dirty: Bool { payload != (saved ?? pristine) }

    var body: some View {
        VStack(spacing: 0) {
            bar
            ZStack {
                switch panel {
                case .edit:
                    RecordForm(payload: $payload, folderId: $folderId, onRun: { runSheet = RunRequest(auto: false) })
                        .transition(.opacity)
                case .preview:
                    RecordPreview(payload: payload, font: model.settings.font)
                        .ignoresSafeArea(edges: .bottom)
                        .transition(.opacity)
                }
            }
            .animation(.easeOut(duration: 0.18), value: panel)
        }
        .background { GraphPaper() }
        // handleFolderChange: picking a subject also switches the record to that subject's layout.
        .onChange(of: folderId) { _, id in
            guard let folder = id.flatMap({ id in model.folders?.first { $0.id == id } }) else { return }
            payload.applyTemplate(folder.effectiveLayout(default: model.settings.defaultLayout))
            if folder.layoutMode == .custom { model.show("Using the \(folder.name) layout.") }
        }
        .overlay(alignment: .top) {
            if let toast = model.toast { ToastView(message: toast).padding(.top, 64) }
        }
        .animation(.snappy, value: model.toast)
        .confirmationDialog("Leave without saving?", isPresented: $confirmLeave, titleVisibility: .visible) {
            Button("Save to cloud") { Task { if await save() { dismiss() } } }
            Button("Discard changes", role: .destructive) { dismiss() }
        } message: {
            Text("Your changes to this record haven't been saved to the cloud.")
        }
        .sheet(isPresented: $signingIn) { SignInView() }
        .sheet(isPresented: Binding(get: { paywall != nil }, set: { if !$0 { paywall = nil } })) {
            PlansSheet(reason: paywall)
        }
        .sheet(isPresented: $aiOpen) {
            AIAssistantSheet(payload: $payload, onRunAfter: { runSheet = RunRequest(auto: true) })
        }
        .sheet(item: $runSheet) { r in RunCodeSheet(payload: $payload, autoRun: r.auto) }
        .fileImporter(isPresented: $importing, allowedContentTypes: [.json, .data]) { result in
            do {
                let url = try result.get()
                payload = try RecordExports.readRlab(url)
                model.show("Opened \(url.lastPathComponent).")
            } catch {
                model.show(error.localizedDescription)
            }
        }
        .interactiveDismissDisabled(dirty)
    }

    // MARK: Bar (MobileModeBar)

    private var bar: some View {
        HStack(spacing: 8) {
            Button {
                if dirty { confirmLeave = true } else { dismiss() }
            } label: {
                HStack(spacing: 2) {
                    Image(systemName: "chevron.left").font(.system(size: 17, weight: .semibold))
                    Text("Home").font(Typeface.text(13, weight: .semibold))
                }
                .foregroundStyle(Palette.inkSoft)
                .padding(.leading, 6)
                .padding(.trailing, 10)
                .frame(height: 40)
                .contentShape(.capsule)
            }
            .buttonStyle(.pressable)
            .accessibilityLabel("Back to Home")

            Spacer(minLength: 0)

            HStack(spacing: 0) {
                ForEach([Panel.edit, .preview], id: \.self) { p in
                    let on = panel == p
                    Button { panel = p } label: {
                        Label(p.rawValue, systemImage: p == .edit ? "pencil" : "eye")
                            .font(Typeface.text(13, weight: .semibold))
                            .foregroundStyle(on ? Palette.accent : Palette.inkSoft)
                            .padding(.horizontal, 14)
                            .frame(minHeight: 34)
                            .background {
                                if on { Capsule().fill(.white).shadow(color: .black.opacity(0.08), radius: 2, y: 1) }
                            }
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(on ? .isSelected : [])
                }
            }
            .padding(3)
            .background(Palette.ink.opacity(0.06), in: .capsule)
            .animation(.snappy(duration: 0.22), value: panel)

            Button { aiOpen = true } label: {
                Image(systemName: "sparkles").font(.system(size: 16, weight: .semibold)).foregroundStyle(Palette.accentInk)
                    .frame(width: 40, height: 40).background(Palette.accentSoft, in: .circle)
            }
            .buttonStyle(.pressable)
            .accessibilityLabel("Generate with AI")

            Menu {
                Section {
                    Button { Task { await save() } } label: { Label(docId == nil ? "Save to cloud" : "Save changes", systemImage: "icloud.and.arrow.up") }
                    Button { runSheet = RunRequest(auto: false) } label: { Label("Run the code", systemImage: "play") }
                }
                Section("Download") {
                    Button { work("pdf") { await exportPDF() } } label: { Label("PDF", systemImage: "doc.richtext") }
                    Button { work("docx") { presentShare(try await RecordExports.docx(payload, font: model.settings.font)) } } label: { Label("Word (.docx)", systemImage: "doc.text") }
                    Button { work("print") { try await RecordExports.print(payload, font: model.settings.font) } } label: { Label("Print", systemImage: "printer") }
                }
                Section {
                    Button { work("share") { await shareLink() } } label: { Label("Share link", systemImage: "link") }
                    Button { work("rlab") { presentShare(try RecordExports.rlab(payload)) } } label: { Label("Save work file (.rlab.json)", systemImage: "square.and.arrow.down") }
                    Button { importing = true } label: { Label("Open work file", systemImage: "folder") }
                }
            } label: {
                Group {
                    if saving || exporting || busy != nil { ProgressView().tint(.white) } else { Image(systemName: dirty ? "icloud.and.arrow.up" : "ellipsis") }
                }
                .font(.system(size: 15, weight: .semibold))
                .frame(width: 40, height: 40)
            } primaryAction: {
                if dirty { Task { await save() } } else { Task { await exportPDF() } }
            }
            .buttonStyle(.primary)
            .accessibilityLabel(dirty ? "Save to cloud" : "Download PDF")
        }
        .padding(.horizontal, 12)
        .padding(.bottom, 8)
        .padding(.top, 4)
        .background(Palette.paper)
        .overlay(alignment: .bottom) { Rectangle().fill(Palette.line).frame(height: 1) }
    }

    // MARK: Actions

    @discardableResult
    private func save() async -> Bool {
        guard model.user != nil else { signingIn = true; return false }
        if docId == nil {
            let count = model.documents?.count ?? 0
            if !store.canCreate(count: count) {
                paywall = store.plan == .free
                    ? "You've used all \(count) free records. Pick a plan to save more."
                    : "Your \(store.plan.name) plan holds \(count) records. Move to Pro for unlimited."
                return false
            }
        }
        saving = true
        defer { saving = false }
        do {
            docId = try await model.save(payload, id: docId, folderId: folderId)
            saved = payload
            model.show("Saved to cloud.")
            return true
        } catch {
            model.show(error.localizedDescription)
            return false
        }
    }

    private func work(_ name: String, _ job: @escaping () async throws -> Void) {
        busy = name
        Task {
            defer { busy = nil }
            do { try await job() } catch { model.show(error.localizedDescription) }
        }
    }

    private func shareLink() async {
        guard model.user != nil, model.cloud else { signingIn = true; return }
        do {
            let url = try await RecordExports.shareLink(payload)
            UIPasteboard.general.url = url
            model.show("Share link copied.")
            presentShare(url)
        } catch {
            model.show(error.localizedDescription)
        }
    }

    private func exportPDF() async {
        exporting = true
        defer { exporting = false }
        do {
            let url = try await PDFExporter.export(payload, font: model.settings.font, title: payload["title"])
            presentShare(url)
        } catch {
            model.show("Unable to create the PDF.")
        }
    }
}
