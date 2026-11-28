import SwiftUI

/// Animated, low-contrast colour field used behind translucent glass surfaces.
struct LiquidGlassBackdrop: View {
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 30.0, paused: false)) { timeline in
            Canvas { context, size in
                let t = timeline.date.timeIntervalSinceReferenceDate
                let rect = CGRect(origin: .zero, size: size)
                let dark = scheme == .dark

                context.fill(
                    Path { path in path.addRect(rect) },
                    with: .linearGradient(
                        Gradient(colors: dark
                            ? [Color(hex: 0x07080C), Color(hex: 0x0C1220), Color(hex: 0x080B12)]
                            : [Color(hex: 0xF8F9FD), Color(hex: 0xEEF2FF), Color(hex: 0xFAF6FF)]),
                        startPoint: .zero,
                        endPoint: CGPoint(x: size.width, y: size.height)
                    )
                )

                context.drawLayer { layer in
                    layer.addFilter(.blur(radius: min(size.width, size.height) * 0.18))
                    let colors: [Color] = dark
                        ? [Color(hex: 0x4D6BFE).opacity(0.44),
                           Color(hex: 0x8B5CF6).opacity(0.34),
                           Color(hex: 0x22D3EE).opacity(0.24),
                           Color(hex: 0xF472B6).opacity(0.20)]
                        : [Color(hex: 0x4D6BFE).opacity(0.26),
                           Color(hex: 0x8B5CF6).opacity(0.22),
                           Color(hex: 0x22D3EE).opacity(0.18),
                           Color(hex: 0xF472B6).opacity(0.16)]
                    let base = min(size.width, size.height)
                    for index in 0..<4 {
                        let phase = Double(index) * 1.7
                        let cx = size.width * (0.16 + 0.24 * Double(index))
                            + sin(t * (0.054 + Double(index) * 0.012) + phase) * size.width * 0.16
                        let cy = size.height * (0.22 + 0.17 * Double(index))
                            + cos(t * (0.041 + Double(index) * 0.010) + phase * 1.3) * size.height * 0.14
                        let radius = base * (0.34 + 0.09 * Double(index % 2))
                        layer.fill(
                            Path(ellipseIn: CGRect(x: cx - radius, y: cy - radius,
                                                   width: radius * 2, height: radius * 2)),
                            with: .radialGradient(
                                Gradient(colors: [colors[index], colors[index].opacity(0)]),
                                center: CGPoint(x: cx, y: cy),
                                startRadius: 0,
                                endRadius: radius
                            )
                        )
                    }
                }

                context.fill(
                    Path { path in path.addRect(rect) },
                    with: .linearGradient(
                        Gradient(colors: [Color.white.opacity(dark ? 0.055 : 0.14), .clear]),
                        startPoint: .zero,
                        endPoint: CGPoint(x: size.width * 0.62, y: size.height * 0.50)
                    )
                )
            }
        }
        .ignoresSafeArea()
        .allowsHitTesting(false)
    }
}

/// Screen background that switches between the classic colour and the animated glass field.
struct GlassScreenBackground: View {
    var body: some View {
        if Theme.glassEnabled {
            LiquidGlassBackdrop()
        } else {
            Theme.background.ignoresSafeArea()
        }
    }
}

private struct AppCardModifier: ViewModifier {
    let cornerRadius: CGFloat
    @Environment(\.colorScheme) private var scheme

    func body(content: Content) -> some View {
        let shape = RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
        if Theme.glassEnabled {
            content
                .background(.ultraThinMaterial, in: shape)
                .overlay(
                    shape.fill(
                        LinearGradient(
                            colors: [Color.white.opacity(scheme == .dark ? 0.065 : 0.18),
                                     Color.clear,
                                     Color.white.opacity(0.018)],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                    )
                )
                .overlay(
                    shape.stroke(
                        LinearGradient(
                            colors: [Color.white.opacity(scheme == .dark ? 0.36 : 0.58),
                                     Color.white.opacity(0.08)],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        ),
                        lineWidth: 1
                    )
                )
                .clipShape(shape)
                .shadow(color: Color.black.opacity(scheme == .dark ? 0.26 : 0.12),
                        radius: 18, x: 0, y: 8)
        } else {
            content
                .background(Theme.card)
                .overlay(shape.stroke(Theme.border, lineWidth: 1))
                .clipShape(shape)
        }
    }
}

extension View {
    func appCard(cornerRadius: CGFloat = 14) -> some View {
        modifier(AppCardModifier(cornerRadius: cornerRadius))
    }
}
