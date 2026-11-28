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
    @Published var language: InAppLanguage { didSet { defaults.set(language.rawValue, forKey: Keys.language) } }
    @Published var fontScale: Double { didSet { defaults.set(fontScale, forKey: Keys.fontScale) } }
    @Published var selectedModelID: String { didSet { defaults.set(selectedModelID, forKey: Keys.selectedModel) } }
    @Published var deepThink: Bool { didSet { defaults.set(deepThink, forKey: Keys.deepThink) } }
    @Published var webSearch: Bool { didSet { defaults.set(webSearch, forKey: Keys.webSearch) } }
    @Published var kbEnabled: Bool { didSet { defaults.set(kbEnabled, forKey: Keys.kbEnabled) } }
    @Published var kbID: String { didSet { defaults.set(kbID, forKey: Keys.kbID) } }
    @Published var kbName: String { didSet { defaults.set(kbName, forKey: Keys.kbName) } }
    @Published var nickname: String { didSet { defaults.set(nickname, forKey: Keys.nickname) } }
    @Published var instructions: String { didSet { defaults.set(instructions, forKey: Keys.instructions) } }
    @Published var replyStyle: ReplyStyle { didSet { defaults.set(replyStyle.rawValue, forKey: Keys.replyStyle) } }

    @Published var models: [ChatModel] = []
    @Published var modelsError: String?
    @Published var isAuthenticating = false
    @Published var loginStatus: String?

    init() {
        token = KeychainStore.read(account: "token")
        email = defaults.string(forKey: Keys.email) ?? ""
        let storedServer = defaults.string(forKey: Keys.server) ?? ""
        server = storedServer.isEmpty ? AppConfig.defaultServer : storedServer
        privacyAccepted = defaults.bool(forKey: Keys.privacyAccepted)
        appearance = AppearanceMode(rawValue: defaults.string(forKey: Keys.appearance) ?? "") ?? .system
        language = InAppLanguage(rawValue: defaults.string(forKey: Keys.language) ?? "") ?? .system
        let scale = defaults.double(forKey: Keys.fontScale)
        fontScale = scale <= 0 ? 1.0 : scale
        selectedModelID = defaults.string(forKey: Keys.selectedModel) ?? ""
        deepThink = defaults.object(forKey: Keys.deepThink) == nil ? true : defaults.bool(forKey: Keys.deepThink)
        webSearch = defaults.bool(forKey: Keys.webSearch)
        kbEnabled = defaults.object(forKey: Keys.kbEnabled) == nil ? true : defaults.bool(forKey: Keys.kbEnabled)
        kbID = defaults.string(forKey: Keys.kbID) ?? AppConfig.defaultKBID
        kbName = defaults.string(forKey: Keys.kbName) ?? AppConfig.defaultKBName
        nickname = defaults.string(forKey: Keys.nickname) ?? ""
        instructions = defaults.string(forKey: Keys.instructions) ?? ""
        replyStyle = ReplyStyle(rawValue: defaults.integer(forKey: Keys.replyStyle)) ?? .balanced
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

    var selectedModel: ChatModel? {
        if let model = models.first(where: { $0.id == selectedModelID }) { return model }
        return models.first
    }

    var selectedModelName: String {
        selectedModel?.shortName ?? L10n.t("chat.model", effectiveLanguage)
    }

    func login(email: String, password: String) async throws {
        isAuthenticating = true
        loginStatus = L10n.t("login.connecting", effectiveLanguage)
        defer { isAuthenticating = false }
        do {
            let newToken = try await APIClient.shared.login(server: server, email: email.trimmingCharacters(in: .whitespacesAndNewlines), password: password)
            token = newToken
            self.email = email.trimmingCharacters(in: .whitespacesAndNewlines)
            try await loadModels()
            loginStatus = L10n.t("login.connected", effectiveLanguage)
        } catch {
            token = ""
            loginStatus = nil
            throw error
        }
    }

    func register(name: String, email: String, password: String) async throws {
        isAuthenticating = true
        loginStatus = L10n.t("login.connecting", effectiveLanguage)
        defer { isAuthenticating = false }
        do {
            let newToken = try await APIClient.shared.signup(server: server, name: name, email: email, password: password)
            token = newToken
            self.email = email
            try await loadModels()
            loginStatus = L10n.t("login.connected", effectiveLanguage)
        } catch {
            token = ""
            loginStatus = nil
            throw error
        }
    }

    func loadModels() async throws {
        guard !token.isEmpty else { throw APIError.missingToken }
        let list = try await APIClient.shared.fetchModels(server: server, token: token)
        models = sortedModels(list)
        modelsError = nil
        if !selectedModelID.isEmpty, models.contains(where: { $0.id == selectedModelID }) {
            return
        }
        selectedModelID = models.first?.id ?? ""
    }

    func refreshModels() async {
        do {
            try await loadModels()
        } catch {
            modelsError = friendly(error)
            if let api = error as? APIError, api.isAuthError {
                // Keep the session but make the error visible. The user can sign out in Settings.
            }
        }
    }

    func applyServer(_ value: String) async {
        let clean = APIClient.normalizedServer(value)
        server = clean
        await refreshModels()
    }

    func logout(clearHistory: Bool = false) {
        token = ""
        email = ""
        models = []
        selectedModelID = ""
        modelsError = nil
        loginStatus = nil
        if clearHistory {
            // HistoryStore owns the file; the caller clears it separately.
        }
    }

    func buildPayload(modelID: String, history: [ChatMessage]) -> [String: Any] {
        var messages: [[String: Any]] = []
        let behavior = behaviorPrompt(modelID: modelID)
        messages.append(["role": "system", "content": behavior])
        messages.append(["role": "system", "content": safetyPrompt()])
        for message in history {
            guard message.role == "user" || message.role == "assistant" else { continue }
            let content = message.content.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !content.isEmpty else { continue }
            messages.append(["role": message.role, "content": content])
        }

        var payload: [String: Any] = [
            "model": modelID,
            "stream": true,
            "messages": messages,
            "features": ["web_search": webSearch]
        ]

        if deepThink && kbEnabled {
            payload["files"] = [[
                "type": "collection",
                "id": kbID,
                "name": kbName
            ]]
        }
        return payload
    }

    func behaviorPrompt(modelID: String) -> String {
        let isEnglish = effectiveLanguage == .en
        var prompt: String
        if isEnglish {
            prompt = "Always answer in English unless the user explicitly asks for another language."
        } else {
            prompt = "请始终用简体中文回答，除非用户明确要求其他语言。"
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
