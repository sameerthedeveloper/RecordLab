import SwiftUI

/// A miniature of the record's first page, so a file is recognisable at a glance (CloudFileViews FileThumb).
struct FileThumb: View {
    let document: CloudDocument

    var body: some View {
        let p = document.data
        VStack(alignment: .leading, spacing: 4) {
            HStack(alignment: .firstTextBaseline) {
                Text("Ex. \(p["exercise_number"].isBlank ? "—" : p["exercise_number"])")
                    .font(Typeface.display(7.5))
                Spacer(minLength: 2)
                Text(p.printedDate).font(Typeface.mono(5)).foregroundStyle(Palette.inkSoft)
            }
            .padding(.bottom, 3)
            .overlay(alignment: .bottom) { Rectangle().fill(Palette.ink.opacity(0.7)).frame(height: 0.5) }

            Text(p["title"].isBlank ? document.title : p["title"])
                .font(Typeface.display(8.5))
                .lineLimit(2)
            let aim = String(p.thumbText.prefix(140))
            if aim.isEmpty {
                VStack(alignment: .leading, spacing: 3) {
                    Rectangle().fill(Palette.line).frame(height: 2)
                    Rectangle().fill(Palette.line).frame(height: 2).padding(.trailing, 12)
                }
                .padding(.top, 2)
            } else {
                Text(aim).font(.system(size: 5.5)).lineSpacing(1.2).foregroundStyle(Palette.inkSoft).lineLimit(4)
            }
            let code = p.thumbCode
            if code.contains(where: { !$0.isBlank }) {
                Text(code.joined(separator: "\n"))
                    .font(Typeface.mono(4.5))
                    .foregroundStyle(Palette.inkSoft)
                    .lineLimit(5)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(3)
                    .background(Palette.paper, in: .rect(cornerRadius: 2))
            }
            Spacer(minLength: 0)
        }
        .foregroundStyle(Palette.ink)
        .padding(8)
        .aspectRatio(210 / 297, contentMode: .fit)
        .background(.white)
        .overlay(Rectangle().strokeBorder(Palette.line))
        .shadow(color: Palette.ink.opacity(0.08), radius: 1, y: 1)
        .shadow(color: Palette.ink.opacity(0.18), radius: 7, y: 6)
        .padding(10)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .accessibilityHidden(true)
    }
}

struct ToastView: View {
    let message: String
    var body: some View {
        Text(message)
            .font(Typeface.text(14, weight: .semibold))
            .foregroundStyle(.white)
            .multilineTextAlignment(.center)
            .padding(.horizontal, 18)
            .padding(.vertical, 12)
            .background(Palette.ink.opacity(0.92), in: .capsule)
            .shadow(color: Palette.ink.opacity(0.3), radius: 16, y: 8)
            .padding(.horizontal, 24)
            .transition(.move(edge: .top).combined(with: .opacity))
            .accessibilityAddTraits(.updatesFrequently)
    }
}

/// Avatar chip that opens the account menu; a Sign in pill when signed out (AccountMenu.tsx).
struct AccountChip: View {
    @Environment(AppModel.self) private var model
    @State private var signingIn = false

    var body: some View {
        Group {
            if let user = model.user {
                Menu {
                    Section(user.displayName ?? user.email ?? "") {
                        if let email = user.email, user.displayName != nil { Text(email) }
                    }
                    Button(role: .destructive) { model.signOut() } label: {
                        Label("Sign out", systemImage: "rectangle.portrait.and.arrow.right")
                    }
                } label: {
                    Avatar(user: user, size: 30)
                        .padding(3)
                        .background(.white, in: .circle)
                        .overlay(Circle().strokeBorder(.black.opacity(0.06)))
                        .shadow(color: Palette.ink.opacity(0.18), radius: 6, y: 2)
                }
                .accessibilityLabel("Account")
            } else {
                Button { signingIn = true } label: {
                    Label("Sign in", systemImage: "person.crop.circle")
                        .font(Typeface.text(13, weight: .semibold))
                        .padding(.horizontal, 14)
                        .frame(minHeight: 40)
                }
                .buttonStyle(.primary)
            }
        }
        .sheet(isPresented: $signingIn) { SignInView() }
    }
}

struct Avatar: View {
    let user: AppUser
    var size: CGFloat = 28
    var body: some View {
        Group {
            if let url = user.photoURL {
                AsyncImage(url: url) { img in img.resizable().scaledToFill() } placeholder: { initial }
            } else {
                initial
            }
        }
        .frame(width: size, height: size)
        .clipShape(.circle)
    }

    private var initial: some View {
        Text(user.initial)
            .font(.system(size: size * 0.42, weight: .bold))
            .foregroundStyle(Palette.accentInk)
            .frame(width: size, height: size)
            .background(Palette.accentSoft)
    }
}

/// Small serif section heading used across Home and Files.
struct SectionTitle: View {
    let text: String
    var body: some View {
        Text(text)
            .font(Typeface.display(17))
            .foregroundStyle(Palette.ink)
            .padding(.horizontal, 4)
            .accessibilityAddTraits(.isHeader)
    }
}

/// Opens the record editor; sits in the header (the editor is where you work, not a tab).
struct EditorPill: View {
    var compact = false
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                Image(systemName: "pencil").font(.system(size: compact ? 16 : 13, weight: .bold))
                if !compact { Text("Editor").font(Typeface.text(13, weight: .semibold)) }
            }
            .foregroundStyle(Palette.accentInk)
            .frame(width: compact ? 40 : nil, height: 40)
            .padding(.horizontal, compact ? 0 : 14)
            .background(Palette.accentSoft, in: .capsule)
        }
        .buttonStyle(.pressable)
        .accessibilityLabel("Open the editor")
    }
}

/// Exports a record to PDF and opens the share sheet.
@MainActor
func sharePDF(for document: CloudDocument, model: AppModel) async {
    do {
        let url = try await PDFExporter.export(document.data, font: model.settings.font, title: document.title)
        presentShare(url)
    } catch {
        model.show("Unable to create the PDF.")
    }
}

@MainActor
func presentShare(_ url: URL) {
    guard let root = UIApplication.shared.connectedScenes.compactMap({ ($0 as? UIWindowScene)?.keyWindow?.rootViewController }).first else { return }
    var top = root
    while let p = top.presentedViewController { top = p }
    let vc = UIActivityViewController(activityItems: [url], applicationActivities: nil)
    vc.popoverPresentationController?.sourceView = top.view
    top.present(vc, animated: true)
}
