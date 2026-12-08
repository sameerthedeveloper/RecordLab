import SwiftUI

/// The PWA's "lab notebook" palette (app/globals.css :root), so the native app reads as the same product.
enum Palette {
    static let paper = Color(hex: 0xFAF7F0)
    static let surface = Color.white
    static let canvas = Color(hex: 0xEFEDE7)
    static let ink = Color(hex: 0x1C2B33)
    static let inkSoft = Color(hex: 0x4B5A63)
    static let line = Color(hex: 0xE5DECB)
    static let caption = Color(hex: 0x9A8F77)
    static let accent = Color(hex: 0xC2410C)
    static let accentTop = Color(hex: 0xD4500F)
    static let accentSoft = Color(hex: 0xFDE8D8)
    static let accentInk = Color(hex: 0x7C2D12)
    static let sage = Color(hex: 0xDFE9E6)
    static let danger = Color(hex: 0xB42318)
}

extension Color {
    init(hex: UInt32, alpha: Double = 1) {
        self.init(
            .sRGB,
            red: Double((hex >> 16) & 0xFF) / 255,
            green: Double((hex >> 8) & 0xFF) / 255,
            blue: Double(hex & 0xFF) / 255,
            opacity: alpha
        )
    }
}

/// Source Serif 4 on the web; New York (the system serif) is its native counterpart. Inter maps to SF.
enum Typeface {
    static func display(_ size: CGFloat, weight: Font.Weight = .bold) -> Font {
        .system(size: size, weight: weight, design: .serif)
    }
    static func text(_ size: CGFloat, weight: Font.Weight = .regular) -> Font {
        .system(size: size, weight: weight)
    }
    static func mono(_ size: CGFloat, weight: Font.Weight = .regular) -> Font {
        .system(size: size, weight: weight, design: .monospaced)
    }
}

// MARK: - Surfaces

/// `.app-canvas`: warm peach wash top-left, sage wash bottom-right, over the canvas grey.
struct AppCanvas: View {
    var body: some View {
        GeometryReader { geo in
            ZStack {
                Palette.canvas
                RadialGradient(
                    colors: [Palette.accentSoft.opacity(0.75), .clear],
                    center: UnitPoint(x: 0.08, y: -0.1),
                    startRadius: 0,
                    endRadius: max(geo.size.width, geo.size.height) * 0.9
                )
                RadialGradient(
                    colors: [Palette.sage.opacity(0.8), .clear],
                    center: UnitPoint(x: 1, y: 1),
                    startRadius: 0,
                    endRadius: max(geo.size.width, geo.size.height) * 0.8
                )
            }
        }
        .ignoresSafeArea()
    }
}

/// `.editor-surface` / Settings screen: paper with a faint 22pt graph-paper grid.
struct GraphPaper: View {
    var spacing: CGFloat = 22
    var opacity: Double = 0.04
    var body: some View {
        Canvas { ctx, size in
            var path = Path()
            var x: CGFloat = 0
            while x <= size.width { path.move(to: .init(x: x, y: 0)); path.addLine(to: .init(x: x, y: size.height)); x += spacing }
            var y: CGFloat = 0
            while y <= size.height { path.move(to: .init(x: 0, y: y)); path.addLine(to: .init(x: size.width, y: y)); y += spacing }
            ctx.stroke(path, with: .color(Palette.ink.opacity(opacity)), lineWidth: 1)
        }
        .background(Palette.paper)
        .ignoresSafeArea()
    }
}

/// `.ui-panel`: 28pt corners, white at 90%, hairline edge, long soft shadow.
struct PanelModifier: ViewModifier {
    var radius: CGFloat = 28
    func body(content: Content) -> some View {
        content
            .background(.white.opacity(0.9), in: .rect(cornerRadius: radius, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: radius, style: .continuous).strokeBorder(.black.opacity(0.06)))
            .shadow(color: Palette.ink.opacity(0.04), radius: 1, y: 1)
            .shadow(color: Palette.ink.opacity(0.16), radius: 22, y: 14)
    }
}

/// `.ui-card`: plainer white card used inside lists.
struct CardModifier: ViewModifier {
    var radius: CGFloat = 24
    func body(content: Content) -> some View {
        content
            .background(.white, in: .rect(cornerRadius: radius, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: radius, style: .continuous).strokeBorder(.black.opacity(0.05)))
            .shadow(color: Palette.ink.opacity(0.1), radius: 14, y: 8)
    }
}

extension View {
    func panel(radius: CGFloat = 28) -> some View { modifier(PanelModifier(radius: radius)) }
    func card(radius: CGFloat = 24) -> some View { modifier(CardModifier(radius: radius)) }
}

// MARK: - Buttons

/// `.ui-primary`: terracotta pill with a top-lit gradient and a warm drop shadow.
struct PrimaryButtonStyle: ButtonStyle {
    var radius: CGFloat = 999
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .foregroundStyle(.white)
            .background(
                LinearGradient(colors: [Palette.accentTop, Palette.accent], startPoint: .top, endPoint: .bottom),
                in: .rect(cornerRadius: radius, style: .continuous)
            )
            .overlay(alignment: .top) {
                RoundedRectangle(cornerRadius: radius, style: .continuous)
                    .strokeBorder(LinearGradient(colors: [.white.opacity(0.25), .clear], startPoint: .top, endPoint: .center))
            }
            .shadow(color: Palette.accent.opacity(0.55), radius: 10, y: 6)
            .scaleEffect(configuration.isPressed ? 0.985 : 1)
            .brightness(configuration.isPressed ? -0.03 : 0)
            .animation(.snappy(duration: 0.18), value: configuration.isPressed)
    }
}

/// Panels that act as buttons shrink a touch on press, like `active:scale-[0.98]`.
struct PressableStyle: ButtonStyle {
    var scale: CGFloat = 0.98
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? scale : 1)
            .animation(.snappy(duration: 0.18), value: configuration.isPressed)
    }
}

extension ButtonStyle where Self == PrimaryButtonStyle {
    static var primary: PrimaryButtonStyle { PrimaryButtonStyle() }
}

extension ButtonStyle where Self == PressableStyle {
    static var pressable: PressableStyle { PressableStyle() }
}

/// `.ui-input`: soft grey well that turns white with an accent ring on focus.
struct FieldBackground: ViewModifier {
    var focused: Bool
    func body(content: Content) -> some View {
        content
            .padding(12)
            .background(focused ? Color.white : Color.black.opacity(0.04), in: .rect(cornerRadius: 14, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .strokeBorder(focused ? Palette.accent.opacity(0.5) : .clear)
            )
            .background(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .fill(Palette.accent.opacity(focused ? 0.15 : 0))
                    .padding(-4)
            )
            .animation(.easeOut(duration: 0.2), value: focused)
    }
}

extension View {
    func fieldBackground(focused: Bool) -> some View { modifier(FieldBackground(focused: focused)) }
}
