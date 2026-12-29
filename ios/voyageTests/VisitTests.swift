import SwiftUI
import XCTest
@testable import voyage

/// Mirrored by Android's `VisitTest`; merging is iOS only, for iCloud.
final class VisitTests: XCTestCase {
    private func visit(_ id: String, from: String = "2024-05-03", to: String = "2024-05-17",
                       country: String = "Japan", modifiedAt: Int64 = 1) -> Visit {
        Visit(id: id, country: country, from: from, to: to, modifiedAt: modifiedAt)
    }

    private func draft(_ country: String = "Japan", from: String = "2024-05-03") -> VisitDraft {
        VisitDraft(country: country, dates: VisitDates(from: VisitDate(from), today: VisitDate(2026, 12, 29)))
    }

    func testPromptShowsOnlyForVisitedCountriesWithoutVisits() {
        let state = GlobeState(inMemory: true)
        XCTAssertFalse(state.asksForVisit("Japan"))
        state.addVisit("Japan")
        XCTAssertTrue(state.asksForVisit("Japan"))

        let draft = self.draft()
        state.saveVisit(draft)
        XCTAssertFalse(state.asksForVisit("Japan"))

        state.deleteVisit(draft.id)
        XCTAssertTrue(state.asksForVisit("Japan"))
    }

    func testSavingAVisitMarksTheCountryVisited() {
        let state = GlobeState(inMemory: true)
        state.saveVisit(draft())
        XCTAssertTrue(state.isVisited("Japan"))
    }

    func testVisitsSurviveUnmarkingTheCountry() {
        let state = GlobeState(inMemory: true)
        state.saveVisit(draft())
        state.removeVisit("Japan")
        XCTAssertEqual(state.visits(in: "Japan").count, 1)
        state.addVisit("Japan")
        XCTAssertFalse(state.asksForVisit("Japan"))
    }

    func testVisitsAreListedNewestFirstPerCountry() {
        let state = GlobeState(inMemory: true)
        for (country, day) in [("Japan", "2019-01-01"), ("Japan", "2024-05-03"), ("Peru", "2022-01-01")] {
            state.saveVisit(draft(country, from: day))
        }
        XCTAssertEqual(state.visits(in: "Japan").map(\.from), ["2024-05-03", "2019-01-01"])
    }

    func testEditingReplacesTheVisit() throws {
        let state = GlobeState(inMemory: true)
        state.saveVisit(draft())
        var draft = VisitDraft(try XCTUnwrap(state.visits(in: "Japan").first))
        draft.title = "  Cherry blossom \n"
        state.saveVisit(draft)
        XCTAssertEqual(state.visits(in: "Japan").map(\.title), ["Cherry blossom"])
    }

    func testResetClearsVisits() {
        let state = GlobeState(inMemory: true)
        state.saveVisit(draft())
        state.resetAllData()
        XCTAssertTrue(state.visits(in: "Japan").isEmpty)
    }

    func testAVisitMayHaveNoEnd() {
        let state = GlobeState(inMemory: true)
        state.saveVisit(draft(from: "2024"))
        XCTAssertEqual(state.visits(in: "Japan").map(\.to), ["2024"])
    }

    func testDraftKeepsToItsLimits() {
        var draft = self.draft()
        draft.title = String(repeating: "a", count: 200)
        draft.note = String(repeating: "a", count: 2000)
        draft.addPhotos(["1", "2"])
        draft.addPhotos(["3", "4"])
        XCTAssertEqual(draft.title.count, 80)
        XCTAssertEqual(draft.note.count, 1000)
        XCTAssertEqual(draft.photos, ["1", "2", "3"])
        draft.removePhoto("2")
        XCTAssertEqual(draft.photosLeft, 1)
        draft.makeCover("3")
        XCTAssertEqual(draft.photos, ["3", "1"])
    }

    func testTheTappedPhotoGrowsOverTheOthers() {
        let size = CGSize(width: 400, height: 800)
        func photo(_ index: Int, _ progress: CGFloat) -> CGRect {
            VisitCardLayout.photo(index, of: 3, position: 2, in: size, progress: progress)
        }
        XCTAssertEqual(photo(2, 0), VisitCardLayout.slots(3, in: size)[2])
        XCTAssertEqual(photo(2, 1), CGRect(x: 0, y: 0, width: 400, height: 528))
        // Halfway, the cover still fills the top beneath it; open, it is a page to the left.
        XCTAssertEqual(photo(0, 0.5).origin, .zero)
        XCTAssertEqual(photo(0, 1).minX, -806, accuracy: 0.01)
    }

    func testTheCardOnShowFollowsTheScroll() {
        XCTAssertEqual(VisitCardLayout.onShow(scrolled: -30, count: 3, end: 520), 0)
        XCTAssertEqual(VisitCardLayout.onShow(scrolled: 294, count: 3, end: 520), 1)
        XCTAssertEqual(VisitCardLayout.onShow(scrolled: 226, count: 2, end: 226), 1)
        XCTAssertEqual(VisitCardLayout.scale(distance: 0), 1)
        XCTAssertEqual(VisitCardLayout.scale(distance: 2), 0.95)
        XCTAssertEqual(VisitCardLayout.drift(distance: 2), -13)
    }

    func testTheOpenYearIsLevelWithTheButtons() {
        let middle = VisitCardLayout.openYearTop(insetTop: 60) + VisitCardLayout.yearSize * VisitCardLayout.openYearScale / 2
        XCTAssertEqual(middle, VisitCardLayout.buttonsTop(insetTop: 60) + VisitCardLayout.buttonSize / 2, accuracy: 0.01)
    }

    /// UIKit gives the keyboard back to a hidden field when a sheet closes.
    @MainActor
    func testAFoldedAwayFormCannotTakeTheKeyboard() throws {
        func canType(isFolded: Bool) throws -> [Bool] {
            let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
            let window = UIWindow(windowScene: scene)
            window.rootViewController = UIHostingController(rootView: TextField("Name", text: .constant("")).folded(isFolded))
            window.makeKeyAndVisible()
            defer { window.isHidden = true }
            window.layoutIfNeeded()
            RunLoop.main.run(until: Date().addingTimeInterval(0.3))
            func fields(in view: UIView) -> [UITextField] {
                (view as? UITextField).map { [$0] } ?? view.subviews.flatMap(fields)
            }
            return fields(in: window).map { $0.becomeFirstResponder() }
        }
        XCTAssertEqual(try canType(isFolded: false), [true])
        XCTAssertFalse(try canType(isFolded: true).contains(true))
    }

    @MainActor
    func testTheOpenPageCanBeTurnedAround() {
        let size = CGSize(width: 400, height: 800)
        let card = VisitPageMotion.Place(frame: CGRect(x: 20, y: 300, width: 282, height: 376), radius: 34, progress: 0)
        let motion = VisitPageMotion(place: card, photo: 1)
        motion.go(to: VisitPageMotion.open(in: size), isOpening: true)
        for _ in 0..<6 { _ = motion.step(1.0 / 60, reduceMotion: false) }
        XCTAssertTrue((0.05...0.95).contains(motion.place.progress))
        motion.go(to: card, isOpening: false)
        var frames = 0
        while motion.step(1.0 / 60, reduceMotion: false), frames < 300 { frames += 1 }
        XCTAssertLessThan(frames, 120)
        XCTAssertEqual(motion.place, card)
        XCTAssertEqual(motion.photo, 1)
    }

    @MainActor
    func testAPulledPageShrinksUnderTheFinger() {
        let size = CGSize(width: 400, height: 800)
        let pulled = VisitPageMotion.pulled(by: CGSize(width: 0, height: 400), from: 0.5, in: size)
        XCTAssertEqual(pulled.frame.width, 316, accuracy: 0.01)
        XCTAssertEqual(pulled.frame.midX, 200, accuracy: 0.01)
        XCTAssertEqual(pulled.frame.minY, 344, accuracy: 0.01)
        XCTAssertEqual(pulled.progress, 0.75, accuracy: 0.01)
    }

    func testTheQuestionNamesTheCountry() {
        XCTAssertEqual(VisitStrings.prompts(for: "Japan").first, "When were you in Japan?")
        XCTAssertEqual(VisitStrings.withArticle("Netherlands"), "the Netherlands")
        XCTAssertEqual(VisitStrings.withArticle("The Bahamas"), "the Bahamas")
    }

    func testPhotosFillTheCard() {
        for count in 1...VisitDraft.photoLimit {
            let slots = VisitCardLayout.slots(count, in: VisitCardLayout.size)
            let all = slots.reduce(CGRect.null) { $0.union($1) }
            XCTAssertEqual(slots.count, count)
            XCTAssertEqual(all.width, VisitCardLayout.size.width, accuracy: 0.01)
            XCTAssertEqual(all.height, VisitCardLayout.size.height, accuracy: 0.01)
        }
        XCTAssertEqual(VisitCardLayout.slots(0, in: VisitCardLayout.size).count, 1)
    }

    func testMergeKeepsEveryVisitAndTheNewestEdit() {
        let local = ["a": visit("a", to: "2024-05-20", modifiedAt: 5), "b": visit("b")]
        let cloud = ["a": visit("a", modifiedAt: 2), "c": visit("c")]
        let merged = Visit.merge(local, cloud)
        XCTAssertEqual(Set(merged.keys), ["a", "b", "c"])
        XCTAssertEqual(merged["a"]?.to, "2024-05-20")
    }

    func testDeletionBeatsAnOlderCopy() {
        let old = visit("a", modifiedAt: 10)
        let merged = Visit.merge(["a": old], ["a": old.deleted(at: 3)])
        XCTAssertEqual(merged["a"]?.isDeleted, true)
    }

    func testRenamedCountriesAndEncoding() throws {
        let visits = Visit.migrateRenamedCountries(in: ["a": visit("a", country: "Turkey")])
        XCTAssertEqual(visits["a"]?.country, "Türkiye")
        XCTAssertEqual(Visit.decode(try XCTUnwrap(Visit.encode(visits))), visits)
    }

    func testDaysSurviveTheDatePicker() {
        for zone in ["Pacific/Kiritimati", "America/Sao_Paulo", "Pacific/Pago_Pago"].compactMap({ TimeZone(identifier: $0) }) {
            // 2018-11-04 had no midnight in São Paulo.
            let noon = DailyDate.noon(of: "2018-11-04", in: zone)
            XCTAssertEqual(noon.map { DailyDate.string(from: $0, in: zone) }, "2018-11-04")
        }
    }

    func testPhotosAreShrunkStoredAndCleanedUp() throws {
        let directory = FileManager.default.temporaryDirectory.appending(path: UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: directory) }
        let photos = VisitPhotos(directory: directory)
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        let big = UIGraphicsImageRenderer(size: CGSize(width: 3200, height: 1000), format: format).jpegData(withCompressionQuality: 0.5) {
            $0.fill(CGRect(x: 0, y: 0, width: 3200, height: 1000))
        }
        let kept = try XCTUnwrap(photos.add(big))
        let unused = try XCTUnwrap(photos.add(big))
        let stored = try XCTUnwrap(UIImage(contentsOfFile: directory.appending(path: kept).path))
        XCTAssertEqual(stored.size.width, 1600)

        photos.deleteAll(except: [kept])
        XCTAssertTrue(photos.exists(kept))
        XCTAssertFalse(photos.exists(unused))
        XCTAssertNil(photos.add(Data("not an image".utf8)))
    }
}
