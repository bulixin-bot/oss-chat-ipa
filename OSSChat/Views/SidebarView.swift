import SwiftUI

struct SidebarView: View {
    @EnvironmentObject private var app: AppModel
    @EnvironmentObject private var history: HistoryStore

    @Binding var conversationID: UUID?
    let compact: Bool
    let onSelect: (Conversation) -> Void
    let onNew: () -> Void
    let onClose: () -> Void
    let onSettings: () -> Void
    let onDelete: (Conversation) -> Void

    @State private var search = ""

    private var rows: [Conversation] { history.filtered(search) }
    private var lang: InAppLanguage { app.effectiveLanguage }

    init(conversationID: Binding<UUID?>,
         compact: Bool,
         onSelect: @escaping (Conversation) -> Void,
         onNew: @escaping () -> Void,
         onClose: @escaping () -> Void,
         onSettings: @escaping () -> Void,
         onDelete: @escaping (Conversation) -> Void) {
        self._conversationID = conversationID
        self.compact = compact
        self.onSelect = onSelect
        self.onNew = onNew
        self.onClose = onClose
        self.onSettings = onSettings
        self.onDelete = onDelete
    }

    var body: some View {
        VStack(spacing: 0) {
            header
            newChatButton
            searchField
            conversationList
            Divider().overlay(Theme.border)
            SidebarAccountRow(onSettings: onSettings)
        }
        .background(Theme.sidebar)
    }

    private var header: some View {
        HStack(spacing: 9) {
            BrandMark(size: 30)
            VStack(alignment: .leading, spacing: 1) {
                Text(L10n.t("app.name", lang))
                    .font(.system(size: 15, weight: .bold))
                    .foregroundColor(Theme.primaryText)
                Text(L10n.t("chat.history", lang))
                    .font(.system(size: 10))
                    .foregroundColor(Theme.tertiaryText)
            }
            Spacer()
            if compact {
                Button(action: onClose) {
                    Image(systemName: "sidebar.left")
                        .font(.system(size: 15, weight: .medium))
                        .foregroundColor(Theme.secondaryText)
                        .frame(width: 32, height: 32)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 16)
        .padding(.top, 14)
        .padding(.bottom, 10)
    }

    private var newChatButton: some View {
        Button(action: onNew) {
            HStack(spacing: 8) {
                Image(systemName: "plus")
                    .font(.system(size: 13, weight: .semibold))
                Text(L10n.t("sidebar.newchat", lang))
                    .font(.system(size: 13, weight: .semibold))
                Spacer()
            }
            .foregroundColor(.white)
            .padding(.horizontal, 13)
            .padding(.vertical, 11)
            .background(Theme.accentGradient)
            .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
        }
        .buttonStyle(.plain)
        .padding(.horizontal, 14)
        .padding(.bottom, 10)
    }

    private var searchField: some View {
        HStack(spacing: 7) {
            Image(systemName: "magnifyingglass")
                .font(.system(size: 12))
                .foregroundColor(Theme.tertiaryText)
            TextField(L10n.t("sidebar.search", lang), text: $search)
                .font(.system(size: 12))
                .foregroundColor(Theme.primaryText)
                .textInputAutocapitalization(.never)
                .disableAutocorrection(true)
            if !search.isEmpty {
                Button {
                    search = ""
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(.system(size: 12))
                        .foregroundColor(Theme.tertiaryText)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 8)
        .background(Theme.field)
        .clipShape(RoundedRectangle(cornerRadius: 9, style: .continuous))
        .padding(.horizontal, 14)
        .padding(.bottom, 9)
    }

    private var conversationList: some View {
        ScrollView {
            if rows.isEmpty {
                VStack(spacing: 8) {
                    Spacer(minLength: 42)
                    Image(systemName: "bubble.left.and.bubble.right")
                        .font(.system(size: 24, weight: .light))
                        .foregroundColor(Theme.tertiaryText)
                    Text(search.isEmpty ? L10n.t("sidebar.empty", lang) : L10n.t("sidebar.nomatch", lang))
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(Theme.secondaryText)
                    if search.isEmpty {
                        Text(L10n.t("sidebar.empty.hint", lang))
                            .font(.system(size: 10))
                            .foregroundColor(Theme.tertiaryText)
                    }
                    Spacer()
                }
                .frame(maxWidth: .infinity)
                .padding(.top, 24)
            } else {
                LazyVStack(spacing: 2) {
                    ForEach(rows) { conversation in
                        conversationRow(conversation)
                    }
                }
                .padding(.horizontal, 8)
                .padding(.bottom, 12)
            }
        }
    }

    private func conversationRow(_ conversation: Conversation) -> some View {
        Button {
            onSelect(conversation)
        } label: {
            VStack(alignment: .leading, spacing: 4) {
                Text(conversation.title)
                    .font(.system(size: 13, weight: conversation.id == conversationID ? .semibold : .regular))
                    .foregroundColor(conversation.id == conversationID ? Theme.primaryText : Theme.secondaryText)
                    .lineLimit(1)
                HStack(spacing: 6) {
                    Text(relativeDate(conversation.updatedAt))
                        .font(.system(size: 10))
                        .foregroundColor(Theme.tertiaryText)
                    if !conversation.messages.isEmpty {
                        Text("·")
                            .font(.system(size: 10))
                            .foregroundColor(Theme.tertiaryText)
                        Text(L10n.f("chat.messages", lang, conversation.messages.count))
                            .font(.system(size: 10))
                            .foregroundColor(Theme.tertiaryText)
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 10)
            .padding(.vertical, 9)
            .background(conversation.id == conversationID ? Theme.accent.opacity(0.11) : Color.clear)
            .overlay(
                RoundedRectangle(cornerRadius: 9, style: .continuous)
                    .stroke(conversation.id == conversationID ? Theme.accent.opacity(0.25) : Color.clear, lineWidth: 1)
            )
            .clipShape(RoundedRectangle(cornerRadius: 9, style: .continuous))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .contextMenu {
            Button(role: .destructive) {
                onDelete(conversation)
            } label: {
                Label(L10n.t("common.delete", lang), systemImage: "trash")
            }
        }
    }

    private func relativeDate(_ date: Date) -> String {
        let calendar = Calendar.current
        if calendar.isDateInToday(date) { return L10n.t("chat.today", lang) }
        if calendar.isDateInYesterday(date) { return L10n.t("chat.yesterday", lang) }
        let formatter = DateFormatter()
        let sameYear = calendar.component(.year, from: date) == calendar.component(.year, from: Date())
        formatter.dateFormat = sameYear ? "MM/dd" : "yyyy/MM/dd"
        return formatter.string(from: date)
    }
}
