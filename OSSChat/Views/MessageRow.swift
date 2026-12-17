import SwiftUI
import UIKit

struct MessageRow: View {
    let message: ChatMessage
    let streaming: Bool
    let fontScale: Double
    let language: InAppLanguage
    let canRegenerate: Bool
    let onRegenerate: () -> Void

    @State private var reasoningExpanded = false
    @State private var copied = false

    init(message: ChatMessage,
         streaming: Bool,
         fontScale: Double,
         language: InAppLanguage,
         canRegenerate: Bool = false,
         onRegenerate: @escaping () -> Void = {}) {
        self.message = message
        self.streaming = streaming
        self.fontScale = fontScale
        self.language = language
        self.canRegenerate = canRegenerate
        self.onRegenerate = onRegenerate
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
                } else if let imagePath = message.imagePath, !imagePath.isEmpty {
                    GeneratedImageView(path: imagePath)
                } else if !message.content.isEmpty {
                    MarkdownText(text: message.content, fontScale: fontScale)
                }

                if let sources = message.sources, !sources.isEmpty {
                    sourcesView(sources)
                }

                if !message.content.isEmpty && !streaming && (message.imagePath ?? "").isEmpty {
                    HStack(spacing: 6) {
                        actionButton(
                            icon: copied ? "checkmark" : "doc.on.doc",
                            label: copied ? L10n.t("common.copied", language) : L10n.t("common.copy", language)
                        ) {
                            UIPasteboard.general.string = message.content
                            copied = true
                            DispatchQueue.main.asyncAfter(deadline: .now() + 1.4) { copied = false }
                        }

                        if canRegenerate {
                            actionButton(
                                icon: "arrow.clockwise",
                                label: L10n.t("chat.regenerate", language),
                                action: onRegenerate
                            )
                        }

                        actionButton(
                            icon: "speaker.wave.2",
                            label: L10n.t("voice.speak", language)
                        ) {
                            SpeechReader.shared.speak(message.content, language: language)
                        }
                    }
                    .padding(.top, 2)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.bottom, 2)
        }
    }

    private func actionButton(icon: String,
                              label: String,
                              action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon)
                .font(.system(size: 14, weight: .regular))
                .foregroundColor(Theme.tertiaryText)
                .frame(width: 32, height: 30)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }

    private func sourcesView(_ sources: [WebSource]) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(L10n.t("chat.sources", language))
                .font(.system(size: CGFloat(11 * fontScale), weight: .semibold))
                .foregroundColor(Theme.secondaryText)
            ForEach(Array(sources.prefix(6))) { source in
                let title = source.title.isEmpty ? source.url : source.title
                let label = HStack(spacing: 5) {
                    Image(systemName: "link")
                        .font(.system(size: 9, weight: .medium))
                    Text(title.isEmpty ? "—" : title)
                        .font(.system(size: CGFloat(11 * fontScale)))
                        .lineLimit(1)
                    Spacer(minLength: 0)
                }
                .foregroundColor(Theme.accent)
                if !source.url.isEmpty, let url = URL(string: source.url) {
                    Link(destination: url) { label }
                } else {
                    label
                }
            }
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 8)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Theme.card.opacity(0.72))
        .overlay(
            RoundedRectangle(cornerRadius: 11, style: .continuous)
                .stroke(Theme.border.opacity(0.85), lineWidth: 0.8)
        )
        .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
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


private struct GeneratedImageView: View {
    let path: String

    var body: some View {
        Group {
            if path.hasPrefix("http://") || path.hasPrefix("https://") {
                AsyncImage(url: URL(string: path)) { phase in
                    if let image = phase.image {
                        image.resizable().scaledToFit()
                    } else if phase.error != nil {
                        imageHint("图片加载失败")
                    } else {
                        ProgressView().padding(24)
                    }
                }
            } else if let image = UIImage(contentsOfFile: filePath) {
                Image(uiImage: image)
                    .resizable()
                    .scaledToFit()
            } else {
                imageHint("图片文件不存在")
            }
        }
        .frame(maxWidth: 330)
        .clipShape(RoundedRectangle(cornerRadius: 13, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 13, style: .continuous)
                .stroke(Theme.border.opacity(0.8), lineWidth: 0.8)
        )
        .padding(.top, 2)
    }

    private var filePath: String {
        if path.hasPrefix("file://"), let url = URL(string: path) { return url.path }
        return path
    }

    private func imageHint(_ text: String) -> some View {
        Text(text)
            .font(.system(size: 12))
            .foregroundColor(Theme.secondaryText)
            .padding(18)
    }
}
