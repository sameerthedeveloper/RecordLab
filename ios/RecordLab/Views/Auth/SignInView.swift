import SwiftUI

/// Sign in (AuthModal): Google first, then email and password, with create-account and reset.
struct SignInView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss

    enum Mode { case signIn, create, reset }
    @State private var mode: Mode = .signIn
    @State private var name = ""
    @State private var email = ""
    @State private var password = ""
    @State private var busy = false
    @State private var error: String?

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    VStack(alignment: .leading, spacing: 6) {
                        Text(title).font(Typeface.display(28)).foregroundStyle(Palette.ink)
                        Text(subtitle).font(Typeface.text(14)).foregroundStyle(Palette.inkSoft)
                    }
                    .padding(.top, 8)

                    if mode != .reset {
                        Button { run { try await model.signInWithGoogle() } } label: {
                            HStack(spacing: 10) {
                                Text("G").font(.system(size: 17, weight: .bold, design: .rounded)).foregroundStyle(Palette.accent)
                                Text("Continue with Google").font(Typeface.text(15, weight: .semibold)).foregroundStyle(Palette.ink)
                            }
                            .frame(maxWidth: .infinity, minHeight: 50)
                            .background(.white, in: .capsule)
                            .overlay(Capsule().strokeBorder(Palette.line))
                            .shadow(color: Palette.ink.opacity(0.08), radius: 6, y: 3)
                        }
                        .buttonStyle(.pressable)
                        .disabled(busy)

                        HStack {
                            Rectangle().fill(Palette.line).frame(height: 1)
                            Text("or with email").font(Typeface.text(12)).foregroundStyle(Palette.inkSoft.opacity(0.7)).fixedSize()
                            Rectangle().fill(Palette.line).frame(height: 1)
                        }
                    }

                    VStack(spacing: 12) {
                        if mode == .create { InputField(placeholder: "Your name", text: $name) }
                        InputField(placeholder: "Email", text: $email, keyboard: .emailAddress)
                            .textInputAutocapitalization(.never)
                            .textContentType(.username)
                        if mode != .reset {
                            SecureField("Password", text: $password)
                                .font(Typeface.text(16))
                                .textContentType(mode == .create ? .newPassword : .password)
                                .fieldBackground(focused: false)
                        }
                    }

                    if let error {
                        Text(error).font(Typeface.text(13, weight: .medium)).foregroundStyle(Palette.danger)
                    }

                    Button { submit() } label: {
                        Group {
                            if busy { ProgressView().tint(.white) } else { Text(action) }
                        }
                        .font(Typeface.text(15, weight: .semibold))
                        .frame(maxWidth: .infinity, minHeight: 50)
                    }
                    .buttonStyle(.primary)
                    .disabled(busy || email.isBlank || (mode != .reset && password.isEmpty))

                    VStack(alignment: .leading, spacing: 10) {
                        if mode == .signIn {
                            Button("Forgot password?") { mode = .reset; error = nil }
                            Button("New here? Create an account") { mode = .create; error = nil }
                        } else {
                            Button("I have an account. Sign in") { mode = .signIn; error = nil }
                        }
                    }
                    .font(Typeface.text(14, weight: .semibold))

                    if !model.cloud {
                        Divider().padding(.vertical, 4)
                        Text("This build has no Firebase config, so it runs in demo mode with sample records kept on this phone.")
                            .font(Typeface.text(12)).foregroundStyle(Palette.inkSoft.opacity(0.8))
                        Button { model.signInDemo(); dismiss() } label: {
                            Text("Open demo records").font(Typeface.text(14, weight: .semibold))
                        }
                    }
                }
                .padding(20)
            }
            .background { AppCanvas() }
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } } }
            .animation(.snappy, value: mode)
        }
        .presentationDragIndicator(.visible)
        .onChange(of: model.user) { _, u in if u != nil { dismiss() } }
    }

    private var title: String {
        switch mode { case .signIn: "Sign in"; case .create: "Create your account"; case .reset: "Reset your password" }
    }
    private var subtitle: String {
        switch mode {
        case .signIn: "Your records follow you to every device you sign in from."
        case .create: "Save records to the cloud and open them anywhere."
        case .reset: "We'll email you a link to choose a new password."
        }
    }
    private var action: String {
        switch mode { case .signIn: "Sign in"; case .create: "Create account"; case .reset: "Send reset link" }
    }

    private func submit() {
        switch mode {
        case .signIn: run { try await model.signIn(email: email, password: password) }
        case .create: run { try await model.createAccount(name: name, email: email, password: password) }
        case .reset:
            run {
                try await model.resetPassword(email: email)
                model.show("Reset link sent. Check your email.")
                mode = .signIn
            }
        }
    }

    private func run(_ work: @escaping () async throws -> Void) {
        busy = true
        error = nil
        Task {
            do { try await work() } catch {
                let ns = error as NSError
                // Closing Google's sheet isn't an error worth showing.
                if ns.domain != "com.google.GIDSignIn" || ns.code != -5 { self.error = Self.message(for: error) }
            }
            busy = false
        }
    }

    private static func message(for error: Error) -> String {
        let text = error.localizedDescription
        if text.contains("password is invalid") || text.contains("credential") { return "Email or password is wrong. Check both and try again." }
        if text.contains("no user record") { return "No account uses that email. Create one instead." }
        if text.contains("already in use") { return "That email already has an account. Sign in instead." }
        if text.contains("network") { return "Can't reach the server. Check your connection." }
        return text
    }
}
