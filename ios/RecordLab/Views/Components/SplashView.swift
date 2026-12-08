import SwiftUI

/// Launch sequence built from the app icon itself: the record sheet lands on the slate, its ruled lines
/// write themselves in, the orange check stamps it done, then the wordmark settles underneath.
/// The static launch screen is the same slate, so the hand-off from iOS is seamless.
struct SplashView: View {
    /// Called once the sequence has played; the root view waits for this and for sign-in to resolve.
    var onFinish: () -> Void

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var sheetIn = false
    @State private var lines = 0
    @State private var badge = false
    @State private var tick = false
    @State private var words = false

    static let slateTop = Color(hex: 0x2B4350)
    static let slateBottom = Color(hex: 0x17252C)

    var body: some View {
        ZStack {
            LinearGradient(colors: [Self.slateTop, Self.slateBottom], startPoint: .top, endPoint: .bottom)
                .ignoresSafeArea()

            // Faint graph paper, the same grid the app's pages sit on.
            GridLines()
                .stroke(.white.opacity(0.045), lineWidth: 1)
                .ignoresSafeArea()
                .mask(RadialGradient(colors: [.white, .clear], center: .center, startRadius: 40, endRadius: 420))

            VStack(spacing: 34) {
                mark.frame(width: 220, height: 220)

                VStack(spacing: 8) {
                    Text("Record Lab")
                        .font(Typeface.display(38))
                        .tracking(-0.8)
                        .foregroundStyle(.white)
                    Text("Lab records, written and printed")
                        .font(Typeface.text(14, weight: .medium))
                        .foregroundStyle(.white.opacity(0.55))
                }
                .opacity(words ? 1 : 0)
                .offset(y: words ? 0 : 14)
                .accessibilityElement(children: .combine)
            }
            .offset(y: -20)
        }
        .task { await play() }
    }

    // MARK: The mark, drawn in the icon's 512 grid

    private var mark: some View {
        GeometryReader { geo in
            let s = geo.size.width / 512
            ZStack(alignment: .topLeading) {
                sheet(s)
                    .rotationEffect(.degrees(sheetIn ? -7 : 6), anchor: UnitPoint(x: 0.5, y: 0.49))
                    .offset(y: sheetIn ? 0 : 160 * s)
                    .opacity(sheetIn ? 1 : 0)

                ZStack {
                    Circle().fill(.black.opacity(0.25)).offset(y: 8 * s).blur(radius: 6 * s)
                    Circle().fill(LinearGradient(colors: [Color(hex: 0xEC6A2B), Palette.accent], startPoint: .top, endPoint: .bottom))
                    Check()
                        .trim(from: 0, to: tick ? 1 : 0)
                        .stroke(.white, style: StrokeStyle(lineWidth: 21 * s, lineCap: .round, lineJoin: .round))
                }
                .frame(width: 160 * s, height: 160 * s)
                .scaleEffect(badge ? 1 : 0.2)
                .opacity(badge ? 1 : 0)
                .offset(x: 272 * s, y: 272 * s)
            }
            .frame(width: geo.size.width, height: geo.size.height, alignment: .topLeading)
        }
        .accessibilityHidden(true)
    }

    private func sheet(_ s: CGFloat) -> some View {
        ZStack(alignment: .topLeading) {
            RoundedRectangle(cornerRadius: 26 * s).fill(.black.opacity(0.28))
                .frame(width: 236 * s, height: 304 * s)
                .offset(x: 138 * s, y: 100 * s)
                .blur(radius: 8 * s)
            Page()
                .fill(LinearGradient(colors: [.white, Color(hex: 0xF3EFE4)], startPoint: .top, endPoint: .bottom))
                .frame(width: 236 * s, height: 304 * s)
                .offset(x: 132 * s, y: 86 * s)
            Fold()
                .fill(Color(hex: 0xE4DCC8))
                .frame(width: 60 * s, height: 60 * s)
                .offset(x: 308 * s, y: 86 * s)
            // Margin rule
            Capsule().fill(Color(hex: 0xE2563B).opacity(0.85))
                .frame(width: 4 * s, height: (sheetIn ? 212 : 0) * s)
                .offset(x: 176 * s, y: 112 * s)
            // Ruled lines, written in one by one
            ForEach(0..<4, id: \.self) { i in
                let w: CGFloat = i.isMultiple(of: 2) ? 120 : 94
                Capsule().fill(Color(hex: 0xCFD8E8))
                    .frame(width: w * s, height: 9 * s)
                    .scaleEffect(x: lines > i ? 1 : 0, y: 1, anchor: .leading)
                    .offset(x: 196 * s, y: (150 + 38 * CGFloat(i)) * s)
            }
        }
        .frame(width: 512 * s, height: 512 * s, alignment: .topLeading)
    }

    // MARK: Sequence

    private func play() async {
        if reduceMotion {
            sheetIn = true; lines = 4; badge = true; tick = true; words = true
            try? await Task.sleep(for: .milliseconds(700))
            return onFinish()
        }
        try? await Task.sleep(for: .milliseconds(120))
        withAnimation(.spring(response: 0.6, dampingFraction: 0.72)) { sheetIn = true }
        try? await Task.sleep(for: .milliseconds(380))
        for i in 1...4 {
            withAnimation(.easeOut(duration: 0.22)) { lines = i }
            try? await Task.sleep(for: .milliseconds(110))
        }
        withAnimation(.spring(response: 0.42, dampingFraction: 0.55)) { badge = true }
        UIImpactFeedbackGenerator(style: .medium).impactOccurred(intensity: 0.7)
        try? await Task.sleep(for: .milliseconds(140))
        withAnimation(.easeOut(duration: 0.3)) { tick = true }
        withAnimation(.spring(response: 0.55, dampingFraction: 0.85).delay(0.1)) { words = true }
        try? await Task.sleep(for: .milliseconds(750))
        onFinish()
    }
}

// MARK: - Shapes

/// Sheet with the top-right corner cut for the fold (icon path, local to the 236 × 304 page).
private struct Page: Shape {
    func path(in r: CGRect) -> Path {
        let sx = r.width / 236, sy = r.height / 304, c = 26 * sx
        var p = Path()
        p.move(to: CGPoint(x: c, y: 0))
        p.addLine(to: CGPoint(x: 176 * sx, y: 0))
        p.addLine(to: CGPoint(x: r.width, y: 60 * sy))
        p.addLine(to: CGPoint(x: r.width, y: r.height - c))
        p.addQuadCurve(to: CGPoint(x: r.width - c, y: r.height), control: CGPoint(x: r.width, y: r.height))
        p.addLine(to: CGPoint(x: c, y: r.height))
        p.addQuadCurve(to: CGPoint(x: 0, y: r.height - c), control: CGPoint(x: 0, y: r.height))
        p.addLine(to: CGPoint(x: 0, y: c))
        p.addQuadCurve(to: CGPoint(x: c, y: 0), control: .zero)
        p.closeSubpath()
        return p
    }
}

private struct Fold: Shape {
    func path(in r: CGRect) -> Path {
        var p = Path()
        p.move(to: .zero)
        p.addLine(to: CGPoint(x: r.width, y: r.height))
        p.addLine(to: CGPoint(x: r.width * 0.43, y: r.height))
        p.addQuadCurve(to: CGPoint(x: 0, y: r.height * 0.57), control: CGPoint(x: 0, y: r.height))
        p.closeSubpath()
        return p
    }
}

/// The check, in the badge's 160 × 160 frame (icon: M318 354 l26 26 50-56, badge at 272,272).
private struct Check: Shape {
    func path(in r: CGRect) -> Path {
        let s = r.width / 160
        var p = Path()
        p.move(to: CGPoint(x: 46 * s, y: 82 * s))
        p.addLine(to: CGPoint(x: 72 * s, y: 108 * s))
        p.addLine(to: CGPoint(x: 122 * s, y: 52 * s))
        return p
    }
}

private struct GridLines: Shape {
    func path(in r: CGRect) -> Path {
        var p = Path()
        let step: CGFloat = 24
        var x: CGFloat = 0
        while x <= r.width { p.move(to: CGPoint(x: x, y: 0)); p.addLine(to: CGPoint(x: x, y: r.height)); x += step }
        var y: CGFloat = 0
        while y <= r.height { p.move(to: CGPoint(x: 0, y: y)); p.addLine(to: CGPoint(x: r.width, y: y)); y += step }
        return p
    }
}
