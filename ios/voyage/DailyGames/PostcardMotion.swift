import Foundation

// Ported from web/src/scripts/daily/postcard-motion.ts; shared/fixtures/postcard_motion.json pins every port.
/// Lengths are in card widths, angles in radians, time in seconds. x points right, y down, z at the viewer.
struct PostcardTuning: Equatable, Codable {
    var aspect = 1.25
    var leanAngle = 0.14
    var tiltFrequency = 10.0
    var tiltDamping = 0.7
    var pressForce = 3.0
    var hoverAngle = 0.018
    var hoverHeight = 0.012

    static let standard = PostcardTuning()

    /// Reduced motion: the card stays still.
    static let calm: PostcardTuning = {
        var tuning = PostcardTuning()
        tuning.leanAngle = 0
        tuning.pressForce = 0
        tuning.hoverAngle = 0
        tuning.hoverHeight = 0
        return tuning
    }()
}

struct PostcardPose: Equatable, Codable {
    var z = 0.0, pitch = 0.0, yaw = 0.0

    mutating func add(_ change: PostcardPose, over seconds: Double) {
        z += change.z * seconds
        pitch += change.pitch * seconds
        yaw += change.yaw * seconds
    }
}

struct PostcardPoint: Equatable, Codable {
    var x = 0.0, y = 0.0
}

private func clamp(_ value: Double, _ limit: Double) -> Double { max(-limit, min(limit, value)) }

private func spring(_ offset: Double, _ velocity: Double, frequency: Double, damping: Double) -> Double {
    frequency * frequency * offset - 2 * damping * frequency * velocity
}

/// A stiff card on springs. Touch and phone tilt only add forces, so either can take over mid-swing.
struct PostcardMotion {
    private static let maxStep = 1.0 / 240
    private static let maxFrame = 1.0 / 15

    private(set) var pose = PostcardPose()
    private var velocity = PostcardPose()
    private var leaning = PostcardPoint()
    private var pressed: PostcardPoint?
    private var time = 0.0
    private let tuning: PostcardTuning

    init(calm: Bool = false) {
        tuning = calm ? .calm : .standard
    }

    /// Turns the face toward a direction, from -1 to 1 on each axis.
    mutating func lean(_ point: PostcardPoint) {
        leaning = PostcardPoint(x: clamp(point.x, 1), y: clamp(point.y, 1))
    }

    /// Dips the card at a point measured from its centre.
    mutating func press(_ point: PostcardPoint) {
        pressed = point
    }

    mutating func release() {
        pressed = nil
    }

    mutating func advance(_ seconds: Double) {
        let frame = min(seconds, Self.maxFrame)
        guard frame > 0 else { return }
        let steps = (frame / Self.maxStep).rounded(.up)
        for _ in 0..<Int(steps) { step(frame / steps) }
    }

    private mutating func step(_ dt: Double) {
        time += dt

        let drift = tuning.hoverAngle
        let yaw = leaning.x * tuning.leanAngle + drift * sin(time * 0.9)
        let pitch = -leaning.y * tuning.leanAngle + drift * sin(time * 1.3 + 1)
        let height = tuning.hoverHeight * sin(time * 1.1)
        let press = pressed == nil ? 0 : tuning.pressForce
        let arm = pressed ?? PostcardPoint()

        let change = PostcardPose(
            z: spring(height - pose.z, velocity.z, frequency: tuning.tiltFrequency, damping: 0.7) - press,
            pitch: tilt(to: pitch, from: pose.pitch, velocity.pitch) - (press * arm.y * 12) / (tuning.aspect * tuning.aspect),
            yaw: tilt(to: yaw, from: pose.yaw, velocity.yaw) + press * arm.x * 12
        )
        velocity.add(change, over: dt)
        pose.add(velocity, over: dt)
    }

    private func tilt(to target: Double, from angle: Double, _ speed: Double) -> Double {
        spring(target - angle, speed, frequency: tuning.tiltFrequency, damping: tuning.tiltDamping)
    }
}

/// Matte paper lit from the upper right, with its shadows on the page below. Opacities are of the shadow at rest.
struct PostcardLight: Equatable, Codable {
    struct Shadow: Equatable, Codable {
        let x, y, scaleX, scaleY, opacity: Double
    }

    struct Sheen: Equatable, Codable {
        let x, y, opacity: Double
    }

    let contact: Shadow
    let cast: Shadow
    let sheen: Sheen
    let shade: Double

    init(_ pose: PostcardPose) {
        let height = max(0, pose.z)
        let facing = pose.yaw * 0.6 + pose.pitch * 0.8
        func shadow(offset: Double, spread: Double, opacity: Double) -> Shadow {
            Shadow(x: -offset * 0.6, y: offset,
                   scaleX: cos(pose.yaw) * spread, scaleY: cos(pose.pitch) * spread, opacity: opacity)
        }
        contact = shadow(offset: 0.012 + height * 0.2, spread: 1, opacity: max(0, 1 - height * 8))
        cast = shadow(offset: 0.045 + height * 0.7, spread: 1 + height * 0.3, opacity: 1)
        sheen = Sheen(x: 0.264 + pose.yaw * 2.64, y: -0.33 - pose.pitch * 3.3, opacity: max(0, 0.1 + facing * 0.5))
        shade = max(0, -facing * 0.3)
    }
}

/// Keeps the card still while the phone turns around it. The turn fades, so any way of holding the phone becomes level.
struct PhoneTilt {
    private static let range = 0.3
    private static let memory = 2.5
    private var angle = PostcardPoint()

    var lean: PostcardPoint { PostcardPoint(x: -angle.y / Self.range, y: -angle.x / Self.range) }

    /// Turn rates in radians per second: x about the screen's width, y about its height, pointing up.
    mutating func turn(_ rate: PostcardPoint, for seconds: Double) {
        let fade = exp(-seconds / Self.memory)
        angle.x = clamp((angle.x + rate.x * seconds) * fade, Self.range)
        angle.y = clamp((angle.y + rate.y * seconds) * fade, Self.range)
    }
}
