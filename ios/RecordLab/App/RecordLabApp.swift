import SwiftUI
import GoogleSignIn

@main
struct RecordLabApp: App {
    @State private var model = AppModel()
    @State private var router = Router()
    @State private var store = SubscriptionStore()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(model)
                .environment(router)
                .environment(store)
                .tint(Palette.accent)
                .onOpenURL { url in
                    if GIDSignIn.sharedInstance.handle(url) { return }
                    if let ref = SharedRef(url.absoluteString) { router.shared = ref }
                }
                .onContinueUserActivity(NSUserActivityTypeBrowsingWeb) { a in
                    if let url = a.webpageURL, let ref = SharedRef(url.absoluteString) { router.shared = ref }
                }
        }
    }
}

/// A record open in the editor: its content, and the cloud file it saves back to (nil until first save).
struct EditorSession: Identifiable {
    let id = UUID()
    var payload: RecordPayload
    var docId: String?
    var folderId: String?
}

@MainActor
@Observable
final class Router {
    enum Tab: Hashable { case home, files, settings }
    var tab: Tab = .home
    var editor: EditorSession?
    /// Subject the Files tab should open on.
    var filesFolder: String?
    /// A shared record or subject link being opened (nil ref: the paste-a-link sheet).
    var shared: SharedRef?
    var pasteLink = false

    func open(_ doc: CloudDocument) {
        editor = EditorSession(payload: doc.data, docId: doc.id, folderId: doc.folderId)
    }

    func newRecord(_ model: AppModel, folderId: String? = nil) {
        editor = EditorSession(payload: model.newRecord(in: folderId), docId: nil, folderId: folderId)
    }
}

struct RootView: View {
    @Environment(AppModel.self) private var model
    @Environment(SubscriptionStore.self) private var store
    @Environment(Router.self) private var router
    @State private var splashDone = false

    private var ready: Bool { model.authResolved && splashDone }

    var body: some View {
        @Bindable var router = router
        ZStack(alignment: .top) {
            if model.authResolved {
                TabView(selection: $router.tab) {
                    Tab("Home", systemImage: "house", value: Router.Tab.home) { HomeView() }
                    Tab("Files", systemImage: "doc.on.doc", value: Router.Tab.files) { FilesView() }
                    Tab("Settings", systemImage: "gearshape", value: Router.Tab.settings) { SettingsView() }
                }
                .transition(.opacity)
            }

            if !ready {
                SplashView { splashDone = true }
                    .transition(.asymmetric(insertion: .identity, removal: .opacity.combined(with: .scale(scale: 1.08))))
                    .zIndex(5)
            }

            if let toast = model.toast {
                ToastView(message: toast)
                    .padding(.top, 8)
                    .zIndex(10)
            }
        }
        .animation(.snappy, value: model.toast)
        .animation(.easeOut(duration: 0.25), value: model.authResolved)
        .animation(.easeInOut(duration: 0.45), value: ready)
        // Light status bar text over the slate splash, then the app's light look.
        .preferredColorScheme(ready ? .light : .dark)
        // The RevenueCat customer is the Record Lab account, so a plan follows it to every device.
        .task(id: model.user?.uid) {
            if let u = model.user, !u.isDemo { await store.logIn(uid: u.uid) } else { await store.logOut() }
        }
        .sheet(item: $router.shared) { ref in
            SharedLinkSheet(ref: ref).environment(model).environment(router).environment(store)
        }
        .sheet(isPresented: $router.pasteLink) {
            SharedLinkSheet(ref: nil).environment(model).environment(router).environment(store).presentationDetents([.medium, .large])
        }
        .fullScreenCover(item: $router.editor) { session in
            EditorView(session: session)
                .environment(model)
                .environment(router)
                .environment(store)
        }
    }
}
