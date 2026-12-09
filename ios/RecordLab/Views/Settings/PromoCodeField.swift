import SwiftUI

/// "Have a promo code?": one line to type an `RL-XXXX-XXXX` code an admin emailed. The server checks that it
/// was issued to this account's email, then adds Pro days; the plan arrives through the Firestore listener.
struct PromoCodeField: View {
    @Environment(AppModel.self) private var model
    /// Runs after a code is accepted (the paywall closes itself).
    var onRedeemed: () -> Void = {}

    @State private var code = ""
    @State private var working = false
    @State private var result: Result<String, PlanWeb.Failure>?
    @FocusState private var focused: Bool

    private var ready: Bool { code.filter { $0.isLetter || $0.isNumber }.count >= 8 }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Label("Have a promo code?", systemImage: "ticket")
                .font(Typeface.text(13, weight: .semibold))
                .foregroundStyle(Palette.inkSoft)

            HStack(spacing: 8) {
                TextField("RL-XXXX-XXXX", text: $code)
                    .font(.system(size: 16, weight: .medium, design: .monospaced))
                    .tracking(1.2)
                    .textInputAutocapitalization(.characters)
                    .autocorrectionDisabled()
                    .keyboardType(.asciiCapable)
                    .submitLabel(.go)
                    .focused($focused)
                    .onSubmit { Task { await apply() } }
                    .onChange(of: code) { _, new in
                        let up = new.uppercased()
                        if up != new { code = up }
                        if result != nil { result = nil }
                    }
                    .padding(.horizontal, 14)
                    .frame(minHeight: 46)
                    .background(.white, in: .rect(cornerRadius: 12, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(focused ? Palette.accent : Palette.line, lineWidth: focused ? 2 : 1))

                Button { Task { await apply() } } label: {
                    Group {
                        if working { ProgressView().tint(Palette.accent) } else { Text("Apply") }
                    }
                    .font(Typeface.text(15, weight: .semibold))
                    .foregroundStyle(Palette.accent)
                    .frame(minWidth: 64, minHeight: 46)
                    .background(Palette.accentSoft.opacity(0.6), in: .rect(cornerRadius: 12, style: .continuous))
                }
                .buttonStyle(.pressable)
                .disabled(!ready || working)
                .opacity(ready ? 1 : 0.5)
            }

            switch result {
            case .success(let message):
                Label(message, systemImage: "checkmark.seal.fill")
                    .font(Typeface.text(13, weight: .semibold))
                    .foregroundStyle(Palette.accentInk)
                    .fixedSize(horizontal: false, vertical: true)
            case .failure(let error):
                Text(error.localizedDescription)
                    .font(Typeface.text(13))
                    .foregroundStyle(Palette.danger)
                    .fixedSize(horizontal: false, vertical: true)
            case nil:
                EmptyView()
            }
        }
        .animation(.snappy(duration: 0.2), value: result == nil)
    }

    private func apply() async {
        guard ready, !working else { return }
        working = true
        focused = false
        defer { working = false }
        do {
            let r = try await PlanWeb.redeem(code: code)
            let message = r.until.isLifetime ? "\(r.plan.name) is yours for life." : "\(r.plan.name) is on until \(r.until.formatted(date: .abbreviated, time: .omitted))."
            result = .success(message)
            model.show("Code accepted. \(message)")
            code = ""
            try? await Task.sleep(for: .seconds(1.2))
            onRedeemed()
        } catch let e as PlanWeb.Failure {
            result = .failure(e)
        } catch {
            result = .failure(PlanWeb.Failure(error.localizedDescription))
        }
    }
}
