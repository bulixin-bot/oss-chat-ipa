import SwiftUI
import Combine
import UIKit

enum ChatAlert: Identifiable {
    case delete(Conversation)
    case sessionExpired
    case info(String)

    var id: String {
        switch self {
        case .delete(let conversation): return "delete-\(conversation.id.uuidString)"
        case .sessionExpired: return "session-expired"
        case .info(let message): return "info-\(message.hashValue)"
        }
    }
}

struct ChatView: View {
    @EnvironmentObject private var app: AppModel
    @EnvironmentObject private var history: HistoryStore
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    @State private var conversationID: UUID?
    @State private var messages: [ChatMessage] = []
    @State private var draft = ""
    @State private var streaming = false
    @State private var streamingMessageID: UUID?
    @State private var streamingIsImage = false
    @State private var streamTask: Task<Void, Never>?
    @State private var currentJobID: String?

    @State private var showHistory = false
    @State private var showSettings = false
    @State private var showModelPicker = false
    @State private var alert: ChatAlert?
    @FocusState private var inputFocused: Bool
    @State private var showVoiceCall = false

    init() {}

    private var isRegular: Bool { horizontalSizeClass == .regular }
    private var lang: InAppLanguage { app.effectiveLanguage }

    var body: some View {
        ZStack {
            Theme.background.ignoresSafeArea()

            if isRegular {
                HStack(spacing: 0) {
                    sidebar(compact: false)
                        .frame(width: 300)
                    Divider().overlay(Theme.border)
                    chatContent
                }
            } else {
                chatContent
                if showHistory {
                    drawer
                        .transition(.opacity)
                        .zIndex(10)
                }
            }
        }
        .fullScreenCover(isPresented: $showVoiceCall) {
            VoiceCallView(conversationID: $conversationID, messages: $messages)
                .environmentObject(app)
                .environmentObject(history)
        }
        .sheet(isPresented: $showSettings) {
            SettingsView()
                .environmentObject(app)
                .environmentObject(history)
        }
        .sheet(isPresented: $showModelPicker) {
            ModelPickerView().environmentObject(app)
        }
        .alert(item: $alert) { item in
            switch item {
            case .delete(let conversation):
                return Alert(
                    title: Text(L10n.t("chat.delete.title", lang)),
                    message: Text(conversation.title),
                    primaryButton: .destructive(Text(L10n.t("common.delete", lang))) {
                        deleteConversation(conversation)
                    },
                    secondaryButton: .cancel(Text(L10n.t("common.cancel", lang)))
                )
            case .sessionExpired:
                return Alert(
                    title: Text(L10n.t("login.expired", lang)),
                    message: Text(L10n.t("settings.logout.message", lang)),
                    primaryButton: .default(Text(L10n.t("login.signin", lang))) {
                        app.logout()
                    },
                    secondaryButton: .cancel(Text(L10n.t("common.cancel", lang)))
                )
            case .info(let message):
                return Alert(
                    title: Text(L10n.t("common.unknown", lang)),
                    message: Text(message),
                    dismissButton: .default(Text(L10n.t("common.done", lang)))
                )
            }
        }
        .onAppear {
            if app.models.isEmpty {
                Task {
                    await app.refreshModels()
                    if app.modelsAuthError && app.models.isEmpty {
                        alert = .sessionExpired
                    }
                }
            }
        }
        .onChange(of: history.conversations) { list in
            if let id = conversationID, !list.contains(where: { $0.id == id }) {
                // 设置页清空了聊天记录：当前会话已不存在，复位界面，避免后续消息永远保存失败。
                if streaming { stopStreaming() }
                conversationID = nil
                messages = []
                draft = ""
                resetStreamingState()
                SpeechReader.shared.stop()
            }
        }
        .onDisappear {
            if streaming { stopStreaming() } else { persist() }
        }
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.willResignActiveNotification)) { _ in
            persist()
        }
    }

    private var chatContent: some View {
        VStack(spacing: 0) {
            topBar
            Divider().overlay(Theme.border)

            ScrollViewReader { proxy in
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 18) {
                        if messages.isEmpty {
                            EmptyChatView { suggestion in
                                send(text: suggestion)
                            }
                            .frame(maxWidth: .infinity)
                        } else {
                            ForEach(messages) { message in
                                MessageRow(
                                    message: message,
                                    streaming: streaming && message.id == streamingMessageID,
                                    fontScale: app.fontScale,
                                    language: lang,
                                    canRegenerate: canRegenerate(message),
                                    onRegenerate: { regenerate(message) }
                                )
                                .id(message.id)
                            }
                            Color.clear
                                .frame(height: 1)
                                .id("chat-bottom")
                        }
                    }
                    .frame(maxWidth: 860)
                    .frame(maxWidth: .infinity)
                    .padding(.horizontal, 14)
                    .padding(.top, 16)
                    .padding(.bottom, 10)
                }
                .background(Theme.background)
                .onChange(of: messages.count) { _ in
                    scrollToBottom(proxy)
                }
                .onChange(of: messages.last?.content) { _ in
                    scrollToBottom(proxy)
                }
                .onChange(of: inputFocused) { focused in
                    if focused { scrollToBottom(proxy) }
                }
            }
            .frame(maxHeight: .infinity)

            if let error = app.modelsError, app.totalModelCount == 0, messages.isEmpty {
                ErrorBanner(message: error) {
                    Task { await app.refreshModels() }
                }
                .padding(.horizontal, 14)
                .padding(.bottom, 8)
            }

            ComposerView(
                text: $draft,
                isStreaming: streaming,
                onSend: { send(text: draft) },
                onStop: stopStreaming,
                onPickModel: { showModelPicker = true },
                onCall: { showVoiceCall = true }
            )
            .frame(maxWidth: 860)
            .frame(maxWidth: .infinity)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Theme.background)
    }

    private var topBar: some View {
        HStack(spacing: 9) {
            if !isRegular {
                Button {
                    withAnimation(.easeInOut(duration: 0.2)) { showHistory = true }
                } label: {
                    Image(systemName: "sidebar.left")
                        .font(.system(size: 16, weight: .medium))
                        .foregroundColor(Theme.secondaryText)
                        .frame(width: 36, height: 36)
                }
                .buttonStyle(.plain)
            }

            VStack(alignment: .leading, spacing: 2) {
                Text(currentTitle)
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundColor(Theme.primaryText)
                    .lineLimit(1)
                HStack(spacing: 5) {
                    Circle()
                        .fill(app.totalModelCount > 0 ? Theme.success : Theme.danger)
                        .frame(width: 5, height: 5)
                    Text(statusText)
                        .font(.system(size: 10))
                        .foregroundColor(Theme.tertiaryText)
                        .lineLimit(1)
                }
            }

            Spacer(minLength: 4)

            Button {
                newChat()
            } label: {
                Image(systemName: "plus")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(Theme.secondaryText)
                    .frame(width: 36, height: 36)
            }
            .buttonStyle(.plain)

            if !isRegular {
                Button {
                    showSettings = true
                } label: {
                    Image(systemName: "gearshape")
                        .font(.system(size: 15, weight: .medium))
                        .foregroundColor(Theme.secondaryText)
                        .frame(width: 36, height: 36)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 12)
        .frame(height: 56)
        .background(Theme.background)
    }

    private var drawer: some View {
        ZStack(alignment: .leading) {
            Color.black.opacity(0.42)
                .ignoresSafeArea()
                .onTapGesture {
                    withAnimation(.easeInOut(duration: 0.2)) { showHistory = false }
                }

            HStack(spacing: 0) {
                sidebar(compact: true)
                    .frame(width: min(330, UIScreen.main.bounds.width * 0.86))
                    .shadow(color: Color.black.opacity(0.28), radius: 18, x: 8, y: 0)
                Spacer(minLength: 0)
            }
        }
    }

    private func sidebar(compact: Bool) -> some View {
        SidebarView(
            conversationID: $conversationID,
            compact: compact,
            onSelect: { conversation in
                open(conversation)
                withAnimation(.easeInOut(duration: 0.2)) { showHistory = false }
            },
            onNew: {
                newChat()
                withAnimation(.easeInOut(duration: 0.2)) { showHistory = false }
            },
            onClose: {
                withAnimation(.easeInOut(duration: 0.2)) { showHistory = false }
            },
            onSettings: {
                showHistory = false
                showSettings = true
            },
            onDelete: { conversation in
                alert = .delete(conversation)
            }
        )
    }

    private var currentTitle: String {
        guard let id = conversationID,
              let conversation = history.conversations.first(where: { $0.id == id }) else {
            return L10n.t("chat.new", lang)
        }
        return conversation.title
    }

    private var statusText: String {
        if app.totalModelCount > 0 {
            return L10n.f("chat.modelsready", lang, app.totalModelCount)
        }
        if app.modelsError != nil {
            return L10n.t("chat.connectfailed", lang)
        }
        return L10n.t("chat.connecting", lang)
    }

    private func scrollToBottom(_ proxy: ScrollViewProxy) {
        DispatchQueue.main.async {
            withAnimation(.easeOut(duration: 0.18)) {
                proxy.scrollTo("chat-bottom", anchor: .bottom)
            }
        }
    }

    private func canRegenerate(_ message: ChatMessage) -> Bool {
        !streaming && message.isAssistant && messages.last?.id == message.id
    }

    private func regenerate(_ message: ChatMessage) {
        guard !streaming else { return }
        guard let assistantIndex = messages.firstIndex(where: { $0.id == message.id }) else { return }
        guard let userIndex = messages[..<assistantIndex].lastIndex(where: { $0.isUser }) else { return }
        let prompt = messages[userIndex].content.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !prompt.isEmpty else { return }
        SpeechReader.shared.stop()
        messages.removeSubrange(userIndex...)
        persist()
        send(text: prompt)
    }

    private func send(text raw: String) {
        guard !streaming else { return }
        let text = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return }
        guard let entry = app.selectedEntry else {
            alert = .info(L10n.t("chat.selectmodelfirst", lang))
            return
        }

        if conversationID == nil {
            let created = history.create(title: title(from: text))
            conversationID = created.id
            messages = []
        }

        let userMessage = ChatMessage(role: "user", content: text)
        let assistantID = UUID()
        let assistantMessage = ChatMessage(id: assistantID, role: "assistant", content: "", reasoning: "")
        messages.append(userMessage)
        messages.append(assistantMessage)

        draft = ""
        inputFocused = false
        app.modelsError = nil
        streaming = true
        streamingIsImage = false
        streamingMessageID = assistantID
        currentJobID = nil
        persist()

        if app.isImageModel(entry) {
            streamingIsImage = true
            if let index = messages.firstIndex(where: { $0.id == assistantID }) {
                messages[index].content = lang == .en ? "Generating image…" : "正在生成图片…"
            }
            startImageRequest(entry: entry, prompt: text, assistantID: assistantID)
            return
        }

        startRequest(entry: entry, history: messages, assistantID: assistantID)
    }

    private func startImageRequest(entry: ModelEntry, prompt: String, assistantID: UUID) {
        let server = app.server
        let token = app.token
        streamTask = Task { @MainActor in
            do {
                let data = try await APIClient.shared.generateImage(
                    server: server, token: token, model: entry.modelID, prompt: prompt
                )
                guard !Task.isCancelled else { return }
                let path = try GeneratedImageStore.save(data)
                guard let index = messages.firstIndex(where: { $0.id == assistantID }) else {
                    resetStreamingState()
                    return
                }
                messages[index].imagePath = path
                messages[index].content = lang == .en ? "Image generated" : "图片生成完成"
                resetStreamingState()
                persist()
            } catch is CancellationError {
                return
            } catch {
                guard !Task.isCancelled else { return }
                fail(assistantID: assistantID, message: app.friendly(error))
            }
        }
    }

    private func startRequest(entry: ModelEntry, history: [ChatMessage], assistantID: UUID) {
        let server = app.server
        let token = app.token
        streamTask = Task { @MainActor in
            do {
                // 内部模型和云端模型都先查一次搜索接口：给普通对话展示参考来源；失败时静默降级为直接回答。
                var webContext: String?
                var sources: [WebSource] = []
                if app.webSearch {
                    let query = history.last(where: { $0.isUser })?.content ?? ""
                    if !query.isEmpty {
                        if let raw = try? await APIClient.shared.searchWeb(server: server, token: token, query: query) {
                            guard !Task.isCancelled else { throw CancellationError() }
                            sources = app.parseWebSources(from: raw)
                            webContext = app.searchContext(from: raw)
                        }
                    }
                }
                guard !Task.isCancelled else { throw CancellationError() }
                if !sources.isEmpty, let index = messages.firstIndex(where: { $0.id == assistantID }) {
                    messages[index].sources = sources
                }

                if entry.isCloud {
                    guard let provider = app.providers.first(where: { $0.id == entry.providerID && $0.enabled }) else {
                        throw APIError.transport(L10n.t("provider.missing", lang))
                    }
                    let payload = app.buildPayload(entry: entry, history: history, webContext: webContext)
                    try await APIClient.shared.streamExternalChat(provider: provider, payload: payload) { content, reasoning in
                        self.applyDelta(content: content, reasoning: reasoning, assistantID: assistantID)
                    }
                    guard !Task.isCancelled else { return }
                    finish(assistantID: assistantID)
                    return
                }

                let payload = app.buildPayload(entry: entry, history: history, webContext: webContext)
                let jobID = try await APIClient.shared.createChatJob(server: server, token: token, payload: payload)
                guard !Task.isCancelled else {
                    await APIClient.shared.cancelJob(server: server, token: token, jobID: jobID)
                    return
                }
                currentJobID = jobID

                while !Task.isCancelled {
                    try await Task.sleep(nanoseconds: 650_000_000)
                    guard !Task.isCancelled else { return }
                    let status = try await APIClient.shared.fetchJob(server: server, token: token, jobID: jobID)
                    guard !Task.isCancelled else { return }
                    apply(status: status, assistantID: assistantID)
                    if status.done {
                        if status.error.isEmpty {
                            finish(assistantID: assistantID)
                        } else {
                            fail(assistantID: assistantID, message: status.error)
                        }
                        return
                    }
                }
            } catch is CancellationError {
                return
            } catch {
                guard !Task.isCancelled else { return }
                fail(assistantID: assistantID, message: app.friendly(error))
            }
        }
    }

    private func applyDelta(content: String, reasoning: String, assistantID: UUID) {
        guard streaming, streamingMessageID == assistantID,
              let index = messages.firstIndex(where: { $0.id == assistantID }) else { return }
        if !content.isEmpty { messages[index].content += content }
        if !reasoning.isEmpty { messages[index].reasoning += reasoning }
    }

    private func apply(status: JobStatus, assistantID: UUID) {
        guard streaming, streamingMessageID == assistantID,
              let index = messages.firstIndex(where: { $0.id == assistantID }) else { return }
        messages[index].content = status.content
        messages[index].reasoning = status.reasoning
    }

    private func finish(assistantID: UUID) {
        guard streamingMessageID == assistantID else { return }
        guard let index = messages.firstIndex(where: { $0.id == assistantID }) else {
            resetStreamingState()
            return
        }
        if messages[index].content.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            if !messages[index].reasoning.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                messages[index].content = messages[index].reasoning
                messages[index].reasoning = ""
            } else {
                messages[index].content = L10n.t("error.empty", lang)
            }
        }
        resetStreamingState()
        persist()
    }

    private func fail(assistantID: UUID, message: String) {
        guard streamingMessageID == assistantID else { return }
        guard let index = messages.firstIndex(where: { $0.id == assistantID }) else {
            resetStreamingState()
            return
        }
        let friendly = message.isEmpty ? L10n.t("error.unknown", lang) : message
        if messages[index].content.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            messages[index].content = L10n.t("chat.requestfailed", lang) + "\n" + friendly
        } else {
            messages[index].content += "\n\n[中断] " + friendly
        }
        resetStreamingState()
        persist()
    }

    private func resetStreamingState() {
        streaming = false
        streamingMessageID = nil
        streamingIsImage = false
        currentJobID = nil
        streamTask = nil
    }

    private func stopStreaming() {
        let wasImage = streamingIsImage
        let assistantID = streamingMessageID
        streamTask?.cancel()
        streamTask = nil
        if let jobID = currentJobID, !jobID.isEmpty {
            let server = app.server
            let token = app.token
            Task { await APIClient.shared.cancelJob(server: server, token: token, jobID: jobID) }
        }
        if let assistantID = assistantID,
           let index = messages.firstIndex(where: { $0.id == assistantID }),
           (messages[index].imagePath ?? "").isEmpty {
            let contentEmpty = messages[index].content.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            let reasoningEmpty = messages[index].reasoning.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            if wasImage {
                messages[index].content = lang == .en ? "Image generation stopped" : "已停止生成图片"
            } else if contentEmpty && reasoningEmpty {
                messages[index].content = L10n.t("chat.stopped", lang)
            }
        }
        resetStreamingState()
        persist()
    }

    private func open(_ conversation: Conversation) {
        if streaming { stopStreaming() }
        let fresh = history.conversations.first(where: { $0.id == conversation.id }) ?? conversation
        conversationID = fresh.id
        messages = fresh.messages
        draft = ""
        app.modelsError = nil
    }

    private func newChat() {
        if streaming { stopStreaming() }
        persist()
        conversationID = nil
        messages = []
        draft = ""
        app.modelsError = nil
        inputFocused = false
    }

    private func deleteConversation(_ conversation: Conversation) {
        if conversation.id == conversationID {
            if streaming { stopStreaming() }
            conversationID = nil
            messages = []
        }
        history.delete(conversation.id)
    }

    private func persist() {
        guard let id = conversationID else { return }
        let savable = messages.filter {
            !$0.content.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                || !$0.reasoning.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        }
        history.update(id: id, messages: savable)
    }

    private func title(from text: String) -> String {
        let collapsed = text
            .components(separatedBy: .whitespacesAndNewlines)
            .filter { !$0.isEmpty }
            .joined(separator: " ")
        guard !collapsed.isEmpty else { return L10n.t("chat.new", lang) }
        return collapsed.count > 30 ? String(collapsed.prefix(29)) + "…" : collapsed
    }
}
