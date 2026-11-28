import SwiftUI

struct ReplyLanguagePickerView: View {
    @EnvironmentObject private var app: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var query = ""

    private var lang: InAppLanguage { app.effectiveLanguage }

    private var languages: [ReplyLanguage] {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return LanguageCatalog.all }
        return LanguageCatalog.all.filter {
            $0.nativeName.localizedCaseInsensitiveContains(q)
                || $0.englishName.localizedCaseInsensitiveContains(q)
                || $0.code.localizedCaseInsensitiveContains(q)
        }
    }

    var body: some View {
        NavigationView {
            List {
                Section {
                    ForEach(languages) { language in
                        Button {
                            app.replyLanguageCode = language.code
                            dismiss()
                        } label: {
                            HStack(spacing: 12) {
                                Text(language.flag)
                                    .font(.system(size: 20))
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(language.nativeName)
                                        .font(.system(size: 15, weight: .medium))
                                        .foregroundColor(Theme.primaryText)
                                    Text(language.code.isEmpty
                                         ? L10n.t("settings.replyLanguage.follow", lang)
                                         : "\(language.englishName) · \(language.code)")
                                        .font(.system(size: 10))
                                        .foregroundColor(Theme.tertiaryText)
                                }
                                Spacer()
                                if app.replyLanguageCode == language.code {
                                    Image(systemName: "checkmark.circle.fill")
                                        .font(.system(size: 17))
                                        .foregroundColor(Theme.accent)
                                }
                            }
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                    }
                } header: {
                    Text(L10n.t("settings.replyLanguage", lang))
                } footer: {
                    Text(L10n.t("settings.replyLanguage.footer", lang))
                }
            }
            .listStyle(.insetGrouped)
            .searchable(text: $query, prompt: L10n.t("settings.searchLanguage", lang))
            .navigationTitle(L10n.t("settings.replyLanguage", lang))
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(L10n.t("common.done", lang)) { dismiss() }
                }
            }
        }
        .navigationViewStyle(.stack)
    }
}
