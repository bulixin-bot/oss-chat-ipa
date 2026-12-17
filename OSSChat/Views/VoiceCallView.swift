import SwiftUI

/// 全屏语音通话：像打电话一样连续对话，挂断后文字留在当前会话里。
struct VoiceCallView: View {
    @EnvironmentObject private var app: AppModel
    @EnvironmentObject private var history: HistoryStore
    @Environment(\.dismiss) private var dismiss

    @Binding var conversationID: UUID?
    @Binding var messages: [ChatMessage]

    @StateObject private var speech = SpeechCallEngine()
    @State private var state: CallState = .connecting
    @State private var transcript = ""
    @State private var lastUserLine = ""
    @State private var level: Double = 0
    @State private var muted = false
    @State private var speaker = true
    @State private var startedAt = Date()
    @State private var elapsed = 0
    @State private var active = true
    @State private var errorText = ""
    @State private var streamingReply = ""
    @State private var currentJobID: String?
    @State private var requestTask: Task<Void, Never>?
    @State private var timer: Timer?
    @State private var watchdog: DispatchWorkItem?
    @State private var speechPollTask: Task<Void, Never>?

    private enum CallState: Equatable {
        case connecting, listening, thinking, speaking, muted, failed
    }

    init(conversationID: Binding<UUID?>, messages: Binding<[ChatMessage]>) {
        self._conversationID = conversationID
        self._messages = messages
    }

    private var lang: InAppLanguage { app.effectiveLanguage }

    private func tr(_ zh: String, _ en: String) -> String {
        lang.isChinese ? zh : en
    }

    private var userLabel: String { tr("你", "You") }
    private var aiLabel: String { tr("AI", "AI") }

    var body: some View {
        ZStack {
            (Theme.isClaude ? Color(hex: 0xFAF9F5) : Color(red: 0.028, green: 0.031, blue: 0.047)).ignoresSafeArea()
            RadialGradient(
                colors: [Theme.accent.opacity(0.30), Theme.accentPurple.opacity(0.08), .clear],
                center: UnitPoint(x: 0.5, y: 0.27),
                startRadius: 10,
                endRadius: 560
            )
            .ignoresSafeArea()

            VStack(spacing: 0) {
                Text(tr("语音通话", "VOICE CALL"))
                    .font(.system(size: 11, weight: .bold))
                    .kerning(2.2)
                    .foregroundColor(Theme.tertiaryText)

                Spacer(minLength: 18)

                orb
                    .frame(height: 290)

                Text(statusText)
                    .font(.system(size: 20, weight: .bold))
                    .foregroundColor(Theme.primaryText)
                    .multilineTextAlignment(.center)
                    .padding(.top, 6)

                Text(timerText)
                    .font(.system(size: 12, weight: .regular).monospacedDigit())
                    .foregroundColor(Theme.secondaryText)
                    .padding(.top, 5)

                Text(transcript)
                    .font(.system(size: 14))
                    .foregroundColor(Theme.secondaryText)
                    .multilineTextAlignment(.center)
                    .lineSpacing(5)
                    .lineLimit(5)
                    .frame(maxWidth: 560, minHeight: 96, alignment: .center)
                    .padding(.horizontal, 22)
                    .padding(.top, 14)

                Spacer(minLength: 18)

                HStack(spacing: 42) {
                    controlButton(
                        icon: muted ? "mic.slash.fill" : "mic.fill",
                        label: muted ? tr("取消静音", "Unmute") : tr("静音", "Mute"),
                        active: muted
                    ) {
                        toggleMute()
                    }

                    Button(action: endCall) {
                        ZStack {
                            Circle()
                                .fill(Color(hex: 0xE5484D))
                                .frame(width: 78, height: 78)
                            Image(systemName: "phone.down.fill")
                                .font(.system(size: 25, weight: .semibold))
                                .foregroundColor(.white)
                        }
                    }
                    .buttonStyle(.plain)

                    controlButton(
                        icon: speaker ? "speaker.wave.2.fill" : "speaker.fill",
                        label: speaker ? tr("免提", "Speaker") : tr("听筒", "Earpiece"),
                        active: speaker
                    ) {
                        toggleSpeaker()
                    }
                }

                Text(tr("点按圆球可打断 AI 或重新聆听", "Tap the orb to interrupt or restart listening"))
                    .font(.system(size: 10))
                    .foregroundColor(Theme.tertiaryText)
                    .padding(.top, 16)
                    .padding(.bottom, 10)
            }
            .padding(.horizontal, 22)
            .padding(.top, 16)
            .padding(.bottom, 10)
        }
        .preferredColorScheme(Theme.isClaude ? .light : .dark)
        .onAppear(perform: startCall)
        .onDisappear(perform: cleanup)
    }

    private var orb: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 30.0)) { timeline in
            let time = timeline.date.timeIntervalSince(startedAt)
            ZStack {
                ForEach(0..<3, id: \.self) { i in
                    let phase = (time / 2.6 + Double(i) / 3.0).truncatingRemainder(dividingBy: 1)
                    Circle()
                        .stroke(Theme.accent.opacity(0.45 * (1 - phase)), lineWidth: 1.2)
                        .frame(width: 162, height: 162)
                        .scaleEffect(1 + CGFloat(phase) * 0.72)
                }

                Circle()
                    .fill(
                        RadialGradient(
                            colors: [Theme.accent.opacity(0.34), .clear],
                            center: .center,
                            startRadius: 20,
                            endRadius: 138
                        )
                    )
                    .frame(width: 276, height: 276)

                Circle()
                    .fill(Theme.accentGradient)
                    .frame(width: 112, height: 112)
                    .overlay(Circle().stroke(Color.white.opacity(0.35), lineWidth: 1))
                    .scaleEffect(1 + CGFloat(level) * 0.045)
                    .shadow(color: Theme.accent.opacity(0.55), radius: 22, x: 0, y: 8)

                Image(systemName: "sparkles")
                    .font(.system(size: 38, weight: .semibold))
                    .foregroundColor(.white)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .contentShape(Rectangle())
            .onTapGesture(perform: interrupt)
        }
    }

    private var statusText: String {
        switch state {
        case .connecting: return tr("正在连接…", "Connecting…")
        case .listening: return tr("正在聆听…", "Listening…")
        case .thinking: return tr("正在思考…", "Thinking…")
        case .speaking: return tr("正在说话…", "Speaking…")
        case .muted: return tr("已静音", "Muted")
        case .failed: return errorText.isEmpty ? tr("连接失败", "Connection failed") : errorText
        }
    }

    private var timerText: String {
        String(format: "%02d:%02d", elapsed / 60, elapsed % 60)
    }

    private func controlButton(icon: String, label: String, active: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 8) {
                ZStack {
                    Circle()
                        .fill(active
                              ? (Theme.isClaude ? Color(hex: 0xF0E4DC) : Color(hex: 0x2A3160))
                              : (Theme.isClaude ? Color(hex: 0xEFE9DE) : Color(hex: 0x1B1D28)))
                        .frame(width: 62, height: 62)
                        .overlay(
                            Circle().stroke(
                                active ? Theme.accent.opacity(0.9) : Theme.border.opacity(0.8),
                                lineWidth: 1
                            )
                        )
                    Image(systemName: icon)
                        .font(.system(size: 22, weight: .medium))
                        .foregroundColor(active ? Theme.accent : Theme.primaryText)
                }
                Text(label)
                    .font(.system(size: 10))
                    .foregroundColor(Theme.secondaryText)
            }
        }
        .buttonStyle(.plain)
        .frame(width: 86)
    }

    private func startCall() {
        guard app.selectedEntry != nil else {
            state = .failed
            errorText = tr("请先在聊天页选择一个模型", "Please select a chat model first")
            return
        }
        startedAt = Date()
        elapsed = 0
        state = .connecting
        let t = Timer(timeInterval: 1, repeats: true) { _ in
            guard active else { return }
            elapsed = max(0, Int(Date().timeIntervalSince(startedAt)))
        }
        timer = t
        RunLoop.main.add(t, forMode: .common)

        speech.onReady = {
            guard active, !muted else { return }
            state = .listening
        }
        speech.onPartial = { partial in
            guard active else { return }
            transcript = "\(userLabel)：\(partial)"
        }
        speech.onFinal = { text in
            handleUser(text)
        }
        speech.onError = { message in
            handleSpeechError(message)
        }
        speech.onSpeakingDone = {
            guard active, state == .speaking else { return }
            resumeListening()
        }
        speech.onLevel = { value in
            guard active else { return }
            level = value
        }
        speech.start(language: lang)
    }

    private func handleUser(_ raw: String) {
        guard active, state != .thinking, state != .speaking else { return }
        let text = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return }
        appendMessage(role: "user", content: text)
        lastUserLine = "\(userLabel)：\(text)"
        transcript = lastUserLine
        state = .thinking
        askModel()
    }

    private func askModel() {
        guard active, let entry = app.selectedEntry else {
            state = .failed
            errorText = tr("请先在聊天页选择一个模型", "Please select a chat model first")
            return
        }
        requestTask?.cancel()
        streamingReply = ""
        requestTask = Task { @MainActor in
            do {
                let reply = try await fetchReply(entry: entry)
                guard active, !Task.isCancelled else { return }
                finishTurn(reply)
            } catch is CancellationError {
                return
            } catch {
                guard active, !Task.isCancelled else { return }
                state = .listening
                transcript = lastUserLine + "\n" + tr("网络错误，请再说一次", "Network error. Please try again.")
                scheduleListening(after: 1.6)
            }
        }
    }

    @MainActor
    private func fetchReply(entry: ModelEntry) async throws -> String {
        let payload = buildVoicePayload(entry: entry)
        if entry.isCloud {
            guard let provider = app.providers.first(where: { $0.id == entry.providerID && $0.enabled }) else {
                throw APIError.transport(tr("外部模型配置缺失", "Provider is missing"))
            }
            var content = ""
            try await APIClient.shared.streamExternalChat(provider: provider, payload: payload) { delta, _ in
                guard !delta.isEmpty else { return }
                content += delta
                streamingReply = content
                transcript = lastUserLine + "\n" + aiLabel + "：" + content
            }
            return content
        }

        let jobID = try await APIClient.shared.createChatJob(server: app.server, token: app.token, payload: payload)
        if Task.isCancelled {
            await APIClient.shared.cancelJob(server: app.server, token: app.token, jobID: jobID)
            throw CancellationError()
        }
        currentJobID = jobID
        while !Task.isCancelled {
            try await Task.sleep(nanoseconds: 650_000_000)
            guard !Task.isCancelled else { break }
            let status = try await APIClient.shared.fetchJob(server: app.server, token: app.token, jobID: jobID)
            if !status.content.isEmpty {
                streamingReply = status.content
                transcript = lastUserLine + "\n" + aiLabel + "：" + status.content
            }
            if status.done {
                currentJobID = nil
                if !status.error.isEmpty { throw APIError.transport(status.error) }
                return status.content
            }
        }
        throw CancellationError()
    }

    private func buildVoicePayload(entry: ModelEntry) -> [String: Any] {
        let prompt: String
        if lang.isChinese {
            prompt = "你正在和用户进行实时语音通话。回答要口语化、自然、简短，通常 1-3 句话，不要超过 80 个汉字。不要使用 Markdown、列表、代码块、链接或表情符号，不要复述用户的问题，先直接回答。用与用户相同的语言回答。"
        } else {
            prompt = "You are having a real-time voice call with the user. Reply naturally and concisely in 1-3 spoken sentences, under 80 words. Do not use Markdown, lists, code blocks, links, or emoji. Answer directly without repeating the question. Reply in the same language as the user."
        }
        var list: [[String: Any]] = [["role": "system", "content": prompt]]
        let recent = messages.filter {
            ($0.role == "user" || $0.role == "assistant")
                && !$0.content.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        }.suffix(20)
        for message in recent {
            list.append(["role": message.role, "content": message.content])
        }
        var payload: [String: Any] = [
            "model": entry.modelID,
            "stream": true,
            "messages": list
        ]
        if !entry.isCloud {
            payload["features"] = ["web_search": false]
        }
        return payload
    }

    private func finishTurn(_ raw: String) {
        guard active else { return }
        let text = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else {
            state = .listening
            transcript = lastUserLine + "\n" + tr("没有收到回复，继续聆听…", "No reply received. Listening again…")
            scheduleListening(after: 0.8)
            return
        }
        appendMessage(role: "assistant", content: text)
        streamingReply = ""
        transcript = lastUserLine + "\n" + aiLabel + "：" + text
        state = .speaking
        speech.speak(text, language: lang)
        startSpeechPoll()

        watchdog?.cancel()
        let work = DispatchWorkItem {
            guard active, state == .speaking else { return }
            resumeListening()
        }
        watchdog = work
        let estimate = min(45.0, max(5.0, Double(text.count) * 0.28 + 3.0))
        DispatchQueue.main.asyncAfter(deadline: .now() + estimate, execute: work)
    }

    private func resumeListening() {
        watchdog?.cancel()
        watchdog = nil
        speechPollTask?.cancel()
        speechPollTask = nil
        guard active else { return }
        if muted {
            state = .muted
            return
        }
        state = .listening
        // 留一点时间给 TTS 尾音和音频路由释放，再开麦。
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
            guard active, !muted, state == .listening else { return }
            speech.startListening()
        }
    }

    /// AVSpeechSynthesizer 的 didFinish 偶发不回调时，用播放状态兜底恢复聆听。
    private func startSpeechPoll() {
        speechPollTask?.cancel()
        let started = Date()
        speechPollTask = Task { @MainActor in
            try? await Task.sleep(nanoseconds: 1_000_000_000)
            var observed = false
            for _ in 0..<110 {
                if Task.isCancelled { return }
                guard active, state == .speaking else { return }
                if speech.isSpeakingNow { observed = true }
                if observed && !speech.isSpeakingNow {
                    try? await Task.sleep(nanoseconds: 350_000_000)
                    if active, state == .speaking { resumeListening() }
                    return
                }
                if !observed && Date().timeIntervalSince(started) > 5 {
                    resumeListening()
                    return
                }
                try? await Task.sleep(nanoseconds: 400_000_000)
            }
        }
    }

    private func scheduleListening(after seconds: Double) {
        DispatchQueue.main.asyncAfter(deadline: .now() + seconds) {
            guard active, !muted, state != .thinking, state != .speaking else { return }
            state = .listening
            speech.startListening()
        }
    }

    private func handleSpeechError(_ message: String) {
        guard active else { return }
        if message.contains("permission") {
            state = .failed
            errorText = tr("语音通话需要麦克风和语音识别权限，请到系统设置开启", "Microphone and speech recognition permissions are required")
            return
        }
        guard state != .thinking, state != .speaking else { return }
        state = .listening
        transcript = tr("没听清，请再说一遍", "Didn't catch that. Please say it again.")
        scheduleListening(after: 1.2)
    }

    private func interrupt() {
        guard active else { return }
        if state == .speaking {
            speech.interruptSpeaking()
            resumeListening()
        } else if state == .thinking {
            requestTask?.cancel()
            requestTask = nil
            if let jobID = currentJobID {
                Task { await APIClient.shared.cancelJob(server: app.server, token: app.token, jobID: jobID) }
                currentJobID = nil
            }
            state = .listening
            transcript = lastUserLine
            speech.startListening()
        } else if !muted {
            // 自动聆听卡住时，点圆球强制重开麦克风。
            speech.stopListening()
            state = .listening
            speech.startListening()
        }
    }

    private func toggleMute() {
        muted.toggle()
        speech.setMuted(muted)
        if muted {
            if state == .listening || state == .connecting { state = .muted }
        } else if state == .muted {
            state = .listening
        }
    }

    private func toggleSpeaker() {
        speaker.toggle()
        speech.setSpeaker(speaker)
    }

    private func appendMessage(role: String, content: String) {
        if conversationID == nil {
            let title = tr("语音通话", "Voice call") + " · " + Self.timeFormatter.string(from: Date())
            let created = history.create(title: title)
            conversationID = created.id
        }
        messages.append(ChatMessage(role: role, content: content))
        persist()
    }

    private func persist() {
        guard let id = conversationID else { return }
        let savable = messages.filter {
            !$0.content.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                || !$0.reasoning.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        }
        history.update(id: id, messages: savable)
    }

    private func endCall() {
        guard active else {
            dismiss()
            return
        }
        active = false
        requestTask?.cancel()
        requestTask = nil
        if let jobID = currentJobID {
            Task { await APIClient.shared.cancelJob(server: app.server, token: app.token, jobID: jobID) }
            currentJobID = nil
        }
        watchdog?.cancel()
        speechPollTask?.cancel()
        timer?.invalidate()
        speech.stopAll()
        persist()
        dismiss()
    }

    private func cleanup() {
        active = false
        requestTask?.cancel()
        watchdog?.cancel()
        speechPollTask?.cancel()
        timer?.invalidate()
        speech.stopAll()
    }

    private static let timeFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateFormat = "HH:mm"
        return formatter
    }()
}
