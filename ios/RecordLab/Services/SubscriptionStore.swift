import RevenueCat
import SwiftUI

/// Subscriptions through RevenueCat (Apple in-app purchase underneath). Two monthly plans in one Apple
/// subscription group, each unlocking a RevenueCat entitlement:
/// - Basic (₹50/month), entitlement `basic`: up to `Plan.basic.limit` cloud records.
/// - Pro (₹100/month), entitlement `pro`: unlimited records.
/// Without a plan an account keeps `Plan.free.limit` records. Existing records are never removed or locked;
/// a full account just can't save new ones. The RevenueCat user is the Firebase uid, so a plan follows the
/// Record Lab account to any device.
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

        /// The RevenueCat entitlement identifier.
        var entitlement: String? {
            switch self {
            case .free: nil
            case .basic: "basic"
            case .pro: "pro"
            }
        }
    }

    static let basicID = "com.mohamedsameer.recordlab.basic.monthly"
    static let proID = "com.mohamedsameer.recordlab.pro.monthly"
    static let basicPackage = "$rc_monthly"
    static let proPackage = "custom_monthly_2"

    /// False when the build has no RevenueCat key: plans are hidden and nothing is limited.
    let enabled: Bool
    private(set) var plan: Plan = .free
    /// When the current plan renews or ends.
    private(set) var renews: Date?
    private(set) var willRenew = true
    private(set) var offering: Offering?
    private(set) var loaded = false

    @ObservationIgnored private var updates: Task<Void, Never>?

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
        offering = try? await Purchases.shared.offerings().current
        if let info = try? await Purchases.shared.customerInfo() { apply(info) }
        loaded = true
    }

    /// Signed in: the plan belongs to this Record Lab account.
    func logIn(uid: String) async {
        guard enabled, Purchases.shared.appUserID != uid else { return }
        if let (info, _) = try? await Purchases.shared.logIn(uid) { apply(info) }
    }

    func logOut() async {
        guard enabled, !Purchases.shared.isAnonymous else { return }
        if let info = try? await Purchases.shared.logOut() { apply(info) }
    }

    private func apply(_ info: CustomerInfo) {
        let active = info.entitlements.active
        let best: Plan = active["pro"] != nil ? .pro : active["basic"] != nil ? .basic : .free
        plan = best
        let ent = best.entitlement.flatMap { active[$0] }
        renews = ent?.expirationDate
        willRenew = ent?.willRenew ?? true
    }

    /// The monthly package for a plan in the current offering (its RevenueCat package identifier).
    func package(_ p: Plan) -> Package? {
        let id = p == .pro ? Self.proPackage : p == .basic ? Self.basicPackage : nil
        return offering?.availablePackages.first { $0.identifier == id }
    }

    /// Room for one more record when the account has `count` already.
    func canCreate(count: Int) -> Bool {
        guard enabled, let limit = plan.limit else { return true }
        return count < limit
    }

    /// Buys a plan. Returns false if the person cancelled.
    func purchase(_ package: Package) async throws -> Bool {
        let result = try await Purchases.shared.purchase(package: package)
        apply(result.customerInfo)
        return !result.userCancelled
    }

    func restore() async throws {
        apply(try await Purchases.shared.restorePurchases())
    }
}
