import SwiftUI

struct ModelPickerView: View {
    @EnvironmentObject private var app: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var search = ""
    @State private var refreshing = false
    @State private var showProviders = false

    init() {}

    private var lang: InAppLanguage { app.effectiveLanguage }
    private var sections: [ModelSection] { app.filteredSections(search) }

    var body: some View {
        VStack(spacing: 0) {
            header
            Divider().overlay(Theme.border)

            searchBar
                .padding(.horizontal, 18)
                .padding(.vertical, 12)

            if let error = app.modelsError, app.models.isEmpty {
                ErrorBanner(message: error) {
                    refresh()
                }
                .padding(.horizontal, 18)
                .padding(.bottom, 8)
            }

            if sections.isEmpty {
                emptyState
            } else {
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 18) {
                        ForEach(sections) { section in
                            sectionView(section)
                        }
                    }
                    .padding(.horizontal, 18)
                    .padding(.bottom, 18)
                }
            }

            Divider().overlay(Theme.border)

            Button {
                showProviders = true
            } label: {
                HStack(spacing: 7) {
                    Image(systemName: "cloud")
                        .font(.system(size: 13, weight: .medium))
                    Text(L10n.t("model.manageCloud", lang))
                        .font(.system(size: 13, weight: .medium))
                    Spacer()
                    Image(systemName: "chevron.right")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundColor(Theme.tertiaryText)
                }
                .foregroundColor(Theme.accent)
                .padding(.horizontal, 18)
                .padding(.vertical, 14)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
        }
        .background(Theme.background.ignoresSafeArea())
        .interactiveDismissDisabled(refreshing)
        .sheet(isPresented: $showProviders) {
            CloudProviderManagerView()
                .environmentObject(app)
        }
    }

    private var header: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(L10n.t("model.title", lang))
                    .font(.system(size: 20, weight: .bold))
                    .foregroundColor(Theme.primaryText)
                Text(L10n.f("model.ready", lang, app.totalModelCount))
                    .font(.system(size: 11))
                    .foregroundColor(Theme.tertiaryText)
            }
            Spacer()
            Button {
                refresh()
            } label: {
                if refreshing {
                    ProgressView().scaleEffect(0.75).tint(Theme.accent)
                        .frame(width: 34, height: 34)
                } else {
                    Image(systemName: "arrow.clockwise")
                        .font(.system(size: 14, weight: .medium))
                        .foregroundColor(Theme.secondaryText)
                        .frame(width: 34, height: 34)
                        .background(Theme.card)
                        .clipShape(Circle())
                }
            }
            .buttonStyle(.plain)
            Button {
                dismiss()
            } label: {
                Image(systemName: "xmark")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(Theme.secondaryText)
                    .frame(width: 34, height: 34)
                    .background(Theme.card)
                    .clipShape(Circle())
            }
            .buttonStyle(.plain)
        }
        .padding(.horizontal, 18)
        .padding(.vertical, 16)
    }

    private var searchBar: some View {
        HStack(spacing: 8) {
            Image(systemName: "magnifyingglass")
                .font(.system(size: 13))
                .foregroundColor(Theme.tertiaryText)
            TextField(L10n.t("model.search", lang), text: $search)
                .font(.system(size: 13))
                .foregroundColor(Theme.primaryText)
                .textInputAutocapitalization(.never)
                .disableAutocorrection(true)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .background(Theme.field)
        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
    }

    private var emptyState: some View {
        VStack(spacing: 12) {
            Spacer(minLength: 40)
            Image(systemName: "square.stack.3d.up")
                .font(.system(size: 30, weight: .light))
                .foregroundColor(Theme.tertiaryText)
            Text(L10n.t("model.empty", lang))
                .font(.system(size: 15, weight: .semibold))
                .foregroundColor(Theme.primaryText)
            Text(L10n.t("model.empty.hint", lang))
                .font(.system(size: 12))
                .foregroundColor(Theme.tertiaryText)
                .multilineTextAlignment(.center)
            Button {
                refresh()
            } label: {
                Text(L10n.t("model.refresh", lang))
                    .font(.system(size: 13, weight: .medium))
                    .foregroundColor(Theme.accent)
            }
            .buttonStyle(.plain)
            Spacer()
        }
        .frame(maxWidth: .infinity)
    }

    private func sectionView(_ section: ModelSection) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .firstTextBaseline, spacing: 8) {
                Image(systemName: section.id == "internal" ? "server.rack" : "cloud")
                    .font(.system(size: 11, weight: .medium))
                    .foregroundColor(Theme.tertiaryText)
                Text(section.title)
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundColor(Theme.secondaryText)
                Spacer()
                Text("\(section.entries.count)")
                    .font(.system(size: 10, weight: .medium))
                    .foregroundColor(Theme.tertiaryText)
            }
            if let subtitle = section.subtitle, !subtitle.isEmpty {
                Text(subtitle)
                    .font(.system(size: 10))
                    .foregroundColor(Theme.tertiaryText)
                    .lineLimit(1)
            }

            ForEach(section.entries) { entry in
                modelRow(entry)
            }
        }
    }

    private func modelRow(_ entry: ModelEntry) -> some View {
        let selected = app.selectedEntry?.id == entry.id
        return Button {
            app.select(entry)
            dismiss()
        } label: {
            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(entry.displayName)
                        .font(.system(size: 14, weight: .medium))
                        .foregroundColor(Theme.primaryText)
                        .lineLimit(1)
                    HStack(spacing: 6) {
                        Text(entry.modelID)
                            .font(.system(size: 10))
                            .foregroundColor(Theme.tertiaryText)
                            .lineLimit(1)
                        if entry.isCloud {
                            Text(entry.providerName)
                                .font(.system(size: 9, weight: .medium))
                                .foregroundColor(Theme.accent)
                                .padding(.horizontal, 5)
                                .padding(.vertical, 2)
                                .background(Theme.accent.opacity(0.10))
                                .clipShape(Capsule())
                        }
                    }
                }
                Spacer(minLength: 6)
                if selected {
                    Text(L10n.t("model.current", lang))
                        .font(.system(size: 10, weight: .semibold))
                        .foregroundColor(Theme.accent)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(Theme.accent.opacity(0.12))
                        .clipShape(Capsule())
                }
                Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                    .font(.system(size: 15))
                    .foregroundColor(selected ? Theme.accent : Theme.divider)
            }
            .padding(.horizontal, 13)
            .padding(.vertical, 11)
            .background(selected ? Theme.accent.opacity(0.08) : Theme.card)
            .overlay(
                RoundedRectangle(cornerRadius: 11, style: .continuous)
                    .stroke(selected ? Theme.accent.opacity(0.35) : Theme.border, lineWidth: 1)
            )
            .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
        }
        .buttonStyle(.plain)
    }

    private func refresh() {
        refreshing = true
        Task {
            await app.refreshModels()
            refreshing = false
        }
    }
}
