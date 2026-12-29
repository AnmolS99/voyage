import SwiftUI

/// Dims and shrinks a button a touch while it is held, so a tap is answered
/// the moment the finger lands. Android's ripple does this job there.
struct PressableButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .opacity(configuration.isPressed ? 0.7 : 1)
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(.easeOut(duration: 0.15), value: configuration.isPressed)
    }
}

extension ButtonStyle where Self == PressableButtonStyle {
    static var pressable: PressableButtonStyle { PressableButtonStyle() }
}

/// Rises in from the bottom edge and sinks back to it; with Reduce Motion on,
/// only fades.
private struct RiseFromBottomTransition: ViewModifier {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func body(content: Content) -> some View {
        content.transition(reduceMotion ? .opacity : .move(edge: .bottom).combined(with: .opacity))
    }
}

extension View {
    /// Folds a row away by animating its height, while its content stays put.
    func folded(_ isFolded: Bool, alignment: Alignment = .top) -> some View {
        fixedSize(horizontal: false, vertical: true)
            // Full width even while empty, so only the height animates.
            .frame(maxWidth: .infinity)
            .frame(height: isFolded ? 0 : nil, alignment: alignment)
            .clipped()
            .opacity(isFolded ? 0 : 1)
            .allowsHitTesting(!isFolded)
            .accessibilityHidden(isFolded)
    }

    func riseFromBottomTransition() -> some View {
        modifier(RiseFromBottomTransition())
    }
}
