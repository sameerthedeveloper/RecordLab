import FirebaseFirestore
import RevenueCat
import SwiftUI

/// Plans in the app. New plans are bought on the website (see `plansURL`); this reads existing Apple
/// subscriptions through RevenueCat, and web plans from Firestore. Originally two monthly Apple plans. Two monthly plans in one Apple
/// subscription group, each unlocking a RevenueCat entitlement:
/// - Basic (₹50/month), entitlement `basic`: up to `Plan.basic.limit` cloud records.
/// - Pro (₹100/month), entitlement `pro`: unlimited records.
/// Without a plan an account keeps `Plan.free.limit` records. Existing records are never removed or locked;
/// a full account just can't save new ones. The RevenueCat user is the Firebase uid, so a plan follows the
/// Record Lab account to any device.
///
/// Plans bought on the web (Razorpay) live in Firestore at `subscriptions/<uid>`, written only by the server.
/// The app listens to that document too; the better of the App Store plan and the web plan wins.
extension Date {
    /// A plan that never ends (an admin-gifted lifetime code): its end date is centuries away.
    var isLifetime: Bool { Calendar(identifier: .gregorian).component(.year, from: self) >= 2100 }
}

@MainActor
@Observable
final class SubscriptionStore {
    enum Plan: Int, Comparable {
        case free, basic, pro

        static func < (a: Plan, b: Plan) -> Bool { a.rawValue < b.rawValue }

        /// Records this plan can keep; nil means unlimited.
        var limit: Int? {
            switch self {
            case .free: 15
            case .basic: 100
            case .pro: nil
            }
        }

        var name: String {
            switch self {
            case .free: "Free"
            case .basic: "Basic"
            case .pro: "Pro"
            }
        }

        /// Web price for one 30-day payment. Keep in step with `lib/billingShared.ts`.
        var webPrice: String {
            switch self {
            case .free: "₹0"
            case .basic: "₹50"
            case .pro: "₹100"
            }
        }

        /// The RevenueCat entitlement identifier.
        var entitlement: String? {
            switch self {
            case .free: nil
            case .basic: "basic"
            case .pro: "pro"
            }
        }
    }

    /// Where plans are bought: the website, signed in with the same Record Lab account.
    static let plansURL = URL(string: "https://recordlab.cogniheim.com/editor?plans=1")!

    static let basicID = "com.mohamedsameer.recordlab.basic.monthly"
    static let proID = "com.mohamedsameer.recordlab.pro.monthly"

    /// False when the build has no RevenueCat key: plans are hidden and nothing is limited.
    let enabled: Bool
    /// The plan in effect: the better of the App Store plan and the web plan.
    var plan: Plan { max(appStorePlan, webPlan?.plan ?? .free) }
    /// True when the plan in effect was bought on the web (manage it there, not in the Apple ID settings).
    var fromWeb: Bool { (webPlan?.plan ?? .free) > appStorePlan }
    /// When the current plan renews or ends.
    var renews: Date? { fromWeb ? webPlan?.ends : appStoreRenews }
    /// Web plans are one-off 30-day payments: they end, never renew.
    var willRenew: Bool { fromWeb ? false : appStoreWillRenew }

    private(set) var appStorePlan: Plan = .free
    private var appStoreRenews: Date?
    private var appStoreWillRenew = true
    /// From `subscriptions/<uid>`; nil when there is no running web plan.
    private(set) var webPlan: (plan: Plan, ends: Date)?
    private(set) var loaded = false

    @ObservationIgnored private var updates: Task<Void, Never>?
    @ObservationIgnored private var webListener: ListenerRegistration?
    @ObservationIgnored private var webUID: String?

    init() {
        let key = (Bundle.main.object(forInfoDictionaryKey: "RevenueCatAPIKey") as? String ?? "")
            .trimmingCharacters(in: .whitespaces)
        enabled = key.hasPrefix("appl_") || key.hasPrefix("test_")
        guard enabled else { loaded = true; return }
        #if DEBUG
        Purchases.logLevel = .warn
        #endif
        Purchases.configure(withAPIKey: key)
        updates = Task { [weak self] in
            for await info in Purchases.shared.customerInfoStream {
                self?.apply(info)
            }
        }
        Task { await load() }
    }

    func load() async {
        guard enabled else { return }
        if let info = try? await Purchases.shared.customerInfo() { apply(info) }
        loaded = true
    }

    /// Signed in: the plan belongs to this Record Lab account.
    func logIn(uid: String) async {
        guard enabled else { return }
        listenForWebPlan(uid: uid)
        guard Purchases.shared.appUserID != uid else { return }
        if let (info, _) = try? await Purchases.shared.logIn(uid) { apply(info) }
    }

    func logOut() async {
        guard enabled else { return }
        listenForWebPlan(uid: nil)
        guard !Purchases.shared.isAnonymous else { return }
        if let info = try? await Purchases.shared.logOut() { apply(info) }
    }

    private func apply(_ info: CustomerInfo) {
        let active = info.entitlements.active
        let best: Plan = active["pro"] != nil ? .pro : active["basic"] != nil ? .basic : .free
        appStorePlan = best
        let ent = best.entitlement.flatMap { active[$0] }
        appStoreRenews = ent?.expirationDate
        appStoreWillRenew = ent?.willRenew ?? true
    }

    /// Follows `subscriptions/<uid>` (nil uid: stop). Unreadable or missing: no web plan.
    private func listenForWebPlan(uid: String?) {
        guard uid != webUID else { return }
        webListener?.remove()
        webListener = nil
        webUID = uid
        webPlan = nil
        guard let uid else { return }
        webListener = Firestore.firestore().collection("subscriptions").document(uid).addSnapshotListener { [weak self] snap, _ in
            let best = SubscriptionStore.bestWebPlan(snap?.data())
            Task { @MainActor in
                guard let self, self.webUID == uid else { return }
                self.webPlan = best
            }
        }
    }

    /// The best web plan still running: `ends.basic` / `ends.pro`, or the older single `plan` + `expiresAt`.
    nonisolated private static func bestWebPlan(_ data: [String: Any]?) -> (plan: Plan, ends: Date)? {
        guard let data else { return nil }
        var ends: [Plan: Date] = [:]
        let map = data["ends"] as? [String: Any] ?? [:]
        for p in [Plan.basic, .pro] {
            if let t = map[p.entitlement ?? ""] as? Timestamp { ends[p] = t.dateValue() }
        }
        if let name = data["plan"] as? String, let p = [Plan.basic, .pro].first(where: { $0.entitlement == name }),
           ends[p] == nil, let t = data["expiresAt"] as? Timestamp {
            ends[p] = t.dateValue()
        }
        let now = Date()
        return ends.filter { $0.value > now }.max { $0.key < $1.key }.map { ($0.key, $0.value) }
    }

    /// Room for one more record when the account has `count` already.
    func canCreate(count: Int) -> Bool {
        guard enabled, let limit = plan.limit else { return true }
        return count < limit
    }

    func restore() async throws {
        apply(try await Purchases.shared.restorePurchases())
    }
}
