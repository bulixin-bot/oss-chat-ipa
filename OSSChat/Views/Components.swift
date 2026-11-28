import SwiftUI
import UIKit

extension View {
    func dismissKeyboard() {
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
    }

    @ViewBuilder
    func scrollDismissesKeyboardIfAvailable() -> some View {
        if #available(iOS 16.0, *) {
            self.scrollDismissesKeyboard(.interactively)
        } else {
            self
        }
    }
}

struct MarkdownSegment: Identifiable {
    let id = UUID()
    let text: String
    let isCode: Bool
    let language: String?
}

struct MarkdownText: View {
    let text: String
    let fontScale: Double

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            ForEach(segments) { segment in
                if segment.isCode {
                    CodeBlockView(code: segment.text, language: segment.language, fontScale: fontScale)
                } else if !segment.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    Text(attributed(segment.text))
                        .font(.system(size: CGFloat(15 * fontScale)))
                        .foregroundColor(Theme.primaryText)
                        .lineSpacing(5)
                        .textSelection(.enabled)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private var segments: [MarkdownSegment] {
        var result: [MarkdownSegment] = []
        var normal = ""
        var code = ""
        var inCode = false
        var language: String?

        for line in text.components(separatedBy: "\n") {
            let trimmed = line.trimmingCharacters(in: .whitespaces)
            if trimmed.hasPrefix("```") {
                if inCode {
                    let body = code.trimmingCharacters(in: .newlines)
                    if !body.isEmpty {
                        result.append(MarkdownSegment(text: body, isCode: true, language: language))
                    }
                    code = ""
                    language = nil
                    inCode = false
                } else {
                    if !normal.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                        result.append(MarkdownSegment(text: normal, isCode: false, language: nil))
                    }
                    normal = ""
                    let lang = trimmed.replacingOccurrences(of: "```", with: "")
                        .trimmingCharacters(in: .whitespacesAndNewlines)
                    language = lang.isEmpty ? nil : lang
                    inCode = true
                }
            } else {
                if inCode { code += line + "\n" } else { normal += line + "\n" }
            }
        }

        if inCode {
            result.append(MarkdownSegment(text: code.trimmingCharacters(in: .newlines), isCode: true, language: language))
        } else if !normal.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            result.append(MarkdownSegment(text: normal, isCode: false, language: nil))
        }
        if result.isEmpty {
            result.append(MarkdownSegment(text: text, isCode: false, language: nil))
        }
        return result
    }

    private func attributed(_ value: String) -> AttributedString {
        let options = AttributedString.MarkdownParsingOptions(interpretedSyntax: .inlineOnlyPreservingWhitespace)
        return (try? AttributedString(markdown: value, options: options)) ?? AttributedString(value)
    }
}

struct CodeBlockView: View {
    let code: String
    let language: String?
    let fontScale: Double
    @State private var copied = false

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text((language ?? "code").uppercased())
                    .font(.system(size: 10, weight: .semibold, design: .monospaced))
                    .foregroundColor(Theme.tertiaryText)
                Spacer()
                Button {
                    UIPasteboard.general.string = code
                    copied = true
                    DispatchQueue.main.asyncAfter(deadline: .now() + 1.4) { copied = false }
                } label: {
                    Image(systemName: copied ? "checkmark" : "doc.on.doc")
                        .font(.system(size: 11, weight: .medium))
                        .foregroundColor(Theme.secondaryText)
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 8)

            Divider().overlay(Theme.border)

            ScrollView(.horizontal, showsIndicators: false) {
                Text(code)
                    .font(.system(size: CGFloat(13 * fontScale), design: .monospaced))
                    .foregroundColor(Theme.primaryText)
                    .padding(12)
                    .textSelection(.enabled)
                    .fixedSize(horizontal: true, vertical: false)
            }
        }
        .background(Theme.codeBackground)
        .overlay(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .stroke(Theme.border, lineWidth: 1)
        )
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
    }
}

struct TypingIndicator: View {
    let text: String
    @State private var animating = false

    init(text: String) {
        self.text = text
    }

    var body: some View {
        HStack(spacing: 8) {
            HStack(spacing: 5) {
                ForEach(0..<3) { index in
                    Circle()
                        .fill(Theme.accent)
                        .frame(width: 6, height: 6)
                        .opacity(animating ? 0.25 : 1)
                        .animation(
                            .easeInOut(duration: 0.55)
                                .repeatForever(autoreverses: true)
                                .delay(Double(index) * 0.16),
                            value: animating
                        )
                }
            }
            Text(text)
                .font(.system(size: 12))
                .foregroundColor(Theme.tertiaryText)
        }
        .onAppear { animating = true }
    }
}

struct ErrorBanner: View {
    let message: String
    var retry: (() -> Void)? = nil

    var body: some View {
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: "exclamationmark.triangle.fill")
                .font(.system(size: 13, weight: .semibold))
                .foregroundColor(Theme.danger)
                .padding(.top, 2)
            Text(message)
                .font(.system(size: 13))
                .foregroundColor(Theme.primaryText.opacity(0.9))
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 4)
            if let retry {
                Button(action: retry) {
                    Text("↻")
                        .font(.system(size: 15, weight: .medium))
                        .foregroundColor(Theme.accent)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(12)
        .background(Theme.danger.opacity(0.09))
        .overlay(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .stroke(Theme.danger.opacity(0.25), lineWidth: 1)
        )
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
    }
}

struct LanguageMenu: View {
    @EnvironmentObject private var app: AppModel
    var compact = false
    @State private var showReplyLanguage = false

    init(compact: Bool = false) {
        self.compact = compact
    }

    var body: some View {
        Menu {
            ForEach(InAppLanguage.allCases) { language in
                Button {
                    app.language = language
                } label: {
                    HStack {
                        Text(displayName(language))
                        if app.language == language {
                            Image(systemName: "checkmark")
                        }
                    }
                }
            }
            Divider()
            Button {
                showReplyLanguage = true
            } label: {
                Label("\(L10n.t("settings.replyLanguage", app.effectiveLanguage)) · \(app.replyLanguageName)",
                      systemImage: "character.bubble")
            }
        } label: {
            HStack(spacing: 5) {
                Image(systemName: "globe")
                    .font(.system(size: 14, weight: .medium))
                if !compact {
                    Text(app.language.shortLabel)
                        .font(.system(size: 13, weight: .medium))
                }
            }
            .foregroundColor(Theme.secondaryText)
            .padding(.horizontal, compact ? 8 : 10)
            .padding(.vertical, 8)
            .background(Theme.card.opacity(0.7))
            .clipShape(Capsule())
            .overlay(Capsule().stroke(Theme.border, lineWidth: 1))
        }
        .sheet(isPresented: $showReplyLanguage) {
            ReplyLanguagePickerView().environmentObject(app)
        }
    }

    private func displayName(_ language: InAppLanguage) -> String {
        switch language {
        case .system: return L10n.t("settings.language.system", app.effectiveLanguage)
        case .zhHans: return "简体中文"
        case .en: return "English"
        }
    }
}

struct EmptyChatView: View {
    @EnvironmentObject private var app: AppModel
    let onSuggestion: (String) -> Void

    init(onSuggestion: @escaping (String) -> Void) {
        self.onSuggestion = onSuggestion
    }

    private var suggestions: [(icon: String, text: String)] {
        [
            ("chevron.left.forwardslash.chevron.right", L10n.t("chat.suggestion.1", app.effectiveLanguage)),
            ("lightbulb", L10n.t("chat.suggestion.2", app.effectiveLanguage)),
            ("calendar", L10n.t("chat.suggestion.3", app.effectiveLanguage))
        ]
    }

    var body: some View {
        VStack(spacing: 24) {
            BrandMark(size: 76)
                .padding(.top, 22)

            VStack(spacing: 8) {
                Text(L10n.t("app.name", app.effectiveLanguage))
                    .font(.system(size: 25, weight: .bold))
                    .foregroundColor(Theme.primaryText)
                Text(L10n.t("chat.empty.title", app.effectiveLanguage))
                    .font(.system(size: 18, weight: .semibold))
                    .foregroundColor(Theme.primaryText)
                Text(L10n.t("chat.empty.subtitle", app.effectiveLanguage))
                    .font(.system(size: 13))
                    .foregroundColor(Theme.secondaryText)
                    .multilineTextAlignment(.center)
            }

            VStack(spacing: 10) {
                ForEach(Array(suggestions.enumerated()), id: \.offset) { _, item in
                    Button {
                        onSuggestion(item.text)
                    } label: {
                        HStack(spacing: 12) {
                            Image(systemName: item.icon)
                                .font(.system(size: 14, weight: .medium))
                                .foregroundColor(Theme.accent)
                                .frame(width: 24)
                            Text(item.text)
                                .font(.system(size: 14))
                                .foregroundColor(Theme.primaryText)
                                .lineLimit(1)
                            Spacer(minLength: 4)
                            Image(systemName: "arrow.up.right")
                                .font(.system(size: 11))
                                .foregroundColor(Theme.tertiaryText)
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 13)
                        .background(Theme.card)
                        .overlay(
                            RoundedRectangle(cornerRadius: 13, style: .continuous)
                                .stroke(Theme.border, lineWidth: 1)
                        )
                        .clipShape(RoundedRectangle(cornerRadius: 13, style: .continuous))
                    }
                    .buttonStyle(.plain)
                }
            }
            .frame(maxWidth: 440)
        }
        .frame(maxWidth: .infinity)
        .padding(.horizontal, 20)
        .padding(.bottom, 24)
    }
}

struct InputShell<Content: View>: View {
    let content: Content

    init(@ViewBuilder content: () -> Content) {
        self.content = content()
    }

    var body: some View {
        content
            .font(.system(size: 15))
            .foregroundColor(Theme.primaryText)
            .padding(.horizontal, 14)
            .frame(minHeight: 50)
            .background(Theme.field)
            .overlay(
                RoundedRectangle(cornerRadius: 13, style: .continuous)
                    .stroke(Theme.border, lineWidth: 1)
            )
            .clipShape(RoundedRectangle(cornerRadius: 13, style: .continuous))
    }
}

struct FieldLabel: View {
    let text: String

    var body: some View {
        Text(text)
            .font(.system(size: 12, weight: .medium))
            .foregroundColor(Theme.secondaryText)
            .frame(maxWidth: .infinity, alignment: .leading)
    }
}

struct SidebarAccountRow: View {
    @EnvironmentObject private var app: AppModel
    let onSettings: () -> Void

    init(onSettings: @escaping () -> Void) {
        self.onSettings = onSettings
    }

    var body: some View {
        HStack(spacing: 10) {
            ZStack {
                Circle()
                    .fill(Theme.accentGradient)
                    .frame(width: 32, height: 32)
                Text(initial)
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(.white)
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(app.email.isEmpty ? L10n.t("sidebar.account", app.effectiveLanguage) : app.email)
                    .font(.system(size: 12, weight: .medium))
                    .foregroundColor(Theme.primaryText)
                    .lineLimit(1)
                Text(L10n.t("sidebar.online", app.effectiveLanguage))
                    .font(.system(size: 10))
                    .foregroundColor(Theme.success)
            }
            Spacer(minLength: 4)
            Button(action: onSettings) {
                Image(systemName: "gearshape")
                    .font(.system(size: 15, weight: .medium))
                    .foregroundColor(Theme.secondaryText)
                    .frame(width: 32, height: 32)
            }
            .buttonStyle(.plain)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
    }

    private var initial: String {
        let value = app.email.trimmingCharacters(in: .whitespacesAndNewlines)
        return value.isEmpty ? "O" : String(value.prefix(1)).uppercased()
    }
}
