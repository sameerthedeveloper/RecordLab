import FirebaseAuth
import SwiftUI
import WebKit

/// Subscribing happens on the website's plan page, shown here inside the app so nobody leaves it. The app's
/// own sign-in is handed over with a one-hour token (Google won't sign in inside an embedded web view), the
/// page takes the Razorpay payment, and the new plan comes back through the Firestore listener.
struct PlansWebSheet: View {
    let plan: SubscriptionStore.Plan
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL

    @State private var url: URL?
    @State private var pageLoaded = false
    @State private var failure: String?
    @State private var attempt = 0

    var body: some View {
        VStack(spacing: 0) {
            header
            ZStack {
                GraphPaper().ignoresSafeArea(edges: .bottom)
                if let url {
                    PlansWebView(url: url, onLoaded: { pageLoaded = true }, onFailed: { failure = "The page didn't load. Check your connection." }, onMessage: handle)
                        .opacity(pageLoaded ? 1 : 0)
                        .animation(.easeOut(duration: 0.25), value: pageLoaded)
                }
                if failure == nil, !pageLoaded {
                    VStack(spacing: 12) {
                        ProgressView().tint(Palette.accent)
                        Text("Opening secure checkout…").font(Typeface.text(13)).foregroundStyle(Palette.inkSoft)
                    }
                }
                if let failure { errorView(failure) }
            }
        }
        .background(Palette.paper)
        .presentationDragIndicator(.visible)
        .task(id: attempt) { await prepare() }
    }

    private var header: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 1) {
                Text("Subscribe").font(Typeface.display(22)).foregroundStyle(Palette.ink).accessibilityAddTraits(.isHeader)
                Text("Secure payment on recordlab.cogniheim.com").font(Typeface.text(11.5)).foregroundStyle(Palette.inkSoft)
            }
            Spacer()
            Button { dismiss() } label: {
                Image(systemName: "xmark")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundStyle(Palette.inkSoft)
                    .frame(width: 36, height: 36)
                    .background(.white, in: .circle)
                    .overlay(Circle().strokeBorder(Palette.line))
            }
            .buttonStyle(.pressable)
            .accessibilityLabel("Close")
        }
        .padding(.horizontal, 20)
        .padding(.top, 22)
        .padding(.bottom, 12)
        .background(Palette.paper)
        .overlay(alignment: .bottom) { Rectangle().fill(Palette.line).frame(height: 1) }
    }

    private func errorView(_ message: String) -> some View {
        VStack(spacing: 14) {
            Image(systemName: "wifi.exclamationmark").font(.system(size: 28)).foregroundStyle(Palette.inkSoft)
            Text(message).font(Typeface.text(14)).foregroundStyle(Palette.ink).multilineTextAlignment(.center)
            Button("Try again") { failure = nil; pageLoaded = false; url = nil; attempt += 1 }
                .buttonStyle(.primary)
            Button("Open in Safari instead") { openURL(SubscriptionStore.plansURL) }
                .font(Typeface.text(13, weight: .semibold))
                .foregroundStyle(Palette.accent)
        }
        .padding(28)
    }

    private func prepare() async {
        do {
            let token = try await PlanWeb.signInToken()
            guard let page = PlanWeb.plansPage(plan: plan, token: token) else { throw PlanWeb.Failure("Couldn't open the plan page.") }
            url = page
        } catch {
            failure = error.localizedDescription
        }
    }

    private func handle(_ type: String) {
        switch type {
        case "paid": UINotificationFeedbackGenerator().notificationOccurred(.success)
        case "close": dismiss()
        default: break
        }
    }
}

private struct PlansWebView: UIViewRepresentable {
    let url: URL
    let onLoaded: () -> Void
    let onFailed: () -> Void
    let onMessage: (String) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.userContentController.add(context.coordinator, name: "recordlab")
        let web = WKWebView(frame: .zero, configuration: config)
        web.navigationDelegate = context.coordinator
        web.uiDelegate = context.coordinator
        web.isOpaque = false
        web.backgroundColor = .clear
        web.scrollView.backgroundColor = .clear
        web.scrollView.contentInsetAdjustmentBehavior = .automatic
        web.load(URLRequest(url: url))
        return web
    }

    func updateUIView(_ web: WKWebView, context: Context) { context.coordinator.parent = self }

    static func dismantleUIView(_ web: WKWebView, coordinator: Coordinator) {
        web.configuration.userContentController.removeScriptMessageHandler(forName: "recordlab")
    }

    final class Coordinator: NSObject, WKNavigationDelegate, WKUIDelegate, WKScriptMessageHandler {
        var parent: PlansWebView
        init(_ parent: PlansWebView) { self.parent = parent }

        func userContentController(_ controller: WKUserContentController, didReceive message: WKScriptMessage) {
            if let body = message.body as? [String: Any], let type = body["type"] as? String { parent.onMessage(type) }
        }

        func webView(_ web: WKWebView, didFinish navigation: WKNavigation!) { parent.onLoaded() }

        func webView(_ web: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) { parent.onFailed() }

        /// UPI and wallet apps open through their own links (upi://, phonepe://…); everything web stays here.
        func webView(_ web: WKWebView, decidePolicyFor action: WKNavigationAction, decisionHandler: @escaping @MainActor (WKNavigationActionPolicy) -> Void) {
            guard let url = action.request.url, let scheme = url.scheme?.lowercased() else { return decisionHandler(.allow) }
            if ["http", "https", "about", "blob", "data"].contains(scheme) { return decisionHandler(.allow) }
            if scheme != "javascript", scheme != "file" { UIApplication.shared.open(url) }
            decisionHandler(.cancel)
        }

        /// Pop-ups (a bank's page, 3-D Secure) load in the same sheet instead of vanishing.
        func webView(_ web: WKWebView, createWebViewWith configuration: WKWebViewConfiguration, for action: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? {
            if action.targetFrame == nil { web.load(action.request) }
            return nil
        }
    }
}
