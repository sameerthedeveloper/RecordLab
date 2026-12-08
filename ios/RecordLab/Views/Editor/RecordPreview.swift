import SwiftUI
import WebKit

/// The A4 preview: the web app's own pages (RecordRenderer), fit to the phone's width, with
/// zoom and page controls like the web's preview bar (PreviewPanel).
struct RecordPreview: View {
    let payload: RecordPayload
    let font: String
    @State private var html: String?
    @State private var pages = 1
    @State private var zoom: Double = 1
    @State private var failed = false

    var body: some View {
        ZStack(alignment: .bottom) {
            Color(hex: 0xECEBE6).ignoresSafeArea()
            if let html {
                PreviewWeb(html: html, zoom: zoom)
            } else if failed {
                Text("Unable to lay out the preview.").font(Typeface.text(14)).foregroundStyle(Palette.inkSoft)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            controls
        }
        .task(id: payload) {
            // Typing in Edit then flipping to Preview lays out once; a short pause skips mid-burst work.
            try? await Task.sleep(for: .milliseconds(60))
            do {
                let doc = try await RecordRenderer.printDocument(payload, font: font)
                pages = doc.pages
                html = RecordRenderer.previewHTML(doc.html, pages: doc.pages)
                failed = false
            } catch {
                failed = true
            }
        }
    }

    private var controls: some View {
        HStack(spacing: 4) {
            Button { zoom = max(0.5, zoom - 0.25) } label: { Image(systemName: "minus.magnifyingglass") }
                .accessibilityLabel("Zoom out")
            Button { zoom = 1 } label: {
                Text(zoom == 1 ? "Fit" : "\(Int(zoom * 100))%").font(Typeface.mono(12, weight: .medium)).frame(minWidth: 44)
            }
            .accessibilityLabel("Fit to width")
            Button { zoom = min(3, zoom + 0.25) } label: { Image(systemName: "plus.magnifyingglass") }
                .accessibilityLabel("Zoom in")
            Divider().frame(height: 18).padding(.horizontal, 4)
            Text("\(pages) \(pages == 1 ? "page" : "pages")").font(Typeface.text(12, weight: .semibold)).foregroundStyle(Palette.inkSoft)
                .padding(.trailing, 6)
        }
        .font(.system(size: 15, weight: .semibold))
        .foregroundStyle(Palette.ink)
        .buttonStyle(.plain)
        .padding(.horizontal, 10)
        .frame(height: 44)
        .glassEffect(.regular, in: .capsule)
        .padding(.bottom, 20)
    }
}

private struct PreviewWeb: UIViewRepresentable {
    let html: String
    let zoom: Double

    func makeUIView(context: Context) -> WKWebView {
        let web = WKWebView()
        web.isOpaque = false
        web.backgroundColor = UIColor(red: 0.925, green: 0.922, blue: 0.902, alpha: 1)
        web.scrollView.backgroundColor = web.backgroundColor
        web.scrollView.pinchGestureRecognizer?.isEnabled = false
        return web
    }

    func updateUIView(_ web: WKWebView, context: Context) {
        if context.coordinator.html != html {
            context.coordinator.html = html
            let offset = web.scrollView.contentOffset
            let seeded = html.replacingOccurrences(of: "<head>", with: "<head><script>window.RL_ZOOM = \(zoom);</script>")
            web.loadHTMLString(seeded, baseURL: nil)
            context.coordinator.restore = offset
        } else if context.coordinator.zoom != zoom {
            web.evaluateJavaScript("window.RL_ZOOM = \(zoom); window.rlFit && rlFit();")
        }
        context.coordinator.zoom = zoom
    }

    func makeCoordinator() -> Coordinator { Coordinator() }
    final class Coordinator { var html: String?; var zoom: Double = 1; var restore: CGPoint? }
}
