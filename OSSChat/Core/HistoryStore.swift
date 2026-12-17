import Foundation

@MainActor
final class HistoryStore: ObservableObject {
    @Published private(set) var conversations: [Conversation] = []

    private let fileURL: URL
    private let encoder: JSONEncoder
    private let decoder: JSONDecoder

    init() {
        let fm = FileManager.default
        let base = fm.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? fm.urls(for: .documentDirectory, in: .userDomainMask).first!
        let folder = base.appendingPathComponent("OSSChat", isDirectory: true)
        try? fm.createDirectory(at: folder, withIntermediateDirectories: true, attributes: nil)
        fileURL = folder.appendingPathComponent("conversations.json")

        encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601
        decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601

        load()
    }

    func filtered(_ query: String) -> [Conversation] {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return conversations }
        return conversations.filter { conversation in
            if conversation.title.localizedCaseInsensitiveContains(q) { return true }
            return conversation.messages.contains { $0.content.localizedCaseInsensitiveContains(q) }
        }
    }

    func create(title: String) -> Conversation {
        let cleaned = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let conversation = Conversation(title: cleaned.isEmpty ? "新对话" : cleaned)
        conversations.insert(conversation, at: 0)
        save()
        return conversation
    }

    func update(id: UUID, title: String? = nil, messages: [ChatMessage]) {
        guard let index = conversations.firstIndex(where: { $0.id == id }) else { return }
        var conversation = conversations[index]
        if let title {
            let cleaned = title.trimmingCharacters(in: .whitespacesAndNewlines)
            conversation.title = cleaned.isEmpty ? conversation.title : cleaned
        }
        conversation.messages = messages
        conversation.updatedAt = Date()
        conversations[index] = conversation
        conversations.sort { $0.updatedAt > $1.updatedAt }
        save()
    }

    func contains(_ id: UUID) -> Bool {
        conversations.contains { $0.id == id }
    }

    func delete(_ id: UUID) {
        conversations.removeAll { $0.id == id }
        save()
    }

    func clearAll() {
        conversations = []
        save()
    }

    private func load() {
        guard let data = try? Data(contentsOf: fileURL) else { return }
        if let list = try? decoder.decode([Conversation].self, from: data) {
            conversations = list.sorted { $0.updatedAt > $1.updatedAt }
        }
    }

    private func save() {
        do {
            let data = try encoder.encode(conversations)
            try data.write(to: fileURL, options: .atomic)
        } catch {
            // Local history is best-effort. A failed write must not block chatting.
        }
    }
}
