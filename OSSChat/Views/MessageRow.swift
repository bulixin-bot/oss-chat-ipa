import SwiftUI
import UIKit

struct MessageRow: View {
    let message: ChatMessage
    let streaming: Bool
    let fontScale: Double
    let language: InAppLanguage

    @State private var reasoningExpanded = false
    @State private var copied = false

    init(message: ChatMessage, streaming: Bool, fontScale: Double, language: InAppLanguage) {
        self.message = message
        self.streaming = streaming
        self.fontScale = fontScale
        self.language = language
    }

    var body: some View {
        if message.isUser {
            userRow
        } else {
            assistantRow
        }
    }

    private var userRow: some View {
        HStack(alignment: .top, spacing: 0) {
            Spacer(minLength: 40)
            Text(message.content)
                .font(.system(size: CGFloat(15 * fontScale)))
                .foregroundColor(Theme.primaryText)
                .lineSpacing(4)
                .textSelection(.enabled)
                .multilineTextAlignment(.leading)
                .padding(.horizontal, 14)
                .padding(.vertical, 11)
                .background(Theme.userBubble)
                .overlay(
                    RoundedRectangle(cornerRadius: 15, style: .continuous)
                        .stroke(Theme.border.opacity(0.75), lineWidth: 0.8)
                )
                .clipShape(RoundedRectangle(cornerRadius: 15, style: .continuous))
        }
    }

    private var assistantRow: some View {
        HStack(alignment: .top, spacing: 9) {
            BrandMark(size: 29)
                .padding(.top, 1)

            VStack(alignment: .leading, spacing: 8) {
                if !message.reasoning.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    reasoningView
                }

                if message.content.isEmpty && streaming {
                    TypingIndicator(text: L10n.t("chat.thinking.empty", language))
                        .padding(.top, 3)
                } else if !message.content.isEmpty {
                    MarkdownText(text: message.content, fontScale: fontScale)
                }

                if !message.content.isEmpty {
                    HStack(spacing: 12) {
                        Button {
                            UIPasteboard.general.string = message.content
                            copied = true
                            DispatchQueue.main.asyncAfter(deadline: .now() + 1.4) { copied = false }
                        } label: {
                            HStack(spacing: 4) {
                                Image(systemName: copied ? "checkmark" : "doc.on.doc")
                                    .font(.system(size: 10, weight: .medium))
                                Text(copied ? L10n.t("common.copied", language) : L10n.t("common.copy", language))
                                    .font(.system(size: 10))
                            }
                            .foregroundColor(Theme.tertiaryText)
                        }
                        .buttonStyle(.plain)
                    }
                    .padding(.top, 1)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.bottom, 2)
        }
    }

    private var reasoningView: some View {
        DisclosureGroup(isExpanded: $reasoningExpanded) {
            Text(message.reasoning)
                .font(.system(size: CGFloat(12 * fontScale)))
                .foregroundColor(Theme.secondaryText)
                .lineSpacing(4)
                .textSelection(.enabled)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.top, 6)
                .padding(.bottom, 2)
        } label: {
            HStack(spacing: 5) {
                Image(systemName: "sparkles")
                    .font(.system(size: 10, weight: .medium))
                Text(L10n.t("chat.thinking", language))
                    .font(.system(size: 11, weight: .medium))
                Image(systemName: reasoningExpanded ? "chevron.up" : "chevron.down")
                    .font(.system(size: 8, weight: .semibold))
            }
            .foregroundColor(Theme.secondaryText)
        }
        .tint(Theme.accent)
        .padding(.horizontal, 11)
        .padding(.vertical, 8)
        .background(Theme.card.opacity(0.72))
        .overlay(
            RoundedRectangle(cornerRadius: 11, style: .continuous)
                .stroke(Theme.border.opacity(0.85), lineWidth: 0.8)
        )
        .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
    }
}
