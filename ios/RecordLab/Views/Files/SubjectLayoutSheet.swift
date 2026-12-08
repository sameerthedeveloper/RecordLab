import SwiftUI

/// SectionTemplateEditor.tsx: pick a department preset, then rename, reorder, add or remove sections.
/// `value == nil` is the original programming-lab layout.
struct SectionTemplateEditor: View {
    @Environment(AppModel.self) private var model
    @Binding var value: SectionTemplate?
    @State private var chosen: String?

    private var active: String? { value == nil ? "programming" : chosen }
    private var suggested: String? { SectionPreset.suggested(department: model.settings.department) }

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            VStack(alignment: .leading, spacing: 8) {
                Text("Start from your department").font(Typeface.text(12, weight: .semibold)).foregroundStyle(Palette.inkSoft)
                ForEach(SectionPreset.all) { p in presetRow(p) }
                if value != nil {
                    Text("Picking a preset replaces the list below. Edit it freely afterwards.")
                        .font(Typeface.text(11.5)).foregroundStyle(Palette.inkSoft.opacity(0.7))
                }
            }

            if let template = value {
                sectionList(template)
            } else {
                VStack(alignment: .leading, spacing: 4) {
                    Text("This layout prints").font(Typeface.text(12, weight: .semibold)).foregroundStyle(Palette.inkSoft)
                    Text("Aim · Algorithm · Source code · Output · Review questions · Result").font(Typeface.text(12.5)).foregroundStyle(Palette.inkSoft)
                    Text("Pick another preset above to build and edit your own sections.").font(Typeface.text(11.5)).foregroundStyle(Palette.inkSoft.opacity(0.7))
                }
                .padding(12)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(Palette.paper.opacity(0.6), in: .rect(cornerRadius: 12))
                .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(Palette.line))
            }
        }
    }

    private func presetRow(_ p: SectionPreset) -> some View {
        let on = p.id == active
        return Button {
            chosen = p.id
            value = p.build?()
        } label: {
            HStack(alignment: .top, spacing: 10) {
                Image(systemName: on ? "checkmark.circle.fill" : "circle")
                    .foregroundStyle(on ? Palette.accent : Palette.inkSoft.opacity(0.4))
                    .font(.system(size: 17))
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 6) {
                        Text(p.name).font(Typeface.text(13.5, weight: .semibold)).foregroundStyle(Palette.ink)
                        if p.id == suggested {
                            Text("Suggested").font(Typeface.text(10, weight: .semibold)).foregroundStyle(Palette.accentInk)
                                .padding(.horizontal, 6).padding(.vertical, 2).background(Palette.accentSoft, in: .capsule)
                        }
                    }
                    Text(p.note).font(Typeface.text(11.5)).foregroundStyle(Palette.inkSoft.opacity(0.75)).multilineTextAlignment(.leading)
                }
                Spacer(minLength: 0)
            }
            .padding(12)
            .background(on ? Palette.accentSoft.opacity(0.5) : .white, in: .rect(cornerRadius: 12, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(on ? Palette.accent : Palette.line))
        }
        .buttonStyle(.pressable)
        .accessibilityAddTraits(on ? .isSelected : [])
    }

    private func set(_ change: (inout SectionTemplate) -> Void) {
        guard var t = value else { return }
        change(&t)
        value = t
    }

    @ViewBuilder private func sectionList(_ t: SectionTemplate) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Sections, in print order (\(t.sections.count)/\(SectionTemplate.maxSections))")
                .font(Typeface.text(12, weight: .semibold)).foregroundStyle(Palette.inkSoft)
            ForEach(Array(t.sections.enumerated()), id: \.element.id) { i, s in
                VStack(alignment: .leading, spacing: 8) {
                    HStack(spacing: 4) {
                        Text(String(format: "%02d", i + 1)).font(Typeface.mono(10.5, weight: .semibold)).foregroundStyle(Palette.accent).frame(width: 22)
                        TextField("Section title", text: Binding(get: { s.title }, set: { v in set { $0.sections[i].title = String(v.prefix(60)) } }))
                            .font(Typeface.text(15)).padding(.horizontal, 10).frame(minHeight: 40)
                            .background(.white, in: .rect(cornerRadius: 9)).overlay(RoundedRectangle(cornerRadius: 9).strokeBorder(Palette.line))
                        iconButton("arrow.up", "Move up", disabled: i == 0) { set { $0.sections.swapAt(i, i - 1) } }
                        iconButton("arrow.down", "Move down", disabled: i == t.sections.count - 1) { set { $0.sections.swapAt(i, i + 1) } }
                        iconButton("trash", "Remove \(s.title)", tint: Palette.danger) { set { $0.sections.remove(at: i) } }
                    }
                    HStack(spacing: 10) {
                        Picker("\(s.title) holds", selection: Binding(get: { s.kind }, set: { k in
                            set { $0.sections[i].kind = k; $0.sections[i].lines = k == .lines ? ($0.sections[i].lines ?? 20) : nil }
                        })) {
                            ForEach(SectionTemplate.kindLabel, id: \.0) { Text($0.1).tag($0.0) }
                        }
                        .pickerStyle(.menu).tint(Palette.ink)
                        if s.kind == .lines {
                            Stepper("\(s.lines ?? 20) lines", value: Binding(get: { s.lines ?? 20 }, set: { v in set { $0.sections[i].lines = v } }), in: 1...SectionTemplate.maxLines)
                                .font(Typeface.text(13, weight: .semibold)).foregroundStyle(Palette.inkSoft)
                        }
                    }
                    .padding(.leading, 22)
                }
                .padding(10)
                .background(.white, in: .rect(cornerRadius: 12, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(Palette.line))
            }
            Button { set { $0.sections.append(.init(id: SectionTemplate.newId(), title: "New section", kind: .text)) } } label: {
                Label("Add a section", systemImage: "plus").font(Typeface.text(13, weight: .semibold))
                    .frame(maxWidth: .infinity, minHeight: 44)
                    .foregroundStyle(Palette.accent)
                    .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(Palette.accent.opacity(0.5), style: StrokeStyle(lineWidth: 1, dash: [5, 4])))
            }
            .disabled(t.sections.count >= SectionTemplate.maxSections)
            Labeled("Closing section is called") {
                InputField(placeholder: "Result", text: Binding(get: { t.resultTitle }, set: { v in set { $0.resultTitle = String(v.prefix(40)) } }))
            }
            .padding(.top, 6)
            Text("Always printed last, e.g. Result or Conclusion.").font(Typeface.text(11.5)).foregroundStyle(Palette.inkSoft.opacity(0.7))
        }
    }

    private func iconButton(_ icon: String, _ label: String, disabled: Bool = false, tint: Color = Palette.inkSoft, action: @escaping () -> Void) -> some View {
        Button(action: { withAnimation(.snappy(duration: 0.2)) { action() } }) {
            Image(systemName: icon).font(.system(size: 14, weight: .semibold)).foregroundStyle(tint).frame(width: 36, height: 40).contentShape(.rect)
        }
        .buttonStyle(.plain)
        .disabled(disabled).opacity(disabled ? 0.3 : 1)
        .accessibilityLabel(label)
    }
}

/// SubjectLayouts.tsx row, as a sheet: which layout records in this subject start with.
struct SubjectLayoutSheet: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let folder: Folder
    @State private var mode: Folder.LayoutMode
    @State private var template: SectionTemplate?
    @State private var saving = false

    init(folder: Folder) {
        self.folder = folder
        _mode = State(initialValue: folder.layoutMode)
        _template = State(initialValue: folder.template)
    }

    private var suggested: SectionPreset? { SectionPreset.suggested(subject: folder.name).flatMap { id in SectionPreset.all.first { $0.id == id } } }
    private var dirty: Bool { mode != folder.layoutMode || (mode == .custom && template != folder.template) }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    if let suggested, mode == .default {
                        HStack(spacing: 12) {
                            Text("\u{201C}\(folder.name)\u{201D} looks like a \(suggested.name) subject.")
                                .font(Typeface.text(13)).foregroundStyle(Palette.accentInk)
                            Spacer(minLength: 0)
                            Button("Use it") {
                                if let build = suggested.build { mode = .custom; template = build() } else { mode = .programming }
                            }
                            .font(Typeface.text(13, weight: .semibold))
                            .buttonStyle(.primary)
                        }
                        .padding(12)
                        .background(Palette.accentSoft.opacity(0.4), in: .rect(cornerRadius: 12))
                        .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(Palette.accent.opacity(0.3)))
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        Text("Layout for records in this subject").font(Typeface.text(12, weight: .semibold)).foregroundStyle(Palette.inkSoft)
                        Picker("Layout", selection: Binding(get: { mode }, set: pick)) {
                            Text("Follow default").tag(Folder.LayoutMode.default)
                            Text("Programming lab").tag(Folder.LayoutMode.programming)
                            Text("Custom").tag(Folder.LayoutMode.custom)
                        }
                        .pickerStyle(.segmented)
                        Text(note).font(Typeface.text(11.5)).foregroundStyle(Palette.inkSoft.opacity(0.7))
                    }

                    if mode == .custom {
                        SectionTemplateEditor(value: Binding(get: { template }, set: { t in
                            // Choosing the programming preset inside the editor means the original layout.
                            if t == nil { mode = .programming } else { template = t }
                        }))
                    }
                }
                .padding(18)
            }
            .background(Palette.canvas)
            .navigationTitle(folder.name)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button(saving ? "Saving…" : "Save") {
                        saving = true
                        Task {
                            if await model.setFolderLayout(folder, mode: mode, template: template) { dismiss() }
                            saving = false
                        }
                    }
                    .disabled(!dirty || saving)
                }
            }
        }
    }

    private var note: String {
        switch mode {
        case .default: "Uses the default layout from Settings, so changing that changes this subject too."
        case .programming: "Aim, Algorithm, Source code, Output, Review questions and Result."
        case .custom: "Pick a department, then rename, reorder or add the sections below."
        }
    }

    private func pick(_ next: Folder.LayoutMode) {
        mode = next
        if next == .custom && template == nil {
            template = model.settings.defaultLayout ?? SectionPreset.all[1].build!()
        }
    }
}
