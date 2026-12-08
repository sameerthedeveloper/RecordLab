import SwiftUI
import PhotosUI

/// One image in `record.output_images`.
struct OutputImage: Identifiable {
    var json: JSONValue
    var id: Double { json["id"]?.number ?? 0 }
    var src: String { json["src"]?.string ?? "" }
    var name: String { json["name"]?.string ?? "image.png" }
    var section: String? { json["section"]?.string }
    var terminal: JSONValue? { json["terminal"] }
    var captured: Bool { json["captured"]?.bool ?? false }
}

extension RecordPayload {
    var outputImages: [OutputImage] { record["output_images"]?.array?.map(OutputImage.init) ?? [] }

    mutating func setOutputImages(_ images: [OutputImage]) { record["output_images"] = .array(images.map(\.json)) }

    mutating func addImage(src: String, name: String, section: String?, terminal: JSONValue? = nil) {
        var o: [String: JSONValue] = ["id": .number(Date.now.timeIntervalSince1970 * 1000 + Double.random(in: 0..<1)), "src": .string(src), "name": .string(name)]
        if let section { o["section"] = .string(section) }
        if let terminal { o["terminal"] = terminal }
        setOutputImages(outputImages + [OutputImage(json: .object(o))])
    }
}

/// Images under an output block: uploads, captured graphs and terminal screenshots, with add / edit / remove.
struct OutputImagesEditor: View {
    @Binding var payload: RecordPayload
    /// Output block id (custom layouts); nil = the record's OUTPUT.
    let section: String?
    let firstBlock: Bool

    @State private var picks: [PhotosPickerItem] = []
    @State private var terminal: TerminalEdit?

    struct TerminalEdit: Identifiable { let id = UUID(); var editing: OutputImage? }

    private var images: [OutputImage] {
        payload.outputImages.filter { img in
            guard let section else { return true }
            return img.section == section || (img.section == nil && firstBlock)
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            if !images.isEmpty {
                ScrollView(.horizontal) {
                    HStack(spacing: 10) {
                        ForEach(images) { img in
                            ZStack(alignment: .topTrailing) {
                                if let ui = UIImage.fromDataURL(img.src) {
                                    Image(uiImage: ui).resizable().scaledToFill().frame(width: 120, height: 90).clipShape(.rect(cornerRadius: 10))
                                        .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(Palette.line))
                                }
                                Menu {
                                    if img.terminal != nil {
                                        Button { terminal = TerminalEdit(editing: img) } label: { Label("Edit terminal screenshot", systemImage: "terminal") }
                                    }
                                    Button(role: .destructive) {
                                        payload.setOutputImages(payload.outputImages.filter { $0.id != img.id })
                                    } label: { Label("Remove image", systemImage: "trash") }
                                } label: {
                                    Image(systemName: "ellipsis.circle.fill").font(.system(size: 22)).symbolRenderingMode(.palette)
                                        .foregroundStyle(.white, Palette.ink.opacity(0.7)).padding(4)
                                }
                            }
                        }
                    }
                }
                .scrollIndicators(.hidden)
            }
            HStack(spacing: 8) {
                PhotosPicker(selection: $picks, matching: .images) {
                    Label("Add images", systemImage: "photo.badge.plus").font(Typeface.text(13, weight: .semibold))
                        .padding(.horizontal, 12).frame(minHeight: 38).background(Palette.accentSoft, in: .capsule).foregroundStyle(Palette.accentInk)
                }
                Button { terminal = TerminalEdit(editing: nil) } label: {
                    Label("Terminal screenshot", systemImage: "terminal").font(Typeface.text(13, weight: .semibold))
                        .padding(.horizontal, 12).frame(minHeight: 38).background(Palette.accentSoft, in: .capsule).foregroundStyle(Palette.accentInk)
                }
                .buttonStyle(.pressable)
            }
        }
        .onChange(of: picks) { _, items in
            Task {
                for item in items {
                    guard let data = try? await item.loadTransferable(type: Data.self), let ui = UIImage(data: data),
                          let jpeg = ui.jpegData(compressionQuality: 0.85) else { continue }
                    payload.addImage(src: "data:image/jpeg;base64," + jpeg.base64EncodedString(), name: "photo.jpg", section: section)
                }
                picks = []
            }
        }
        .sheet(item: $terminal) { t in
            TerminalImageSheet(payload: $payload, section: section, editing: t.editing)
        }
    }
}

/// "Terminal screenshot" (TerminalImageModal): draws the output as a terminal window, with the web's renderer.
struct TerminalImageSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Binding var payload: RecordPayload
    let section: String?
    let editing: OutputImage?

    @AppStorage("recordlab.terminal.user") private var user = "student"
    @AppStorage("recordlab.terminal.host") private var host = "lab-pc"
    @AppStorage("recordlab.terminal.dir") private var dir = "record"
    @State private var platform = "macos"
    @State private var symbol = "%"
    @State private var commands = ""
    @State private var output = ""
    @State private var dark = true
    @State private var windowBar = true
    @State private var endPrompt = true
    @State private var clearText = true
    @State private var preview: UIImage?
    @State private var src = ""

    static let platforms: [(id: String, label: String, symbol: String)] = [
        ("macos", "macOS", "%"), ("linux", "Linux", "$"), ("cmd", "Windows CMD", ">"), ("powershell", "PowerShell", ">"),
    ]

    private var options: [String: Any] {
        ["platform": platform, "user": user, "host": host, "dir": dir, "symbol": symbol, "commands": commands, "output": output,
         "theme": dark ? "dark" : "light", "windowBar": windowBar, "endPrompt": endPrompt]
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    if let preview {
                        Image(uiImage: preview).resizable().scaledToFit().clipShape(.rect(cornerRadius: 8))
                    } else {
                        ProgressView().frame(maxWidth: .infinity, minHeight: 120)
                    }
                }
                Section("Terminal") {
                    Picker("Terminal", selection: $platform) {
                        ForEach(Self.platforms, id: \.id) { Text($0.label).tag($0.id) }
                    }
                    .onChange(of: platform) { _, p in symbol = Self.platforms.first { $0.id == p }?.symbol ?? symbol }
                    Toggle("Dark theme", isOn: $dark)
                    Toggle("Window title bar", isOn: $windowBar)
                    Toggle("End with an empty prompt", isOn: $endPrompt)
                }
                Section("Prompt") {
                    LabeledContent("User") { TextField("student", text: $user).multilineTextAlignment(.trailing) }
                    if platform == "macos" || platform == "linux" {
                        LabeledContent("Host") { TextField("lab-pc", text: $host).multilineTextAlignment(.trailing) }
                    }
                    LabeledContent("Folder") { TextField("record", text: $dir).multilineTextAlignment(.trailing) }
                    LabeledContent("Symbol") { TextField("%", text: $symbol).multilineTextAlignment(.trailing) }
                }
                .textInputAutocapitalization(.never).autocorrectionDisabled()
                Section("Commands (one per line)") {
                    TextField("javac Main.java\njava Main", text: $commands, axis: .vertical).font(Typeface.mono(13)).lineLimit(2...5)
                        .textInputAutocapitalization(.never).autocorrectionDisabled()
                }
                Section("Output") {
                    TextField("What the program printed", text: $output, axis: .vertical).font(Typeface.mono(13)).lineLimit(3...12)
                        .textInputAutocapitalization(.never).autocorrectionDisabled()
                }
                if editing == nil && section == nil {
                    Section { Toggle("Clear the OUTPUT text (it's in the picture now)", isOn: $clearText).tint(Palette.accent) }
                }
            }
            .tint(Palette.accent)
            .navigationTitle("Terminal screenshot")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button(editing == nil ? "Add" : "Update") { commit() }.disabled(src.isEmpty) }
            }
        }
        .task { await seed() }
        .task(id: options.description) { await render() }
    }

    private func seed() async {
        if let t = editing?.terminal {
            platform = t["platform"]?.string ?? platform
            symbol = t["symbol"]?.string ?? symbol
            commands = t["commands"]?.string ?? ""
            output = t["output"]?.string ?? ""
            dark = t["theme"]?.string != "light"
            windowBar = t["windowBar"]?.bool ?? true
            endPrompt = t["endPrompt"]?.bool ?? true
            return
        }
        output = section.map { payload.sectionValue($0) } ?? payload["output"]
        let code = (try? await WebBridge.shared.call("return RL.runnableSource(RL.normalize(record));", ["record": payload.record.any]) as? String) ?? ""
        commands = (try? await WebBridge.shared.call("return RL.suggestCommands(RL.detectLanguage(code), code);", ["code": code]) as? String) ?? ""
    }

    private func render() async {
        try? await Task.sleep(for: .milliseconds(120))
        guard let s = try? await WebBridge.shared.call("return RL.renderTerminalImage(o);", ["o": options]) as? String else { return }
        src = s
        preview = UIImage.fromDataURL(s)
    }

    private func commit() {
        let terminal = JSONValue(any: options)
        if let editing {
            payload.setOutputImages(payload.outputImages.map { img in
                guard img.id == editing.id else { return img }
                var j = img.json
                j["src"] = .string(src)
                j["terminal"] = terminal
                return OutputImage(json: j)
            })
        } else {
            payload.addImage(src: src, name: "terminal-output.png", section: section, terminal: terminal)
            if clearText && section == nil { payload["output"] = "" }
        }
        dismiss()
    }
}
