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

    func sendEmailCode(server: String, email: String) async throws {
        let body: [String: Any] = ["email": email]
        _ = try await request(server: server, path: "/api/email/send-code", method: "POST", token: nil, body: body)
    }

    func signup(server: String, name: String, email: String, password: String, verificationCode: String) async throws -> String {
        let body: [String: Any] = [
            "name": name,
            "email": email,
            "password": password,
            "verification_code": verificationCode,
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

    /// 云端生图：走登录后的网关，返回图片数据。API Key 不进入客户端。
    func generateImage(server: String, token: String, model: String, prompt: String,
                       size: String = "1024x1024") async throws -> Data {
        let body: [String: Any] = [
            "model": model,
            "prompt": prompt,
            "n": 1,
            "size": size,
            "response_format": "b64_json",
        ]
        let data = try await request(server: server, path: "/api/images/generations",
                                     method: "POST", token: token, body: body, timeout: 240)
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let rows = root["data"] as? [[String: Any]],
              let first = rows.first else {
            throw APIError.decoding("生图响应格式错误")
        }
        if let b64 = first["b64_json"] as? String,
           let image = Data(base64Encoded: b64) {
            return image
        }
        if let raw = first["url"] as? String, let url = URL(string: raw) {
            let (image, response) = try await session.data(from: url)
            guard let http = response as? HTTPURLResponse,
                  (200..<300).contains(http.statusCode), !image.isEmpty else {
                throw APIError.transport("下载生成图片失败")
            }
            return image
        }
        throw APIError.decoding("生图响应没有图片数据")
    }

    // MARK: - OpenAI-compatible cloud providers

    func fetchExternalModels(provider: CloudProvider) async throws -> [String] {
        guard let url = provider.modelsURL else { throw APIError.invalidURL }
        var request = URLRequest(url: url)
        request.httpMethod = "GET"
        request.timeoutInterval = 45
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        request.setValue("OSS-Chat/1.0 iOS", forHTTPHeaderField: "User-Agent")
        if !provider.apiKey.isEmpty {
            request.setValue("Bearer \(provider.apiKey)", forHTTPHeaderField: "Authorization")
        }

        let (data, response) = try await session.data(for: request)
        guard let http = response as? HTTPURLResponse else { throw APIError.decoding("not an HTTP response") }
        guard (200..<300).contains(http.statusCode) else {
            throw APIError.http(http.statusCode, Self.detailText(String(data: data, encoding: .utf8) ?? "") ?? "")
        }
        guard let root = try? JSONSerialization.jsonObject(with: data) else {
            throw APIError.decoding("models response is not JSON")
        }
        let items: [Any]
        if let array = root as? [Any] {
            items = array
        } else if let object = root as? [String: Any],
                  let array = object["data"] as? [Any] {
            items = array
        } else if let object = root as? [String: Any],
                  let array = object["models"] as? [Any] {
            items = array
        } else {
            items = []
        }

        var seen = Set<String>()
        var result: [String] = []
        for item in items {
            let id: String
            if let text = item as? String {
                id = text.trimmingCharacters(in: .whitespacesAndNewlines)
            } else if let object = item as? [String: Any] {
                id = ((object["id"] as? String) ?? (object["name"] as? String) ?? "")
                    .trimmingCharacters(in: .whitespacesAndNewlines)
            } else {
                continue
            }
            guard !id.isEmpty, !seen.contains(id), Self.isChatModel(item, id: id) else { continue }
            seen.insert(id)
            result.append(id)
        }
        return result
    }

    /// Streams an OpenAI-compatible `/chat/completions` response.
    /// Supports SSE (`data: {...}`) and a non-stream JSON fallback.
    func streamExternalChat(provider: CloudProvider,
                            payload: [String: Any],
                            onDelta: @escaping @MainActor (String, String) -> Void) async throws {
        guard let url = provider.chatURL else { throw APIError.invalidURL }
        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.timeoutInterval = 90
        request.setValue("text/event-stream, application/json", forHTTPHeaderField: "Accept")
        request.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
        request.setValue("OSS-Chat/1.0 iOS", forHTTPHeaderField: "User-Agent")
        if !provider.apiKey.isEmpty {
            request.setValue("Bearer \(provider.apiKey)", forHTTPHeaderField: "Authorization")
        }
        var body = payload
        body["stream"] = provider.streaming
        request.httpBody = try JSONSerialization.data(withJSONObject: body, options: [])

        let (bytes, response) = try await session.bytes(for: request)
        guard let http = response as? HTTPURLResponse else { throw APIError.decoding("not an HTTP response") }
        guard (200..<300).contains(http.statusCode) else {
            var body = Data()
            for try await byte in bytes {
                body.append(byte)
                if body.count > 1_000_000 { break }
            }
            let text = String(data: body, encoding: .utf8) ?? ""
            throw APIError.http(http.statusCode, Self.detailText(text) ?? "")
        }

        let contentType = (http.value(forHTTPHeaderField: "Content-Type") ?? "").lowercased()
        if contentType.contains("application/json") {
            var body = Data()
            for try await byte in bytes {
                body.append(byte)
                if body.count > 4_000_000 { break }
            }
            try await parseWholeJSON(String(data: body, encoding: .utf8) ?? "", onDelta: onDelta)
            return
        }

        var sawPayload = false
        var rawError = ""
        var pendingContent = ""
        var pendingReasoning = ""
        var lastEmit = Date.distantPast

        for try await line in bytes.lines {
            if Task.isCancelled { throw CancellationError() }
            let trimmed = line.trimmingCharacters(in: .whitespacesAndNewlines)
            if trimmed.isEmpty || trimmed.hasPrefix(":") { continue }
            if trimmed.hasPrefix("event:") || trimmed.hasPrefix("id:") || trimmed.hasPrefix("retry:") { continue }
            let dataText: String
            if trimmed.hasPrefix("data:") {
                dataText = String(trimmed.dropFirst(5)).trimmingCharacters(in: .whitespacesAndNewlines)
            } else if trimmed.hasPrefix("{") {
                // 兼容 NDJSON：没有 data: 前缀、一行一个 JSON。
                dataText = trimmed
            } else {
                if rawError.count < 400 { rawError += line + "\n" }
                continue
            }
            if dataText.isEmpty { continue }
            if dataText == "[DONE]" {
                if !pendingContent.isEmpty || !pendingReasoning.isEmpty {
                    let c = pendingContent, r = pendingReasoning
                    pendingContent = ""
                    pendingReasoning = ""
                    await onDelta(c, r)
                }
                return
            }
            guard let data = dataText.data(using: .utf8),
                  let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
                if dataText.hasPrefix("{"), rawError.count < 400 { rawError += line + "\n" }
                continue
            }
            if let error = object["error"] {
                if let dict = error as? [String: Any], let message = dict["message"] as? String {
                    throw APIError.transport(message)
                }
                throw APIError.transport(String(describing: error))
            }
            if let message = Self.messageText(object) {
                throw APIError.transport(message)
            }
            var content = ""
            var reasoning = ""
            if let choices = object["choices"] as? [Any], let first = choices.first as? [String: Any] {
                if let delta = first["delta"] as? [String: Any] {
                    content += Self.extractContent(delta["content"])
                    let r = Self.extractContent(delta["reasoning_content"])
                    reasoning += r.isEmpty ? Self.extractContent(delta["reasoning"]) : r
                }
                if let message = first["message"] as? [String: Any] {
                    content += Self.extractContent(message["content"])
                    let r = Self.extractContent(message["reasoning_content"])
                    reasoning += r.isEmpty ? Self.extractContent(message["reasoning"]) : r
                }
            } else if let rootMessage = object["message"] as? [String: Any] {
                content += Self.extractContent(rootMessage["content"])
                let r = Self.extractContent(rootMessage["reasoning_content"])
                reasoning += r.isEmpty ? Self.extractContent(rootMessage["reasoning"]) : r
            }
            sawPayload = true
            if !content.isEmpty || !reasoning.isEmpty {
                pendingContent += content
                pendingReasoning += reasoning
                let now = Date()
                if now.timeIntervalSince(lastEmit) >= 0.06 {
                    let c = pendingContent, r = pendingReasoning
                    pendingContent = ""
                    pendingReasoning = ""
                    lastEmit = now
                    await onDelta(c, r)
                }
            }
        }
        if !pendingContent.isEmpty || !pendingReasoning.isEmpty {
            let c = pendingContent, r = pendingReasoning
            pendingContent = ""
            pendingReasoning = ""
            await onDelta(c, r)
        } else if !sawPayload && !rawError.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            let message = String(rawError.trimmingCharacters(in: .whitespacesAndNewlines).prefix(300))
            throw APIError.transport(message)
        }
    }

    private func parseWholeJSON(_ text: String,
                                onDelta: @escaping @MainActor (String, String) -> Void) async throws {
        guard let data = text.data(using: .utf8),
              let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw APIError.decoding("response is not JSON")
        }
        if let error = object["error"] {
            if let dict = error as? [String: Any], let message = dict["message"] as? String {
                throw APIError.transport(message)
            }
            throw APIError.transport(String(describing: error))
        }
        if let message = Self.messageText(object) {
            throw APIError.transport(message)
        }
        guard let choices = object["choices"] as? [Any], let first = choices.first as? [String: Any] else {
            throw APIError.decoding("response has no choices")
        }
        if let message = first["message"] as? [String: Any] {
            let content = Self.extractContent(message["content"])
            let reasoning = Self.extractContent(message["reasoning_content"]).isEmpty
                ? Self.extractContent(message["reasoning"])
                : Self.extractContent(message["reasoning_content"])
            if !content.isEmpty || !reasoning.isEmpty {
                await onDelta(content, reasoning)
            }
            return
        }
        if let delta = first["delta"] as? [String: Any] {
            let content = Self.extractContent(delta["content"])
            let reasoning = Self.extractContent(delta["reasoning_content"])
            if !content.isEmpty || !reasoning.isEmpty {
                await onDelta(content, reasoning)
            }
            return
        }
        let content = Self.extractContent(first["text"])
        if !content.isEmpty { await onDelta(content, "") }
    }

    private static func messageText(_ object: [String: Any]) -> String? {
        if let message = object["message"] as? String, !message.isEmpty { return message }
        if let detail = object["detail"] as? String, !detail.isEmpty { return detail }
        if let error = object["error"] as? String, !error.isEmpty { return error }
        return nil
    }

    private static func extractContent(_ value: Any?) -> String {
        guard let value else { return "" }
        if let text = value as? String { return text }
        if let array = value as? [Any] {
            var result = ""
            for item in array {
                if let text = item as? String {
                    result += text
                } else if let object = item as? [String: Any] {
                    if let text = object["text"] as? String { result += text }
                    if object["content"] != nil { result += extractContent(object["content"]) }
                }
            }
            return result
        }
        if let object = value as? [String: Any] {
            return (object["text"] as? String) ?? ""
        }
        return ""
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
                if text.lowercased().contains("region_not_supported") {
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
        let rawId = (object["id"] as? String)
            ?? (object["name"] as? String)
            ?? (object["model"] as? String)
            ?? ""
        let id = rawId.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !id.isEmpty else { return nil }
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
            if let detail = object["detail"] as? [String: Any],
               let message = detail["message"] as? String, !message.isEmpty { return message }
            if let error = object["error"] as? [String: Any],
               let message = error["message"] as? String, !message.isEmpty { return message }
            if let message = object["message"] as? String, !message.isEmpty { return message }
            if let error = object["error"] as? String, !error.isEmpty { return error }
        }
        return String(trimmed.prefix(240))
    }
}

enum AppConfig {
    static let defaultServer = "https://sub2api.103.116.247.118.sslip.io/oss-api"
    static let defaultKBID = "e08d092f-ac67-4ca0-b19f-2de0432caed9"
    static let defaultKBName = "R1中文知识库"
    static var appVersion: String {
        let version = (Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String) ?? ""
        let trimmed = version.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? "1.2.17" : trimmed
    }
}
