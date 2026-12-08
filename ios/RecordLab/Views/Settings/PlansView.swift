import RevenueCat
import StoreKit
import SwiftUI

/// The paywall, in the app's own look: graph paper, serif headings, two plan cards drawn as stacks of
/// record sheets. Prices and purchases come from RevenueCat's current offering. Shown when an account is
/// out of room (with the reason on top), and from Settings > Plan.
struct PlansSheet: View {
    @Environment(AppModel.self) private var model
    @Environment(SubscriptionStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    /// Why it opened ("You've used all 15 free records.").
    var reason: String?

    @State private var choice: SubscriptionStore.Plan = .pro
    @State private var buying = false
    @State private var restoring = false
    @State private var loadFailed = false

    private var used: Int { model.documents?.count ?? 0 }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                header
                VStack(spacing: 12) {
                    PlanCard(plan: .basic, title: "Basic", detail: "Up to \(SubscriptionStore.Plan.basic.limit ?? 0) records",
                             sheets: 2, price: price(.basic), current: store.plan == .basic, selected: choice == .basic) { choice = .basic }
                    PlanCard(plan: .pro, title: "Pro", detail: "Unlimited records",
                             sheets: 4, price: price(.pro), current: store.plan == .pro, selected: choice == .pro) { choice = .pro }
                }
                .padding(.top, 22)

                Text("Every plan keeps PDF, print, share links and the AI assistant. A plan only changes how many records you can save. Records you already have are never removed.")
                    .font(Typeface.text(13))
                    .foregroundStyle(Palette.inkSoft)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.top, 16)
                    .padding(.horizontal, 4)
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 24)
        }
        .scrollBounceBehavior(.basedOnSize)
        .background { GraphPaper().ignoresSafeArea() }
        .safeAreaInset(edge: .bottom) { footer }
        .overlay(alignment: .topTrailing) {
            Button { dismiss() } label: {
                Image(systemName: "xmark")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundStyle(Palette.inkSoft)
                    .frame(width: 36, height: 36)
                    .background(.white, in: .circle)
                    .overlay(Circle().strokeBorder(Palette.line))
            }
            .buttonStyle(.pressable)
            .padding(16)
            .accessibilityLabel("Close")
        }
        .presentationDragIndicator(.visible)
        .interactiveDismissDisabled(buying)
        .task {
            if store.offering == nil {
                await store.load()
                loadFailed = store.offering == nil
            }
        }
    }

    // MARK: Parts

    private var header: some View {
        VStack(alignment: .leading, spacing: 8) {
            if let reason {
                Text(reason)
                    .font(Typeface.text(13, weight: .semibold))
                    .foregroundStyle(Palette.accentInk)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .background(Palette.accentSoft, in: .rect(cornerRadius: 10, style: .continuous))
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.bottom, 6)
            }
            Text("More room for\nyour records")
                .font(Typeface.display(34))
                .tracking(-0.6)
                .foregroundStyle(Palette.ink)
                .accessibilityAddTraits(.isHeader)
            if let limit = store.plan.limit {
                Text("\(store.plan.name) holds \(limit). You've saved \(used).")
                    .font(Typeface.text(14))
                    .foregroundStyle(Palette.inkSoft)
                RoomMeter(used: used, limit: limit).padding(.top, 6)
            } else {
                Text("You're on Pro, with no limit.")
                    .font(Typeface.text(14))
                    .foregroundStyle(Palette.inkSoft)
            }
        }
        .padding(.top, 56)
        .padding(.horizontal, 4)
    }

    private var footer: some View {
        VStack(spacing: 10) {
            if loadFailed {
                Button("Couldn't load plans. Try again") {
                    Task { await store.load(); loadFailed = store.offering == nil }
                }
                .font(Typeface.text(13, weight: .semibold))
                .foregroundStyle(Palette.danger)
            }
            Button { Task { await buy() } } label: {
                Group {
                    if buying { ProgressView().tint(.white) } else { Text(buyLabel) }
                }
                .font(Typeface.text(16, weight: .semibold))
                .frame(maxWidth: .infinity, minHeight: 50)
            }
            .buttonStyle(.primary)
            .disabled(buying || store.package(choice) == nil || store.plan == choice)

            Text("Renews every month until you cancel. Cancel any time in Settings › Apple ID › Subscriptions, at least a day before it renews.")
                .font(Typeface.text(11))
                .foregroundStyle(Palette.inkSoft.opacity(0.8))
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)

            HStack(spacing: 18) {
                Button(restoring ? "Restoring…" : "Restore purchases") { Task { await restore() } }
                    .disabled(restoring || buying)
                Link("Terms", destination: URL(string: "https://record-lab.vercel.app/terms")!)
                Link("Privacy", destination: URL(string: "https://record-lab.vercel.app/privacy")!)
            }
            .font(Typeface.text(12.5, weight: .semibold))
            .foregroundStyle(Palette.accent)
        }
        .padding(.horizontal, 20)
        .padding(.top, 14)
        .padding(.bottom, 6)
        .background(alignment: .top) {
            Palette.paper.ignoresSafeArea()
                .overlay(alignment: .top) { Rectangle().fill(Palette.line).frame(height: 1) }
        }
    }

    private var buyLabel: String {
        if store.plan == choice { return "You're on \(choice.name)" }
        guard let p = store.package(choice) else { return "Loading plans…" }
        let verb = store.plan == .free ? "Subscribe" : choice > store.plan ? "Upgrade" : "Switch"
        return "\(verb) for \(p.storeProduct.localizedPriceString)/month"
    }

    private func price(_ plan: SubscriptionStore.Plan) -> String? {
        store.package(plan).map { $0.storeProduct.localizedPriceString }
    }

    // MARK: Actions

    private func buy() async {
        guard let package = store.package(choice) else { return }
        buying = true
        defer { buying = false }
        do {
            if try await store.purchase(package) {
                model.show("You're on \(store.plan.name). Thanks!")
                dismiss()
            }
        } catch {
            model.show("The purchase didn't go through. You weren't charged.")
        }
    }

    private func restore() async {
        restoring = true
        defer { restoring = false }
        do {
            try await store.restore()
            if store.appStorePlan == .free {
                model.show("No active plan found for this Apple ID.")
            } else {
                model.show("Restored \(store.appStorePlan.name).")
                dismiss()
            }
        } catch {
            model.show("Couldn't reach the App Store. Try again.")
        }
    }
}

/// One plan, drawn as a small stack of ruled record sheets: more sheets, more room.
private struct PlanCard: View {
    let plan: SubscriptionStore.Plan
    let title: String
    let detail: String
    let sheets: Int
    let price: String?
    let current: Bool
    let selected: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 16) {
                SheetStack(count: sheets, unlimited: plan == .pro)
                    .frame(width: 54, height: 62)
                VStack(alignment: .leading, spacing: 3) {
                    HStack(spacing: 8) {
                        Text(title).font(Typeface.display(21)).foregroundStyle(Palette.ink)
                        if current {
                            Text("Current")
                                .font(Typeface.text(11, weight: .bold))
                                .foregroundStyle(Palette.accentInk)
                                .padding(.horizontal, 7).padding(.vertical, 2)
                                .background(Palette.accentSoft, in: .capsule)
                        }
                    }
                    Text(detail).font(Typeface.text(13.5)).foregroundStyle(Palette.inkSoft)
                }
                Spacer(minLength: 8)
                VStack(alignment: .trailing, spacing: 0) {
                    if let price {
                        Text(price).font(Typeface.text(17, weight: .bold)).foregroundStyle(Palette.ink)
                        Text("a month").font(Typeface.text(11.5)).foregroundStyle(Palette.inkSoft)
                    } else {
                        ProgressView()
                    }
                }
            }
            .padding(16)
            .background(.white, in: .rect(cornerRadius: 18, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .strokeBorder(selected ? Palette.accent : Palette.line, lineWidth: selected ? 2 : 1)
            )
            .shadow(color: Palette.ink.opacity(selected ? 0.16 : 0.08), radius: selected ? 18 : 10, y: selected ? 12 : 6)
            .contentShape(.rect)
        }
        .buttonStyle(.pressable)
        .animation(.snappy(duration: 0.2), value: selected)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(selected ? [.isButton, .isSelected] : .isButton)
    }
}

/// Fanned record sheets with a red margin rule and ruled lines, like the app icon's sheet.
private struct SheetStack: View {
    let count: Int
    let unlimited: Bool

    var body: some View {
        ZStack {
            ForEach(0..<count, id: \.self) { i in
                let back = count - 1 - i
                sheet
                    .rotationEffect(.degrees(Double(back) * 5 - 4))
                    .offset(x: CGFloat(back) * 2, y: CGFloat(back) * -2)
                    .opacity(1 - Double(back) * 0.12)
            }
            if unlimited {
                Image(systemName: "infinity")
                    .font(.system(size: 11, weight: .heavy))
                    .foregroundStyle(.white)
                    .frame(width: 22, height: 22)
                    .background(Palette.accent, in: .circle)
                    .offset(x: 18, y: 20)
            }
        }
    }

    private var sheet: some View {
        RoundedRectangle(cornerRadius: 4, style: .continuous)
            .fill(Palette.paper)
            .overlay(RoundedRectangle(cornerRadius: 4, style: .continuous).strokeBorder(Palette.line))
            .overlay(alignment: .topLeading) {
                VStack(alignment: .leading, spacing: 5) {
                    ForEach(0..<4, id: \.self) { n in
                        Capsule().fill(Palette.ink.opacity(0.14)).frame(width: n == 3 ? 14 : 22, height: 2)
                    }
                }
                .padding(.leading, 12).padding(.top, 10)
            }
            .overlay(alignment: .leading) {
                Rectangle().fill(Palette.accent.opacity(0.55)).frame(width: 1).padding(.leading, 8)
            }
            .frame(width: 38, height: 50)
            .shadow(color: Palette.ink.opacity(0.08), radius: 2, y: 1)
    }
}

/// How full the account is: a row of ticks, one per slot, filled in orange.
private struct RoomMeter: View {
    let used: Int
    let limit: Int

    var body: some View {
        GeometryReader { geo in
            let full = Double(min(used, limit)) / Double(max(limit, 1))
            ZStack(alignment: .leading) {
                Capsule().fill(Palette.line.opacity(0.7))
                Capsule()
                    .fill(used >= limit ? Palette.danger : Palette.accent)
                    .frame(width: used == 0 ? 0 : max(8, geo.size.width * full))
            }
        }
        .frame(height: 8)
        .accessibilityLabel("\(used) of \(limit) records used")
    }
}

/// Settings > Plan: what the account is on, how much room is left, and ways to change it.
struct PlanSettingsPage: View {
    @Environment(AppModel.self) private var model
    @Environment(SubscriptionStore.self) private var store
    @State private var showPlans = false
    @State private var manage = false
    @State private var restoring = false

    private var used: Int { model.documents?.count ?? 0 }

    var body: some View {
        Group {
            if !store.enabled {
                Block("Plans aren't set up", hint: "This build has no RevenueCat key, so nothing is limited.") { EmptyView() }
            }
            Block("Current plan") {
                VStack(alignment: .leading, spacing: 6) {
                    Text(store.plan.name).font(Typeface.display(24)).foregroundStyle(Palette.ink)
                    Text(usage).font(Typeface.text(13)).foregroundStyle(Palette.inkSoft)
                    if let limit = store.plan.limit {
                        ProgressView(value: Double(min(used, limit)), total: Double(limit))
                            .tint(used >= limit ? Palette.danger : Palette.accent)
                            .padding(.top, 4)
                    }
                    if let renews = store.renews, store.plan != .free {
                        Text("\(store.willRenew ? "Renews" : "Ends") \(renews.formatted(date: .abbreviated, time: .omitted))\(store.fromWeb ? ". Bought on the web; renew it there." : "")")
                            .font(Typeface.text(12.5)).foregroundStyle(Palette.inkSoft)
                    }
                }
            }
            Block("Plans", hint: "Billed monthly by Apple. Cancel any time in your Apple ID settings; your records stay.") {
                VStack(spacing: 10) {
                    planRow(.basic, detail: "Up to \(SubscriptionStore.Plan.basic.limit ?? 0) records")
                    planRow(.pro, detail: "Unlimited records")
                    Button { showPlans = true } label: {
                        Text(store.plan == .free ? "See plans" : "Change plan").font(Typeface.text(15, weight: .semibold)).frame(maxWidth: .infinity, minHeight: 44)
                    }
                    .buttonStyle(.primary)
                    HStack {
                        if store.appStorePlan != .free {
                            Button("Manage subscription") { manage = true }
                        }
                        Spacer()
                        Button(restoring ? "Restoring…" : "Restore purchases") {
                            restoring = true
                            Task {
                                defer { restoring = false }
                                do {
                                    try await store.restore()
                                    model.show(store.appStorePlan == .free ? "No active plan found for this Apple ID." : "Restored \(store.appStorePlan.name).")
                                } catch {
                                    model.show("Couldn't reach the App Store. Try again.")
                                }
                            }
                        }
                        .disabled(restoring)
                    }
                    .font(Typeface.text(13, weight: .semibold))
                    .foregroundStyle(Palette.accent)
                }
            }
        }
        .sheet(isPresented: $showPlans) { PlansSheet() }
        .manageSubscriptionsSheet(isPresented: $manage)
        .task { await store.load() }
    }

    private var usage: String {
        guard let limit = store.plan.limit else { return "\(used) records, no limit" }
        return "\(used) of \(limit) records used"
    }

    private func planRow(_ plan: SubscriptionStore.Plan, detail: String) -> some View {
        let on = store.plan == plan
        return HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(plan.name).font(Typeface.text(15, weight: .bold)).foregroundStyle(Palette.ink)
                Text(detail).font(Typeface.text(12.5)).foregroundStyle(Palette.inkSoft)
            }
            Spacer()
            Text(on ? "Current" : (store.package(plan).map { "\($0.localizedPriceString)/month" } ?? (plan == .pro ? "₹100/month" : "₹50/month")))
                .font(Typeface.text(13, weight: .semibold))
                .foregroundStyle(on ? Palette.accent : Palette.ink)
        }
        .padding(12)
        .background(on ? Palette.accentSoft.opacity(0.4) : .white, in: .rect(cornerRadius: 12, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(on ? Palette.accent : Palette.line))
    }
}
