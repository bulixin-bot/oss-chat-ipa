import Foundation
import SwiftUI
import Security

enum KeychainStore {
    private static let service = "com.mzy.osschat.ios"

    static func save(_ value: String, account: String) {
        guard let data = value.data(using: .utf8) else { return }
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account
        ]
        SecItemDelete(query as CFDictionary)
        var add = query
        add[kSecValueData as String] = data
        add[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlock
        SecItemAdd(add as CFDictionary, nil)
    }

    static func read(account: String) -> String {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne
        ]
        var result: CFTypeRef?
        guard SecItemCopyMatching(query as CFDictionary, &result) == errSecSuccess,
              let data = result as? Data,
              let value = String(data: data, encoding: .utf8) else {
            return ""
        }
        return value
    }

    static func delete(account: String) {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account
        ]
        SecItemDelete(query as CFDictionary)
    }
}

@MainActor
final class AppModel: ObservableObject {
    private enum Keys {
        static let email = "oss.email"
        static let server = "oss.server"
        static let privacyAccepted = "oss.privacyAccepted"
        static let appearance = "oss.appearance"
        static let uiTheme = "oss.uiTheme"
        static let language = "oss.language"
        static let fontScale = "oss.fontScale"
        static let selectedModel = "oss.selectedModel"
        static let deepThink = "oss.deepThink"
        static let webSearch = "oss.webSearch"
        static let kbEnabled = "oss.kbEnabled"
        static let kbID = "oss.kbID"
        static let kbName = "oss.kbName"
        static let nickname = "oss.nickname"
        static let instructions = "oss.instructions"
        static let replyStyle = "oss.replyStyle"
        static let replyLanguage = "oss.replyLanguage"
        static let selectedProvider = "oss.selectedProvider"
        static let cloudProviders = "oss.cloudProviders"
        static let cloudSeeded = "oss.cloudSeeded"
        static let liquidGlass = "app.liquidGlass"
    }

    private let defaults = UserDefaults.standard

    @Published var token: String {
        didSet {
            if token.isEmpty { KeychainStore.delete(account: "token") }
            else { KeychainStore.save(token, account: "token") }
        }
    }
    @Published var email: String { didSet { defaults.set(email, forKey: Keys.email) } }
    @Published var server: String { didSet { defaults.set(server, forKey: Keys.server) } }
    @Published var privacyAccepted: Bool { didSet { defaults.set(privacyAccepted, forKey: Keys.privacyAccepted) } }
    @Published var appearance: AppearanceMode { didSet { defaults.set(appearance.rawValue, forKey: Keys.appearance) } }
    @Published var uiTheme: UIThemeStyle {
        didSet { defaults.set(uiTheme.rawValue, forKey: Keys.uiTheme) }
    }
    @Published var language: InAppLanguage { didSet { defaults.set(language.rawValue, forKey: Keys.language) } }
    @Published var fontScale: Double { didSet { defaults.set(fontScale, forKey: Keys.fontScale) } }
    @Published var selectedModelID: String { didSet { defaults.set(selectedModelID, forKey: Keys.selectedModel) } }
    @Published var selectedProviderID: String { didSet { defaults.set(selectedProviderID, forKey: Keys.selectedProvider) } }
    @Published var replyLanguageCode: String { didSet { defaults.set(replyLanguageCode, forKey: Keys.replyLanguage) } }
    @Published var providers: [CloudProvider] { didSet { saveProviders() } }
    @Published var deepThink: Bool { didSet { defaults.set(deepThink, forKey: Keys.deepThink) } }
    @Published var webSearch: Bool { didSet { defaults.set(webSearch, forKey: Keys.webSearch) } }
    @Published var kbEnabled: Bool { didSet { defaults.set(kbEnabled, forKey: Keys.kbEnabled) } }
    @Published var kbID: String { didSet { defaults.set(kbID, forKey: Keys.kbID) } }
    @Published var kbName: String { didSet { defaults.set(kbName, forKey: Keys.kbName) } }
    @Published var nickname: String { didSet { defaults.set(nickname, forKey: Keys.nickname) } }
    @Published var instructions: String { didSet { defaults.set(instructions, forKey: Keys.instructions) } }
    @Published var replyStyle: ReplyStyle { didSet { defaults.set(replyStyle.rawValue, forKey: Keys.replyStyle) } }
    @Published var liquidGlass: Bool { didSet { defaults.set(liquidGlass, forKey: Keys.liquidGlass) } }

    @Published var models: [ChatModel] = []
    @Published var modelsError: String?
    @Published var modelsAuthError = false
    @Published var isAuthenticating = false
    @Published var loginStatus: String?

    init() {
        token = KeychainStore.read(account: "token")
        email = defaults.string(forKey: Keys.email) ?? ""
        let storedServer = defaults.string(forKey: Keys.server) ?? ""
        server = storedServer.isEmpty ? AppConfig.defaultServer : storedServer
        privacyAccepted = defaults.bool(forKey: Keys.privacyAccepted)
        appearance = AppearanceMode(rawValue: defaults.string(forKey: Keys.appearance) ?? "") ?? .system
        uiTheme = UIThemeStyle(rawValue: defaults.string(forKey: Keys.uiTheme) ?? "") ?? .claude
        let storedLanguage = defaults.string(forKey: Keys.language)
        language = storedLanguage.flatMap(InAppLanguage.init(rawValue:)) ?? .en
        let scale = defaults.double(forKey: Keys.fontScale)
        fontScale = scale <= 0 ? 1.0 : scale
        selectedModelID = defaults.string(forKey: Keys.selectedModel) ?? ""
        selectedProviderID = defaults.string(forKey: Keys.selectedProvider) ?? "internal"
        replyLanguageCode = defaults.string(forKey: Keys.replyLanguage) ?? ""
        let storedProviders: [CloudProvider]
        if let data = defaults.data(forKey: Keys.cloudProviders),
           let decoded = try? JSONDecoder().decode([CloudProvider].self, from: data) {
            storedProviders = decoded
        } else {
            storedProviders = []
        }
        if storedProviders.isEmpty && !defaults.bool(forKey: Keys.cloudSeeded) {
            let seeds = CloudProvider.builtInPresets()
            providers = seeds
            defaults.set(true, forKey: Keys.cloudSeeded)
            if let data = try? JSONEncoder().encode(seeds) {
                defaults.set(data, forKey: Keys.cloudProviders)
            }
        } else {
            providers = storedProviders
        }
        deepThink = defaults.object(forKey: Keys.deepThink) == nil ? true : defaults.bool(forKey: Keys.deepThink)
        webSearch = defaults.bool(forKey: Keys.webSearch)
        kbEnabled = defaults.object(forKey: Keys.kbEnabled) == nil ? true : defaults.bool(forKey: Keys.kbEnabled)
        kbID = defaults.string(forKey: Keys.kbID) ?? AppConfig.defaultKBID
        kbName = defaults.string(forKey: Keys.kbName) ?? AppConfig.defaultKBName
        nickname = defaults.string(forKey: Keys.nickname) ?? ""
        instructions = defaults.string(forKey: Keys.instructions) ?? ""
        replyStyle = ReplyStyle(rawValue: defaults.integer(forKey: Keys.replyStyle)) ?? .balanced
        liquidGlass = defaults.object(forKey: Keys.liquidGlass) == nil ? true : defaults.bool(forKey: Keys.liquidGlass)
        removeCloudImageProvider()
        removeOvhProvider()
    }

    /// 2026-11-28 实测上游无可用图像账号，移除生图分组，避免选中必然失败的模型。
    private func removeCloudImageProvider() {
        if providers.contains(where: { $0.id == ImageModels.providerID }) {
            providers.removeAll { $0.id == ImageModels.providerID }
        }
        if selectedProviderID == ImageModels.providerID {
            selectedProviderID = "internal"
            selectedModelID = models.first?.id ?? ""
        }
    }

    /// 2026-11-28：移除 OVHcloud 免费通道。
    private func removeOvhProvider() {
        if providers.contains(where: { $0.id == "ovh-free" }) {
            providers.removeAll { $0.id == "ovh-free" }
        }
        if selectedProviderID == "ovh-free" {
            selectedProviderID = "internal"
            selectedModelID = models.first?.id ?? ""
        }
    }

    func isImageModel(_ entry: ModelEntry) -> Bool {
        entry.providerID == ImageModels.providerID || ImageModels.isImage(entry.modelID)
    }

    var isLoggedIn: Bool { !token.isEmpty }
    var effectiveLanguage: InAppLanguage { language.resolved }
    var colorScheme: ColorScheme? {
        switch appearance {
        case .system: return nil
        case .dark: return .dark
        case .light: return .light
        }
    }

    var internalEntries: [ModelEntry] {
        models.map {
            ModelEntry(providerID: "internal", providerName: "OSS Server",
                       modelID: $0.id, displayName: $0.displayName, isCloud: false)
        }
    }

    var cloudEntries: [ModelEntry] {
        providers.filter { $0.enabled }.flatMap { provider in
            provider.models.map { model in
                ModelEntry(providerID: provider.id, providerName: provider.name,
                           modelID: model, displayName: ChatModel.friendlyName(for: model),
                           isCloud: true)
            }
        }
    }

    var allEntries: [ModelEntry] { internalEntries + cloudEntries }

    var modelSections: [ModelSection] {
        var sections: [ModelSection] = []
        if !internalEntries.isEmpty {
            sections.append(ModelSection(id: "internal", title: "OSS Server",
                                         subtitle: L10n.t("model.internal.hint", effectiveLanguage),
                                         entries: internalEntries))
        }
        for provider in providers where provider.enabled && !provider.models.isEmpty {
            sections.append(ModelSection(
                id: provider.id,
                title: provider.name,
                subtitle: provider.note.isEmpty ? L10n.t("model.cloud.hint", effectiveLanguage) : provider.note,
                entries: provider.models.map {
                    ModelEntry(providerID: provider.id, providerName: provider.name,
                               modelID: $0, displayName: ChatModel.friendlyName(for: $0),
                               isCloud: true)
                }
            ))
        }
        return sections
    }

    func filteredSections(_ query: String) -> [ModelSection] {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return modelSections }
        return modelSections.compactMap { section in
            let entries = section.entries.filter {
                $0.modelID.localizedCaseInsensitiveContains(q)
                    || $0.displayName.localizedCaseInsensitiveContains(q)
                    || $0.providerName.localizedCaseInsensitiveContains(q)
            }
            guard !entries.isEmpty else { return nil }
            return ModelSection(id: section.id, title: section.title,
                                subtitle: section.subtitle, entries: entries)
        }
    }

    var selectedEntry: ModelEntry? {
        if selectedProviderID == "internal" {
            if let model = models.first(where: { $0.id == selectedModelID }) {
                return ModelEntry(providerID: "internal", providerName: "OSS Server",
                                  modelID: model.id, displayName: model.displayName, isCloud: false)
            }
            return internalEntries.first
        }
        if let provider = providers.first(where: { $0.id == selectedProviderID && $0.enabled }),
           let model = provider.models.first(where: { $0 == selectedModelID }) {
            return ModelEntry(providerID: provider.id, providerName: provider.name,
                              modelID: model, displayName: ChatModel.friendlyName(for: model),
                              isCloud: true)
        }
        return internalEntries.first ?? cloudEntries.first
    }

    var selectedModelName: String {
        selectedEntry?.shortName ?? L10n.t("chat.model", effectiveLanguage)
    }

    var selectedProviderName: String {
        selectedEntry?.providerName ?? ""
    }

    var replyLanguage: ReplyLanguage { LanguageCatalog.find(replyLanguageCode) }

    var replyLanguageName: String {
        let language = replyLanguage
        if language.code.isEmpty {
            return L10n.t("settings.replyLanguage.follow", effectiveLanguage)
                + " · " + (effectiveLanguage == .en ? "English" : "简体中文")
        }
        return language.nativeName
    }

    var totalModelCount: Int { allEntries.count }

    func select(_ entry: ModelEntry) {
        selectedProviderID = entry.providerID
        selectedModelID = entry.modelID
    }

    func login(email: String, password: String) async throws {
        isAuthenticating = true
        loginStatus = L10n.t("login.connecting", effectiveLanguage)
        defer { isAuthenticating = false }
        let address = email.trimmingCharacters(in: .whitespacesAndNewlines)
        do {
            let newToken = try await APIClient.shared.login(server: server, email: address, password: password)
            token = newToken
            self.email = address
        } catch {
            token = ""
            loginStatus = nil
            throw error
        }
        // 登录凭证已经拿到：模型列表失败只显示错误，不能把 token 清掉当登录失败。
        await refreshModels()
        loginStatus = L10n.t("login.connected", effectiveLanguage)
    }

    func sendEmailCode(email: String) async throws {
        try await APIClient.shared.sendEmailCode(server: server, email: email)
    }

    func register(name: String, email: String, password: String, verificationCode: String) async throws {
        isAuthenticating = true
        loginStatus = L10n.t("login.connecting", effectiveLanguage)
        defer { isAuthenticating = false }
        let address = email.trimmingCharacters(in: .whitespacesAndNewlines)
        do {
            let newToken = try await APIClient.shared.signup(server: server, name: name, email: address, password: password, verificationCode: verificationCode)
            token = newToken
            self.email = address
        } catch {
            token = ""
            loginStatus = nil
            throw error
        }
        await refreshModels()
        loginStatus = L10n.t("login.connected", effectiveLanguage)
    }

    func loadModels() async throws {
        guard !token.isEmpty else { throw APIError.missingToken }
        let list = try await APIClient.shared.fetchModels(server: server, token: token)
        models = sortedModels(list)
        modelsError = nil
        modelsAuthError = false
        if selectedProviderID == "internal" {
            if selectedModelID.isEmpty || !models.contains(where: { $0.id == selectedModelID }) {
                selectedModelID = models.first?.id ?? ""
            }
        } else if !providers.contains(where: { $0.id == selectedProviderID && $0.enabled }) {
            selectedProviderID = "internal"
            selectedModelID = models.first?.id ?? ""
        }
    }

    func refreshModels() async {
        do {
            try await loadModels()
        } catch {
            modelsError = friendly(error)
            modelsAuthError = (error as? APIError)?.isAuthError == true
        }
    }

    func saveProviders() {
        if let data = try? JSONEncoder().encode(providers) {
            defaults.set(data, forKey: Keys.cloudProviders)
        }
    }

    func updateProvider(_ provider: CloudProvider) {
        if let index = providers.firstIndex(where: { $0.id == provider.id }) {
            providers[index] = provider
        } else {
            providers.append(provider)
        }
        if selectedProviderID == provider.id {
            if !provider.enabled {
                selectedProviderID = "internal"
                selectedModelID = models.first?.id ?? ""
            } else if !provider.models.contains(selectedModelID) {
                selectedModelID = provider.models.first ?? ""
            }
        }
    }

    func deleteProvider(_ id: String) {
        providers.removeAll(where: { $0.id == id })
        if selectedProviderID == id {
            selectedProviderID = "internal"
            selectedModelID = models.first?.id ?? ""
        }
    }

    func restoreBuiltInProviders() {
        var existing = Set(providers.map { $0.id })
        for preset in CloudProvider.builtInPresets() where !existing.contains(preset.id) {
            providers.append(preset)
            existing.insert(preset.id)
        }
    }

    func refreshModels(for provider: CloudProvider) async throws -> [String] {
        let list = try await APIClient.shared.fetchExternalModels(provider: provider)
        return list
    }

    func applyExternalModels(_ models: [String], to providerID: String) {
        guard let index = providers.firstIndex(where: { $0.id == providerID }) else { return }
        providers[index].models = models
        if selectedProviderID == providerID,
           !models.contains(selectedModelID) {
            selectedModelID = models.first ?? ""
        }
    }

    func logout(clearHistory: Bool = false) {
        token = ""
        email = ""
        models = []
        selectedProviderID = "internal"
        selectedModelID = ""
        modelsError = nil
        modelsAuthError = false
        loginStatus = nil
        if clearHistory {
            // HistoryStore owns the file; the caller clears it separately.
        }
    }

    func buildPayload(entry: ModelEntry, history: [ChatMessage], webContext: String? = nil) -> [String: Any] {
        var messages: [[String: Any]] = []
        messages.append(["role": "system", "content": behaviorPrompt(modelID: entry.modelID)])
        messages.append(["role": "system", "content": safetyPrompt()])
        if let webContext, !webContext.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            messages.append(["role": "system", "content": webContext])
        }
        for message in history {
            guard message.role == "user" || message.role == "assistant" else { continue }
            let content = message.content.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !content.isEmpty else { continue }
            messages.append(["role": message.role, "content": content])
        }

        var payload: [String: Any] = [
            "model": entry.modelID,
            "stream": true,
            "messages": messages
        ]

        let forceMax = deepThink || ChatModel.isMaxReasoningModel(entry.modelID)
        if entry.isCloud {
            if forceMax {
                payload["reasoning_effort"] = "high"
            }
            return payload
        }

        payload["features"] = ["web_search": webSearch]
        if deepThink && kbEnabled {
            payload["files"] = [[
                "type": "collection",
                "id": kbID,
                "name": kbName
            ]]
        }
        if forceMax {
            payload["reasoning_effort"] = "high"
        }
        return payload
    }

    func parseWebSources(from body: String) -> [WebSource] {
        guard let data = body.data(using: .utf8),
              let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let results = root["results"] as? [Any], !results.isEmpty else {
            return []
        }
        var sources: [WebSource] = []
        var seen = Set<String>()
        for item in results.prefix(6) {
            guard let object = item as? [String: Any] else { continue }
            let title = (object["title"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let snippet = (object["snippet"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let url = (object["url"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            if title.isEmpty && snippet.isEmpty && url.isEmpty { continue }
            let source = WebSource(title: title, url: url, snippet: snippet.isEmpty ? nil : snippet)
            if seen.insert(source.id).inserted {
                sources.append(source)
            }
        }
        return sources
    }

    func searchContext(from body: String) -> String {
        guard let data = body.data(using: .utf8),
              let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let results = root["results"] as? [Any], !results.isEmpty else {
            return ""
        }
        var lines = ["以下是联网搜索结果，可作为参考，注意核对时效和来源："]
        for item in results.prefix(4) {
            guard let object = item as? [String: Any] else { continue }
            let title = (object["title"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let snippet = (object["snippet"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let url = (object["url"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            if title.isEmpty && snippet.isEmpty { continue }
            lines.append("- " + (title.isEmpty ? "未命名来源" : title))
            if !snippet.isEmpty { lines.append("  " + snippet) }
            if !url.isEmpty { lines.append("  " + url) }
        }
        return lines.count > 1 ? lines.joined(separator: "\n") : ""
    }

    func behaviorPrompt(modelID: String) -> String {
        let isEnglish = effectiveLanguage == .en
        let reply = replyLanguage
        var prompt: String
        if reply.code.isEmpty {
            prompt = isEnglish
                ? "Always answer in English unless the user explicitly asks for another language."
                : "请始终用简体中文回答，除非用户明确要求其他语言。"
        } else if reply.code == "zh-Hans" {
            prompt = "请始终用简体中文回答，除非用户明确要求其他语言。"
        } else if reply.code == "zh-Hant" {
            prompt = "請始終用繁體中文回答，除非使用者明確要求其他語言。"
        } else {
            prompt = "Always answer in \(reply.englishName) unless the user explicitly asks for another language."
        }
        if !nickname.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            prompt += isEnglish ? "\nAddress me as \"\(nickname)\"." : "\n请称呼我为“\(nickname)”。"
        }
        switch replyStyle {
        case .concise:
            prompt += isEnglish ? "\nKeep answers concise and direct; avoid filler." : "\n回答尽量简洁直接，少说客套话。"
        case .detailed:
            prompt += isEnglish ? "\nGive detailed answers with reasoning and examples when useful." : "\n回答尽量详细，必要时给出理由和例子。"
        case .balanced:
            break
        }
        let extra = instructions.trimmingCharacters(in: .whitespacesAndNewlines)
        if !extra.isEmpty {
            prompt += isEnglish ? "\nAdditional user instructions: " : "\n用户自定义指令："
            prompt += extra
        }
        if deepThink && !ChatModel.isReasoningModel(modelID) {
            prompt += isEnglish
                ? "\nThink internally. Do not include your thinking process, inner monologue or step list in the answer; output only the final answer."
                : "\n请在内部完成思考，不要把思考过程、内心独白、步骤清单或 Thinking Process 写进回答，只输出最终答案。"
        }
        return prompt
    }

    func safetyPrompt() -> String {
        if effectiveLanguage == .en {
            return "Follow applicable laws and public order. For requests involving political sensitivity, pornography, violence, crime, self-harm or harm to minors, do not elaborate, explain or help; reply only: Sorry, I cannot reply to this comment right now."
        }
        return "你应遵守中华人民共和国法律法规和公序良俗。对政治敏感、色情低俗、暴力恐怖、违法犯罪、自伤自残、危害未成年人等违规请求，不展开、不解释、不提供任何帮助，只回复：对不起，暂时无法回复您的评论。"
    }

    func friendly(_ error: Error) -> String {
        if let api = error as? APIError {
            switch api {
            case .region:
                return L10n.t("error.region", effectiveLanguage)
            case .invalidURL:
                return L10n.t("error.invalidurl", effectiveLanguage)
            case .missingToken:
                return L10n.t("error.auth", effectiveLanguage)
            case .missingJobID:
                return L10n.t("error.noserver", effectiveLanguage)
            case .transport(let message):
                let lower = message.lowercased()
                if lower.contains("timed out") || lower.contains("timeout") {
                    return L10n.t("error.timeout", effectiveLanguage)
                }
                if lower.contains("offline") || lower.contains("internet") || lower.contains("connect") {
                    return L10n.t("error.offline", effectiveLanguage)
                }
                return L10n.f("error.network", effectiveLanguage, message)
            case .http(let code, let body):
                if code == 401 || code == 403 {
                    return L10n.t("error.auth", effectiveLanguage)
                }
                if code == 429 {
                    return L10n.t("error.ratelimit", effectiveLanguage)
                }
                if code == 404 {
                    return L10n.t("error.jobexpired", effectiveLanguage)
                }
                let detail = body.isEmpty ? L10n.t("common.unknown", effectiveLanguage) : body
                return L10n.f("error.http", effectiveLanguage, code, detail)
            case .decoding(let message):
                return L10n.f("error.json", effectiveLanguage, message)
            }
        }
        return error.localizedDescription
    }

    private func sortedModels(_ list: [ChatModel]) -> [ChatModel] {
        var seen = Set<String>()
        let unique = list.filter { model in
            if seen.contains(model.id) { return false }
            seen.insert(model.id)
            return true
        }
        return unique.sorted { lhs, rhs in
            modelScore(lhs.id) > modelScore(rhs.id)
        }
    }

    private func modelScore(_ id: String) -> Int {
        let s = id.lowercased()
        if s.contains("deepseek") { return 300 }
        if s.contains("gpt-oss") { return 260 }
        if s.contains("qwen") { return 240 }
        if s.contains("gemini") { return 230 }
        if s.contains("mistral") || s.contains("nemotron") { return 210 }
        if s.contains("llama") || s.contains("gemma") { return 180 }
        if s.contains("tiny") { return 20 }
        return 100
    }
}
