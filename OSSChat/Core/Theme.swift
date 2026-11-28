import SwiftUI
import UIKit

extension Color {
    init(hex: UInt32, alpha: Double = 1) {
        let red = Double((hex >> 16) & 0xFF) / 255.0
        let green = Double((hex >> 8) & 0xFF) / 255.0
        let blue = Double(hex & 0xFF) / 255.0
        self.init(.sRGB, red: red, green: green, blue: blue, opacity: alpha)
    }

    init(light: UInt32, dark: UInt32) {
        self.init(uiColor: UIColor { traits in
            traits.userInterfaceStyle == .dark ? UIColor(hex: dark) : UIColor(hex: light)
        })
    }
}

extension UIColor {
    convenience init(hex: UInt32, alpha: CGFloat = 1) {
        self.init(
            red: CGFloat((hex >> 16) & 0xFF) / 255.0,
            green: CGFloat((hex >> 8) & 0xFF) / 255.0,
            blue: CGFloat(hex & 0xFF) / 255.0,
            alpha: alpha
        )
    }
}

enum Theme {
    /// Two complete interface skins. DeepSeek is the original dark/blue look;
    /// Claude is the warm cream/coral editorial look.
    static var style: UIThemeStyle {
        UIThemeStyle(rawValue: UserDefaults.standard.string(forKey: "oss.uiTheme") ?? "claude") ?? .claude
    }

    static var isClaude: Bool { style == .claude }

    static var glassEnabled: Bool {
        UserDefaults.standard.object(forKey: "app.liquidGlass") as? Bool ?? true
    }

    private static func palette(_ claudeLight: UInt32, _ claudeDark: UInt32,
                                _ deepseekLight: UInt32, _ deepseekDark: UInt32) -> Color {
        Color(uiColor: UIColor { traits in
            let dark = traits.userInterfaceStyle == .dark
            let hex: UInt32
            if isClaude {
                hex = dark ? claudeDark : claudeLight
            } else {
                hex = dark ? deepseekDark : deepseekLight
            }
            return UIColor(hex: hex)
        })
    }

    private static func glassWhite(light: Double, dark: Double) -> Color {
        Color(uiColor: UIColor { traits in
            UIColor.white.withAlphaComponent(traits.userInterfaceStyle == .dark ? dark : light)
        })
    }

    static var background: Color {
        if glassEnabled && !isClaude { return glassWhite(light: 0.04, dark: 0.08) }
        return palette(0xFAF9F5, 0x181715, 0xF6F6F8, 0x0D0E11)
    }
    static var backgroundElevated: Color {
        if glassEnabled && !isClaude { return glassWhite(light: 0.60, dark: 0.13) }
        return palette(0xFFFFFF, 0x252320, 0xFFFFFF, 0x141519)
    }
    static var sidebar: Color {
        if glassEnabled && !isClaude { return glassWhite(light: 0.34, dark: 0.05) }
        return palette(0xF5F0E8, 0x1C1B19, 0xEFEFF2, 0x111216)
    }
    static var card: Color {
        if glassEnabled && !isClaude { return glassWhite(light: 0.56, dark: 0.10) }
        return palette(0xEFE9DE, 0x252320, 0xFFFFFF, 0x17181D)
    }
    static var field: Color {
        if glassEnabled && !isClaude { return glassWhite(light: 0.62, dark: 0.12) }
        return palette(0xF5F0E8, 0x2A2825, 0xFFFFFF, 0x1B1D23)
    }
    static var userBubble: Color {
        if glassEnabled && !isClaude { return Color(hex: 0x4D6BFE).opacity(0.18) }
        return palette(0xEFE9DE, 0x3A2E28, 0xE6EAF7, 0x262A38)
    }
    static var codeBackground: Color {
        if glassEnabled && !isClaude { return glassWhite(light: 0.48, dark: 0.16) }
        return palette(0xF5F0E8, 0x141312, 0xF1F2F5, 0x0A0B0E)
    }
    static var divider: Color {
        if glassEnabled && !isClaude { return glassWhite(light: 0.12, dark: 0.16) }
        return palette(0xE6DFD8, 0x3A3733, 0xD9DBE1, 0x292B32)
    }
    static var border: Color {
        if glassEnabled && !isClaude { return glassWhite(light: 0.16, dark: 0.24) }
        return palette(0xE6DFD8, 0x3A3733, 0xDADCE2, 0x2A2D35)
    }
    static var primaryText: Color { palette(0x141413, 0xFAF9F5, 0x15171C, 0xF2F3F5) }
    static var secondaryText: Color { palette(0x6C6A64, 0xA09D96, 0x646973, 0x9CA1AA) }
    static var tertiaryText: Color { palette(0x8E8B82, 0x8E8B82, 0x8B909A, 0x717783) }
    static var accent: Color { isClaude ? Color(hex: 0xCC785C) : Color(hex: 0x4D6BFE) }
    static var accentPurple: Color { isClaude ? Color(hex: 0xA9583E) : Color(hex: 0x8B5CF6) }
    static var danger: Color { Color(hex: 0xFF5D5D) }
    static var success: Color { Color(hex: 0x45C483) }
    static var accentGradient: LinearGradient {
        LinearGradient(
            colors: isClaude
                ? [Color(hex: 0xCC785C), Color(hex: 0xA9583E)]
                : [Color(hex: 0x4D6BFE), Color(hex: 0x8B5CF6)],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )
    }

    static var glassBaseColors: [Color] {
        isClaude
            ? [Color(hex: 0xFAF9F5), Color(hex: 0xF5F0E8), Color(hex: 0xFBF7F0)]
            : [Color(hex: 0xF8F9FD), Color(hex: 0xEEF2FF), Color(hex: 0xFAF6FF)]
    }
    static var glassDarkBaseColors: [Color] {
        isClaude
            ? [Color(hex: 0x181715), Color(hex: 0x252320), Color(hex: 0x141312)]
            : [Color(hex: 0x07080C), Color(hex: 0x0C1220), Color(hex: 0x080B12)]
    }
    static var glassBlobColors: [Color] {
        isClaude
            ? [Color(hex: 0xCC785C), Color(hex: 0xE8A55A), Color(hex: 0x5DB8A6), Color(hex: 0xC64545)]
            : [Color(hex: 0x4D6BFE), Color(hex: 0x8B5CF6), Color(hex: 0x22D3EE), Color(hex: 0xF472B6)]
    }
}

/// Claude's eight-ray spark (filled center + thin rays), drawn with SwiftUI paths.
struct ClaudeSparkShape: Shape {
    func path(in rect: CGRect) -> Path {
        let center = CGPoint(x: rect.midX, y: rect.midY)
        let outer = min(rect.width, rect.height) / 2
        var path = Path()
        for i in 0..<8 {
            let angle = -Double.pi / 2 + Double(i) * Double.pi / 4
            let inner = outer * 0.16
            let point = CGPoint(x: center.x + CGFloat(cos(angle)) * inner,
                                y: center.y + CGFloat(sin(angle)) * inner)
            let end = CGPoint(x: center.x + CGFloat(cos(angle)) * outer,
                              y: center.y + CGFloat(sin(angle)) * outer)
            path.move(to: point)
            path.addLine(to: end)
        }
        return path
    }
}

struct BrandMark: View {
    var size: CGFloat = 32

    var body: some View {
        if Theme.isClaude {
            ZStack {
                ClaudeSparkShape()
                    .stroke(Theme.accent, lineWidth: max(2, size * 0.09))
                Circle()
                    .fill(Theme.accent)
                    .frame(width: size * 0.14, height: size * 0.14)
            }
            .frame(width: size * 0.92, height: size * 0.92)
        } else {
            ZStack {
                RoundedRectangle(cornerRadius: size * 0.27, style: .continuous)
                    .fill(Theme.accentGradient)
                Circle()
                    .stroke(Color.white.opacity(0.92), lineWidth: max(1.5, size * 0.075))
                    .frame(width: size * 0.61, height: size * 0.61)
                StarShape()
                    .fill(Color.white)
                    .frame(width: size * 0.34, height: size * 0.34)
            }
            .frame(width: size, height: size)
            .shadow(color: Theme.accent.opacity(0.22), radius: size * 0.18, y: size * 0.12)
        }
    }
}

struct StarShape: Shape {
    func path(in rect: CGRect) -> Path {
        let center = CGPoint(x: rect.midX, y: rect.midY)
        let outer = min(rect.width, rect.height) / 2
        let inner = outer * 0.28
        var path = Path()
        for i in 0..<8 {
            let angle = -Double.pi / 2 + Double(i) * Double.pi / 4
            let radius = i % 2 == 0 ? outer : inner
            let point = CGPoint(x: center.x + CGFloat(cos(angle)) * radius,
                                y: center.y + CGFloat(sin(angle)) * radius)
            if i == 0 { path.move(to: point) } else { path.addLine(to: point) }
        }
        path.closeSubpath()
        return path
    }
}

struct PrimaryButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 16, weight: .semibold))
            .foregroundColor(.white)
            .frame(maxWidth: .infinity)
            .padding(.vertical, 14)
            .background(Theme.accentGradient)
            .clipShape(RoundedRectangle(cornerRadius: Theme.isClaude ? 11 : 15, style: .continuous))
            .opacity(configuration.isPressed ? 0.82 : 1)
            .scaleEffect(configuration.isPressed ? 0.995 : 1)
    }
}

struct SoftIconButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 16, weight: .medium))
            .foregroundColor(Theme.secondaryText)
            .frame(width: 36, height: 36)
            .background(configuration.isPressed ? Theme.card : Color.clear)
            .clipShape(Circle())
    }
}
