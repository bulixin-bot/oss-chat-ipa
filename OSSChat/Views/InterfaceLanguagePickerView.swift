import SwiftUI

struct InterfaceLanguagePickerView: View {
    @EnvironmentObject private var app: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var query = ""

    private var lang: InAppLanguage { app.effectiveLanguage }

    private var commonLanguages: [InAppLanguage] {
        [.system, .zhHans, .zhHant, .en, .ja, .ko, .es, .fr, .de, .ru, .ar, .pt, .it, .hi, .th, .vi]
    }

    private var filtered: [InAppLanguage] {
        let all = InAppLanguage.allCases
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return all }
        let needle = trimmed.lowercased()
        return all.filter {
            $0.nativeName.lowercased().contains(needle)
            || $0.englishName.lowercased().contains(needle)
            || $0.rawValue.lowercased().contains(needle)
        }
    }

    var body: some View {
        NavigationView {
            List {
                if query.isEmpty {
                    Section {
                        ForEach(commonLanguages) { language in
                            row(language)
                        }
                    } header: {
                        Text(L10n.t("settings.interface.common", lang))
                    }
                    Section {
                        ForEach(filtered) { language in
                            row(language)
                        }
                    } header: {
                        Text(L10n.t("settings.interface.all", lang))
                    }
                } else {
                    Section {
                        if filtered.isEmpty {
                            Text(L10n.t("chat.nomatch", lang))
                                .foregroundColor(Theme.secondaryText)
                        } else {
                            ForEach(filtered) { language in
                                row(language)
                            }
                        }
                    } header: {
                        Text(L10n.t("settings.interface.all", lang))
                    }
                }
            }
            .listStyle(.insetGrouped)
            .searchable(text: $query, prompt: L10n.t("settings.interface.search", lang))
            .navigationTitle(L10n.t("settings.interface.title", lang))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button(L10n.t("common.done", lang)) { dismiss() }
                        .foregroundColor(Theme.accent)
                }
            }
        }
    }

    @ViewBuilder
    private func row(_ language: InAppLanguage) -> some View {
        Button {
            app.language = language
            dismiss()
        } label: {
            HStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(language == .system ? L10n.t("settings.language.system", lang) : language.nativeName)
                        .font(.system(size: 14, weight: .medium))
                        .foregroundColor(Theme.primaryText)
                    if language != .system && language.englishName != language.nativeName {
                        Text(language.englishName)
                            .font(.system(size: 11))
                            .foregroundColor(Theme.tertiaryText)
                    }
                }
                Spacer()
                if app.language == language {
                    Image(systemName: "checkmark")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundColor(Theme.accent)
                }
            }
        }
        .buttonStyle(.plain)
    }
}
