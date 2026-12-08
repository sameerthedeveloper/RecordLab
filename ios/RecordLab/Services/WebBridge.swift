import UIKit
import WebKit

/// The web app's site: the AI endpoint and the code-runner workers live here.
enum Site {
    static let url = URL(string: "https://record-lab.vercel.app")!
}

/// A hidden web view whose page has the site's origin, so web-only logic (DOMParser parsing,
/// the Python / JavaScript runner workers) runs exactly as it does in the web app.
@MainActor
final class WebBridge: NSObject, WKNavigationDelegate {
    static let shared = WebBridge()

    private var web: WKWebView?
    private var ready: [CheckedContinuation<Void, Never>] = []
    private var loaded = false

    private func view() async -> WKWebView {
        if let web, loaded { return web }
        if web == nil {
            let config = WKWebViewConfiguration()
            let w = WKWebView(frame: CGRect(x: 0, y: 0, width: 400, height: 400), configuration: config)
            w.navigationDelegate = self
            w.alpha = 0.01
            w.isUserInteractionEnabled = false
            UIApplication.shared.connectedScenes.compactMap { ($0 as? UIWindowScene)?.keyWindow }.first?.insertSubview(w, at: 0)
            web = w
            let bundle = Bundle.main.url(forResource: "bridge", withExtension: "js").flatMap { try? String(contentsOf: $0, encoding: .utf8) } ?? ""
            // Keep a stray "</script>" in the bundle from ending the tag early.
            let script = bundle.replacingOccurrences(of: "</script", with: "<\\/script")
            w.loadHTMLString("<!DOCTYPE html><html><head><meta charset=utf-8></head><body><script>\(script)</script></body></html>", baseURL: Site.url)
        }
        await withCheckedContinuation { ready.append($0) }
        return web!
    }

    nonisolated func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        MainActor.assumeIsolated {
            loaded = true
            ready.forEach { $0.resume() }
            ready = []
        }
    }

    /// Runs an async JS function body with arguments and returns its JSON-decoded result.
    func call(_ body: String, _ args: [String: Any] = [:]) async throws -> Any? {
        let web = await view()
        return try await web.callAsyncJavaScript(body, arguments: args, contentWorld: .page)
    }
}
