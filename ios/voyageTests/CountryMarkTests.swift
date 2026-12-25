import XCTest
@testable import voyage

/// Android `CountryMarkTest` pins the same timings.
final class CountryMarkTests: XCTestCase {

    private func mark(_ paint: CountryStyle.Paint?, from: CountryStyle.Paint = .plain, to: CountryStyle.Paint = .visited,
                      interrupting previous: CountryMark? = nil, at time: Double = 0,
                      extent: Double? = nil) -> CountryMark {
        CountryMark(country: "Norway", extent: extent, paint: paint, fromBorder: from, toBorder: to, interrupting: previous, at: time)
    }

    func testTheFloodSpreadsHoldsAndSettlesIntoTheBorder() throws {
        let mark = mark(.visited)
        XCTAssertEqual(mark.duration, 0.7, accuracy: 1e-9)

        let first = mark.frame(at: 0)
        XCTAssertEqual(first.floods.last?.alpha(at: 0), 0)
        XCTAssertEqual(first.border, .plain)

        let halfway = try XCTUnwrap(mark.frame(at: 0.1).floods.last)
        XCTAssertGreaterThan(halfway.alpha(at: 0), halfway.alpha(at: 1))

        let covered = mark.frame(at: 0.4)
        XCTAssertEqual(try XCTUnwrap(covered.floods.last).alpha(at: 1), 1, accuracy: 1e-9)
        XCTAssertEqual(covered.border, .visited)

        XCTAssertEqual(try XCTUnwrap(mark.frame(at: 0.7).floods.last).opacity, 0, accuracy: 1e-9)
        XCTAssertFalse(mark.isFinished(at: 0.69))
        XCTAssertTrue(mark.isFinished(at: 0.7))
    }

    func testLargeCountriesFloodAtOneSpeed() throws {
        func traveled(_ extent: Double) throws -> Double {
            try XCTUnwrap(mark(.visited, extent: extent).frame(at: 0.2).floods.last).reach * extent
        }
        XCTAssertEqual(try traveled(0.6), try traveled(1.03), accuracy: 1e-9)
        XCTAssertEqual(mark(.visited, extent: 1.03).spreadDuration, 0.653, accuracy: 0.001)
        XCTAssertEqual(mark(.visited, extent: 0.1).spreadDuration, 0.35)
    }

    func testLandBeyondTheMainLandmassLightsUpWithItsEdge() {
        let flood = CountryMark.Flood(paint: .visited, reach: 1.1, opacity: 1)
        XCTAssertEqual(flood.alpha(at: 5), flood.alpha(at: 1))
    }

    func testGradientStopsFollowTheAlpha() {
        for reach in [0, 0.1, 0.6, 1.1, 1.3] {
            let flood = CountryMark.Flood(paint: .visited, reach: reach, opacity: 0.8)
            for (a, b) in zip(flood.stops, flood.stops.dropFirst()) {
                XCTAssertLessThanOrEqual(a.location, b.location)
                XCTAssertEqual((a.alpha + b.alpha) / 2, flood.alpha(at: (a.location + b.location) / 2), accuracy: 1e-9)
            }
        }
    }

    func testRemovingOnlyFades() {
        let removal = mark(nil, from: .visited, to: .plain)
        XCTAssertEqual(removal.duration, 0.15)
        XCTAssertTrue(removal.frame(at: 0).floods.isEmpty)
        XCTAssertEqual(removal.frame(at: 0).border, .visited)
        XCTAssertEqual(removal.frame(at: 0.15).border, .plain)
    }

    func testAnInterruptedMarkCarriesOnFromWhatWasShown() {
        let visit = mark(.visited)
        let shown = visit.frame(at: 0.3)
        let removal = mark(nil, from: .visited, to: .plain, interrupting: visit, at: 0.3)
        XCTAssertEqual(removal.frame(at: 0.3).floods, shown.floods)
        XCTAssertEqual(removal.frame(at: 0.3).border, shown.border)
        XCTAssertTrue(removal.frame(at: 0.45).floods.isEmpty)

        let wish = mark(.wishlist, from: .visited, to: .visitedAndWishlist, interrupting: visit, at: 0.3)
        XCTAssertEqual(wish.frame(at: 0.3).floods.map(\.paint), [.visited, .wishlist])

        XCTAssertNil(mark(nil, interrupting: visit, at: 1).residual)
    }

    func testReduceMotionFadesInPlace() throws {
        let frame = mark(.visited).frame(at: 0.1, calm: true)
        let flood = try XCTUnwrap(frame.floods.last)
        XCTAssertEqual(flood.alpha(at: 0), flood.alpha(at: 1))
        XCTAssertLessThan(flood.opacity, 1)
        XCTAssertEqual(frame.dotScale, 1)
    }

    func testOnlyTheSelectedCountryIsMarked() {
        let state = GlobeState(inMemory: true)
        state.selectCountry("Norway")
        state.addVisit("Sweden")
        XCTAssertNil(state.countryMark)

        state.addVisit("Norway")
        XCTAssertEqual(state.countryMark?.paint, .visited)
        state.addToWishlist("Norway")
        XCTAssertEqual(state.countryMark?.paint, .wishlist)
        XCTAssertEqual(state.countryMark?.toBorder, .visitedAndWishlist)
        state.removeVisit("Norway")
        XCTAssertNil(state.countryMark?.paint)
        XCTAssertEqual(state.countryMark?.toBorder, .wishlist)
    }

    func testEveryShapedCountryHasSomewhereToFloodFrom() throws {
        for country in CountryDataCache.shared.countries where !country.isPointCountry {
            XCTAssertNotNil(CountryMarkShape(country: country), country.name)
        }
        let france = try XCTUnwrap(CountryDataCache.shared.countryNamed("France").flatMap(CountryMarkShape.init))
        XCTAssertLessThan(france.extentDegrees, 15)
    }
}
