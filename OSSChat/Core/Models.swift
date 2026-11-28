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

struct ChatMessage: Identifiable, Codable, Equatable {
    var id: UUID
    var role: String
    var content: String
    var reasoning: String
    var createdAt: Date

    init(id: UUID = UUID(), role: String, content: String, reasoning: String = "", createdAt: Date = Date()) {
        self.id = id
        self.role = role
        self.content = content
        self.reasoning = reasoning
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

enum InAppLanguage: String, CaseIterable, Identifiable, Hashable {
    case system
    case zhHans
    case en

    var id: String { rawValue }

    var resolved: InAppLanguage {
        guard self == .system else { return self }
        let preferred = Locale.preferredLanguages.first ?? "en"
        return preferred.lowercased().hasPrefix("zh") ? .zhHans : .en
    }

    var isEnglish: Bool { resolved == .en }

    var shortLabel: String {
        switch self {
        case .system: return "Auto"
        case .zhHans: return "中文"
        case .en: return "EN"
        }
    }
}

enum ReplyStyle: Int, CaseIterable, Identifiable, Hashable {
    case balanced = 0
    case concise = 1
    case detailed = 2

    var id: Int { rawValue }
}
