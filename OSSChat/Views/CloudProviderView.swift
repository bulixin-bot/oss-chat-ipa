import SwiftUI

enum CloudProviderSheet: Identifiable {
    case edit(CloudProvider)
    case create

    var id: String {
        switch self {
        case .edit(let provider): return "edit-\(provider.id)"
        case .create: return "create"
        }
    }
}

struct CloudProviderManagerView: View {
    @EnvironmentObject private var app: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var activeSheet: CloudProviderSheet?

    private var lang: InAppLanguage { app.effectiveLanguage }

    var body: some View {
        NavigationView {
            List {
                Section {
                    if app.providers.isEmpty {
                        Text(L10n.t("provider.empty", lang))
                            .font(.system(size: 13))
                            .foregroundColor(Theme.secondaryText)
                    } else {
                        ForEach(app.providers) { provider in
                            Button {
                                activeSheet = .edit(provider)
                            } label: {
                                providerRow(provider)
                            }
                            .buttonStyle(.plain)
                            .swipeActions(edge: .trailing, allowsFullSwipe: false) {
                                Button(role: .destructive) {
                                    app.deleteProvider(provider.id)
                                } label: {
                                    Label(L10n.t("common.delete", lang), systemImage: "trash")
                                }
                            }
                        }
                    }
                } header: {
                    Text(L10n.t("provider.list", lang))
                } footer: {
                    Text(L10n.t("provider.list.hint", lang))
                }

                Section {
                    Button {
                        activeSheet = .create
                    } label: {
                        Label(L10n.t("provider.add", lang), systemImage: "plus.circle.fill")
                            .foregroundColor(Theme.accent)
                    }
                    Button {
                        app.restoreBuiltInProviders()
                    } label: {
                        Label(L10n.t("provider.restore", lang), systemImage: "arrow.counterclockwise")
                            .foregroundColor(Theme.secondaryText)
                    }
                }
            }
            .listStyle(.insetGrouped)
            .navigationTitle(L10n.t("provider.title", lang))
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(L10n.t("common.done", lang)) { dismiss() }
                }
            }
        }
        .navigationViewStyle(.stack)
        .sheet(item: $activeSheet) { sheet in
            switch sheet {
            case .edit(let provider):
                CloudProviderEditorView(provider: provider)
                    .environmentObject(app)
            case .create:
                CloudProviderEditorView(provider: CloudProvider(
                    name: L10n.t("provider.custom.name", lang),
                    baseURL: "",
                    apiKey: "",
                    models: [],
                    builtin: false,
                    enabled: true,
                    note: L10n.t("provider.custom.note", lang)
                ))
                .environmentObject(app)
            }
        }
    }

    private func providerRow(_ provider: CloudProvider) -> some View {
        HStack(spacing: 12) {
            Image(systemName: provider.builtin ? "cloud.fill" : "square.stack.3d.up.fill")
                .font(.system(size: 15, weight: .medium))
                .foregroundColor(provider.enabled ? Theme.accent : Theme.tertiaryText)
                .frame(width: 26, height: 26)
                .background((provider.enabled ? Theme.accent : Theme.tertiaryText).opacity(0.10))
                .clipShape(RoundedRectangle(cornerRadius: 7, style: .continuous))

            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 5) {
                    Text(provider.name)
                        .font(.system(size: 14, weight: .medium))
                        .foregroundColor(Theme.primaryText)
                        .lineLimit(1)
                    if provider.builtin {
                        Text(L10n.t("provider.builtin", lang))
                            .font(.system(size: 9, weight: .medium))
                            .foregroundColor(Theme.tertiaryText)
                            .padding(.horizontal, 5)
                            .padding(.vertical, 2)
                            .background(Theme.field)
                            .clipShape(Capsule())
                    }
                }
                Text(provider.host)
                    .font(.system(size: 10))
                    .foregroundColor(Theme.tertiaryText)
                    .lineLimit(1)
                Text(L10n.f("provider.models.count", lang, provider.models.count))
                    .font(.system(size: 10))
                    .foregroundColor(provider.enabled ? Theme.secondaryText : Theme.tertiaryText)
            }
            Spacer()
            if !provider.enabled {
                Text(L10n.t("provider.disabled", lang))
                    .font(.system(size: 10))
                    .foregroundColor(Theme.tertiaryText)
            }
            Image(systemName: "chevron.right")
                .font(.system(size: 11, weight: .semibold))
                .foregroundColor(Theme.tertiaryText)
        }
        .padding(.vertical, 3)
    }
}

struct CloudProviderEditorView: View {
    @EnvironmentObject private var app: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var draft: CloudProvider
    @State private var modelsText: String
    @State private var message: String?
    @State private var errorMessage: String?
    @State private var fetching = false

    init(provider: CloudProvider) {
        _draft = State(initialValue: provider)
        _modelsText = State(initialValue: provider.models.joined(separator: "\n"))
    }

    private var lang: InAppLanguage { app.effectiveLanguage }

    var body: some View {
        NavigationView {
            Form {
                Section {
                    TextField(L10n.t("provider.name", lang), text: $draft.name)
                    TextField(L10n.t("provider.baseurl", lang), text: $draft.baseURL)
                        .keyboardType(.URL)
                        .textInputAutocapitalization(.never)
                        .disableAutocorrection(true)
                    SecureField(L10n.t("provider.apikey", lang), text: $draft.apiKey)
                        .textInputAutocapitalization(.never)
                        .disableAutocorrection(true)
                    if !draft.apiKey.isEmpty {
                        Text(L10n.f("provider.key.hint", lang, draft.maskedKey))
                            .font(.system(size: 11))
                            .foregroundColor(Theme.tertiaryText)
                    }
                } header: {
                    Text(L10n.t("provider.basic", lang))
                }

                Section {
                    if draft.builtin {
                        ForEach(draft.models, id: \.self) { model in
                            Text(model)
                                .font(.system(size: 12, design: .monospaced))
                                .foregroundColor(Theme.primaryText)
                        }
                    } else {
                        TextEditor(text: $modelsText)
                            .font(.system(size: 12, design: .monospaced))
                            .frame(minHeight: 100)
                        Button {
                            fetchModels()
                        } label: {
                            HStack(spacing: 7) {
                                if fetching { ProgressView().scaleEffect(0.7) }
                                Text(fetching ? L10n.t("provider.fetching", lang) : L10n.t("provider.fetch", lang))
                            }
                            .foregroundColor(Theme.accent)
                        }
                        .disabled(fetching)
                    }
                    if let message {
                        Text(message)
                            .font(.system(size: 11))
                            .foregroundColor(Theme.secondaryText)
                    }
                    if let errorMessage {
                        Text(errorMessage)
                            .font(.system(size: 11))
                            .foregroundColor(Theme.danger)
                    }
                } header: {
                    Text(L10n.t("provider.models", lang))
                } footer: {
                    Text(draft.builtin ? L10n.t("provider.models.fixed", lang) : L10n.t("provider.models.hint", lang))
                }

                Section {
                    Toggle(L10n.t("provider.enabled", lang), isOn: $draft.enabled)
                        .tint(Theme.accent)
                    if !draft.builtin {
                        Toggle(L10n.t("provider.streaming", lang), isOn: $draft.streaming)
                            .tint(Theme.accent)
                    }
                } footer: {
                    Text(L10n.t("provider.streaming.hint", lang))
                        .font(.system(size: 11))
                }

                if !draft.builtin {
                    Section {
                        Button(role: .destructive) {
                            app.deleteProvider(draft.id)
                            dismiss()
                        } label: {
                            Text(L10n.t("provider.delete", lang))
                        }
                    }
                }
            }
            .navigationTitle(draft.name.isEmpty ? L10n.t("provider.title", lang) : draft.name)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(L10n.t("common.cancel", lang)) { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(L10n.t("common.save", lang)) { save() }
                }
            }
        }
        .navigationViewStyle(.stack)
    }

    private func fetchModels() {
        var provider = draft
        provider.baseURL = CloudProvider.normalize(provider.baseURL)
        provider.models = []
        guard !provider.baseURL.isEmpty else {
            errorMessage = L10n.t("error.invalidurl", lang)
            return
        }
        fetching = true
        message = nil
        errorMessage = nil
        Task { @MainActor in
            do {
                let list = try await app.refreshModels(for: provider)
                fetching = false
                if list.isEmpty {
                    errorMessage = L10n.t("provider.fetch.empty", lang)
                } else {
                    modelsText = list.joined(separator: "\n")
                    draft.models = list
                    message = L10n.f("provider.fetchsuccess", lang, list.count)
                }
            } catch {
                fetching = false
                errorMessage = app.friendly(error)
            }
        }
    }

    private func save() {
        var provider = draft
        provider.name = provider.name.trimmingCharacters(in: .whitespacesAndNewlines)
        provider.baseURL = CloudProvider.normalize(provider.baseURL)
        if provider.name.isEmpty { provider.name = L10n.t("provider.custom.name", lang) }
        if provider.builtin {
            // Fixed built-in models are kept as-is.
        } else {
            provider.models = modelsText
                .components(separatedBy: .newlines)
                .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                .filter { !$0.isEmpty }
                .reduce(into: [String]()) { result, model in
                    if !result.contains(model) { result.append(model) }
                }
        }
        app.updateProvider(provider)
        dismiss()
    }
}
