import SwiftUI
import UIKit

@main
@MainActor
struct OSSChatApp: App {
    @StateObject private var app = AppModel()
    @StateObject private var history = HistoryStore()

    init() {
        UITextView.appearance().backgroundColor = .clear
        UITableView.appearance().backgroundColor = .clear
        UISwitch.appearance().onTintColor = UIColor(hex: Theme.isClaude ? 0xCC785C : 0x4D6BFE)
    }

    var body: some Scene {
        WindowGroup {
            ZStack {
                if app.liquidGlass && !Theme.isClaude {
                    LiquidGlassBackdrop()
                } else {
                    Theme.background.ignoresSafeArea()
                }
                RootView()
                    .environmentObject(app)
                    .environmentObject(history)
                    .preferredColorScheme(app.colorScheme)
                    .environment(\.layoutDirection, app.effectiveLanguage.isRTL ? .rightToLeft : .leftToRight)
                    .tint(Theme.accent)
            }
        }
    }
}

struct RootView: View {
    @EnvironmentObject private var app: AppModel

    var body: some View {
        Group {
            if app.isLoggedIn {
                ChatView()
            } else {
                LoginView()
            }
        }
    }
}
