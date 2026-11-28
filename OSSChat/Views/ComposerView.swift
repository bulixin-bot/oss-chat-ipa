import SwiftUI

struct ComposerView: View {
    @EnvironmentObject private var app: AppModel
    @Binding var text: String
    let isStreaming: Bool
    let onSend: () -> Void
    let onStop: () -> Void
    let onPickModel: () -> Void
    let onCall: () -> Void

    init(text: Binding<String>,
         isStreaming: Bool,
         onSend: @escaping () -> Void,
         onStop: @escaping () -> Void,
         onPickModel: @escaping () -> Void,
         onCall: @escaping () -> Void = {}) {
        self._text = text
        self.isStreaming = isStreaming
        self.onSend = onSend
        self.onStop = onStop
        self.onPickModel = onPickModel
        self.onCall = onCall
    }

    private var lang: InAppLanguage { app.effectiveLanguage }

    private var editorHeight: CGFloat {
        let lines = CGFloat(max(1, text.components(separatedBy: "\n").count))
        return min(128, max(46, 30 + lines * 20))
    }

    private var canSend: Bool {
        !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    private var buttonFill: AnyShapeStyle {
        if isStreaming { return AnyShapeStyle(Theme.card) }
        if canSend { return AnyShapeStyle(Theme.accentGradient) }
        return AnyShapeStyle(Theme.field)
    }

    var body: some View {
        VStack(spacing: 8) {
            HStack(spacing: 7) {
                toggleChip(
                    title: L10n.t("chat.deepthink", lang),
                    icon: "sparkles",
                    active: app.deepThink
                ) {
                    app.deepThink.toggle()
                }
                toggleChip(
                    title: L10n.t("chat.websearch", lang),
                    icon: "globe",
                    active: app.webSearch
                ) {
                    app.webSearch.toggle()
                }
                Spacer(minLength: 3)
                Button(action: onCall) {
                    Image(systemName: "phone.fill")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundColor(isStreaming ? Theme.tertiaryText : Theme.accent)
                        .frame(width: 30, height: 30)
                        .background(Theme.field)
                        .clipShape(Circle())
                        .overlay(Circle().stroke(Theme.border, lineWidth: 0.8))
                }
                .buttonStyle(.plain)
                .disabled(isStreaming)
                .accessibilityLabel("语音通话")

                Button(action: onPickModel) {
                    HStack(spacing: 5) {
                        Image(systemName: "cpu")
                            .font(.system(size: 10, weight: .medium))
                            .foregroundColor(Theme.secondaryText)
                        Text(app.selectedModelName)
                            .font(.system(size: 11, weight: .medium))
                            .foregroundColor(Theme.secondaryText)
                            .lineLimit(1)
                        Image(systemName: "chevron.down")
                            .font(.system(size: 8, weight: .semibold))
                            .foregroundColor(Theme.tertiaryText)
                    }
                    .padding(.horizontal, 9)
                    .padding(.vertical, 6)
                    .background(Theme.field)
                    .clipShape(Capsule())
                    .overlay(Capsule().stroke(Theme.border, lineWidth: 0.8))
                }
                .buttonStyle(.plain)
                .frame(maxWidth: 190)
            }

            HStack(alignment: .bottom, spacing: 8) {
                ZStack(alignment: .topLeading) {
                    if text.isEmpty {
                        Text(L10n.t("chat.input.placeholder", lang))
                            .font(.system(size: 14))
                            .foregroundColor(Theme.tertiaryText)
                            .padding(.horizontal, 9)
                            .padding(.vertical, 11)
                            .allowsHitTesting(false)
                    }
                    editor
                        .font(.system(size: 14))
                        .foregroundColor(Theme.primaryText)
                        .frame(height: editorHeight)
                        .padding(.horizontal, 4)
                        .background(Color.clear)
                        .disableAutocorrection(false)
                }
                .frame(maxWidth: .infinity)

                Button {
                    if isStreaming { onStop() } else { onSend() }
                } label: {
                    ZStack {
                        Circle()
                            .fill(buttonFill)
                            .frame(width: 36, height: 36)
                        Image(systemName: isStreaming ? "stop.fill" : "arrow.up")
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(isStreaming ? Theme.primaryText : (canSend ? .white : Theme.tertiaryText))
                    }
                    .overlay(
                        Circle().stroke(isStreaming || canSend ? Color.clear : Theme.border, lineWidth: 1)
                    )
                }
                .buttonStyle(.plain)
                .disabled(!canSend && !isStreaming)
                .padding(.bottom, 2)
            }
        }
        .padding(.horizontal, 10)
        .padding(.top, 9)
        .padding(.bottom, 8)
        .appCard(cornerRadius: 17)
        .padding(.horizontal, 12)
        .padding(.bottom, 8)
    }

    @ViewBuilder
    private var editor: some View {
        if #available(iOS 16.0, *) {
            TextEditor(text: $text)
                .scrollContentBackground(.hidden)
        } else {
            TextEditor(text: $text)
                .onAppear {
                    UITextView.appearance().backgroundColor = .clear
                }
        }
    }

    private func toggleChip(title: String, icon: String, active: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 4) {
                Image(systemName: icon)
                    .font(.system(size: 10, weight: .medium))
                Text(title)
                    .font(.system(size: 10, weight: .medium))
                    .lineLimit(1)
            }
            .foregroundColor(active ? Theme.accent : Theme.tertiaryText)
            .padding(.horizontal, 8)
            .padding(.vertical, 6)
            .background(active ? Theme.accent.opacity(0.12) : Theme.field)
            .clipShape(Capsule())
            .overlay(Capsule().stroke(active ? Theme.accent.opacity(0.35) : Theme.border, lineWidth: 0.8))
        }
        .buttonStyle(.plain)
    }
}
