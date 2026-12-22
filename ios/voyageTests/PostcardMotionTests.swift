import CoreMotion
import XCTest
@testable import voyage

/// `shared/fixtures/postcard_motion.json`, which Android's `PostcardMotionTest` and the website read too.
final class PostcardMotionTests: XCTestCase {
    private struct Fixture: Decodable {
        struct Event: Decodable {
            let frame: Int
            let type: String
            let x, y: Double?
            var point: PostcardPoint { PostcardPoint(x: x ?? 0, y: y ?? 0) }
        }
        struct Sample: Decodable {
            let frame: Int
            let pose: PostcardPose
            let light: PostcardLight
        }
        struct Case: Decodable {
            let name: String
            let calm: Bool
            let events: [Event]
            let poses: [Sample]
        }
        struct Turn: Decodable {
            let x, y: Double
            let frames: Int
            let lean: PostcardPoint
        }
        let tuning: PostcardTuning
        let frameRate: Double
        let cases: [Case]
        let phoneTilt: [Turn]
    }

    private func fixture() throws -> Fixture {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "postcard_motion", withExtension: "json"))
        return try JSONDecoder().decode(Fixture.self, from: Data(contentsOf: url))
    }

    func testTuningMatchesTheFixture() throws {
        XCTAssertEqual(PostcardTuning.standard, try fixture().tuning)
    }

    func testMotionAndLightMatchTheFixture() throws {
        let fixture = try fixture()
        for example in fixture.cases {
            var motion = PostcardMotion(calm: example.calm)
            for frame in 0..<(example.poses.last?.frame ?? 0) {
                for event in example.events where event.frame == frame {
                    switch event.type {
                    case "lean": motion.lean(event.point)
                    case "grab": motion.grab(event.point)
                    case "drag": motion.drag(event.point)
                    default: motion.release()
                    }
                }
                motion.advance(1 / fixture.frameRate)
                guard let sample = example.poses.first(where: { $0.frame == frame + 1 }) else { continue }
                let place = "\(example.name), frame \(sample.frame)"
                assertClose(numbers(motion.pose), numbers(sample.pose), place)
                assertClose(numbers(PostcardLight(motion.pose)), numbers(sample.light), "light: " + place)
            }
        }
    }

    func testPhoneTiltMatchesTheFixture() throws {
        let fixture = try fixture()
        for turn in fixture.phoneTilt {
            var tilt = PhoneTilt()
            for _ in 0..<turn.frames { tilt.turn(PostcardPoint(x: turn.x, y: turn.y), for: 1 / fixture.frameRate) }
            assertClose([tilt.lean.x, tilt.lean.y], [turn.lean.x, turn.lean.y], "\(turn)")
        }
    }

    func testTheTopAndRightEdgesTurnAwayTogether() {
        let size = CGSize(width: 100, height: 125)
        let still = corners(PostcardPose(), size)
        assertClose(still, [0, 0, 100, 0, 0, 125, 100, 125], "at rest")
        let pitched = corners(PostcardPose(pitch: 0.2), size)
        XCTAssertLessThan(pitched[2] - pitched[0], pitched[6] - pitched[4])
        let turned = corners(PostcardPose(yaw: 0.2), size)
        XCTAssertLessThan(turned[7] - turned[3], turned[5] - turned[1])
    }

    @MainActor func testTiltFollowsTheScreenInLandscape() {
        let rate = CMRotationRate(x: 1, y: 2, z: 3)
        XCTAssertEqual(PostcardFloat.onScreen(rate, in: .portrait), PostcardPoint(x: 1, y: 2))
        XCTAssertEqual(PostcardFloat.onScreen(rate, in: .portraitUpsideDown), PostcardPoint(x: -1, y: -2))
        XCTAssertEqual(PostcardFloat.onScreen(rate, in: .landscapeRight), PostcardPoint(x: -2, y: 1))
        XCTAssertEqual(PostcardFloat.onScreen(rate, in: .landscapeLeft), PostcardPoint(x: 2, y: -1))
    }

    private func corners(_ pose: PostcardPose, _ size: CGSize) -> [Double] {
        let t = pose.transform(in: size)
        return [(0, 0), (size.width, 0), (0, size.height), (size.width, size.height)].flatMap { x, y -> [Double] in
            let w = x * t.m14 + y * t.m24 + t.m44
            return [Double((x * t.m11 + y * t.m21 + t.m41) / w), Double((x * t.m12 + y * t.m22 + t.m42) / w)]
        }
    }

    private func numbers(_ pose: PostcardPose) -> [Double] {
        [pose.x, pose.y, pose.z, pose.pitch, pose.yaw, pose.roll]
    }

    private func numbers(_ light: PostcardLight) -> [Double] {
        [light.contact, light.cast].flatMap { [$0.x, $0.y, $0.scaleX, $0.scaleY, $0.opacity] }
            + [light.sheen.x, light.sheen.y, light.sheen.opacity, light.shade]
    }

    private func assertClose(_ actual: [Double], _ expected: [Double], _ place: String) {
        for (a, b) in zip(actual, expected) { XCTAssertEqual(a, b, accuracy: 1e-6, place) }
    }
}
