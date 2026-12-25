import XCTest
@testable import voyage

/// Android's `GlobePreviewMotionTest` pins the same behavior.
final class GlobePreviewTests: XCTestCase {
    func testEveryStyleBundlesItsStill() {
        for style in GlobeStyle.allCases {
            XCTAssertNotNil(UIImage(named: style.previewName), "\(style)")
        }
    }

    func testTheSurfaceFollowsTheFinger() {
        let pose = GlobePreviewPose.home.turned(right: 0.5, down: 0.25)
        XCTAssertEqual(pose.longitude, GlobePreviewPose.home.longitude - 0.5, accuracy: 1e-5)
        XCTAssertEqual(pose.latitude, GlobePreviewPose.home.latitude + 0.25, accuracy: 1e-5)
    }

    func testTheGlobeNeverTipsOverAPole() {
        let limit = Float(GlobeCamera.maxCameraLatitude) * .pi / 180
        XCTAssertEqual(GlobePreviewPose.home.turned(right: 0, down: 9).latitude, limit, accuracy: 1e-5)
        XCTAssertEqual(GlobePreviewPose.home.turned(right: 0, down: -9).latitude, -limit, accuracy: 1e-5)
    }

    func testSettlingTakesTheShortestWayHome() {
        let pose = GlobePreviewPose.home.turned(right: -(2 * .pi + 0.5), down: 0.1)
        XCTAssertEqual(pose.nearestHome.latitude, GlobePreviewPose.home.latitude)
        XCTAssertEqual(pose.nearestHome.longitude, pose.longitude - 0.5, accuracy: 1e-4)
    }
}
