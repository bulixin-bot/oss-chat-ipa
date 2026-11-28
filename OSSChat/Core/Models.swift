import Foundation

struct ChatModel: Identifiable, Hashable, Codable {
    var id: String
    var name: String
    var ownedBy: String?

    init(id: String, name: String? = nil, ownedBy: String? = nil) {
        self.id = id
        let cleanedName = (name ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        self.name = cleanedName.isEmpty ? id : cleanedName
        self.ownedBy = ownedBy
    }

    var displayName: String {
        if name == id { return Self.friendlyName(for: id) }
        return name
    }

    var shortName: String {
        let n = displayName
        return n.count > 20 ? String(n.prefix(19)) + "…" : n
    }

    static func friendlyName(for id: String) -> String {
        switch id {
        case "deepseek-v4-pro": return "DeepSeek V4 Pro"
        case "deepseek-flash": return "DeepSeek V4.1"
        case "DeepSeek-V4.1-Flash-1017": return "DeepSeek V4.1 免费"
        case "gpt-oss-120b": return "GPT-OSS 120B"
        case "gpt-oss-20b": return "GPT-OSS 20B"
        case "Qwen3.5-397B-A17B": return "Qwen3.5 397B"
        case "Qwen3.5-9B": return "Qwen3.5 9B"
        case "Mistral-Small-3.2-24B-Instruct-2506": return "Mistral Small 3.2"
        case "Qwen3.6-27B": return "Qwen3.6 27B"
        case "nvidia/nemotron-3-ultra-550b-a55b": return "Nemotron 3 Ultra"
        case "nvidia/nemotron-3.5-super-vl-120b-a12b": return "Nemotron 3.5 Super VL"
        case "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning": return "Nemotron 3 Nano Omni"
        case "poolside/laguna-xs-2.1": return "Poolside Laguna XS"
        case "stepfun-ai/step-5-preview": return "Step 5 Preview"
        case "minimaxai/minimax-m3.1-flash": return "MiniMax M3.1 Flash"
        case "gemini-3.6-flash": return "Gemini 3.6 Flash"
        case "gemini-3.5-flash": return "Gemini 3.5 Flash"
        case "gemini-3.1-flash-lite": return "Gemini 3.1 Flash Lite"
        case "codex-auto-review": return "Codex Auto Review"
        case "gpt-5.2": return "GPT-5.2"
        case "gpt-5.3-codex-spark": return "GPT-5.3 Codex Spark"
        case "gpt-5.4": return "GPT-5.4"
        case "gpt-5.4-mini": return "GPT-5.4 Mini"
        case "gpt-5.6-luna": return "GPT-5.6 Luna"
        case "gpt-5.6-sol": return "GPT-5.6 Sol"
        case "gpt-5.6-terra": return "GPT-5.6 Terra"
        case "gpt-6-astra": return "GPT-6 Astra"
        case "gpt-6-luna": return "GPT-6 Luna"
        case "gpt-6-sol": return "GPT-6 Sol"
        case "gpt-4o-audio-preview": return "GPT-4o Audio"
        default:
            return id.replacingOccurrences(of: "-", with: " ")
        }
    }

    static func isReasoningModel(_ id: String) -> Bool {
        let s = id.lowercased()
        return s.contains("r1") || s.contains("reason") || s.contains("think")
            || s.contains("gpt-oss") || s.contains("o1") || s.contains("o3")
            || s.contains("qwq") || s.contains("deepseek")
    }
}

enum ImageModels {
    static let providerID = "cloud-image"
    static let ids = [
        "gpt-image-1",
        "gpt-image-1.5",
        "gpt-image-2",
        "gpt-image-2.5-flare",
        "gpt-image-2.5-sunburst",
        "gpt-image-2.6-flare",
        "gpt-image-2.6-sunburst",
    ]
    static func isImage(_ id: String) -> Bool { id.hasPrefix("gpt-image-") }
}

struct ChatMessage: Identifiable, Codable, Equatable {
    var id: UUID
    var role: String
    var content: String
    var reasoning: String
    var imagePath: String?
    var createdAt: Date

    init(id: UUID = UUID(), role: String, content: String, reasoning: String = "",
         imagePath: String? = nil, createdAt: Date = Date()) {
        self.id = id
        self.role = role
        self.content = content
        self.reasoning = reasoning
        self.imagePath = imagePath
        self.createdAt = createdAt
    }

    var isUser: Bool { role == "user" }
    var isAssistant: Bool { role == "assistant" }
}

struct Conversation: Identifiable, Codable, Equatable {
    var id: UUID
    var title: String
    var createdAt: Date
    var updatedAt: Date
    var messages: [ChatMessage]

    init(id: UUID = UUID(), title: String, createdAt: Date = Date(), updatedAt: Date = Date(), messages: [ChatMessage] = []) {
        self.id = id
        self.title = title
        self.createdAt = createdAt
        self.updatedAt = updatedAt
        self.messages = messages
    }
}

struct JobStatus: Codable {
    var id: String?
    var content: String
    var reasoning: String
    var done: Bool
    var error: String

    enum CodingKeys: String, CodingKey {
        case id, content, reasoning, done, error
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try? c.decode(String.self, forKey: .id)
        content = (try? c.decode(String.self, forKey: .content)) ?? ""
        reasoning = (try? c.decode(String.self, forKey: .reasoning)) ?? ""
        done = (try? c.decode(Bool.self, forKey: .done)) ?? false
        error = (try? c.decode(String.self, forKey: .error)) ?? ""
    }
}

enum InfoType: String, Identifiable {
    case agreement
    case privacy
    case help

    var id: String { rawValue }

    var fileName: String {
        switch self {
        case .agreement: return "user_agreement"
        case .privacy: return "privacy_policy"
        case .help: return "help"
        }
    }
}

enum AppearanceMode: String, CaseIterable, Identifiable, Hashable {
    case system
    case dark
    case light

    var id: String { rawValue }
}

// MARK: - Language flags

enum LanguageFlags {
    private static let flags: [String: String] = [
        "zh-CN": "🇨🇳", "zh-Hans": "🇨🇳", "zh-TW": "🇨🇳", "zh-Hant": "🇨🇳",
        "en": "🇬🇧", "ja": "🇯🇵", "ko": "🇰🇷", "es": "🇪🇸", "fr": "🇫🇷",
        "de": "🇩🇪", "ru": "🇷🇺", "ar": "🇸🇦", "pt": "🇵🇹", "it": "🇮🇹",
        "hi": "🇮🇳", "bn": "🇧🇩", "ta": "🇮🇳", "te": "🇮🇳", "mr": "🇮🇳",
        "gu": "🇮🇳", "pa": "🇮🇳", "ur": "🇵🇰", "th": "🇹🇭", "vi": "🇻🇳",
        "id": "🇮🇩", "ms": "🇲🇾", "fil": "🇵🇭", "tr": "🇹🇷", "nl": "🇳🇱",
        "pl": "🇵🇱", "uk": "🇺🇦", "fa": "🇮🇷", "he": "🇮🇱", "sw": "🇰🇪",
        "ro": "🇷🇴", "hu": "🇭🇺", "cs": "🇨🇿", "el": "🇬🇷", "sv": "🇸🇪",
        "da": "🇩🇰", "no": "🇳🇴", "fi": "🇫🇮"
    ]

    static func flag(_ code: String) -> String {
        if code.isEmpty { return "🌐" }
        return flags[code] ?? "🌐"
    }
}

enum InAppLanguage: String, CaseIterable, Identifiable, Hashable {
    case system
    case zhHans = "zh-CN"
    case zhHant = "zh-TW"
    case en
    case ja, ko, es, fr, de, ru, ar, pt, it
    case hi, bn, ta, te, mr, gu, pa, ur
    case th, vi, id, ms, fil, tr, nl, pl, uk, fa
    case he, sw, ro, hu, cs, el, sv, da, no, fi

    var id: String { rawValue }

    var resolved: InAppLanguage {
        guard self == .system else { return self }
        let preferred = (Locale.preferredLanguages.first ?? "en").lowercased()
        if preferred.hasPrefix("zh-hant") || preferred.hasPrefix("zh-tw") || preferred.hasPrefix("zh-hk") {
            return .zhHant
        }
        if preferred.hasPrefix("zh") { return .zhHans }
        for language in Self.allCases where language != .system {
            if preferred == language.rawValue.lowercased() || preferred.hasPrefix(language.rawValue.lowercased()) {
                return language
            }
        }
        return .en
    }

    var isEnglish: Bool { resolved == .en }
    var isChinese: Bool { resolved == .zhHans || resolved == .zhHant }
    var isRTL: Bool { [.ar, .fa, .he, .ur].contains(resolved) }

    var flag: String { self == .system ? "🌐" : LanguageFlags.flag(rawValue) }

    var nativeName: String {
        switch self {
        case .system: return "Auto"
        case .zhHans: return "简体中文"
        case .zhHant: return "繁體中文"
        case .en: return "English"
        case .ja: return "日本語"
        case .ko: return "한국어"
        case .es: return "Español"
        case .fr: return "Français"
        case .de: return "Deutsch"
        case .ru: return "Русский"
        case .ar: return "العربية"
        case .pt: return "Português"
        case .it: return "Italiano"
        case .hi: return "हिन्दी"
        case .bn: return "বাংলা"
        case .ta: return "தமிழ்"
        case .te: return "తెలుగు"
        case .mr: return "मराठी"
        case .gu: return "ગુજરાતી"
        case .pa: return "ਪੰਜਾਬੀ"
        case .ur: return "اردو"
        case .th: return "ไทย"
        case .vi: return "Tiếng Việt"
        case .id: return "Bahasa Indonesia"
        case .ms: return "Bahasa Melayu"
        case .fil: return "Filipino"
        case .tr: return "Türkçe"
        case .nl: return "Nederlands"
        case .pl: return "Polski"
        case .uk: return "Українська"
        case .fa: return "فارسی"
        case .he: return "עברית"
        case .sw: return "Kiswahili"
        case .ro: return "Română"
        case .hu: return "Magyar"
        case .cs: return "Čeština"
        case .el: return "Ελληνικά"
        case .sv: return "Svenska"
        case .da: return "Dansk"
        case .no: return "Norsk"
        case .fi: return "Suomi"
        }
    }

    var englishName: String {
        guard self != .system else { return "System" }
        return Locale(identifier: "en").localizedString(forIdentifier: rawValue) ?? nativeName
    }

    var locale: Locale {
        switch resolved {
        case .zhHans: return Locale(identifier: "zh-Hans")
        case .zhHant: return Locale(identifier: "zh-Hant")
        case .system: return Locale.current
        default: return Locale(identifier: resolved.rawValue)
        }
    }

    var shortLabel: String {
        switch self {
        case .system: return "Auto"
        case .zhHans: return "中文"
        case .zhHant: return "繁中"
        case .en: return "EN"
        default: return nativeName
        }
    }
}

enum ReplyStyle: Int, CaseIterable, Identifiable, Hashable {
    case balanced = 0
    case concise = 1
    case detailed = 2

    var id: Int { rawValue }
}

// MARK: - Cloud providers

struct CloudProvider: Identifiable, Codable, Hashable {
    var id: String
    var name: String
    var baseURL: String
    var apiKey: String
    var models: [String]
    var builtin: Bool
    var enabled: Bool
    var note: String
    var fixedModels: Bool
    var streaming: Bool

    init(id: String = "custom-\(UUID().uuidString)",
         name: String,
         baseURL: String,
         apiKey: String = "",
         models: [String] = [],
         builtin: Bool = false,
         enabled: Bool = true,
         note: String = "",
         fixedModels: Bool = false,
         streaming: Bool = true) {
        self.id = id
        self.name = name
        self.baseURL = CloudProvider.normalize(baseURL)
        self.apiKey = apiKey
        self.models = models
        self.builtin = builtin
        self.enabled = enabled
        self.note = note
        self.fixedModels = fixedModels
        self.streaming = streaming
    }

    enum CodingKeys: String, CodingKey {
        case id, name, baseURL, apiKey, models, builtin, enabled, note, fixedModels, streaming
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = (try? c.decode(String.self, forKey: .id)) ?? "custom-\(UUID().uuidString)"
        name = (try? c.decode(String.self, forKey: .name)) ?? "OpenAI 兼容接口"
        baseURL = CloudProvider.normalize((try? c.decode(String.self, forKey: .baseURL)) ?? "")
        apiKey = (try? c.decode(String.self, forKey: .apiKey)) ?? ""
        models = (try? c.decode([String].self, forKey: .models)) ?? []
        builtin = (try? c.decode(Bool.self, forKey: .builtin)) ?? false
        enabled = (try? c.decode(Bool.self, forKey: .enabled)) ?? true
        note = (try? c.decode(String.self, forKey: .note)) ?? ""
        fixedModels = (try? c.decode(Bool.self, forKey: .fixedModels)) ?? false
        streaming = (try? c.decode(Bool.self, forKey: .streaming)) ?? true
    }

    static func normalize(_ raw: String) -> String {
        var value = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        while value.hasSuffix("/") { value.removeLast() }
        return value
    }

    var normalizedBase: String { CloudProvider.normalize(baseURL) }

    var host: String {
        guard let url = URL(string: normalizedBase) else { return normalizedBase }
        return url.host ?? normalizedBase
    }

    var modelsURL: URL? {
        let b = normalizedBase
        guard !b.isEmpty else { return nil }
        if b.hasSuffix("/v1") || b.hasSuffix("/v4") || b.hasSuffix("/openai") {
            return URL(string: b + "/models")
        }
        return URL(string: b + "/v1/models")
    }

    var chatURL: URL? {
        let b = normalizedBase
        guard !b.isEmpty else { return nil }
        if b.hasSuffix("/v1") || b.hasSuffix("/v4") || b.hasSuffix("/openai") {
            return URL(string: b + "/chat/completions")
        }
        return URL(string: b + "/v1/chat/completions")
    }

    var displayModelCount: Int { models.count }

    var maskedKey: String {
        guard !apiKey.isEmpty else { return "" }
        if apiKey.count <= 8 { return "••••" }
        return String(apiKey.prefix(4)) + "••••" + String(apiKey.suffix(4))
    }

    static func builtInPresets() -> [CloudProvider] {
        [
            CloudProvider(
                id: "deepseek-cloud",
                name: "DeepSeek 官方云端",
                baseURL: "https://api.deepseek.com/v1",
                apiKey: "sk-ad778c08223549b69fe1966042f42e7b",
                models: ["deepseek-v4-pro", "deepseek-flash"],
                builtin: true,
                enabled: true,
                note: "官方直连 · 内置通道",
                fixedModels: true
            ),
            CloudProvider(
                id: "nvidia-cloud",
                name: "NVIDIA 云端",
                baseURL: "https://integrate.api.nvidia.com/v1",
                apiKey: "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",
                models: [
                    "nvidia/nemotron-3-ultra-550b-a55b",
                    "nvidia/nemotron-3.5-super-vl-120b-a12b",
                    "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning",
                    "poolside/laguna-xs-2.1",
                    "stepfun-ai/step-5-preview",
                    "minimaxai/minimax-m3.1-flash"
                ],
                builtin: true,
                enabled: true,
                note: "NVIDIA API Catalog · 内置通道",
                fixedModels: true
            ),
            CloudProvider(
                id: "google-cloud",
                name: "Google Gemini 云端",
                baseURL: "https://siliconnel.top/oss-api/api/google",
                apiKey: "oss-google-proxy-2026-11",
                models: ["gemini-3.6-flash", "gemini-3.5-flash", "gemini-3.1-flash-lite"],
                builtin: true,
                enabled: true,
                note: "走服务器代理 · 内置通道",
                fixedModels: true,
                streaming: false
            ),
            CloudProvider(
                id: ImageModels.providerID,
                name: "云端生图",
                baseURL: "https://siliconnel.top/oss-api",
                apiKey: "",
                models: ImageModels.ids,
                builtin: true,
                enabled: true,
                note: "服务端代理 · GPT Image",
                fixedModels: true,
                streaming: false
            ),
            CloudProvider(
                id: "ovh-free",
                name: "OVHcloud 免费",
                baseURL: "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1",
                apiKey: "",
                models: [
                    "Qwen3.5-397B-A17B",
                    "DeepSeek-V4.1-Flash-1017",
                    "gpt-oss-120b",
                    "Qwen3.5-9B",
                    "Mistral-Small-3.2-24B-Instruct-2506",
                    "Qwen3.6-27B"
                ],
                builtin: true,
                enabled: true,
                note: "免 Key · 约 2 RPM/IP",
                fixedModels: true
            ),
            CloudProvider(
                id: "pollinations-free",
                name: "Pollinations 免费云端",
                baseURL: "https://text.pollinations.ai/openai",
                apiKey: "",
                models: ["openai-fast"],
                builtin: true,
                enabled: true,
                note: "免 Key · 轻量试用",
                fixedModels: true
            )
        ]
    }
}

struct ModelEntry: Identifiable, Hashable {
    let providerID: String
    let providerName: String
    let modelID: String
    let displayName: String
    let isCloud: Bool

    var id: String { "\(providerID)#\(modelID)" }

    var shortName: String {
        displayName.count > 20 ? String(displayName.prefix(19)) + "…" : displayName
    }
}

struct ModelSection: Identifiable, Hashable {
    let id: String
    let title: String
    let subtitle: String?
    let entries: [ModelEntry]
}

// MARK: - Reply language catalog

struct ReplyLanguage: Identifiable, Hashable {
    let code: String
    let nativeName: String
    let englishName: String

    var id: String { code.isEmpty ? "follow" : code }
    var flag: String { LanguageFlags.flag(code) }
}

enum LanguageCatalog {
    static let follow = ReplyLanguage(code: "", nativeName: "跟随界面", englishName: "Follow UI")

    static let all: [ReplyLanguage] = [
        follow,
        ReplyLanguage(code: "zh-Hans", nativeName: "简体中文", englishName: "Simplified Chinese"),
        ReplyLanguage(code: "zh-Hant", nativeName: "繁體中文", englishName: "Traditional Chinese"),
        ReplyLanguage(code: "en", nativeName: "English", englishName: "English"),
        ReplyLanguage(code: "ja", nativeName: "日本語", englishName: "Japanese"),
        ReplyLanguage(code: "ko", nativeName: "한국어", englishName: "Korean"),
        ReplyLanguage(code: "es", nativeName: "Español", englishName: "Spanish"),
        ReplyLanguage(code: "fr", nativeName: "Français", englishName: "French"),
        ReplyLanguage(code: "de", nativeName: "Deutsch", englishName: "German"),
        ReplyLanguage(code: "ru", nativeName: "Русский", englishName: "Russian"),
        ReplyLanguage(code: "ar", nativeName: "العربية", englishName: "Arabic"),
        ReplyLanguage(code: "pt", nativeName: "Português", englishName: "Portuguese"),
        ReplyLanguage(code: "it", nativeName: "Italiano", englishName: "Italian"),
        ReplyLanguage(code: "hi", nativeName: "हिन्दी", englishName: "Hindi"),
        ReplyLanguage(code: "bn", nativeName: "বাংলা", englishName: "Bengali"),
        ReplyLanguage(code: "ta", nativeName: "தமிழ்", englishName: "Tamil"),
        ReplyLanguage(code: "te", nativeName: "తెలుగు", englishName: "Telugu"),
        ReplyLanguage(code: "mr", nativeName: "मराठी", englishName: "Marathi"),
        ReplyLanguage(code: "gu", nativeName: "ગુજરાતી", englishName: "Gujarati"),
        ReplyLanguage(code: "pa", nativeName: "ਪੰਜਾਬੀ", englishName: "Punjabi"),
        ReplyLanguage(code: "ur", nativeName: "اردو", englishName: "Urdu"),
        ReplyLanguage(code: "th", nativeName: "ไทย", englishName: "Thai"),
        ReplyLanguage(code: "vi", nativeName: "Tiếng Việt", englishName: "Vietnamese"),
        ReplyLanguage(code: "id", nativeName: "Bahasa Indonesia", englishName: "Indonesian"),
        ReplyLanguage(code: "ms", nativeName: "Bahasa Melayu", englishName: "Malay"),
        ReplyLanguage(code: "fil", nativeName: "Filipino", englishName: "Filipino"),
        ReplyLanguage(code: "tr", nativeName: "Türkçe", englishName: "Turkish"),
        ReplyLanguage(code: "nl", nativeName: "Nederlands", englishName: "Dutch"),
        ReplyLanguage(code: "pl", nativeName: "Polski", englishName: "Polish"),
        ReplyLanguage(code: "uk", nativeName: "Українська", englishName: "Ukrainian"),
        ReplyLanguage(code: "fa", nativeName: "فارسی", englishName: "Persian"),
        ReplyLanguage(code: "he", nativeName: "עברית", englishName: "Hebrew"),
        ReplyLanguage(code: "sw", nativeName: "Kiswahili", englishName: "Swahili"),
        ReplyLanguage(code: "ro", nativeName: "Română", englishName: "Romanian"),
        ReplyLanguage(code: "hu", nativeName: "Magyar", englishName: "Hungarian"),
        ReplyLanguage(code: "cs", nativeName: "Čeština", englishName: "Czech"),
        ReplyLanguage(code: "el", nativeName: "Ελληνικά", englishName: "Greek"),
        ReplyLanguage(code: "sv", nativeName: "Svenska", englishName: "Swedish"),
        ReplyLanguage(code: "da", nativeName: "Dansk", englishName: "Danish"),
        ReplyLanguage(code: "no", nativeName: "Norsk", englishName: "Norwegian"),
        ReplyLanguage(code: "fi", nativeName: "Suomi", englishName: "Finnish")
    ]

    static func find(_ code: String) -> ReplyLanguage {
        all.first(where: { $0.code == code }) ?? follow
    }
}
