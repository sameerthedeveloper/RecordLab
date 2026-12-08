import SwiftUI
import UIKit

// MARK: - Model (ports of lib/types.ts resolvers and lib/recordFormat.ts)

/// One border line (HeaderLine / PageBorderSide). `style == "none"` means off.
struct BorderLine: Equatable {
    var style: String
    var width: Double
    var color: String

    static let styles = ["solid", "double", "dashed", "dotted", "none"]
    static let off = BorderLine(style: "none", width: 1, color: "#111827")
    var isOn: Bool { style != "none" }

    /// resolveHeaderLine / resolveSide: invalid fields fall back to `base`; double lines never go under 3px.
    static func resolve(_ json: JSONValue?, base: BorderLine, min lo: Double, max hi: Double) -> BorderLine {
        let style = styles.contains(json?["style"]?.string ?? "") ? json!["style"]!.string! : base.style
        let raw = json?["width"]?.number ?? base.width
        let width = Swift.min(hi, Swift.max(lo, raw.isFinite ? raw : base.width))
        let c = json?["color"]?.string ?? ""
        let color = c.range(of: "^#[0-9a-fA-F]{6}$", options: .regularExpression) != nil ? c : base.color
        return BorderLine(style: style, width: style == "double" ? Swift.max(3, width) : width, color: color)
    }

    var json: JSONValue { .object(["style": .string(style), "width": .number(width), "color": .string(color)]) }
}

enum HeaderLineName: String, CaseIterable {
    case top, bottom, left, right, insideH, insideV
    static let outer: [HeaderLineName] = [.top, .bottom, .left, .right]
    static let inner: [HeaderLineName] = [.insideH, .insideV]
}

enum SheetGeometry {
    static let contentWidth = 176.0
    static let minHeaderWidth = 40.0
    static let padX = 17.0
    static let padY = 18.0
    static let swatches = ["#111827", "#c2410c", "#1d4ed8", "#15803d", "#6b7280"]
}

extension RecordPayload {
    var headerLayout: JSONValue {
        get { record["headerLayout"] ?? .object(["x": .number(0), "y": .number(0), "width": .number(176), "height": .number(21.2)]) }
        set { record["headerLayout"] = newValue }
    }

    /// resolveHeaderBorders: the legacy single-border fields are the base for every line.
    var headerBorders: [HeaderLineName: BorderLine] {
        let h = headerLayout
        let base = BorderLine.resolve(
            .object(["style": h["borderStyle"] ?? .null, "width": h["borderWidth"] ?? .null, "color": h["borderColor"] ?? .null]),
            base: BorderLine(style: "solid", width: 1, color: "#111827"), min: 0.5, max: 4)
        var out: [HeaderLineName: BorderLine] = [:]
        for n in HeaderLineName.allCases { out[n] = BorderLine.resolve(h["borders"]?[n.rawValue], base: base, min: 0.5, max: 4) }
        return out
    }

    mutating func setHeaderBorders(_ b: [HeaderLineName: BorderLine]) {
        var obj: [String: JSONValue] = [:]
        for (k, v) in b { obj[k.rawValue] = v.json }
        headerLayout["borders"] = .object(obj)
    }

    var headerUnderline: (line: BorderLine, gap: Double) {
        let u = headerLayout["underline"]
        let line = BorderLine.resolve(u, base: BorderLine(style: "none", width: 1, color: "#6b7280"), min: 0.5, max: 4)
        let gap = u?["gap"]?.number ?? 4
        return (line, min(20, max(0, gap.isFinite ? gap : 4)))
    }

    mutating func setHeaderUnderline(_ line: BorderLine, gap: Double) {
        var j = line.json
        j["gap"] = .number(gap)
        headerLayout["underline"] = j
    }

    /// resolveTitlePos: centre on the standard sheet, left on the college sheet.
    var titlePos: (x: Double, y: Double) {
        let h = headerLayout
        let x = h["titleX"]?.number.map { min(100, max(0, $0)) } ?? (isCollege ? 0 : 50)
        let y = h["titleY"]?.number.map { min(10, max(-10, $0)) } ?? 0
        return (x, y)
    }

    /// "None", "Box", "All" or "Custom" (describeHeaderBorders).
    var headerPreset: String {
        let b = headerBorders
        let outerOn = HeaderLineName.outer.allSatisfy { b[$0]!.isOn }
        let innerOn = HeaderLineName.inner.allSatisfy { b[$0]!.isOn }
        let outerOff = HeaderLineName.outer.allSatisfy { !b[$0]!.isOn }
        let innerOff = HeaderLineName.inner.allSatisfy { !b[$0]!.isOn }
        if outerOff && innerOff { return "None" }
        if outerOn && innerOff { return "Box" }
        if outerOn && innerOn { return "All" }
        return "Custom"
    }

    // Page border

    static let pageSides = ["top", "right", "bottom", "left"]

    var pageBorder: (sides: [String: BorderLine], inset: [String: Double], radius: Double) {
        let pb = record["pageBorder"]
        var sides: [String: BorderLine] = [:]
        var inset: [String: Double] = [:]
        for s in Self.pageSides {
            sides[s] = BorderLine.resolve(pb?[s], base: BorderLine(style: "solid", width: 1, color: "#111827"), min: 0.5, max: 6)
            let i = pb?["inset"]?[s]?.number ?? 8
            inset[s] = min(20, max(0, i.isFinite ? i : 8))
        }
        let r = pb?["radius"]?.number ?? 0
        return (sides, inset, min(20, max(0, r.isFinite ? r : 0)))
    }

    mutating func setPageBorder(sides: [String: BorderLine], inset: [String: Double], radius: Double) {
        var obj: [String: JSONValue] = [:]
        for s in Self.pageSides { obj[s] = sides[s]!.json }
        obj["inset"] = .object(inset.mapValues { .number($0) })
        obj["radius"] = .number(radius)
        record["pageBorder"] = .object(obj)
        // The college heading block hugs the border: move it with it.
        if isCollege { applyCollegeGeometry() }
    }

    mutating func resetPageBorder() {
        let side = BorderLine(style: "solid", width: 1, color: "#111827")
        setPageBorder(sides: Dictionary(uniqueKeysWithValues: Self.pageSides.map { ($0, side) }),
                      inset: Dictionary(uniqueKeysWithValues: Self.pageSides.map { ($0, 8.0) }), radius: 0)
    }

    /// collegeGeometry: flush with the (variable) page border.
    private mutating func applyCollegeGeometry() {
        let inset = pageBorder.inset
        headerLayout["x"] = .number(inset["left"]! - SheetGeometry.padX)
        headerLayout["y"] = .number(inset["top"]! - SheetGeometry.padY)
        headerLayout["width"] = .number(210 - inset["left"]! - inset["right"]!)
    }

    /// formatPatch: the format flag plus the heading geometry and borders that go with it.
    mutating func applyFormat(_ format: String) {
        let underline = headerLayout["underline"]
        record["format"] = .string(format)
        if format == "college" {
            let solid = BorderLine(style: "solid", width: 1, color: "#111827").json
            let none: JSONValue = .object(["style": .string("none")])
            headerLayout = .object([
                "x": .number(-9), "y": .number(-10), "width": .number(194), "height": .number(28),
                "borders": .object(["top": none, "left": none, "right": none, "insideH": none, "bottom": solid, "insideV": solid]),
                "underline": none,
            ])
            applyCollegeGeometry()
        } else {
            var h: [String: JSONValue] = ["x": .number(0), "y": .number(0), "width": .number(176), "height": .number(21.2)]
            if let underline { h["underline"] = underline }
            headerLayout = .object(h)
        }
    }

    // Watermark

    mutating func setWatermark(_ key: String, _ value: JSONValue) {
        var w = json["watermark"] ?? .object([:])
        w[key] = value
        json["watermark"] = w
    }
}

extension Color {
    init(hexString: String) {
        let v = UInt32(hexString.dropFirst(), radix: 16) ?? 0x111827
        self.init(hex: v)
    }

    var hexString: String {
        var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
        UIColor(self).getRed(&r, green: &g, blue: &b, alpha: &a)
        let c = { (v: CGFloat) in Int((min(1, max(0, v)) * 255).rounded()) }
        return String(format: "#%02x%02x%02x", c(r), c(g), c(b))
    }
}

private func hexBinding(_ get: @escaping () -> String, _ set: @escaping (String) -> Void) -> Binding<Color> {
    Binding(get: { Color(hexString: get()) }, set: { set($0.hexString) })
}

private func strokeStyle(_ line: BorderLine) -> StrokeStyle {
    switch line.style {
    case "dashed": StrokeStyle(lineWidth: line.width, dash: [line.width * 3, line.width * 2])
    case "dotted": StrokeStyle(lineWidth: line.width, lineCap: .round, dash: [0.1, line.width * 2])
    default: StrokeStyle(lineWidth: line.style == "double" ? 1 : line.width)
    }
}

// MARK: - Sheet setup card

/// SheetSetup.tsx: format, heading table, page border and watermark, one panel at a time.
struct SheetSetupCard: View {
    @Binding var payload: RecordPayload
    @State private var tab = "format"

    private var tabs: [(id: String, label: String, value: String, icon: String)] {
        [
            ("format", "Format", payload.isCollege ? "College sheet" : "Standard", "rectangle.split.1x2"),
            ("heading", "Heading", "Borders: \(payload.headerPreset)", "tablecells"),
            ("border", "Border", describeBorder, "square.dashed"),
            ("watermark", "Watermark", payload.watermarkText.isEmpty ? "No register no. yet" : "\(Int(payload.watermark.size))px · \(Int(payload.watermark.opacity))%", "seal"),
        ]
    }

    private var describeBorder: String {
        let b = payload.pageBorder
        let sides = RecordPayload.pageSides.map { b.sides[$0]! }
        if sides.allSatisfy({ !$0.isOn }) { return "None" }
        let insets = RecordPayload.pageSides.map { b.inset[$0]! }
        if !sides.allSatisfy({ $0 == sides[0] }) || !insets.allSatisfy({ $0 == insets[0] }) { return "Custom" }
        return "\(sides[0].style.capitalized) \(sides[0].width.clean)px · \(insets[0].clean)mm"
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            VStack(alignment: .leading, spacing: 2) {
                Text("Sheet setup").font(Typeface.display(17)).foregroundStyle(Palette.ink)
                Text("How the page looks when printed. Applies to this record.")
                    .font(Typeface.text(12)).foregroundStyle(Palette.inkSoft.opacity(0.8))
            }
            LazyVGrid(columns: [GridItem(.flexible(), spacing: 8), GridItem(.flexible(), spacing: 8)], spacing: 8) {
                ForEach(tabs, id: \.id) { t in
                    let on = tab == t.id
                    Button { withAnimation(.snappy(duration: 0.25)) { tab = t.id } } label: {
                        VStack(alignment: .leading, spacing: 2) {
                            Label(t.label, systemImage: t.icon).font(Typeface.text(12.5, weight: .semibold))
                            Text(t.value).font(Typeface.text(11)).lineLimit(1)
                                .foregroundStyle(on ? Palette.accentInk.opacity(0.8) : Palette.inkSoft.opacity(0.65))
                        }
                        .foregroundStyle(on ? Palette.accentInk : Palette.inkSoft)
                        .frame(maxWidth: .infinity, minHeight: 50, alignment: .leading)
                        .padding(.horizontal, 10)
                        .background(on ? Palette.accentSoft : .white, in: .rect(cornerRadius: 12, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(on ? Palette.accent.opacity(0.5) : Palette.line))
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(on ? .isSelected : [])
                }
            }
            Group {
                switch tab {
                case "format": FormatPanel(payload: $payload)
                case "heading": HeadingPanel(payload: $payload)
                case "border": PageBorderPanel(payload: $payload)
                default: WatermarkPanel(payload: $payload)
                }
            }
            .padding(.top, 2)
        }
        .padding(16)
        .background(.white, in: .rect(cornerRadius: 20, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(Palette.line))
        .shadow(color: Palette.ink.opacity(0.03), radius: 2, y: 2)
    }
}

extension Double {
    /// 1 → "1", 1.5 → "1.5".
    var clean: String { truncatingRemainder(dividingBy: 1) == 0 ? String(Int(self)) : String(format: "%g", self) }
}

// MARK: Shared controls

private struct Segmented: View {
    let options: [(id: String, label: String)]
    let selected: String?
    var disabled = false
    let pick: (String) -> Void

    var body: some View {
        HStack(spacing: 3) {
            ForEach(options, id: \.id) { o in
                let on = selected == o.id
                Button { pick(o.id) } label: {
                    Text(o.label).font(Typeface.text(12, weight: .semibold))
                        .frame(maxWidth: .infinity, minHeight: 34)
                        .foregroundStyle(on ? .white : Palette.inkSoft)
                        .background(on ? Palette.accent : .clear, in: .rect(cornerRadius: 9, style: .continuous))
                        .contentShape(.rect)
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(on ? .isSelected : [])
            }
        }
        .padding(3)
        .background(Palette.paper, in: .rect(cornerRadius: 12, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(Palette.line))
        .disabled(disabled)
        .opacity(disabled ? 0.4 : 1)
    }
}

private struct ValueSlider: View {
    let label: String
    let value: String
    @Binding var number: Double
    let range: ClosedRange<Double>
    var step: Double = 1

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            HStack {
                Text(label).font(Typeface.text(12, weight: .semibold)).foregroundStyle(Palette.inkSoft)
                Spacer()
                Text(value).font(Typeface.mono(11.5, weight: .medium)).foregroundStyle(Palette.inkSoft)
            }
            Slider(value: $number, in: range, step: step).tint(Palette.accent)
                .accessibilityLabel(label).accessibilityValue(value)
        }
    }
}

private struct ColorRow: View {
    let label: String
    @Binding var hex: String

    var body: some View {
        HStack(spacing: 8) {
            ForEach(SheetGeometry.swatches, id: \.self) { c in
                let on = hex.lowercased() == c
                Button { hex = c } label: {
                    Circle().fill(Color(hexString: c)).frame(width: 26, height: 26)
                        .overlay(Circle().strokeBorder(on ? Palette.accent : .white, lineWidth: 2))
                        .shadow(color: on ? Palette.accent.opacity(0.3) : Palette.line, radius: on ? 3 : 0.5)
                        .frame(width: 34, height: 34)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("\(label) \(c)")
            }
            Spacer()
            ColorPicker(label, selection: hexBinding({ hex }, { hex = $0 }), supportsOpacity: false).labelsHidden()
        }
    }
}

private struct Note: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View { Text(text).font(Typeface.text(11.5)).foregroundStyle(Palette.inkSoft.opacity(0.7)).fixedSize(horizontal: false, vertical: true) }
}

private struct SubLabel: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View { Text(text).font(Typeface.text(12, weight: .semibold)).foregroundStyle(Palette.inkSoft) }
}

private struct Inset<C: View>: View {
    @ViewBuilder let content: () -> C
    var body: some View {
        VStack(alignment: .leading, spacing: 12, content: content)
            .padding(12)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Palette.paper.opacity(0.6), in: .rect(cornerRadius: 12, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(Palette.line))
    }
}

// MARK: Format

struct FormatPanel: View {
    @Binding var payload: RecordPayload

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 12) {
                option("standard", "Standard", "Boxed heading table")
                option("college", "College sheet", "Heading flush to the border")
            }
            Note("College sheet puts EX / DATE and the title in a block that runs edge to edge across the top of page 1, like a printed lab sheet.")
        }
    }

    private func option(_ id: String, _ name: String, _ note: String) -> some View {
        let active = (payload["format"].isEmpty ? "standard" : payload["format"]) == id
        return Button { payload.applyFormat(id) } label: {
            VStack(alignment: .leading, spacing: 2) {
                FormatThumb(college: id == "college").frame(maxWidth: .infinity).padding(.bottom, 8)
                Text(name).font(Typeface.text(13, weight: .bold)).foregroundStyle(Palette.ink)
                Text(note).font(Typeface.text(11)).foregroundStyle(Palette.inkSoft.opacity(0.7)).lineLimit(2, reservesSpace: true)
            }
            .padding(12)
            .background(active ? Palette.accentSoft.opacity(0.4) : .white, in: .rect(cornerRadius: 16, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(active ? Palette.accent : Palette.line, lineWidth: active ? 2 : 1))
        }
        .buttonStyle(.pressable)
        .accessibilityAddTraits(active ? .isSelected : [])
    }
}

private struct FormatThumb: View {
    let college: Bool
    var body: some View {
        ZStack(alignment: .top) {
            RoundedRectangle(cornerRadius: 3).fill(.white).shadow(color: .black.opacity(0.08), radius: 1, y: 1)
            RoundedRectangle(cornerRadius: 3).strokeBorder(Palette.line)
            ZStack(alignment: .topLeading) {
                Rectangle().strokeBorder(Palette.ink.opacity(0.5), lineWidth: 1)
                if college {
                    HStack(spacing: 0) {
                        Rectangle().fill(.clear).frame(width: 15).overlay(alignment: .trailing) { Rectangle().fill(Palette.ink.opacity(0.6)).frame(width: 1) }
                        Spacer()
                    }
                    .frame(height: 14)
                    .overlay(alignment: .bottom) { Rectangle().fill(Palette.ink.opacity(0.6)).frame(height: 1) }
                } else {
                    HStack(spacing: 0) {
                        Rectangle().fill(.clear).frame(width: 13).overlay(alignment: .trailing) { Rectangle().fill(Palette.ink.opacity(0.6)).frame(width: 1) }
                        Spacer()
                    }
                    .frame(height: 11)
                    .overlay(Rectangle().strokeBorder(Palette.ink.opacity(0.6), lineWidth: 1))
                    .padding(.horizontal, 4).padding(.top, 5)
                }
                VStack(alignment: .leading, spacing: 3) {
                    ForEach([1.0, 0.8, 1.0, 0.6], id: \.self) { w in
                        Capsule().fill(Palette.ink.opacity(0.15)).frame(width: 42 * w, height: 2)
                    }
                }
                .padding(.leading, 5).padding(.top, 24)
            }
            .padding(4)
        }
        .frame(width: 60, height: 84)
        .accessibilityHidden(true)
    }
}

// MARK: Heading

struct HeadingPanel: View {
    @Binding var payload: RecordPayload
    @State private var pen = BorderLine(style: "solid", width: 1, color: "#111827")
    @State private var penReady = false

    private var penLine: BorderLine { BorderLine(style: pen.style, width: pen.style == "double" ? max(3, pen.width) : pen.width, color: pen.color) }

    var body: some View {
        let h = payload.headerLayout
        let width = min(SheetGeometry.contentWidth, max(SheetGeometry.minHeaderWidth, h["width"]?.number ?? SheetGeometry.contentWidth))
        let maxX = max(0, SheetGeometry.contentWidth - width)
        let x = min(maxX, max(0, h["x"]?.number ?? 0))
        let tp = payload.titlePos

        VStack(alignment: .leading, spacing: 16) {
            VStack(alignment: .leading, spacing: 8) {
                SubLabel("Move title text")
                Segmented(options: [("0", "Left"), ("50", "Center"), ("100", "Right")],
                          selected: [0.0, 50, 100].first { abs(tp.x - $0) < 1 }.map { String(Int($0)) }) {
                    payload.headerLayout["titleX"] = .number(Double($0)!)
                }
                HStack(spacing: 14) {
                    ValueSlider(label: "Left to right", value: "\(Int(tp.x.rounded()))%", number: num("titleX", tp.x), range: 0...100)
                    ValueSlider(label: "Up / down", value: "\(tp.y > 0 ? "+" : "")\(tp.y.clean)mm", number: num("titleY", tp.y), range: -10...10, step: 0.5)
                }
                Note("Moves only the title text. Word snaps it to left, centre or right.")
            }

            VStack(alignment: .leading, spacing: 8) {
                SubLabel("Move heading")
                Segmented(options: [("l", "Left"), ("c", "Center"), ("r", "Right")],
                          selected: maxX == 0 ? nil : abs(x) < 0.5 ? "l" : abs(x - maxX / 2) < 0.5 ? "c" : abs(x - maxX) < 0.5 ? "r" : nil,
                          disabled: maxX == 0) { id in
                    payload.headerLayout["x"] = .number(id == "l" ? 0 : id == "c" ? maxX / 2 : maxX)
                }
                HStack(spacing: 14) {
                    ValueSlider(label: "Width", value: "\(Int(width.rounded()))mm", number: Binding(get: { width }, set: { w in
                        payload.headerLayout["width"] = .number(w)
                        payload.headerLayout["x"] = .number(min(x, max(0, SheetGeometry.contentWidth - w)))
                    }), range: SheetGeometry.minHeaderWidth...SheetGeometry.contentWidth)
                    ValueSlider(label: "Position", value: "\(Int(x.rounded()))mm", number: num("x", x), range: 0...max(1, maxX))
                        .disabled(maxX == 0).opacity(maxX == 0 ? 0.4 : 1)
                }
                Note("Narrow the table to slide it left or right. Works with no borders too.")
            }

            HStack(alignment: .top, spacing: 14) {
                VStack(alignment: .leading, spacing: 6) {
                    BorderDiagram(borders: payload.headerBorders, toggle: toggle)
                    Note("Tap an edge to draw or erase it with the pen.").frame(width: 170, alignment: .leading)
                }
                VStack(alignment: .leading, spacing: 6) {
                    SubLabel("Setting")
                    Segmented(options: [("None", "None"), ("Box", "Box"), ("All", "All")], selected: payload.headerPreset, pick: applyPreset)
                    Note(presetNote)
                    Button("Apply pen to all lines", action: restyleAll)
                        .font(Typeface.text(12, weight: .semibold)).foregroundStyle(Palette.inkSoft)
                        .padding(.horizontal, 10).padding(.vertical, 7)
                        .background(.white, in: .rect(cornerRadius: 9)).overlay(RoundedRectangle(cornerRadius: 9).strokeBorder(Palette.line))
                        .buttonStyle(.pressable)
                }
            }

            Inset {
                Text("Pen").font(Typeface.mono(10.5, weight: .medium)).foregroundStyle(Palette.accent)
                Segmented(options: [("solid", "Solid"), ("double", "Double"), ("dashed", "Dashed"), ("dotted", "Dotted")], selected: pen.style) { pen.style = $0 }
                ValueSlider(label: "Thickness", value: "\(penLine.width.clean)px", number: $pen.width, range: 0.5...4, step: 0.5)
                ColorRow(label: "Pen colour", hex: $pen.color)
            }

            underlineCard
        }
        .onAppear {
            guard !penReady else { return }
            penReady = true
            if let first = HeaderLineName.allCases.compactMap({ payload.headerBorders[$0] }).first(where: \.isOn) { pen = first }
        }
    }

    private var presetNote: String {
        switch payload.headerPreset {
        case "Custom": "Custom: edges set one by one."
        case "None": "No lines around the table."
        case "Box": "Outer box only."
        default: "Box plus the two inside dividers."
        }
    }

    private func num(_ key: String, _ current: Double) -> Binding<Double> {
        Binding(get: { current }, set: { payload.headerLayout[key] = .number($0) })
    }

    private func toggle(_ name: HeaderLineName) {
        var b = payload.headerBorders
        let cur = b[name]!
        b[name] = cur.isOn && cur == penLine ? .off : penLine
        payload.setHeaderBorders(b)
    }

    private func applyPreset(_ kind: String) {
        var b = payload.headerBorders
        for n in HeaderLineName.allCases {
            let on = kind == "All" || (kind == "Box" && HeaderLineName.outer.contains(n))
            b[n] = on ? penLine : .off
        }
        payload.setHeaderBorders(b)
    }

    private func restyleAll() {
        var b = payload.headerBorders
        for n in HeaderLineName.allCases where b[n]!.isOn { b[n] = penLine }
        payload.setHeaderBorders(b)
    }

    @ViewBuilder private var underlineCard: some View {
        let u = payload.headerUnderline
        Inset {
            Toggle(isOn: Binding(get: { u.line.isOn }, set: { on in
                var l = u.line; l.style = on ? "solid" : "none"
                payload.setHeaderUnderline(l, gap: u.gap)
            })) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Line under heading").font(Typeface.mono(10.5, weight: .medium)).foregroundStyle(Palette.accent)
                    Note("A full-width rule below the table, separate from its borders.")
                }
            }
            .tint(Palette.accent)
            if u.line.isOn {
                Segmented(options: [("solid", "Solid"), ("double", "Double"), ("dashed", "Dashed"), ("dotted", "Dotted")], selected: u.line.style) { s in
                    var l = u.line; l.style = s; payload.setHeaderUnderline(l, gap: u.gap)
                }
                ValueSlider(label: "Thickness", value: "\(u.line.width.clean)px", number: Binding(get: { u.line.width }, set: { w in
                    var l = u.line; l.width = w; payload.setHeaderUnderline(l, gap: u.gap)
                }), range: 0.5...4, step: 0.5)
                ColorRow(label: "Underline colour", hex: Binding(get: { u.line.color }, set: { c in
                    var l = u.line; l.color = c; payload.setHeaderUnderline(l, gap: u.gap)
                }))
                ValueSlider(label: "Space below the table", value: "\(u.gap.clean)mm", number: Binding(get: { u.gap }, set: { g in
                    payload.setHeaderUnderline(u.line, gap: g)
                }), range: 0...20, step: 0.5)
            }
        }
    }
}

/// The 28% / 72% two-cell title table; each edge is a hit zone.
private struct BorderDiagram: View {
    let borders: [HeaderLineName: BorderLine]
    let toggle: (HeaderLineName) -> Void
    private let w = 140.0, h = 64.0

    var body: some View {
        let split = w * 0.28
        ZStack(alignment: .topLeading) {
            HStack(spacing: 0) {
                VStack(spacing: 0) {
                    Text("EX NO").frame(maxHeight: .infinity)
                    Text("DATE").frame(maxHeight: .infinity)
                }
                .frame(width: split)
                Text("TITLE").font(.system(size: 9, weight: .bold)).frame(maxWidth: .infinity)
            }
            .font(.system(size: 8, weight: .bold))
            .foregroundStyle(Palette.inkSoft.opacity(0.4))
            .frame(width: w, height: h)

            line(.top, from: .zero, to: CGPoint(x: w, y: 0))
            line(.bottom, from: CGPoint(x: 0, y: h), to: CGPoint(x: w, y: h))
            line(.left, from: .zero, to: CGPoint(x: 0, y: h))
            line(.right, from: CGPoint(x: w, y: 0), to: CGPoint(x: w, y: h))
            line(.insideV, from: CGPoint(x: split, y: 0), to: CGPoint(x: split, y: h))
            line(.insideH, from: CGPoint(x: 0, y: h / 2), to: CGPoint(x: split, y: h / 2))

            hit(.top, CGRect(x: 0, y: -11, width: w, height: 22))
            hit(.bottom, CGRect(x: 0, y: h - 11, width: w, height: 22))
            hit(.left, CGRect(x: -11, y: 0, width: 22, height: h))
            hit(.right, CGRect(x: w - 11, y: 0, width: 22, height: h))
            hit(.insideV, CGRect(x: split - 11, y: 11, width: 22, height: h - 22))
            hit(.insideH, CGRect(x: 11, y: h / 2 - 11, width: split - 22, height: 22))
        }
        .frame(width: w, height: h)
        .padding(15)
        .background(Color(hex: 0xFDFCF8), in: .rect(cornerRadius: 10))
        .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(Palette.line))
    }

    private func line(_ n: HeaderLineName, from a: CGPoint, to b: CGPoint) -> some View {
        let l = borders[n]!
        return Path { p in p.move(to: a); p.addLine(to: b) }
            .stroke(l.isOn ? Color(hexString: l.color) : Color(hex: 0xD9D2BF),
                    style: l.isOn ? strokeStyle(BorderLine(style: l.style, width: min(4, l.width), color: l.color)) : StrokeStyle(lineWidth: 1, dash: [3, 2]))
            .allowsHitTesting(false)
    }

    private func hit(_ n: HeaderLineName, _ r: CGRect) -> some View {
        Button { toggle(n) } label: { Color.clear.contentShape(.rect) }
            .buttonStyle(.plain)
            .frame(width: r.width, height: r.height)
            .offset(x: r.minX, y: r.minY)
            .accessibilityLabel("\(n.label) border")
            .accessibilityValue(borders[n]!.isOn ? "On" : "Off")
    }
}

private extension HeaderLineName {
    var label: String {
        switch self {
        case .top: "Top"; case .bottom: "Bottom"; case .left: "Left"; case .right: "Right"
        case .insideH: "Inside horizontal"; case .insideV: "Inside vertical"
        }
    }
}

// MARK: Page border

struct PageBorderPanel: View {
    @Binding var payload: RecordPayload

    var body: some View {
        let pb = payload.pageBorder
        let shown = pb.sides["top"]!
        let mixed = RecordPayload.pageSides.contains { pb.sides[$0] != shown }
        let insetMixed = RecordPayload.pageSides.contains { pb.inset[$0] != pb.inset["top"] }
        let off = !shown.isOn

        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 16) {
                PageThumb(line: shown, inset: pb.inset["top"]!, radius: pb.radius)
                VStack(alignment: .leading, spacing: 4) {
                    SubLabel("Border around every page")
                    Note(mixed ? "Sides differ now. Changing anything here sets all four." : "Changes apply to all four sides.")
                }
            }
            VStack(alignment: .leading, spacing: 6) {
                SubLabel("Line style")
                Segmented(options: BorderLine.styles.map { ($0, $0.capitalized) }, selected: mixed ? nil : shown.style) { s in setSide { $0.style = s } }
            }
            VStack(alignment: .leading, spacing: 10) {
                ValueSlider(label: "Thickness", value: "\(shown.width.clean)px", number: Binding(get: { shown.width }, set: { w in setSide { $0.width = w } }), range: 0.5...6, step: 0.5)
                ColorRow(label: "Border colour", hex: Binding(get: { shown.color }, set: { c in setSide { $0.color = c } }))
            }
            .disabled(off).opacity(off ? 0.4 : 1)
            ValueSlider(label: "Distance from page edge", value: insetMixed ? "mixed" : "\(pb.inset["top"]!.clean)mm",
                        number: Binding(get: { pb.inset["top"]! }, set: { v in
                            payload.setPageBorder(sides: pb.sides, inset: Dictionary(uniqueKeysWithValues: RecordPayload.pageSides.map { ($0, v) }), radius: pb.radius)
                        }), range: 0...20, step: 0.5)
            VStack(alignment: .leading, spacing: 4) {
                ValueSlider(label: "Corner radius", value: "\(pb.radius.clean)mm", number: Binding(get: { pb.radius }, set: { r in
                    payload.setPageBorder(sides: pb.sides, inset: pb.inset, radius: r)
                }), range: 0...20)
                Note("Word (.docx) can't round corners and caps the edge distance at about 11mm; the PDF follows exactly.")
            }
            Button { payload.resetPageBorder() } label: {
                Label("Reset to default", systemImage: "arrow.counterclockwise").font(Typeface.text(12, weight: .semibold))
            }
            .foregroundStyle(Palette.inkSoft)
            .padding(.horizontal, 10).padding(.vertical, 7)
            .background(.white, in: .rect(cornerRadius: 9)).overlay(RoundedRectangle(cornerRadius: 9).strokeBorder(Palette.line))
            .buttonStyle(.pressable)
        }
    }

    private func setSide(_ change: (inout BorderLine) -> Void) {
        let pb = payload.pageBorder
        var sides = pb.sides
        for s in RecordPayload.pageSides {
            var l = sides[s]!
            change(&l)
            if l.style == "double" { l.width = max(3, l.width) }
            sides[s] = l
        }
        payload.setPageBorder(sides: sides, inset: pb.inset, radius: pb.radius)
    }
}

private struct PageThumb: View {
    let line: BorderLine
    let inset: Double
    let radius: Double

    var body: some View {
        // 84pt wide for 210mm: 0.4 scale like the web thumbnail.
        let mm = 84.0 / 210.0
        ZStack {
            RoundedRectangle(cornerRadius: 2).fill(.white).shadow(color: .black.opacity(0.08), radius: 1, y: 1)
            if line.isOn {
                RoundedRectangle(cornerRadius: radius * mm * 1.5)
                    .stroke(Color(hexString: line.color), style: strokeStyle(BorderLine(style: line.style, width: min(2, line.width), color: line.color)))
                    .padding(inset * mm * 1.5)
            }
            VStack(alignment: .leading, spacing: 5) {
                Capsule().fill(Palette.ink.opacity(0.1)).frame(width: 44, height: 3)
                Capsule().fill(Palette.ink.opacity(0.1)).frame(width: 33, height: 3)
                Capsule().fill(Palette.ink.opacity(0.1)).frame(width: 22, height: 3)
            }
            .frame(maxHeight: .infinity, alignment: .top).padding(.top, 24)
        }
        .frame(width: 84, height: 118)
        .overlay(RoundedRectangle(cornerRadius: 2).strokeBorder(Palette.line))
        .accessibilityHidden(true)
    }
}

// MARK: Watermark

struct WatermarkPanel: View {
    @Binding var payload: RecordPayload

    var body: some View {
        let w = payload.watermark
        let sample = payload.watermarkText.isEmpty ? "24007160106" : payload.watermarkText

        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 12) {
                ZStack {
                    RoundedRectangle(cornerRadius: 3).fill(.white).shadow(color: .black.opacity(0.08), radius: 1, y: 1)
                    Rectangle().strokeBorder(Palette.ink.opacity(0.3)).padding(6)
                    Text(sample)
                        .font(.custom(Self.iosFont(w.font), size: max(6, w.size * 120 / 794)).bold())
                        .foregroundStyle(Color(hexString: w.color))
                        .opacity(min(1, w.opacity / 100 * 1.6))
                        .fixedSize()
                        .rotationEffect(.degrees(w.rotation))
                }
                .frame(width: 120, height: 170)
                .clipped()
                .overlay(RoundedRectangle(cornerRadius: 3).strokeBorder(Palette.line))
                .accessibilityHidden(true)
                Note("Your register number is printed faintly across every page. This is how it will sit on the sheet.")
            }
            .padding(12)
            .background(Palette.paper.opacity(0.6), in: .rect(cornerRadius: 12, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(Palette.line))

            Labeled("Font family") {
                Picker("Font family", selection: Binding(get: { w.font }, set: { payload.setWatermark("font", .string($0)) })) {
                    ForEach(AppSettings.fonts, id: \.value) { Text($0.label).tag($0.value) }
                }
                .pickerStyle(.menu).tint(Palette.ink)
                .frame(maxWidth: .infinity, alignment: .leading)
                .fieldBackground(focused: false)
            }
            HStack(spacing: 12) {
                stepper("Size (px)", value: w.size, range: 20...200, step: 2, key: "size")
                stepper("Rotation (°)", value: w.rotation, range: -180...180, step: 5, key: "rotation")
            }
            ValueSlider(label: "Opacity", value: "\(Int(w.opacity))%", number: Binding(get: { w.opacity }, set: { payload.setWatermark("opacity", .number($0)) }), range: 1...50)
            HStack {
                SubLabel("Color")
                Spacer()
                ColorPicker("Watermark colour", selection: hexBinding({ w.color }, { payload.setWatermark("color", .string($0)) }), supportsOpacity: false)
                    .labelsHidden()
            }
        }
    }

    private func stepper(_ label: String, value: Double, range: ClosedRange<Double>, step: Double, key: String) -> some View {
        Labeled(label) {
            HStack {
                Text(value.clean).font(Typeface.text(15, weight: .semibold)).monospacedDigit().foregroundStyle(Palette.ink)
                Spacer(minLength: 4)
                Stepper(label, value: Binding(get: { value }, set: { payload.setWatermark(key, .number(min(range.upperBound, max(range.lowerBound, $0)))) }),
                        in: range, step: step).labelsHidden()
            }
            .padding(.leading, 12).padding(.vertical, 4).padding(.trailing, 4)
            .background(.white, in: .rect(cornerRadius: 12)).overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(Palette.line))
        }
    }

    static func iosFont(_ css: String) -> String {
        switch AppSettings.fonts.first(where: { $0.value == css })?.label ?? "Arial" {
        case "Calibri": "Helvetica"
        case "Times New Roman": "Times New Roman"
        case "Courier New": "Courier New"
        case "Georgia": "Georgia"
        case "Impact": "Impact"
        case "Trebuchet MS": "Trebuchet MS"
        case "Verdana": "Verdana"
        default: "Arial"
        }
    }
}
