import SwiftUI

/// "AI prompt & import" (AiAssistantModal): Copy prompt, Paste & import, and Direct LLM.
struct AIAssistantSheet: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @Binding var payload: RecordPayload
    /// Called after a successful import when "Run the program after importing" was ticked.
    var onRunAfter: () -> Void = {}

    enum Tab: String, CaseIterable { case prompt = "Copy prompt", importAnswer = "Paste & import", direct = "Direct LLM" }
    @State private var tab: Tab = .prompt
    @State private var request = AIService.Request()
    @State private var answer = ""
    @State private var runAfter = false
    @State private var error: String?
    @State private var busy = false
    @State private var copied = false
    @State private var directOn = true
    @State private var generation = UUID()

    private var programming: Bool { !payload.isCustom }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    Picker("AI assistant", selection: $tab) {
                        ForEach(Tab.allCases.filter { $0 != .direct || directOn }, id: \.self) { Text($0.rawValue).tag($0) }
                    }
                    .pickerStyle(.segmented)
                    .onChange(of: tab) { error = nil }

                    if programming {
                        Toggle(isOn: $runAfter) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Run the program after importing").font(Typeface.text(14, weight: .semibold)).foregroundStyle(Palette.ink)
                                Text("Captures the real output (and graphs) instead of the AI's sample output. You review it before it goes in.")
                                    .font(Typeface.text(12)).foregroundStyle(Palette.inkSoft.opacity(0.8))
                            }
                        }
                        .tint(Palette.accent)
                        .padding(14)
                        .background(.white, in: .rect(cornerRadius: 18, style: .continuous))
                    }

                    if let error {
                        Label(error, systemImage: "exclamationmark.circle")
                            .font(Typeface.text(13, weight: .medium))
                            .foregroundStyle(Color(hex: 0xB91C1C))
                            .padding(12)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(Color(hex: 0xFEF2F2), in: .rect(cornerRadius: 12))
                            .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(Color(hex: 0xFECACA)))
                    }

                    switch tab {
                    case .prompt: promptTab
                    case .importAnswer: importTab
                    case .direct: directTab
                    }
                }
                .padding(16)
            }
            .background(Color.black.opacity(0.03))
            .scrollDismissesKeyboard(.interactively)
            .navigationTitle("AI prompt & import")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { generation = UUID(); dismiss() } } }
        }
        .task {
            directOn = await AIService.directEnabled()
            let start = model.settings.aiStart
            tab = start == "import" ? .importAnswer : start == "direct" && directOn ? .direct : .prompt
            if request.title.isEmpty { request.title = payload["title"] }
        }
    }

    // MARK: Fields

    private var fields: some View {
        VStack(spacing: 0) {
            row(programming ? "Title" : "Title", "Binary Search Tree", $request.title)
            Divider().padding(.leading, 16)
            row(programming ? "Language" : "Apparatus", programming ? "Python, C++" : "Optional: ammeter, voltmeter, 100 Ω", $request.lang)
            Divider().padding(.leading, 16)
            area(programming ? "Problem / requirements" : "What the experiment covers",
                 programming ? "Tree insertion, deletion and in-order traversal" : "Verify Ohm's law by plotting V against I for a fixed resistor",
                 $request.requirement)
            Divider().padding(.leading, 16)
            area("Custom instructions", "Optional: keep the algorithm in Step 1 format, add viva questions", $request.custom)
        }
        .background(.white, in: .rect(cornerRadius: 18, style: .continuous))
    }

    private func row(_ label: String, _ placeholder: String, _ text: Binding<String>) -> some View {
        HStack(spacing: 12) {
            Text(label).font(Typeface.text(15)).foregroundStyle(Palette.ink).frame(width: 88, alignment: .leading)
            TextField(placeholder, text: text).font(Typeface.text(15))
        }
        .padding(.horizontal, 16)
        .frame(minHeight: 48)
    }

    private func area(_ label: String, _ placeholder: String, _ text: Binding<String>) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label).font(Typeface.text(15)).foregroundStyle(Palette.ink)
            TextField(placeholder, text: text, axis: .vertical).font(Typeface.text(15)).lineLimit(2...6)
        }
        .padding(16)
    }

    // MARK: Tabs

    private var promptTab: some View {
        VStack(alignment: .leading, spacing: 14) {
            fields
            Text("Copy the prompt into ChatGPT, Gemini or any AI chat. Then paste its whole answer in Paste & import.")
                .font(Typeface.text(12)).foregroundStyle(Palette.inkSoft.opacity(0.8))
            HStack(spacing: 10) {
                Button {
                    guard check() else { return }
                    Task {
                        do {
                            UIPasteboard.general.string = try await AIService.prompt(request, payload: payload, department: model.settings.department)
                            copied = true
                            model.show("Prompt copied.")
                            try? await Task.sleep(for: .seconds(2))
                            copied = false
                        } catch { self.error = error.localizedDescription }
                    }
                } label: {
                    Label(copied ? "Copied" : "Copy prompt", systemImage: copied ? "checkmark" : "doc.on.doc")
                        .font(Typeface.text(15, weight: .semibold)).frame(maxWidth: .infinity, minHeight: 48)
                }
                .buttonStyle(.primary)
                Button { tab = .importAnswer } label: {
                    Text("Paste answer").font(Typeface.text(14, weight: .semibold)).padding(.horizontal, 16).frame(minHeight: 48)
                        .background(.white, in: .capsule).overlay(Capsule().strokeBorder(Palette.line))
                }
                .buttonStyle(.pressable)
            }
        }
    }

    private var importTab: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Paste the AI's whole answer. Record Lab reads each section and fills in the record.")
                .font(Typeface.text(13)).foregroundStyle(Palette.inkSoft)
            TextField("Paste the HTML answer here", text: $answer, axis: .vertical)
                .font(Typeface.mono(12))
                .lineLimit(8...16)
                .autocorrectionDisabled()
                .textInputAutocapitalization(.never)
                .padding(14)
                .background(.white, in: .rect(cornerRadius: 18, style: .continuous))
            HStack(spacing: 10) {
                Button {
                    if let s = UIPasteboard.general.string { answer = s }
                } label: {
                    Label("Paste", systemImage: "doc.on.clipboard").font(Typeface.text(14, weight: .semibold)).padding(.horizontal, 16).frame(minHeight: 48)
                        .background(.white, in: .capsule).overlay(Capsule().strokeBorder(Palette.line))
                }
                .buttonStyle(.pressable)
                Button { Task { await importAnswer(answer) } } label: {
                    Group { if busy { ProgressView().tint(.white) } else { Label("Import into record", systemImage: "square.and.arrow.down") } }
                        .font(Typeface.text(15, weight: .semibold)).frame(maxWidth: .infinity, minHeight: 48)
                }
                .buttonStyle(.primary)
                .disabled(answer.isBlank || busy)
            }
        }
    }

    private var directTab: some View {
        VStack(alignment: .leading, spacing: 14) {
            fields
            Text("Generates the record on Record Lab's AI and fills it in. Check it before you hand it in.")
                .font(Typeface.text(12)).foregroundStyle(Palette.inkSoft.opacity(0.8))
            Button {
                guard check() else { return }
                let id = UUID()
                generation = id
                Task {
                    busy = true
                    defer { busy = false }
                    do {
                        let p = try await AIService.prompt(request, payload: payload, department: model.settings.department)
                        let text = try await AIService.generate(prompt: p)
                        guard generation == id else { return }
                        await importAnswer(text)
                    } catch {
                        if generation == id { self.error = error.localizedDescription }
                    }
                }
            } label: {
                Group {
                    if busy { HStack(spacing: 8) { ProgressView().tint(.white); Text("Generating…") } } else { Label("Generate record", systemImage: "sparkles") }
                }
                .font(Typeface.text(15, weight: .semibold)).frame(maxWidth: .infinity, minHeight: 48)
            }
            .buttonStyle(.primary)
            .disabled(busy)
        }
    }

    // MARK: Actions

    private func check() -> Bool {
        var missing: [String] = []
        if request.title.isBlank { missing.append("a title") }
        if programming && request.lang.isBlank { missing.append("a language") }
        if request.requirement.isBlank { missing.append(programming ? "the problem" : "what the experiment covers") }
        if missing.isEmpty { error = nil; return true }
        error = "Add " + ListFormatter.localizedString(byJoining: missing) + "."
        return false
    }

    private func importAnswer(_ text: String) async {
        busy = true
        defer { busy = false }
        do {
            payload = try await AIService.apply(answer: text, title: request.title, to: payload, department: model.settings.department)
            model.show("Record filled in. Check it before you hand it in.")
            dismiss()
            if runAfter && programming { onRunAfter() }
        } catch {
            self.error = (error as NSError).userInfo["WKJavaScriptExceptionMessage"] as? String ?? error.localizedDescription
        }
    }
}
