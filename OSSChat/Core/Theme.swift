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
    static var glassEnabled: Bool {
        UserDefaults.standard.object(forKey: "app.liquidGlass") as? Bool ?? true
    }

    private static func glassWhite(light: Double, dark: Double) -> Color {
        Color(uiColor: UIColor { traits in
            UIColor.white.withAlphaComponent(traits.userInterfaceStyle == .dark ? dark : light)
        })
    }

    static var background: Color {
        glassEnabled ? glassWhite(light: 0.04, dark: 0.08) : Color(light: 0xF6F6F8, dark: 0x0D0E11)
    }
    static var backgroundElevated: Color {
        glassEnabled ? glassWhite(light: 0.60, dark: 0.13) : Color(light: 0xFFFFFF, dark: 0x141519)
    }
    static var sidebar: Color {
        glassEnabled ? glassWhite(light: 0.34, dark: 0.05) : Color(light: 0xEFEFF2, dark: 0x111216)
    }
    static var card: Color {
        glassEnabled ? glassWhite(light: 0.56, dark: 0.10) : Color(light: 0xFFFFFF, dark: 0x17181D)
    }
    static var field: Color {
        glassEnabled ? glassWhite(light: 0.62, dark: 0.12) : Color(light: 0xFFFFFF, dark: 0x1B1D23)
    }
    static var userBubble: Color {
        glassEnabled ? Color(hex: 0x4D6BFE).opacity(0.18) : Color(light: 0xE6EAF7, dark: 0x262A38)
    }
    static var codeBackground: Color {
        glassEnabled ? glassWhite(light: 0.48, dark: 0.16) : Color(light: 0xF1F2F5, dark: 0x0A0B0E)
    }
    static var divider: Color {
        glassEnabled ? glassWhite(light: 0.12, dark: 0.16) : Color(light: 0xD9DBE1, dark: 0x292B32)
    }
    static var border: Color {
        glassEnabled ? glassWhite(light: 0.16, dark: 0.24) : Color(light: 0xDADCE2, dark: 0x2A2D35)
    }
    static let primaryText = Color(light: 0x15171C, dark: 0xF2F3F5)
    static let secondaryText = Color(light: 0x646973, dark: 0x9CA1AA)
    static let tertiaryText = Color(light: 0x8B909A, dark: 0x717783)
    static let accent = Color(hex: 0x4D6BFE)
    static let accentPurple = Color(hex: 0x8B5CF6)
    static let danger = Color(hex: 0xFF5D5D)
    static let success = Color(hex: 0x45C483)
    static let accentGradient = LinearGradient(
        colors: [Color(hex: 0x4D6BFE), Color(hex: 0x8B5CF6)],
        startPoint: .topLeading,
        endPoint: .bottomTrailing
    )
}

struct BrandMark: View {
    var size: CGFloat = 32

    var body: some View {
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
            .clipShape(RoundedRectangle(cornerRadius: 15, style: .continuous))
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
