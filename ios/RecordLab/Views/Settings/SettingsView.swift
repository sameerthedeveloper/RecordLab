import SwiftUI

/// Settings, phone layout (SettingsModal `screen`): a grouped index on graph paper; each row pushes a page.
/// Edits are a draft until Save settings, which keeps them on this phone and syncs them to the account.
struct SettingsView: View {
    @Environment(AppModel.self) private var model
    @Environment(SubscriptionStore.self) private var store
    @State private var draft = AppSettings()
    @State private var path: [Page] = []

    enum Page: String, Hashable, CaseIterable {
        case account, plan, appearance, app, ai, record, heading, watermark, sections, subjects
        var label: String {
            switch self {
            case .account: "Account"
            case .plan: "Plan"
            case .appearance: "Appearance"
            case .app: "App"
            case .record: "Record"
            case .heading: "Heading"
            case .ai: "AI assistant"
            case .watermark: "Watermark"
            case .sections: "Record sections"
            case .subjects: "Subjects"
            }
        }
        var icon: String {
            switch self {
            case .account: "person.crop.circle"
            case .plan: "creditcard"
            case .appearance: "paintpalette"
            case .app: "iphone"
            case .record: "doc.text"
            case .heading: "tablecells"
            case .ai: "sparkles"
            case .watermark: "drop"
            case .sections: "list.bullet.rectangle"
            case .subjects: "folder"
            }
        }
    }

    private let groups: [(name: String, pages: [Page])] = [
        ("You", [.account, .plan]),
        ("How it looks", [.appearance, .app, .ai]),
        ("Every new record", [.record, .heading, .watermark]),
        ("Layout", [.sections, .subjects]),
    ]

    private var dirty: Bool { draft != model.settings }

    private func note(_ p: Page) -> String {
        switch p {
        case .account: "Name, department and sign-in"
        case .plan: store.plan.limit.map { "\(store.plan.name), \(model.documents?.count ?? 0) of \($0) records" } ?? "\(store.plan.name), unlimited records"
        case .appearance: "\(Self.styles.first { $0.id == draft.uiStyle }?.name ?? "Modern") interface on the web"
        case .app: "Version and storage"
        case .record: "\(draft.fontLabel), \(draft.recordFormat) format"
        case .heading: "Title table, \(draft.headerHeight.formatted(.number.precision(.fractionLength(0...1)))) mm tall"
        case .ai: draft.aiStart == "import" ? "Opens on Paste & import" : draft.aiStart == "direct" ? "Opens on Direct" : "Opens on Copy prompt"
        case .watermark: draft.rrn.isEmpty ? "Add a register number to print it" : "Prints \(draft.rrn), \(Int(draft.sheetPayload.watermark.opacity))% opacity"
        case .sections: draft.defaultLayout.map { "Custom, \($0.sections.count) sections" } ?? "Programming lab"
        case .subjects: "\(model.folders?.count ?? 0) subjects, layout for each"
        }
    }

    static let styles: [(id: String, name: String, note: String)] = [
        ("apple", "Modern", "Apple-style, clean, neutral"),
        ("soft", "Soft", "Warm, frosted, rounded"),
        ("material", "Material", "Tonal, flat, Android-like"),
        ("classic", "Classic", "Flat, crisp, original"),
    ]

    var body: some View {
        NavigationStack(path: $path) {
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    Text("Settings")
                        .font(Typeface.display(38))
                        .tracking(-0.6)
                        .foregroundStyle(Palette.ink)
                        .padding(.horizontal, 4)
                        .padding(.top, 12)
                        .accessibilityAddTraits(.isHeader)
                    Text("Defaults for every new record")
                        .font(Typeface.text(13))
                        .foregroundStyle(Palette.inkSoft)
                        .padding(.horizontal, 4)
                        .padding(.top, 6)
                        .padding(.bottom, 24)

                    VStack(alignment: .leading, spacing: 24) {
                        ForEach(groups, id: \.name) { g in
                            VStack(alignment: .leading, spacing: 6) {
                                Text(g.name)
                                    .font(.system(size: 14, design: .serif).italic())
                                    .foregroundStyle(Palette.inkSoft)
                                    .padding(.horizontal, 4)
                                VStack(spacing: 0) {
                                    ForEach(Array(g.pages.enumerated()), id: \.element) { i, page in
                                        if i > 0 { DashedRule() }
                                        NavigationLink(value: page) { row(page) }
                                            .buttonStyle(SettingsRowStyle())
                                    }
                                }
                                .settingsCard()
                            }
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, dirty ? 120 : 40)
            }
            .background { GraphPaper() }
            .toolbar(.hidden, for: .navigationBar)
            .navigationDestination(for: Page.self) { page in
                SettingsPage(page: page, note: note(page), draft: $draft)
            }
        }
        .safeAreaInset(edge: .bottom) {
            if dirty { saveBar.transition(.move(edge: .bottom).combined(with: .opacity)) }
        }
        .animation(.snappy, value: dirty)
        .onAppear { draft = model.settings }
        .onChange(of: model.settings) { _, s in draft = s }
    }

    private func row(_ page: Page) -> some View {
        HStack(spacing: 14) {
            Image(systemName: page.icon).font(.system(size: 21)).foregroundStyle(Palette.accent).frame(width: 26)
            VStack(alignment: .leading, spacing: 2) {
                Text(page.label).font(Typeface.display(18)).foregroundStyle(Palette.ink)
                Text(note(page)).font(Typeface.text(12.5)).foregroundStyle(Palette.inkSoft).lineLimit(1)
            }
            Spacer(minLength: 0)
            Image(systemName: "chevron.right").font(.system(size: 13, weight: .bold)).foregroundStyle(Palette.inkSoft.opacity(0.4))
        }
        .padding(.leading, 20)
        .padding(.trailing, 16)
        .frame(minHeight: 66)
        .contentShape(.rect)
    }

    private var saveBar: some View {
        HStack(spacing: 8) {
            Button("Discard") { draft = model.settings }
                .font(Typeface.text(14, weight: .semibold))
                .foregroundStyle(Palette.inkSoft)
                .padding(.horizontal, 16)
                .frame(minHeight: 44)
            Button { model.saveSettings(draft) } label: {
                Text("Save settings").font(Typeface.text(15, weight: .semibold)).frame(maxWidth: .infinity, minHeight: 44)
            }
            .buttonStyle(.primary)
        }
        .padding(6)
        .background(.white, in: .rect(cornerRadius: 18, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).strokeBorder(Palette.line))
        .shadow(color: Palette.ink.opacity(0.3), radius: 20, y: 12)
        .padding(.horizontal, 16)
        .padding(.bottom, 8)
    }
}

/// Pressed rows get a tint and the accent tick on their left edge, like the web's `before:` bar.
struct SettingsRowStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .background(Palette.accentSoft.opacity(configuration.isPressed ? 0.5 : 0))
            .overlay(alignment: .leading) {
                Capsule().fill(Palette.accent).frame(width: 3).padding(.vertical, 12).opacity(configuration.isPressed ? 1 : 0)
            }
    }
}

struct DashedRule: View {
    var body: some View {
        Line().stroke(Palette.line, style: StrokeStyle(lineWidth: 1, dash: [4, 3])).frame(height: 1)
    }
    struct Line: Shape {
        func path(in rect: CGRect) -> Path { Path { $0.move(to: .init(x: 0, y: 0.5)); $0.addLine(to: .init(x: rect.width, y: 0.5)) } }
    }
}

extension View {
    func settingsCard() -> some View {
        background(.white, in: .rect(cornerRadius: 16, style: .continuous))
            .clipShape(.rect(cornerRadius: 16, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(Palette.line))
            .shadow(color: Palette.ink.opacity(0.14), radius: 16, y: 12)
    }
}

// MARK: - Pages

struct SettingsPage: View {
    @Environment(AppModel.self) private var model
    let page: SettingsView.Page
    let note: String
    @Binding var draft: AppSettings
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text(page.label).font(Typeface.display(30)).tracking(-0.4).foregroundStyle(Palette.ink).padding(.horizontal, 4)
                Text(note).font(Typeface.text(13)).foregroundStyle(Palette.inkSoft).padding(.horizontal, 4).padding(.bottom, 14)
                VStack(alignment: .leading, spacing: 22) { content }
                    .padding(16)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .settingsCard()
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 140)
        }
        .background { GraphPaper() }
        .navigationBarTitleDisplayMode(.inline)
    }

    @ViewBuilder private var content: some View {
        switch page {
        case .account: account
        case .plan: PlanSettingsPage()
        case .appearance: appearance
        case .app: app
        case .record: record
        case .heading: heading
        case .ai: AISettingsPage(draft: $draft)
        case .watermark: WatermarkPanel(payload: $draft.sheetPayload)
        case .sections:
            Block("Default record sections", hint: "Every new record starts with these sections, unless its subject has its own layout.") {
                SectionTemplateEditor(value: $draft.defaultLayout)
            }
        case .subjects: SubjectsSettingsPage()
        }
    }

    private var account: some View { AccountSettingsPage(draft: $draft) }

    private var appearance: some View {
        Block("Interface style", hint: "This app keeps its own look; the style applies to the web app on every device you sign in from.") {
            LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
                ForEach(SettingsView.styles, id: \.id) { s in
                    let on = draft.uiStyle == s.id
                    Button { draft.uiStyle = s.id } label: {
                        VStack(alignment: .leading, spacing: 2) {
                            StylePreview(id: s.id).padding(.bottom, 8)
                            Text(s.name).font(Typeface.text(13, weight: .bold)).foregroundStyle(Palette.ink)
                            Text(s.note).font(Typeface.text(11)).foregroundStyle(Palette.inkSoft.opacity(0.75)).lineLimit(2, reservesSpace: true)
                        }
                        .padding(12)
                        .background(on ? Palette.accentSoft.opacity(0.4) : .white, in: .rect(cornerRadius: 16, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(on ? Palette.accent : Palette.line, lineWidth: on ? 1.5 : 1))
                    }
                    .buttonStyle(.pressable)
                    .accessibilityAddTraits(on ? .isSelected : [])
                }
            }
        }
    }

    private var app: some View {
        Group {
            Block("Version") {
                Text(Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0")
                    .font(Typeface.text(15)).foregroundStyle(Palette.ink)
            }
            Divider()
            Block("Where records are kept") {
                Text(model.cloud
                     ? "In your account, synced with the web app. Sign in on any device to open them."
                     : "Demo mode: records stay on this phone. Add a GoogleService-Info.plist to the build to sync with your account.")
                    .font(Typeface.text(14)).foregroundStyle(Palette.inkSoft)
            }
        }
    }

    private var record: some View {
        Group {
            Block("Document font", hint: "Used for the whole record in the preview and the PDF.") {
                Picker("Document font", selection: Binding(get: { draft.font }, set: { draft.font = $0 })) {
                    ForEach(AppSettings.fonts, id: \.value) { Text($0.label).tag($0.value) }
                }
                .pickerStyle(.menu)
                .tint(Palette.ink)
                .frame(maxWidth: .infinity, alignment: .leading)
                .fieldBackground(focused: false)
            }
            Divider()
            Block("Record format") {
                FormatPanel(payload: $draft.sheetPayload)
            }
            Divider()
            Block("Page border", hint: "The frame drawn around every page.") {
                PageBorderPanel(payload: $draft.sheetPayload)
            }
        }
    }

    private var heading: some View {
        Group {
        Block("Title table height", hint: "The box with the exercise number, date and title at the top of page one.") {
            HStack {
                Text("\(draft.headerHeight.formatted(.number.precision(.fractionLength(0...1)))) mm")
                    .font(Typeface.mono(15, weight: .medium)).foregroundStyle(Palette.ink).monospacedDigit()
                Spacer()
                Stepper("Title table height", value: Binding(get: { draft.headerHeight }, set: { draft.headerHeight = $0 }), in: 14...60, step: 1)
                    .labelsHidden()
            }
        }
        Divider()
        Block("Lines and title", hint: "Tap a line in the diagram to restyle it.") {
            HeadingPanel(payload: $draft.sheetPayload)
        }
        }
    }
}

struct Block<Content: View>: View {
    let title: String
    var hint: String?
    @ViewBuilder let content: () -> Content

    init(_ title: String, hint: String? = nil, @ViewBuilder content: @escaping () -> Content) {
        self.title = title
        self.hint = hint
        self.content = content
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(title).font(Typeface.display(15)).foregroundStyle(Palette.ink)
            content()
            if let hint { Text(hint).font(Typeface.text(12)).foregroundStyle(Palette.inkSoft.opacity(0.75)) }
        }
    }
}

struct InputField: View {
    let placeholder: String
    @Binding var text: String
    var keyboard: UIKeyboardType = .default
    @FocusState private var focused: Bool

    var body: some View {
        TextField(placeholder, text: $text)
            .font(Typeface.text(16))
            .foregroundStyle(Palette.ink)
            .keyboardType(keyboard)
            .autocorrectionDisabled()
            .focused($focused)
            .fieldBackground(focused: focused)
    }
}

/// Miniature of each web interface style, as on the web's style picker.
struct StylePreview: View {
    let id: String
    var body: some View {
        let rounded = id != "classic"
        HStack(alignment: .bottom, spacing: 6) {
            RoundedRectangle(cornerRadius: rounded ? 10 : 5).fill(.white).frame(maxWidth: 40)
                .shadow(color: Palette.ink.opacity(rounded ? 0.18 : 0), radius: 5, y: 3)
                .overlay(RoundedRectangle(cornerRadius: rounded ? 10 : 5).strokeBorder(Palette.line.opacity(rounded ? 0 : 1)))
            VStack(alignment: .leading, spacing: 4) {
                Spacer()
                RoundedRectangle(cornerRadius: 3).fill(Palette.ink.opacity(0.1)).frame(height: 5)
                RoundedRectangle(cornerRadius: rounded ? 6 : 3).fill(Palette.accent).frame(width: 34, height: 11)
            }
            .padding(6)
            .background(.white, in: .rect(cornerRadius: rounded ? 10 : 5))
            .shadow(color: Palette.ink.opacity(rounded ? 0.18 : 0), radius: 5, y: 3)
        }
        .padding(8)
        .frame(height: 64)
        .background(background, in: .rect(cornerRadius: rounded ? 14 : 8))
    }

    private var background: AnyShapeStyle {
        switch id {
        case "soft": AnyShapeStyle(LinearGradient(colors: [Palette.accentSoft, Palette.canvas, Palette.sage], startPoint: .topLeading, endPoint: .bottomTrailing))
        case "material": AnyShapeStyle(Color(hex: 0xF6EFE6))
        case "apple": AnyShapeStyle(Color(hex: 0xF5F5F7))
        default: AnyShapeStyle(Color(hex: 0xF3F4F6))
        }
    }
}
