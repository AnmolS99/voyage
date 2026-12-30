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
            // A text field in it must not get the keyboard back when a sheet closes.
            .disabled(isFolded)
            .accessibilityHidden(isFolded)
    }

    func riseFromBottomTransition() -> some View {
        modifier(RiseFromBottomTransition())
    }
}

/// Calls back once a frame for as long as there is something left to move.
@MainActor
final class FrameClock: NSObject {
    private var link: CADisplayLink?
    private var last: CFTimeInterval?
    private var onFrame: ((TimeInterval) -> Bool)?

    /// Runs until `onFrame` returns false. Starting again only swaps what is called.
    func run(_ onFrame: @escaping (_ seconds: TimeInterval) -> Bool) {
        self.onFrame = onFrame
        guard link == nil else { return }
        let link = CADisplayLink(target: self, selector: #selector(tick))
        link.add(to: .main, forMode: .common)
        self.link = link
    }

    func stop() {
        link?.invalidate()
        link = nil
        last = nil
        onFrame = nil
    }

    @objc private func tick(_ link: CADisplayLink) {
        let seconds = min(0.1, link.timestamp - (last ?? link.timestamp - link.duration))
        last = link.timestamp
        if onFrame?(seconds) != true { stop() }
    }
}
