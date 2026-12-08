import UIKit
import WebKit
import PDFKit

/// Lays the record out in an off-screen web view, snapshots each A4 page as vector PDF,
/// and stitches them into one A4 document.
@MainActor
final class PDFExporter: NSObject, WKNavigationDelegate {
    private var webView: WKWebView?
    private var continuation: CheckedContinuation<Int, Error>?

    /// 210 x 297 mm at 96 CSS px per inch.
    private static let pageCSS = CGSize(width: 793.7008, height: 1122.5197)
    private static let pageA4 = CGSize(width: 595.2756, height: 841.8898)

    static func export(_ payload: RecordPayload, font: String, title: String) async throws -> URL {
        let exporter = PDFExporter()
        return try await exporter.run(payload, font: font, title: title)
    }

    private func run(_ payload: RecordPayload, font: String, title: String) async throws -> URL {
        let config = WKWebViewConfiguration()
        let web = WKWebView(frame: CGRect(origin: .zero, size: Self.pageCSS), configuration: config)
        web.navigationDelegate = self
        webView = web
        // A web view lays out only when it is in a window.
        let host = UIApplication.shared.connectedScenes.compactMap { ($0 as? UIWindowScene)?.keyWindow }.first
        web.alpha = 0.01
        web.isUserInteractionEnabled = false
        host?.insertSubview(web, at: 0)
        defer { web.removeFromSuperview() }

        let doc = try await RecordRenderer.printDocument(payload, font: font)
        let pageCount = doc.pages
        _ = try await withCheckedThrowingContinuation { (c: CheckedContinuation<Int, Error>) in
            continuation = c
            web.loadHTMLString(Self.pinned(doc.html), baseURL: nil)
        }

        web.frame.size.height = Self.pageCSS.height * CGFloat(pageCount)
        try await Task.sleep(for: .milliseconds(80))

        var pdfPages: [CGPDFPage] = []
        for i in 0..<pageCount {
            let cfg = WKPDFConfiguration()
            cfg.rect = CGRect(x: 0, y: Self.pageCSS.height * CGFloat(i), width: Self.pageCSS.width, height: Self.pageCSS.height)
            let data = try await web.pdf(configuration: cfg)
            if let doc = CGPDFDocument(CGDataProvider(data: data as CFData)!), let page = doc.page(at: 1) {
                pdfPages.append(page)
            }
        }

        let bounds = CGRect(origin: .zero, size: Self.pageA4)
        let renderer = UIGraphicsPDFRenderer(bounds: bounds)
        let out = renderer.pdfData { ctx in
            for page in pdfPages {
                ctx.beginPage()
                let cg = ctx.cgContext
                let box = page.getBoxRect(.mediaBox)
                cg.saveGState()
                cg.translateBy(x: 0, y: bounds.height)
                cg.scaleBy(x: bounds.width / box.width, y: -bounds.height / box.height)
                cg.drawPDFPage(page)
                cg.restoreGState()
            }
        }

        let url = FileManager.default.temporaryDirectory.appending(path: RecordExports.fileName(payload, ext: "pdf"))
        try out.write(to: url, options: .atomic)
        return url
    }

    /// Without a viewport tag WebKit lays the page out 980px wide, and the print CSS centres the 210mm
    /// document in that (`margin: 0 auto`), pushing each page's right side past the 794px capture.
    /// Pin the layout to the page width and the document to the left edge.
    private static func pinned(_ html: String) -> String {
        let head = """
        <meta name="viewport" content="width=\(Int(pageCSS.width.rounded())), initial-scale=1, shrink-to-fit=no">
        <style>html, body { width: 210mm !important; margin: 0 !important; } .print-document { margin: 0 !important; }</style>
        """
        return html.contains("</head>") ? html.replacingOccurrences(of: "</head>", with: head + "</head>") : head + html
    }

    nonisolated func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        MainActor.assumeIsolated {
            continuation?.resume(returning: 1)
            continuation = nil
        }
    }

    nonisolated func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        MainActor.assumeIsolated {
            continuation?.resume(throwing: error)
            continuation = nil
        }
    }
}
