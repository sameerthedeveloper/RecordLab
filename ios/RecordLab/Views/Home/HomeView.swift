import SwiftUI

/// Phone home (MobileHome.tsx): pick up the last record, start a new one, jump to a subject or a
/// recent file, and see the week at a glance.
struct HomeView: View {
    @Environment(AppModel.self) private var model
    @Environment(Router.self) private var router
    @State private var busyId: String?

    private var sorted: [CloudDocument] { (model.documents ?? []).sorted { $0.touched > $1.touched } }

    var body: some View {
        ZStack {
            AppCanvas()
            ScrollView {
                VStack(alignment: .leading, spacing: 24) {
                    header
                    lead
                    actions
                    if let docs = model.documents, !docs.isEmpty, model.user != nil { WeekStrip(documents: docs) }
                    subjects
                    recent
                }
                .padding(.horizontal, 16)
                .padding(.top, 8)
                .padding(.bottom, 32)
                .frame(maxWidth: 480)
                .frame(maxWidth: .infinity)
            }
            .scrollIndicators(.hidden)
        }
    }

    // MARK: Header

    private var header: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 8) {
                Text(Date.now.formatted(.dateTime.weekday(.wide).day().month(.wide)))
                    .font(Typeface.text(12, weight: .medium))
                    .foregroundStyle(Palette.inkSoft)
                    .lineLimit(1)
                Spacer()
                EditorPill(compact: true) { router.newRecord(model) }
                AccountChip()
            }
            Text(greeting + (model.user?.firstName.map { ", \($0)" } ?? ""))
                .font(Typeface.display(30))
                .tracking(-0.4)
                .foregroundStyle(Palette.ink)
                .accessibilityAddTraits(.isHeader)
        }
    }

    private var greeting: String {
        let h = Calendar.current.component(.hour, from: .now)
        return h < 12 ? "Good morning" : h < 18 ? "Good afternoon" : "Good evening"
    }

    // MARK: Continue card

    @ViewBuilder private var lead: some View {
        if model.user == nil {
            message("Your records live here", "Sign in to see saved records, pick up where you left off and open them on any device.")
        } else if model.documents == nil {
            RoundedRectangle(cornerRadius: 28, style: .continuous)
                .fill(Palette.ink.opacity(0.05))
                .frame(height: 176)
                .phaseAnimator([0.5, 1]) { v, o in v.opacity(o) } animation: { _ in .easeInOut(duration: 0.9) }
                .accessibilityLabel("Loading your records")
        } else if let latest = sorted.first {
            HStack(alignment: .top, spacing: 16) {
                FileThumb(document: latest)
                    .frame(width: 112, height: 148)
                    .background(Palette.paper)
                    .clipShape(.rect(cornerRadius: 12, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(Palette.line))
                VStack(alignment: .leading, spacing: 4) {
                    Text("Pick up where you left off")
                        .font(Typeface.text(12, weight: .semibold))
                        .foregroundStyle(Palette.accent)
                    Text(latest.title)
                        .font(Typeface.display(19))
                        .foregroundStyle(Palette.ink)
                        .lineLimit(2)
                    Text(latest.data.thumbText.isEmpty ? "Edited \(relativeTime(latest.updatedAt))" : latest.data.thumbText)
                        .font(Typeface.text(12))
                        .foregroundStyle(Palette.inkSoft)
                        .lineLimit(2)
                    Spacer(minLength: 8)
                    Button { router.open(latest) } label: {
                        Label("Continue", systemImage: "pencil")
                            .font(Typeface.text(14, weight: .semibold))
                            .frame(maxWidth: .infinity, minHeight: 44)
                    }
                    .buttonStyle(.primary)
                }
            }
            .padding(16)
            .panel()
            .accessibilityElement(children: .contain)
            .accessibilityLabel("Continue editing")
        } else {
            message("Nothing saved yet", "Write a record in the editor, then Save to cloud to find it here.")
        }
    }

    private func message(_ title: String, _ body: String) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(title).font(Typeface.display(19)).foregroundStyle(Palette.ink)
            Text(body).font(Typeface.text(14)).foregroundStyle(Palette.inkSoft)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(20)
        .panel()
    }

    // MARK: Quick actions

    private var actions: some View {
        Grid(horizontalSpacing: 12) {
            GridRow {
                Button { router.newRecord(model) } label: {
                    HStack(spacing: 12) {
                        Image(systemName: "plus").font(.system(size: 19, weight: .bold))
                        Text("New record").font(Typeface.text(14, weight: .semibold))
                        Spacer(minLength: 0)
                    }
                    .padding(.horizontal, 16)
                    .frame(maxWidth: .infinity, minHeight: 64)
                }
                .buttonStyle(PrimaryButtonStyle(radius: 28))

                Button { router.filesFolder = nil; router.tab = .files } label: {
                    HStack(spacing: 12) {
                        Image(systemName: "doc.on.doc").font(.system(size: 18)).foregroundStyle(Palette.accent)
                        Text("All files" + (model.documents.map { " (\($0.count))" } ?? ""))
                            .font(Typeface.text(14, weight: .semibold))
                            .foregroundStyle(Palette.ink)
                        Spacer(minLength: 0)
                    }
                    .padding(.horizontal, 16)
                    .frame(maxWidth: .infinity, minHeight: 64)
                    .panel()
                }
                .buttonStyle(.pressable)
            }
            GridRow {
                Button { router.pasteLink = true } label: {
                    HStack(spacing: 10) {
                        Image(systemName: "link").font(.system(size: 15, weight: .semibold)).foregroundStyle(Palette.accent)
                        Text("Open a shared link").font(Typeface.text(13.5, weight: .semibold)).foregroundStyle(Palette.ink)
                        Spacer(minLength: 0)
                        Image(systemName: "chevron.right").font(.system(size: 12, weight: .bold)).foregroundStyle(Palette.inkSoft.opacity(0.4))
                    }
                    .padding(.horizontal, 16)
                    .frame(maxWidth: .infinity, minHeight: 48)
                    .panel()
                }
                .buttonStyle(.pressable)
                .gridCellColumns(2)
            }
        }
    }

    // MARK: Subjects

    @ViewBuilder private var subjects: some View {
        if let folders = model.folders, !folders.isEmpty {
            VStack(alignment: .leading, spacing: 8) {
                SectionTitle(text: "Subjects")
                ScrollView(.horizontal) {
                    HStack(spacing: 10) {
                        ForEach(folders) { f in
                            let n = model.documents?.filter { $0.folderId == f.id }.count ?? 0
                            Button { router.filesFolder = f.id; router.tab = .files } label: {
                                HStack(spacing: 10) {
                                    Image(systemName: "folder").font(.system(size: 19)).foregroundStyle(Palette.accent)
                                    VStack(alignment: .leading, spacing: 1) {
                                        Text(f.name).font(Typeface.text(13, weight: .semibold)).foregroundStyle(Palette.ink).lineLimit(1)
                                        Text("\(n) \(n == 1 ? "file" : "files")").font(Typeface.text(11)).foregroundStyle(Palette.inkSoft.opacity(0.7))
                                    }
                                    Spacer(minLength: 0)
                                }
                                .padding(.horizontal, 14)
                                .frame(width: 168, height: 58)
                                .panel(radius: 22)
                            }
                            .buttonStyle(.pressable)
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 18)
                }
                .scrollIndicators(.hidden)
                .padding(.horizontal, -16)
                .padding(.vertical, -18)
            }
        }
    }

    // MARK: Recent

    @ViewBuilder private var recent: some View {
        let items = Array(sorted.dropFirst().prefix(6))
        if !items.isEmpty {
            VStack(alignment: .leading, spacing: 8) {
                SectionTitle(text: "Recent")
                VStack(spacing: 0) {
                    ForEach(Array(items.enumerated()), id: \.element.id) { i, d in
                        if i > 0 { Rectangle().fill(Palette.line).frame(height: 1) }
                        HStack(spacing: 0) {
                            Button { router.open(d) } label: {
                                HStack(spacing: 12) {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(d.title).font(Typeface.text(14, weight: .semibold)).foregroundStyle(Palette.ink).lineLimit(1)
                                        Text((d.exercise.isBlank ? "" : "Ex. \(d.exercise) · ") + relativeTime(d.updatedAt))
                                            .font(Typeface.text(12)).foregroundStyle(Palette.inkSoft.opacity(0.8)).lineLimit(1)
                                    }
                                    Spacer(minLength: 0)
                                    Image(systemName: "chevron.right").font(.system(size: 13, weight: .semibold)).foregroundStyle(Palette.inkSoft.opacity(0.5))
                                }
                                .padding(.leading, 16)
                                .padding(.trailing, 8)
                                .frame(minHeight: 58)
                                .contentShape(.rect)
                            }
                            .buttonStyle(.plain)

                            Button {
                                busyId = d.id
                                Task { await sharePDF(for: d, model: model); busyId = nil }
                            } label: {
                                Group {
                                    if busyId == d.id { ProgressView() } else { Image(systemName: "arrow.down.doc").font(.system(size: 17)) }
                                }
                                .foregroundStyle(Palette.inkSoft)
                                .frame(width: 44, height: 44)
                                .contentShape(.circle)
                            }
                            .buttonStyle(.plain)
                            .disabled(busyId == d.id)
                            .padding(.trailing, 8)
                            .accessibilityLabel("Download PDF of \(d.title)")
                        }
                    }
                }
                .panel()
            }
        }
    }
}

/// Seven-day strip, oldest to today: how many records were touched each day.
struct WeekStrip: View {
    let documents: [CloudDocument]

    private var days: [(label: String, count: Int, today: Bool)] {
        let cal = Calendar.current
        let start = cal.startOfDay(for: .now)
        let letters = ["S", "M", "T", "W", "T", "F", "S"]
        return (0..<7).map { i in
            let day = cal.date(byAdding: .day, value: i - 6, to: start)!
            let next = cal.date(byAdding: .day, value: 1, to: day)!
            let n = documents.filter { $0.touched >= day && $0.touched < next }.count
            return (letters[cal.component(.weekday, from: day) - 1], n, i == 6)
        }
    }

    var body: some View {
        let days = days
        let total = days.reduce(0) { $0 + $1.count }
        let peak = max(1, days.map(\.count).max() ?? 1)
        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .firstTextBaseline) {
                Text("This week").font(Typeface.display(17)).foregroundStyle(Palette.ink)
                Spacer()
                Text("\(total) \(total == 1 ? "record" : "records") edited").font(Typeface.text(12)).foregroundStyle(Palette.inkSoft)
            }
            HStack(alignment: .bottom, spacing: 8) {
                ForEach(Array(days.enumerated()), id: \.offset) { _, d in
                    VStack(spacing: 6) {
                        Spacer(minLength: 0)
                        RoundedRectangle(cornerRadius: 6, style: .continuous)
                            .fill(d.count == 0 ? Palette.line : d.today ? Palette.accent : Palette.accent.opacity(0.45))
                            .frame(maxWidth: 28)
                            .frame(height: d.count == 0 ? 3 : max(7, 48 * CGFloat(d.count) / CGFloat(peak)))
                        Text(d.label)
                            .font(.system(size: 10, weight: .semibold))
                            .foregroundStyle(d.today ? Palette.accent : Palette.inkSoft.opacity(0.7))
                    }
                    .frame(maxWidth: .infinity)
                }
            }
            .frame(height: 64)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel("Records edited per day: \(days.map { String($0.count) }.joined(separator: ", "))")
        }
        .padding(16)
        .panel()
    }
}
