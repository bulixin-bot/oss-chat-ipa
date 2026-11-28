import Foundation

enum APIError: Error {
    case invalidURL
    case transport(String)
    case region
    case http(Int, String)
    case decoding(String)
    case missingToken
    case missingJobID

    var isAuthError: Bool {
        if case .http(let code, _) = self {
            return code == 401 || code == 403
        }
        return false
    }

    var detail: String {
        switch self {
        case .http(_, let body): return body
        case .transport(let message): return message
        case .decoding(let message): return message
        case .invalidURL: return "invalid_url"
        case .region: return "region_not_supported"
        case .missingToken: return "missing_token"
        case .missingJobID: return "missing_job_id"
        }
    }
}

final class APIClient {
    static let shared = APIClient()

    private let session: URLSession

    private init() {
        let config = URLSessionConfiguration.default
        config.timeoutIntervalForRequest = 35
        config.timeoutIntervalForResource = 180
        config.requestCachePolicy = .reloadIgnoringLocalCacheData
        config.httpAdditionalHeaders = ["Accept": "application/json"]
        session = URLSession(configuration: config)
    }

    static func normalizedServer(_ raw: String) -> String {
        var value = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if value.isEmpty { return AppConfig.defaultServer }
        while value.hasSuffix("/") { value.removeLast() }
        return value
    }

    func login(server: String, email: String, password: String) async throws -> String {
        let body: [String: Any] = ["email": email, "password": password]
        let data = try await request(server: server, path: "/api/v1/auths/signin", method: "POST", token: nil, body: body)
        guard let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw APIError.decoding("login response is not JSON")
        }
        if let token = object["token"] as? String, !token.isEmpty { return token }
        if let token = object["access_token"] as? String, !token.isEmpty { return token }
        throw APIError.missingToken
    }

    func signup(server: String, name: String, email: String, password: String) async throws -> String {
        let body: [String: Any] = [
            "name": name,
            "email": email,
            "password": password,
            "profile_image_url": "/user.png"
        ]
        let data = try await request(server: server, path: "/api/v1/auths/signup", method: "POST", token: nil, body: body)
        guard let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw APIError.decoding("signup response is not JSON")
        }
        if let token = object["token"] as? String, !token.isEmpty { return token }
        if let token = object["access_token"] as? String, !token.isEmpty { return token }
        throw APIError.missingToken
    }

    func fetchModels(server: String, token: String) async throws -> [ChatModel] {
        let data = try await request(server: server, path: "/api/models", method: "GET", token: token, body: nil)
        guard let root = try? JSONSerialization.jsonObject(with: data) else {
            throw APIError.decoding("models response is not JSON")
        }

        let items: [Any]
        if let array = root as? [Any] {
            items = array
        } else if let object = root as? [String: Any] {
            if let array = object["data"] as? [Any] {
                items = array
            } else if let array = object["models"] as? [Any] {
                items = array
            } else {
                items = []
            }
        } else {
            items = []
        }

        var seen = Set<String>()
        var result: [ChatModel] = []
        for item in items {
            guard let model = Self.parseModel(item), !model.id.isEmpty else { continue }
            guard !seen.contains(model.id), Self.isChatModel(item, id: model.id) else { continue }
            seen.insert(model.id)
            result.append(model)
        }
        return result
    }

    func createChatJob(server: String, token: String, payload: [String: Any]) async throws -> String {
        let data = try await request(server: server, path: "/api/chat/jobs", method: "POST", token: token, body: payload, timeout: 90)
        guard let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw APIError.decoding("job response is not JSON")
        }
        guard let jobID = object["id"] as? String, !jobID.isEmpty else {
            throw APIError.missingJobID
        }
        return jobID
    }

    func fetchJob(server: String, token: String, jobID: String) async throws -> JobStatus {
        let data = try await request(server: server, path: "/api/chat/jobs/\(jobID)", method: "GET", token: token, body: nil, timeout: 20)
        do {
            return try JSONDecoder().decode(JobStatus.self, from: data)
        } catch {
            throw APIError.decoding(error.localizedDescription)
        }
    }

    func cancelJob(server: String, token: String, jobID: String) async {
        _ = try? await request(server: server, path: "/api/chat/jobs/\(jobID)", method: "DELETE", token: token, body: nil, timeout: 15)
    }

    func searchWeb(server: String, token: String, query: String) async throws -> String {
        let body: [String: Any] = ["query": query]
        let data = try await request(server: server, path: "/api/web/search", method: "POST", token: token, body: body, timeout: 25)
        return String(data: data, encoding: .utf8) ?? ""
    }

    private func request(server: String,
                         path: String,
                         method: String,
                         token: String?,
                         body: [String: Any]?,
                         timeout: TimeInterval = 35) async throws -> Data {
        let base = Self.normalizedServer(server)
        guard let url = URL(string: base + path) else { throw APIError.invalidURL }
        var request = URLRequest(url: url)
        request.httpMethod = method
        request.timeoutInterval = timeout
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        request.setValue("OSS-Chat/1.0 iOS", forHTTPHeaderField: "User-Agent")
        if let token, !token.isEmpty {
            request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        }
        if let body {
            request.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
            request.httpBody = try JSONSerialization.data(withJSONObject: body, options: [])
        }

        do {
            let (data, response) = try await session.data(for: request)
            guard let http = response as? HTTPURLResponse else {
                throw APIError.decoding("not an HTTP response")
            }
            guard (200..<300).contains(http.statusCode) else {
                let text = String(data: data, encoding: .utf8) ?? ""
                if let parsed = Self.detailText(text), parsed.lowercased().contains("region_not_supported") {
                    throw APIError.region
                }
                throw APIError.http(http.statusCode, Self.detailText(text) ?? "")
            }
            return data
        } catch let api as APIError {
            throw api
        } catch let error as URLError {
            throw APIError.transport(error.localizedDescription)
        } catch {
            throw APIError.transport(error.localizedDescription)
        }
    }

    private static func parseModel(_ item: Any) -> ChatModel? {
        if let value = item as? String {
            let id = value.trimmingCharacters(in: .whitespacesAndNewlines)
            return id.isEmpty ? nil : ChatModel(id: id)
        }
        guard let object = item as? [String: Any] else { return nil }
        let id = (object["id"] as? String)
            ?? (object["name"] as? String)
            ?? (object["model"] as? String)
            ?? ""
        guard !id.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return nil }
        let name = object["name"] as? String
        let owner = object["owned_by"] as? String
        return ChatModel(id: id, name: name, ownedBy: owner)
    }

    private static func isChatModel(_ item: Any, id: String) -> Bool {
        if let object = item as? [String: Any] {
            var caps = object["capabilities"] as? [String]
            if let ollama = object["ollama"] as? [String: Any], let nested = ollama["capabilities"] as? [String] {
                caps = nested
            }
            if let caps {
                var embedding = false
                var completion = false
                for cap in caps {
                    if cap == "embedding" { embedding = true }
                    if cap == "completion" || cap == "chat" { completion = true }
                }
                if embedding && !completion { return false }
            }
        }
        let lower = id.lowercased()
        let excluded = ["tts", "embed", "rerank", "guard", "stable-diffusion", "diffusion",
                        "whisper", "suno", "speech", "audio"]
        if excluded.contains(where: { lower.contains($0) }) { return false }
        if lower.contains("bge") && lower.contains("embed") { return false }
        return true
    }

    private static func detailText(_ text: String) -> String? {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }
        if let data = trimmed.data(using: .utf8),
           let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            if let detail = object["detail"] as? String, !detail.isEmpty { return detail }
            if let error = object["error"] as? [String: Any],
               let message = error["message"] as? String, !message.isEmpty { return message }
            if let message = object["message"] as? String, !message.isEmpty { return message }
            if let error = object["error"] as? String, !error.isEmpty { return error }
        }
        return String(trimmed.prefix(240))
    }
}

enum AppConfig {
    static let defaultServer = "https://siliconnel.top/oss-api"
    static let defaultKBID = "e08d092f-ac67-4ca0-b19f-2de0432caed9"
    static let defaultKBName = "R1中文知识库"
    static let appVersion = "1.0.0"
}
