import SwiftUI

enum SettingsAlert: Identifiable {
    case logout
    case clear

    var id: String {
        switch self {
        case .logout: return "logout"
        case .clear: return "clear"
        }
    }
}

struct SettingsView: View {
    @EnvironmentObject private var app: AppModel
    @EnvironmentObject private var history: HistoryStore
    @Environment(\.dismiss) private var dismiss

    @State private var serverDraft = ""
    @State private var refreshing = false
    @State private var refreshMessage: String?
    @State private var settingsAlert: SettingsAlert?
    @State private var infoType: InfoType?
    @State private var showKBAdvanced = false

    init() {}

    private var lang: InAppLanguage { app.effectiveLanguage }

    var body: some View {
        VStack(spacing: 0) {
            header
            Divider().overlay(Theme.border)

            ScrollView {
                VStack(alignment: .leading, spacing: 22) {
                    connectionSection
                    appearanceSection
                    languageSection
                    chatSection
                    personalizationSection
                    historySection
                    aboutSection
                }
                .padding(.horizontal, 18)
                .padding(.top, 18)
                .padding(.bottom, 34)
            }
            .scrollDismissesKeyboardIfAvailable()
        }
        .background(Theme.background.ignoresSafeArea())
        .onAppear { serverDraft = app.server }
        .alert(item: $settingsAlert) { item in
            switch item {
            case .logout:
                return Alert(
                    title: Text(L10n.t("settings.logout.title", lang)),
                    message: Text(L10n.t("settings.logout.message", lang)),
                    primaryButton: .destructive(Text(L10n.t("settings.logout.confirm", lang))) {
                        history.clearAll()
                        app.logout()
                        dismiss()
                    },
                    secondaryButton: .cancel(Text(L10n.t("common.cancel", lang)))
                )
            case .clear:
                return Alert(
                    title: Text(L10n.t("settings.clear.title", lang)),
                    message: Text(L10n.t("settings.clear.message", lang)),
                    primaryButton: .destructive(Text(L10n.t("settings.clear.confirm", lang))) {
                        history.clearAll()
                    },
                    secondaryButton: .cancel(Text(L10n.t("common.cancel", lang)))
                )
            }
        }
        .sheet(item: $infoType) { type in
            InfoView(type: type).environmentObject(app)
        }
    }

    private var header: some View {
        HStack {
            Text(L10n.t("settings.title", lang))
                .font(.system(size: 22, weight: .bold))
                .foregroundColor(Theme.primaryText)
            Spacer()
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
        .padding(.horizontal, 20)
        .padding(.vertical, 16)
    }

    private var connectionSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            sectionTitle(L10n.t("settings.account", lang))

            VStack(spacing: 0) {
                HStack(spacing: 12) {
                    Text(app.email.isEmpty ? "—" : app.email)
                        .font(.system(size: 13))
                        .foregroundColor(Theme.primaryText)
                        .lineLimit(1)
                    Spacer()
                    Text("\(app.models.count)")
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(Theme.accent)
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 13)

                Divider().overlay(Theme.border)

                VStack(alignment: .leading, spacing: 8) {
                    Text(L10n.t("settings.server", lang))
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(Theme.secondaryText)
                    TextField(L10n.t("login.server.placeholder", lang), text: $serverDraft)
                        .font(.system(size: 13))
                        .foregroundColor(Theme.primaryText)
                        .keyboardType(.URL)
                        .textInputAutocapitalization(.never)
                        .disableAutocorrection(true)
                        .padding(.horizontal, 11)
                        .padding(.vertical, 10)
                        .background(Theme.field)
                        .clipShape(RoundedRectangle(cornerRadius: 9, style: .continuous))
                    Text(L10n.t("settings.server.hint", lang))
                        .font(.system(size: 11))
                        .foregroundColor(Theme.tertiaryText)
                        .lineSpacing(3)

                    HStack(spacing: 10) {
                        Button {
                            refresh()
                        } label: {
                            HStack(spacing: 6) {
                                if refreshing {
                                    ProgressView().scaleEffect(0.7).tint(Theme.accent)
                                }
                                Text(L10n.t("settings.reconnect", lang))
                                    .font(.system(size: 12, weight: .medium))
                            }
                            .foregroundColor(Theme.accent)
                        }
                        .buttonStyle(.plain)
                        .disabled(refreshing)

                        Spacer()

                        if let refreshMessage {
                            Text(refreshMessage)
                                .font(.system(size: 11))
                                .foregroundColor(Theme.tertiaryText)
                                .lineLimit(1)
                        }
                    }
                    .padding(.top, 2)
                }
                .padding(14)

                Divider().overlay(Theme.border)

                Button {
                    settingsAlert = .logout
                } label: {
                    HStack {
                        Text(L10n.t("settings.logout", lang))
                            .font(.system(size: 13, weight: .medium))
                            .foregroundColor(Theme.danger)
                        Spacer()
                        Image(systemName: "rectangle.portrait.and.arrow.right")
                            .font(.system(size: 13))
                            .foregroundColor(Theme.danger.opacity(0.8))
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 13)
                }
                .buttonStyle(.plain)
            }
            .background(Theme.card)
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .stroke(Theme.border, lineWidth: 1)
            )
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        }
    }

    private var appearanceSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            sectionTitle(L10n.t("settings.appearance", lang))
            VStack(alignment: .leading, spacing: 15) {
                Picker("", selection: $app.appearance) {
                    Text(L10n.t("settings.appearance.system", lang)).tag(AppearanceMode.system)
                    Text(L10n.t("settings.appearance.dark", lang)).tag(AppearanceMode.dark)
                    Text(L10n.t("settings.appearance.light", lang)).tag(AppearanceMode.light)
                }
                .pickerStyle(.segmented)

                Divider().overlay(Theme.border)

                HStack {
                    Text(L10n.t("settings.fontsize", lang))
                        .font(.system(size: 13))
                        .foregroundColor(Theme.primaryText)
                    Spacer()
                    Text(String(format: "%.0f%%", app.fontScale * 100))
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(Theme.secondaryText)
                }
                Slider(value: $app.fontScale, in: 0.85...1.30, step: 0.05)
                    .tint(Theme.accent)
                Text(L10n.t("chat.empty.subtitle", lang))
                    .font(.system(size: CGFloat(14 * app.fontScale)))
                    .foregroundColor(Theme.secondaryText)
                    .lineLimit(2)
            }
            .padding(14)
            .background(Theme.card)
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .stroke(Theme.border, lineWidth: 1)
            )
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        }
    }

    private var languageSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            sectionTitle(L10n.t("settings.language", lang))
            Picker("", selection: $app.language) {
                Text(L10n.t("settings.language.system", lang)).tag(InAppLanguage.system)
                Text(L10n.t("settings.language.zh", lang)).tag(InAppLanguage.zhHans)
                Text(L10n.t("settings.language.en", lang)).tag(InAppLanguage.en)
            }
            .pickerStyle(.segmented)
            .padding(14)
            .background(Theme.card)
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .stroke(Theme.border, lineWidth: 1)
            )
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        }
    }

    private var chatSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            sectionTitle(L10n.t("settings.chat", lang))
            VStack(alignment: .leading, spacing: 12) {
                Toggle(isOn: $app.kbEnabled) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text(L10n.t("settings.kb", lang))
                            .font(.system(size: 13, weight: .medium))
                            .foregroundColor(Theme.primaryText)
                        Text(L10n.t("settings.kb.hint", lang))
                            .font(.system(size: 11))
                            .foregroundColor(Theme.tertiaryText)
                            .lineSpacing(2)
                    }
                }
                .toggleStyle(SwitchToggleStyle(tint: Theme.accent))

                DisclosureGroup(isExpanded: $showKBAdvanced) {
                    VStack(alignment: .leading, spacing: 10) {
                        fieldLine(title: L10n.t("settings.kbid", lang), text: $app.kbID)
                        fieldLine(title: L10n.t("settings.kbname", lang), text: $app.kbName)
                    }
                    .padding(.top, 8)
                } label: {
                    Text(L10n.t("settings.advanced", lang))
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(Theme.accent)
                }
                .tint(Theme.accent)
            }
            .padding(14)
            .background(Theme.card)
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .stroke(Theme.border, lineWidth: 1)
            )
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        }
    }

    private var personalizationSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            sectionTitle(L10n.t("settings.personalization", lang))
            VStack(alignment: .leading, spacing: 13) {
                fieldLine(title: L10n.t("settings.nickname", lang), text: $app.nickname, placeholder: L10n.t("settings.nickname.placeholder", lang))

                VStack(alignment: .leading, spacing: 6) {
                    Text(L10n.t("settings.instructions", lang))
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(Theme.secondaryText)
                    ZStack(alignment: .topLeading) {
                        if app.instructions.isEmpty {
                            Text(L10n.t("settings.instructions.placeholder", lang))
                                .font(.system(size: 12))
                                .foregroundColor(Theme.tertiaryText)
                                .padding(.horizontal, 9)
                                .padding(.vertical, 10)
                                .allowsHitTesting(false)
                        }
                        TextEditor(text: $app.instructions)
                            .font(.system(size: 13))
                            .foregroundColor(Theme.primaryText)
                            .frame(minHeight: 78, maxHeight: 110)
                            .padding(4)
                            .background(Color.clear)
                    }
                    .background(Theme.field)
                    .clipShape(RoundedRectangle(cornerRadius: 9, style: .continuous))
                }

                Divider().overlay(Theme.border)

                VStack(alignment: .leading, spacing: 8) {
                    Text(L10n.t("settings.style", lang))
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(Theme.secondaryText)
                    Picker("", selection: $app.replyStyle) {
                        Text(L10n.t("settings.style.balanced", lang)).tag(ReplyStyle.balanced)
                        Text(L10n.t("settings.style.concise", lang)).tag(ReplyStyle.concise)
                        Text(L10n.t("settings.style.detailed", lang)).tag(ReplyStyle.detailed)
                    }
                    .pickerStyle(.segmented)
                }
            }
            .padding(14)
            .background(Theme.card)
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .stroke(Theme.border, lineWidth: 1)
            )
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        }
    }

    private var historySection: some View {
        VStack(alignment: .leading, spacing: 10) {
            sectionTitle(L10n.t("settings.history", lang))
            Button {
                settingsAlert = .clear
            } label: {
                HStack {
                    Text(L10n.t("settings.clear", lang))
                        .font(.system(size: 13, weight: .medium))
                        .foregroundColor(Theme.danger)
                    Spacer()
                    Image(systemName: "trash")
                        .font(.system(size: 13))
                        .foregroundColor(Theme.danger.opacity(0.8))
                }
                .padding(14)
                .background(Theme.card)
                .overlay(
                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                        .stroke(Theme.border, lineWidth: 1)
                )
                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            }
            .buttonStyle(.plain)
        }
    }

    private var aboutSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            sectionTitle(L10n.t("settings.about", lang))
            VStack(spacing: 0) {
                HStack {
                    Text(L10n.t("settings.version", lang))
                        .font(.system(size: 13))
                        .foregroundColor(Theme.secondaryText)
                    Spacer()
                    Text(AppConfig.appVersion)
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(Theme.primaryText)
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 13)

                Divider().overlay(Theme.border)

                settingsLink(L10n.t("settings.terms", lang)) { infoType = .agreement }
                Divider().overlay(Theme.border)
                settingsLink(L10n.t("settings.privacy", lang)) { infoType = .privacy }
                Divider().overlay(Theme.border)
                settingsLink(L10n.t("settings.help", lang)) { infoType = .help }
                Divider().overlay(Theme.border)

                externalLink(L10n.t("settings.feedback", lang), url: "https://siliconnel.top/oss-chat/feedback.html")
                Divider().overlay(Theme.border)
                externalLink(L10n.t("settings.website", lang), url: "https://siliconnel.top/")
                Divider().overlay(Theme.border)
                externalLink(L10n.t("settings.oss.studio", lang), url: "https://siliconnel.top/studio/")
            }
            .background(Theme.card)
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .stroke(Theme.border, lineWidth: 1)
            )
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))

            Text(L10n.t("about.body", lang))
                .font(.system(size: 11))
                .foregroundColor(Theme.tertiaryText)
                .lineSpacing(4)
                .padding(.horizontal, 4)
                .padding(.top, 2)
        }
    }

    private func sectionTitle(_ text: String) -> some View {
        Text(text)
            .font(.system(size: 12, weight: .semibold))
            .foregroundColor(Theme.secondaryText)
            .padding(.leading, 3)
    }

    private func fieldLine(title: String, text: Binding<String>, placeholder: String? = nil) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(.system(size: 12, weight: .medium))
                .foregroundColor(Theme.secondaryText)
            TextField(placeholder ?? title, text: text)
                .font(.system(size: 13))
                .foregroundColor(Theme.primaryText)
                .textInputAutocapitalization(.never)
                .disableAutocorrection(true)
                .padding(.horizontal, 10)
                .padding(.vertical, 9)
                .background(Theme.field)
                .clipShape(RoundedRectangle(cornerRadius: 9, style: .continuous))
        }
    }

    private func settingsLink(_ text: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack {
                Text(text)
                    .font(.system(size: 13))
                    .foregroundColor(Theme.primaryText)
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.system(size: 11))
                    .foregroundColor(Theme.tertiaryText)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 13)
        }
        .buttonStyle(.plain)
    }

    private func externalLink(_ text: String, url: String) -> some View {
        Link(destination: URL(string: url)!) {
            HStack {
                Text(text)
                    .font(.system(size: 13))
                    .foregroundColor(Theme.primaryText)
                Spacer()
                Image(systemName: "arrow.up.right")
                    .font(.system(size: 11))
                    .foregroundColor(Theme.tertiaryText)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 13)
        }
    }

    private func refresh() {
        dismissKeyboard()
        refreshing = true
        refreshMessage = nil
        Task {
            await app.applyServer(serverDraft)
            serverDraft = app.server
            refreshing = false
            if let error = app.modelsError {
                refreshMessage = error
            } else {
                refreshMessage = L10n.f("settings.models.count", lang, app.models.count)
            }
        }
    }
}
