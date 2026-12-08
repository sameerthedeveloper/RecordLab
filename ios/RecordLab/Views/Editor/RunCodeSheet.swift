import SwiftUI

/// "Run the code" (RunCodeModal): runs the program for real and puts its output, and any graphs, in the record.
struct RunCodeSheet: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @Binding var payload: RecordPayload
    var autoRun = false

    @AppStorage("recordlab.run-consent") private var consent = false
    @AppStorage("recordlab.run-remote") private var remoteUrl = ""

    @State private var language = "auto"
    @State private var code = ""
    @State private var running = false
    @State private var result: [String: Any]?
    @State private var error: String?
    @State private var replace = true
    @State private var useText = true
    @State private var useImages = true

    static let languages: [(id: String, label: String, remote: Bool)] = [
        ("auto", "Auto-detect", false), ("python", "Python", false), ("javascript", "JavaScript", false),
        ("web", "HTML / CSS / JS", false), ("c", "C", true), ("cpp", "C++", true), ("java", "Java", true),
    ]

    private var detectedRemote: Bool {
        if language != "auto" { return Self.languages.first { $0.id == language }?.remote ?? false }
        let c = code
        return c.contains("#include") || c.contains("System.out") || c.contains("public class")
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Picker("Language", selection: $language) {
                        ForEach(Self.languages, id: \.id) { Text($0.label).tag($0.id) }
                    }
                } footer: {
                    Text("Python and JavaScript run on this phone. C, C++ and Java are compiled on an online runner.")
                }
                Section("Your code") {
                    TextField("Your program", text: $code, axis: .vertical)
                        .font(Typeface.mono(13)).lineLimit(6...14).autocorrectionDisabled().textInputAutocapitalization(.never)
                }
                Section {
                    TextField("5\n10", text: Binding(get: { payload["program_input"] }, set: { payload["program_input"] = $0 }), axis: .vertical)
                        .font(Typeface.mono(13)).lineLimit(2...6).autocorrectionDisabled().textInputAutocapitalization(.never)
                } header: { Text("Input") } footer: { Text("What the program reads, one value per line.") }

                if detectedRemote {
                    Section {
                        Toggle("Send this code to the online runner", isOn: $consent).tint(Palette.accent)
                        DisclosureGroup("Use a different runner") {
                            TextField("https://ce.judge0.com", text: $remoteUrl).keyboardType(.URL).textInputAutocapitalization(.never).autocorrectionDisabled()
                            Text("Any Judge0-compatible server, for example your own.").font(.footnote).foregroundStyle(.secondary)
                        }
                    } footer: {
                        Text("Your code is sent to Judge0 to compile and run. Nothing else from the record is sent.")
                    }
                }

                Section {
                    Button { Task { await run() } } label: {
                        HStack {
                            if running { ProgressView() } else { Image(systemName: "play.fill") }
                            Text(running ? "Running…" : "Run the code").fontWeight(.semibold)
                        }
                    }
                    .disabled(running || code.isBlank || (detectedRemote && !consent))
                }

                if let error { Section { Text(error).foregroundStyle(Palette.danger) } }

                if let result { resultSection(result) }
            }
            .navigationTitle("Run the code")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } } }
        }
        .task {
            code = (try? await WebBridge.shared.call("return RL.runnableSource(RL.normalize(record));", ["record": payload.record.any]) as? String) ?? payload["source_code"]
            if autoRun && !detectedRemote { await run() }
        }
    }

    @ViewBuilder private func resultSection(_ r: [String: Any]) -> some View {
        let ok = r["ok"] as? Bool ?? false
        let stdout = r["stdout"] as? String ?? ""
        let stderr = r["stderr"] as? String ?? ""
        let images = (r["images"] as? [[String: Any]]) ?? []
        Section {
            Label(ok ? "Ran successfully" : "The program ended with an error", systemImage: ok ? "checkmark.circle.fill" : "xmark.octagon.fill")
                .foregroundStyle(ok ? Color(hex: 0x15803D) : Palette.danger)
            if !stdout.isEmpty { Text(stdout).font(Typeface.mono(12)).textSelection(.enabled) }
            if !stderr.isEmpty { Text(stderr).font(Typeface.mono(12)).foregroundStyle(Palette.danger).textSelection(.enabled) }
            if stdout.isEmpty && stderr.isEmpty && ok { Text("The program finished without printing anything.").foregroundStyle(.secondary) }
            ForEach(Array(images.enumerated()), id: \.offset) { _, img in
                if let src = img["dataUrl"] as? String, let ui = UIImage.fromDataURL(src) {
                    Image(uiImage: ui).resizable().scaledToFit().clipShape(.rect(cornerRadius: 8))
                }
            }
        } header: { Text("Result") }

        Section("Put in the record") {
            Toggle("Output text", isOn: $useText).tint(Palette.accent)
            if !images.isEmpty { Toggle("Graphs and images", isOn: $useImages).tint(Palette.accent) }
            Picker("", selection: $replace) {
                Text("Replace what's there").tag(true)
                Text("Add below").tag(false)
            }
            .pickerStyle(.segmented)
            Button {
                Task {
                    do {
                        let out = try await WebBridge.shared.call(
                            "return RL.useRun(record, result, code, opts);",
                            ["record": payload.record.any, "result": r, "code": code,
                             "opts": ["replace": replace, "text": useText, "images": useImages && !images.isEmpty]]
                        )
                        payload.record = JSONValue(any: out)
                        model.show("Output captured from the real run.")
                        dismiss()
                    } catch { self.error = error.localizedDescription }
                }
            } label: { Text("Use this output").fontWeight(.semibold) }
        }
    }

    private func run() async {
        running = true
        error = nil
        defer { running = false }
        do {
            let r = try await WebBridge.shared.call(
                "return await RL.run(language, code, stdin, remote);",
                ["language": language, "code": code, "stdin": payload["program_input"], "remote": remoteUrl]
            )
            result = r as? [String: Any]
        } catch {
            self.error = (error as NSError).userInfo["WKJavaScriptExceptionMessage"] as? String ?? error.localizedDescription
        }
    }
}

extension UIImage {
    static func fromDataURL(_ s: String) -> UIImage? {
        guard let comma = s.firstIndex(of: ","), let data = Data(base64Encoded: String(s[s.index(after: comma)...])) else { return nil }
        return UIImage(data: data)
    }
}

extension Data {
    var pngDataURL: String { "data:image/png;base64," + base64EncodedString() }
}
