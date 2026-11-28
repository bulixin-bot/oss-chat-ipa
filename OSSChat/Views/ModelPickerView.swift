import SwiftUI

struct ModelPickerView: View {
    @EnvironmentObject private var app: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var search = ""
    @State private var refreshing = false

    init() {}

    private var filtered: [ChatModel] {
        let q = search.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return app.models }
        return app.models.filter {
            $0.id.localizedCaseInsensitiveContains(q) || $0.displayName.localizedCaseInsensitiveContains(q)
        }
    }

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(L10n.t("model.title", app.effectiveLanguage))
                        .font(.system(size: 20, weight: .bold))
                        .foregroundColor(Theme.primaryText)
                    Text(L10n.f("model.ready", app.effectiveLanguage, app.models.count))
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

            Divider().overlay(Theme.border)

            HStack(spacing: 8) {
                Image(systemName: "magnifyingglass")
                    .font(.system(size: 13))
                    .foregroundColor(Theme.tertiaryText)
                TextField(L10n.t("model.search", app.effectiveLanguage), text: $search)
                    .font(.system(size: 13))
                    .foregroundColor(Theme.primaryText)
                    .textInputAutocapitalization(.never)
                    .disableAutocorrection(true)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .background(Theme.field)
            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
            .padding(.horizontal, 18)
            .padding(.vertical, 12)

            if let error = app.modelsError {
                ErrorBanner(message: error) {
                    refresh()
                }
                .padding(.horizontal, 18)
                .padding(.bottom, 8)
            }

            if filtered.isEmpty {
                VStack(spacing: 12) {
                    Spacer(minLength: 40)
                    Image(systemName: "square.stack.3d.up")
                        .font(.system(size: 30, weight: .light))
                        .foregroundColor(Theme.tertiaryText)
                    Text(L10n.t("model.empty", app.effectiveLanguage))
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(Theme.primaryText)
                    Text(L10n.t("model.empty.hint", app.effectiveLanguage))
                        .font(.system(size: 12))
                        .foregroundColor(Theme.tertiaryText)
                    Button {
                        refresh()
                    } label: {
                        Text(L10n.t("model.refresh", app.effectiveLanguage))
                            .font(.system(size: 13, weight: .medium))
                            .foregroundColor(Theme.accent)
                    }
                    .buttonStyle(.plain)
                    Spacer()
                }
                .frame(maxWidth: .infinity)
            } else {
                ScrollView {
                    LazyVStack(spacing: 7) {
                        ForEach(filtered) { model in
                            Button {
                                app.selectedModelID = model.id
                                dismiss()
                            } label: {
                                HStack(spacing: 10) {
                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(model.displayName)
                                            .font(.system(size: 14, weight: .medium))
                                            .foregroundColor(Theme.primaryText)
                                            .lineLimit(1)
                                        if model.displayName != model.id {
                                            Text(model.id)
                                                .font(.system(size: 10))
                                                .foregroundColor(Theme.tertiaryText)
                                                .lineLimit(1)
                                        }
                                    }
                                    Spacer(minLength: 6)
                                    if app.selectedModelID == model.id {
                                        Text(L10n.t("model.current", app.effectiveLanguage))
                                            .font(.system(size: 10, weight: .semibold))
                                            .foregroundColor(Theme.accent)
                                            .padding(.horizontal, 8)
                                            .padding(.vertical, 4)
                                            .background(Theme.accent.opacity(0.12))
                                            .clipShape(Capsule())
                                    }
                                    Image(systemName: app.selectedModelID == model.id ? "checkmark.circle.fill" : "circle")
                                        .font(.system(size: 15))
                                        .foregroundColor(app.selectedModelID == model.id ? Theme.accent : Theme.divider)
                                }
                                .padding(.horizontal, 13)
                                .padding(.vertical, 11)
                                .background(app.selectedModelID == model.id ? Theme.accent.opacity(0.08) : Theme.card)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 11, style: .continuous)
                                        .stroke(app.selectedModelID == model.id ? Theme.accent.opacity(0.35) : Theme.border, lineWidth: 1)
                                )
                                .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal, 18)
                    .padding(.bottom, 24)
                }
            }
        }
        .background(Theme.background.ignoresSafeArea())
        .interactiveDismissDisabled(refreshing)
    }

    private func refresh() {
        refreshing = true
        Task {
            await app.refreshModels()
            refreshing = false
        }
    }
}
