import SwiftUI

/// The record form (RecordEditorPanel): Record details, then each section of the layout in print order.
/// Sections fold like the web accordion; a dot marks the ones with something in them.
struct RecordForm: View {
    @Environment(AppModel.self) private var model
    @Binding var payload: RecordPayload
    @Binding var folderId: String?
    @State private var open: Set<String> = ["details"]
    var onRun: () -> Void = {}
    @State private var generating: String?

    var body: some View {
        ScrollView {
            LazyVStack(spacing: 12) {
                details
                SheetSetupCard(payload: $payload)
                if payload.isCustom { customSections } else { standardSections }
                section("result", payload.isCustom ? payload.resultTitle : "Result", filled: !payload["result"].isBlank) {
                    TextArea(text: field("result"), placeholder: "Conclude in a sentence or two.")
                }
            }
            .padding(.horizontal, 12)
            .padding(.top, 12)
            .padding(.bottom, 48)
            .frame(maxWidth: 640)
            .frame(maxWidth: .infinity)
        }
        .scrollDismissesKeyboard(.interactively)
    }

    private func field(_ key: String) -> Binding<String> {
        Binding(get: { payload[key] }, set: { payload[key] = $0 })
    }

    private func sectionValue(_ id: String) -> Binding<String> {
        Binding(get: { payload.sectionValue(id) }, set: { payload.setSectionValue(id, $0) })
    }

    // MARK: Record details

    private var details: some View {
        section("details", "Record details", filled: !payload["title"].isBlank || !payload["exercise_number"].isBlank) {
            VStack(alignment: .leading, spacing: 14) {
                HStack(spacing: 10) {
                    Labeled("Register number") { InputField(placeholder: "e.g. 24007160106", text: field("rrn"), keyboard: .numbersAndPunctuation) }
                    Labeled("Exercise no.") { InputField(placeholder: "Ex: 2", text: field("exercise_number"), keyboard: .numbersAndPunctuation) }
                        .frame(maxWidth: 112)
                }
                Labeled("Date") {
                    HStack {
                        DatePicker("Date", selection: dateBinding, displayedComponents: .date)
                            .labelsHidden()
                        Spacer()
                        if payload["date"].isBlank {
                            Button("Today") { payload["date"] = RecordPayload.today() }.font(Typeface.text(13, weight: .semibold))
                        }
                    }
                }
                Labeled("Title") { InputField(placeholder: "Binary search using recursion", text: field("title")) }
                if model.user != nil {
                    Labeled("Subject") {
                        Picker("Subject", selection: $folderId) {
                            Text("No subject").tag(String?.none)
                            ForEach(model.folders ?? []) { Text($0.name).tag(Optional($0.id)) }
                        }
                        .pickerStyle(.menu)
                        .tint(Palette.ink)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .fieldBackground(focused: false)
                    }
                }
                if !payload.isCustom {
                    VStack(spacing: 0) {
                        toggle("Aim & algorithm", "Off prints both headings with blank space to write by hand. Text stays saved.",
                               isOn: Binding(get: { !payload.flag("hide_aim_algorithm", default: false) }, set: { payload.setFlag("hide_aim_algorithm", !$0) }))
                        Divider()
                        toggle("Review questions", "Print the questions and answers before the result.",
                               isOn: Binding(get: { payload.flag("review_questions_enabled", default: true) }, set: { payload.setFlag("review_questions_enabled", $0) }))
                        Divider()
                        toggle("Manual calculation", "Blank ruled lines to work by hand, before the result.",
                               isOn: Binding(get: { payload.flag("manual_calculation_enabled", default: false) }, set: { payload.setFlag("manual_calculation_enabled", $0) }))
                    }
                    .padding(.horizontal, 12)
                    .background(Color.black.opacity(0.03), in: .rect(cornerRadius: 14, style: .continuous))
                }
            }
        }
    }

    private var dateBinding: Binding<Date> {
        Binding(
            get: {
                let f = DateFormatter(); f.dateFormat = "yyyy-MM-dd"
                return f.date(from: payload["date"]) ?? .now
            },
            set: {
                let f = DateFormatter(); f.dateFormat = "yyyy-MM-dd"
                payload["date"] = f.string(from: $0)
            }
        )
    }

    private func toggle(_ title: String, _ hint: String, isOn: Binding<Bool>) -> some View {
        Toggle(isOn: isOn) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(Typeface.text(14, weight: .semibold)).foregroundStyle(Palette.ink)
                Text(hint).font(Typeface.text(11.5)).foregroundStyle(Palette.inkSoft.opacity(0.8))
            }
        }
        .tint(Palette.accent)
        .padding(.vertical, 10)
    }

    // MARK: Programming-lab layout

    @ViewBuilder private var standardSections: some View {
        section("aim", "Aim", index: "01", filled: !payload["aim"].isBlank) {
            TextArea(text: field("aim"), placeholder: "State what this experiment sets out to do.")
        }
        section("algorithm", "Algorithm", index: "02", filled: !payload["algorithm"].isBlank) {
            TextArea(text: field("algorithm"), placeholder: "Write the steps, one per line.")
        }
        section("code", "Source code", index: "03", filled: !payload["source_code"].isBlank) {
            TextArea(text: field("source_code"), placeholder: "Paste or type your program.", code: true)
        }
        section("output", "Output", index: "04", filled: !payload["output"].isBlank || !payload.outputImages.isEmpty) {
            VStack(alignment: .leading, spacing: 12) {
                TextArea(text: field("output"), placeholder: "Paste what the program printed.", code: true)
                Button { onRun() } label: {
                    Label("Run the code", systemImage: "play.fill").font(Typeface.text(13, weight: .semibold))
                        .padding(.horizontal, 12).frame(minHeight: 38).background(Palette.ink.opacity(0.06), in: .capsule).foregroundStyle(Palette.ink)
                }
                .buttonStyle(.pressable)
                OutputImagesEditor(payload: $payload, section: nil, firstBlock: true)
            }
        }
        if payload.flag("review_questions_enabled", default: true) {
            section("review", "Review questions", filled: !payload["review_questions"].isBlank) {
                TextArea(text: field("review_questions"), placeholder: "Write each question with its answer.")
            }
        }
        if payload.flag("manual_calculation_enabled", default: false) {
            section("manual", "Manual calculation", filled: false) {
                LineCount(value: Binding(get: { payload.manualLines }, set: { payload.manualLines = $0 }))
            }
        }
    }

    // MARK: Custom layout

    @ViewBuilder private var customSections: some View {
        ForEach(Array(payload.sections.enumerated()), id: \.element.id) { i, s in
            let index = String(format: "%02d", i + 1)
            switch s.kind {
            case .lines:
                section(s.id, s.title, index: index, filled: false) {
                    Text("\(s.lines) blank lines to write by hand.").font(Typeface.text(13)).foregroundStyle(Palette.inkSoft)
                }
            case .codeoutput:
                section(s.id, s.title, index: index, filled: !payload.sectionValue(s.id).isBlank) {
                    VStack(alignment: .leading, spacing: 14) {
                        ForEach(0..<s.pairs, id: \.self) { p in
                            let ids = s.pairIds(p), titles = s.pairTitles(p)
                            Labeled(titles.code) { TextArea(text: sectionValue(ids.code), placeholder: "Type or paste. Spacing is kept.", code: true) }
                            Labeled(titles.out) { TextArea(text: sectionValue(ids.out), placeholder: "Paste what the program printed. Optional.", code: true) }
                            OutputImagesEditor(payload: $payload, section: ids.out, firstBlock: i == firstOutputIndex && p == 0)
                        }
                        HStack(spacing: 8) {
                            Button { setPairs(s.id, s.pairs + 1) } label: { Label("Add a program", systemImage: "plus") }
                                .disabled(s.pairs >= 10)
                            if s.pairs > 1 {
                                Button(role: .destructive) { setPairs(s.id, s.pairs - 1) } label: { Label("Remove last", systemImage: "minus") }
                            }
                            Spacer()
                            Button { Task { await generateAll(s.id) } } label: {
                                if generating == s.id { ProgressView() } else { Label("Run all", systemImage: "play.rectangle") }
                            }
                            .disabled(generating != nil)
                            .accessibilityLabel("Run every program and make a terminal screenshot of each output")
                        }
                        .font(Typeface.text(13, weight: .semibold))
                    }
                }
            case .output:
                section(s.id, s.title, index: index, filled: !payload.sectionValue(s.id).isBlank) {
                    VStack(alignment: .leading, spacing: 12) {
                        TextArea(text: sectionValue(s.id), placeholder: "Write this section.")
                        OutputImagesEditor(payload: $payload, section: s.id, firstBlock: i == firstOutputIndex)
                    }
                }
            default:
                section(s.id, s.title, index: index, filled: !payload.sectionValue(s.id).isBlank) {
                    TextArea(text: sectionValue(s.id), placeholder: s.kind == .code ? "Type or paste. Spacing is kept." : "Write this section.", code: s.kind == .code)
                }
            }
        }
    }

    private var firstOutputIndex: Int { payload.sections.firstIndex { $0.kind == .output || $0.kind == .codeoutput } ?? -1 }

    private func setPairs(_ id: String, _ n: Int) {
        guard var list = payload.record["sections"]?.array, let i = list.firstIndex(where: { $0["id"]?.string == id }) else { return }
        list[i]["pairs"] = .number(Double(min(10, max(1, n))))
        payload.record["sections"] = .array(list)
    }

    private func generateAll(_ id: String) async {
        generating = id
        defer { generating = nil }
        let identity: [String: Any] = [
            "user": UserDefaults.standard.string(forKey: "recordlab.terminal.user") ?? "student",
            "host": UserDefaults.standard.string(forKey: "recordlab.terminal.host") ?? "lab-pc",
            "dir": UserDefaults.standard.string(forKey: "recordlab.terminal.dir") ?? "record",
        ]
        do {
            let out = try await WebBridge.shared.call(
                "return await RL.generateAll(record, id, remote, identity);",
                ["record": payload.record.any, "id": id, "remote": UserDefaults.standard.string(forKey: "recordlab.run-remote") ?? "", "identity": identity]
            ) as? [String: Any]
            guard let out else { return }
            let total = (out["total"] as? Int) ?? 0, made = (out["made"] as? Int) ?? 0, failed = (out["failed"] as? Int) ?? 0
            if total == 0 { return model.show("Add a program first.") }
            payload.record = JSONValue(any: out["record"])
            model.show(failed > 0 ? "Output made for \(made) of \(total) programs. \(failed) had errors."
                                  : "Output screenshots made for \(made) program\(made == 1 ? "" : "s").")
        } catch {
            model.show("A program could not be run.")
        }
    }

    // MARK: Accordion

    private func section<C: View>(_ id: String, _ title: String, index: String? = nil, filled: Bool, @ViewBuilder content: @escaping () -> C) -> some View {
        AccordionCard(title: title, index: index, filled: filled, isOpen: Binding(
            get: { open.contains(id) },
            set: { if $0 { open.insert(id) } else { open.remove(id) } }
        ), content: content)
    }
}

struct AccordionCard<C: View>: View {
    let title: String
    let index: String?
    let filled: Bool
    @Binding var isOpen: Bool
    @ViewBuilder let content: () -> C

    var body: some View {
        VStack(spacing: 0) {
            Button { withAnimation(.snappy(duration: 0.3)) { isOpen.toggle() } } label: {
                HStack(spacing: 12) {
                    if let index {
                        Text(index).font(Typeface.mono(11, weight: .medium)).foregroundStyle(Palette.caption)
                    }
                    Text(title).font(Typeface.display(17)).foregroundStyle(Palette.ink)
                    if filled {
                        Circle().fill(Palette.accent).frame(width: 6, height: 6).accessibilityLabel("Has content")
                    }
                    Spacer(minLength: 0)
                    Image(systemName: "chevron.down")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(Palette.inkSoft.opacity(0.6))
                        .rotationEffect(.degrees(isOpen ? 180 : 0))
                }
                .padding(.horizontal, 16)
                .frame(minHeight: 56)
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityAddTraits(.isHeader)
            .accessibilityHint(isOpen ? "Collapse" : "Expand")

            if isOpen {
                content()
                    .padding(.horizontal, 16)
                    .padding(.bottom, 16)
                    .transition(.opacity.combined(with: .move(edge: .top)))
            }
        }
        .background(.white, in: .rect(cornerRadius: 20, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .strokeBorder(isOpen ? Color(hex: 0xEABF98, alpha: 0.7) : Palette.line)
        )
        .clipShape(.rect(cornerRadius: 20, style: .continuous))
        .shadow(color: Palette.ink.opacity(isOpen ? 0.06 : 0.03), radius: isOpen ? 8 : 2, y: 2)
    }
}

struct Labeled<C: View>: View {
    let label: String
    @ViewBuilder let content: () -> C
    init(_ label: String, @ViewBuilder content: @escaping () -> C) { self.label = label; self.content = content }
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label).font(Typeface.text(12, weight: .semibold)).foregroundStyle(Palette.inkSoft)
            content()
        }
    }
}

/// Auto-growing text area (AutoTextarea). Code keeps spacing and turns off autocorrect.
struct TextArea: View {
    @Binding var text: String
    let placeholder: String
    var code = false
    @FocusState private var focused: Bool

    var body: some View {
        TextField(placeholder, text: $text, axis: .vertical)
            .font(code ? Typeface.mono(14) : Typeface.text(16))
            .lineLimit(3...)
            .foregroundStyle(Palette.ink)
            .autocorrectionDisabled(code)
            .textInputAutocapitalization(code ? .never : .sentences)
            .focused($focused)
            .fieldBackground(focused: focused)
    }
}

struct LineCount: View {
    @Binding var value: Int
    var body: some View {
        HStack {
            Text("\(value) lines").font(Typeface.text(15, weight: .semibold)).foregroundStyle(Palette.ink).monospacedDigit()
            Spacer()
            Stepper("Manual calculation size", value: $value, in: 5...80, step: 5).labelsHidden()
        }
    }
}
