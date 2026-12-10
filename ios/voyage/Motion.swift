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
    func riseFromBottomTransition() -> some View {
        modifier(RiseFromBottomTransition())
    }
}
