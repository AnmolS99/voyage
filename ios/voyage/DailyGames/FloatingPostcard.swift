import CoreMotion
import SwiftUI

/// The finished postcard as a stiff card hovering over the page.
struct FloatingPostcard: View {
    let image: UIImage
    let isDarkMode: Bool
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.scenePhase) private var scenePhase
    @State private var float = PostcardFloat()

    var body: some View {
        GeometryReader { proxy in
            FloatingSheet(float: float, image: image, isDarkMode: isDarkMode, size: proxy.size)
                .overlay { PostcardTouch(size: proxy.size, float: float).accessibilityHidden(true) }
        }
        .aspectRatio(1 / PostcardTuning.standard.aspect, contentMode: .fit)
        .onAppear { float.start(calm: reduceMotion) }
        .onDisappear { float.stop() }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { float.start(calm: reduceMotion) } else { float.stop() }
        }
        .onChange(of: reduceMotion) { _, calm in float.start(calm: calm) }
    }
}

private struct FloatingSheet: View {
    let float: PostcardFloat
    let image: UIImage
    let isDarkMode: Bool
    let size: CGSize

    var body: some View {
        let pose = float.pose
        let light = PostcardLight(pose)
        let card = RoundedRectangle(cornerRadius: 12)
        ZStack {
            shadow(light.cast, blur: 26, roll: pose.roll)
            shadow(light.contact, blur: 6, roll: pose.roll)
            Image(uiImage: image).resizable()
                .overlay { AppColors.textPrimaryLight.opacity(light.shade) }
                .overlay { sheen(light.sheen) }
                .clipShape(card)
                .projectionEffect(ProjectionTransform(pose.transform(in: size)))
        }
    }

    private func shadow(_ shadow: PostcardLight.Shadow, blur: CGFloat, roll: Double) -> some View {
        RoundedRectangle(cornerRadius: 12)
            .fill(isDarkMode ? .black : AppColors.textPrimaryLight)
            .blur(radius: blur)
            .opacity(shadow.opacity * (isDarkMode ? 0.5 : 0.2))
            .scaleEffect(x: shadow.scaleX, y: shadow.scaleY)
            .rotationEffect(.radians(roll))
            .offset(x: shadow.x * size.width, y: shadow.y * size.width)
    }

    private func sheen(_ sheen: PostcardLight.Sheen) -> some View {
        EllipticalGradient(colors: [.white, .white.opacity(0)])
            .frame(width: size.width * 1.672, height: size.height * 1.672)
            .offset(x: sheen.x * size.width, y: sheen.y * size.width)
            .opacity(sheen.opacity)
    }
}

extension PostcardPose {
    /// The card's place on screen, seen from three card widths away.
    func transform(in size: CGSize) -> CATransform3D {
        var perspective = CATransform3DIdentity
        perspective.m34 = -1 / (3 * size.width)
        return [
            CATransform3DMakeTranslation(-size.width / 2, -size.height / 2, 0),
            CATransform3DMakeRotation(roll, 0, 0, 1),
            CATransform3DMakeRotation(yaw, 0, 1, 0),
            CATransform3DMakeRotation(pitch, 1, 0, 0),
            CATransform3DMakeTranslation(0, 0, z * size.width),
            perspective,
            CATransform3DMakeTranslation(size.width / 2 + x * size.width, size.height / 2 + y * size.width, 0),
        ].reduce(CATransform3DIdentity, CATransform3DConcat)
    }
}

/// Moves the card every frame while it is on screen, listening to the gyroscope only for as long.
@MainActor @Observable
final class PostcardFloat {
    private(set) var pose = PostcardPose()
    @ObservationIgnored private var motion = PostcardMotion()
    @ObservationIgnored private var calm = false
    @ObservationIgnored private var tilt = PhoneTilt()
    @ObservationIgnored private let sensors = CMMotionManager()
    @ObservationIgnored private var link: CADisplayLink?
    @ObservationIgnored private var last: CFTimeInterval?

    func start(calm: Bool) {
        stop()
        if calm != self.calm {
            self.calm = calm
            motion = PostcardMotion(calm: calm)
        }
        tilt = PhoneTilt()
        if !calm && sensors.isDeviceMotionAvailable {
            sensors.deviceMotionUpdateInterval = 1 / 60
            sensors.startDeviceMotionUpdates()
        }
        let link = CADisplayLink(target: FrameTarget(self), selector: #selector(FrameTarget.tick))
        link.add(to: .main, forMode: .common)
        self.link = link
    }

    func stop() {
        link?.invalidate()
        link = nil
        last = nil
        sensors.stopDeviceMotionUpdates()
    }

    func grab(_ point: PostcardPoint) { motion.grab(point) }
    func drag(_ point: PostcardPoint) { motion.drag(point) }
    func release() { motion.release() }

    fileprivate func advance(to now: CFTimeInterval) {
        let seconds = now - (last ?? now)
        last = now
        if let rate = sensors.deviceMotion?.rotationRate {
            tilt.turn(Self.onScreen(rate, in: Self.orientation), for: seconds)
            motion.lean(tilt.lean)
        }
        motion.advance(seconds)
        pose = motion.pose
    }

    private static var orientation: UIInterfaceOrientation {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        return scenes.first { $0.activationState == .foregroundActive }?.interfaceOrientation ?? .portrait
    }

    /// The sensor's axes are fixed to the device, so they turn with the screen.
    static func onScreen(_ rate: CMRotationRate, in orientation: UIInterfaceOrientation) -> PostcardPoint {
        switch orientation {
        case .portraitUpsideDown: PostcardPoint(x: -rate.x, y: -rate.y)
        case .landscapeRight: PostcardPoint(x: -rate.y, y: rate.x)
        case .landscapeLeft: PostcardPoint(x: rate.y, y: -rate.x)
        default: PostcardPoint(x: rate.x, y: rate.y)
        }
    }

    /// A display link keeps its target alive, so it must not hold the float itself.
    @MainActor private final class FrameTarget: NSObject {
        private weak var float: PostcardFloat?

        init(_ float: PostcardFloat) { self.float = float }

        @objc func tick(_ link: CADisplayLink) {
            guard let float else { return link.invalidate() }
            float.advance(to: link.timestamp)
        }
    }
}

/// A SwiftUI drag loses to the scroll view and the sheet's swipe to close. This press makes both wait.
private struct PostcardTouch: UIViewRepresentable {
    let size: CGSize
    let float: PostcardFloat

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIView(context: Context) -> UIView {
        let view = UIView()
        let press = UILongPressGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.pressed))
        press.minimumPressDuration = 0
        press.delegate = context.coordinator
        view.addGestureRecognizer(press)
        return view
    }

    func updateUIView(_ view: UIView, context: Context) {
        context.coordinator.touch = self
    }

    @MainActor final class Coordinator: NSObject, UIGestureRecognizerDelegate {
        var touch: PostcardTouch

        init(_ touch: PostcardTouch) { self.touch = touch }

        @objc func pressed(_ press: UILongPressGestureRecognizer) {
            guard press.state == .began || press.state == .changed, press.numberOfTouches > 0 else {
                return touch.float.release()
            }
            let location = press.location(ofTouch: 0, in: press.view)
            let point = PostcardPoint(x: (location.x - touch.size.width / 2) / touch.size.width,
                                      y: (location.y - touch.size.height / 2) / touch.size.width)
            if press.state == .began { touch.float.grab(point) } else { touch.float.drag(point) }
        }

        func gestureRecognizer(_ press: UIGestureRecognizer, shouldBeRequiredToFailBy other: UIGestureRecognizer) -> Bool {
            other is UIPanGestureRecognizer
        }
    }
}
