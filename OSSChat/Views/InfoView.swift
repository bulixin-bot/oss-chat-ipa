import SwiftUI

struct InfoView: View {
    let type: InfoType
    @EnvironmentObject private var app: AppModel
    @Environment(\.dismiss) private var dismiss

    init(type: InfoType) {
        self.type = type
    }

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text(title)
                    .font(.system(size: 19, weight: .bold))
                    .foregroundColor(Theme.primaryText)
                Spacer()
                Button {
                    dismiss()
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(Theme.secondaryText)
                        .frame(width: 34, height: 34)
                        .background(Theme.card)
                        .clipShape(Circle())
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 16)

            Divider().overlay(Theme.border)

            ScrollView {
                Text(bodyText)
                    .font(.system(size: 14))
                    .foregroundColor(Theme.secondaryText)
                    .lineSpacing(5)
                    .textSelection(.enabled)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 20)
                    .padding(.vertical, 18)
            }
        }
        .background(Theme.background.ignoresSafeArea())
    }

    private var title: String {
        switch type {
        case .agreement: return L10n.t("info.agreement", app.effectiveLanguage)
        case .privacy: return L10n.t("info.privacy", app.effectiveLanguage)
        case .help: return L10n.t("info.help", app.effectiveLanguage)
        }
    }

    private var bodyText: String {
        let suffix = app.effectiveLanguage == .en ? "_en" : ""
        if let url = Bundle.main.url(forResource: type.fileName + suffix, withExtension: "txt"),
           let text = try? String(contentsOf: url, encoding: .utf8) {
            return text
        }
        if let url = Bundle.main.url(forResource: type.fileName, withExtension: "txt"),
           let text = try? String(contentsOf: url, encoding: .utf8) {
            return text
        }
        return L10n.t("legal.loadfail", app.effectiveLanguage)
    }
}
