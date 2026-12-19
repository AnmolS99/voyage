import XCTest
import SceneKit
import SwiftUI
import simd
@testable import voyage

final class voyageTests: XCTestCase {

    // ThemeMode mirrors Android's ThemeMode: same cases, same rule
    func testThemeModeResolvesAgainstSystemAndSun() {
        for isNight in [true, false] {
            XCTAssertTrue(ThemeMode.system.isDark(systemIsDark: true, isNight: isNight))
            XCTAssertFalse(ThemeMode.system.isDark(systemIsDark: false, isNight: isNight))
        }
        XCTAssertFalse(ThemeMode.light.isDark(systemIsDark: true, isNight: true))
        XCTAssertTrue(ThemeMode.dark.isDark(systemIsDark: false, isNight: false))
        XCTAssertTrue(ThemeMode.daylight.isDark(systemIsDark: false, isNight: true))
        XCTAssertFalse(ThemeMode.daylight.isDark(systemIsDark: true, isNight: false))
        XCTAssertEqual(ThemeMode.allCases.map(\.rawValue), ["daylight", "system", "light", "dark"])
        XCTAssertEqual(ThemeMode.appIcons, [.system, .light, .dark])
    }

    // Every bundled Journey painting names the place it shows, as on Android
    // (`JourneyArtTest`), so the pin over the art is never missing or empty
    func testJourneyArtNamesItsPlace() throws {
        let folder = try XCTUnwrap(Bundle(for: GlobeState.self).url(forResource: "journey", withExtension: nil))
        let files = try FileManager.default.contentsOfDirectory(atPath: folder.path)
        let painted = Set(files.filter { $0.hasSuffix("_day.webp") }.map { String($0.prefix(2)) })
        XCTAssertFalse(painted.isEmpty)
        for code in painted {
            XCTAssertTrue(files.contains("\(code)_night.webp"), "\(code) has no night painting")
            XCTAssertNotNil(JourneyArt.image(for: code, isDarkMode: true), "\(code)'s night painting doesn't load")
            let place = JourneyArt.place(for: code)
            XCTAssertFalse(place?.isEmpty ?? true, "\(code) names no place in journey/places.json")
        }
    }

    // The Journey header's title rule, with the same cases as Android's
    // `JourneyTitleTest`: every letter 20 pt wide at full size
    func testJourneyTitleFitsLongNamesOnTwoLines() {
        let width: (String) -> CGFloat = { CGFloat($0.count) * 20 }
        XCTAssertEqual(JourneyTitle.fit("Chad", in: 222, widthAtFullSize: width),
                       .init(size: 40, lines: ["Chad"]))
        XCTAssertEqual(JourneyTitle.fit("United Kingdom", in: 222, widthAtFullSize: width),
                       .init(size: 31.5, lines: ["United Kingdom"]))
        XCTAssertEqual(JourneyTitle.fit("United States of America", in: 222, widthAtFullSize: width),
                       .init(size: 30, lines: ["United States", "of America"]))
        XCTAssertEqual(JourneyTitle.fit("Democratic Republic of the Congo", in: 222, widthAtFullSize: width),
                       .init(size: 23, lines: ["Democratic Republic", "of the Congo"]))
        XCTAssertEqual(JourneyTitle.fit("Kyrgyzstanabcdefghij", in: 222, widthAtFullSize: width),
                       .init(size: 22, lines: ["Kyrgyzstanabcdefghij"]))
    }

    // Test that globe.scn contains all countries from source data (map and globe consistency)
    func testGlobeAndMapCountryConsistency() {
        // Get expected countries from source data (used by map)
        // All countries (both polygon and point) are now in world.geojson
        let expectedCountries = Set(GeoJSONParser.loadCountries().map { $0.name })

        // Load globe.scn and extract country names
        guard let url = Bundle.main.url(forResource: "globe", withExtension: "scn"),
              let scene = try? SCNScene(url: url, options: nil),
              let globeNode = scene.rootNode.childNode(withName: "globe", recursively: true) else {
            XCTFail("Could not load globe.scn")
            return
        }

        var globeCountries = Set<String>()
        globeNode.enumerateChildNodes { node, _ in
            if let name = node.name,
               !name.isEmpty,
               !name.hasSuffix("_outline"),
               !name.hasPrefix("outline_sector_"),
               name != "ocean" {
                globeCountries.insert(name)
            }
        }

        // Check for countries missing from globe
        let missingFromGlobe = expectedCountries.subtracting(globeCountries)
        XCTAssertTrue(missingFromGlobe.isEmpty,
            "Countries in map but missing from globe: \(missingFromGlobe.sorted()). Regenerate globe.scn.")

        // Check for extra countries in globe
        let extraInGlobe = globeCountries.subtracting(expectedCountries)
        XCTAssertTrue(extraInGlobe.isEmpty,
            "Countries in globe but missing from map data: \(extraInGlobe.sorted())")
    }

    // Test point-in-polygon algorithm
    func testPointInPolygon() {
        // Simple square polygon: corners at (0,0), (10,0), (10,10), (0,10)
        let square = Ring(geoJSON: [
            [0, 0],
            [10, 0],
            [10, 10],
            [0, 10],
            [0, 0]  // Closing point
        ])

        // Point inside
        XCTAssertTrue(isPointInPolygon(lon: 5, lat: 5, polygon: square), "Point (5,5) should be inside square")

        // Point outside
        XCTAssertFalse(isPointInPolygon(lon: 15, lat: 5, polygon: square), "Point (15,5) should be outside square")
        XCTAssertFalse(isPointInPolygon(lon: -5, lat: 5, polygon: square), "Point (-5,5) should be outside square")

        // Point on edge (may vary by implementation)
        // Points exactly on edges can be tricky with ray casting
    }

    // Test with a real country polygon (simplified USA bounding box)
    func testUSABoundingBox() {
        // Rough bounding box for continental USA
        let usaBounds = Ring(geoJSON: [
            [-125, 24],  // SW corner
            [-66, 24],   // SE corner
            [-66, 49],   // NE corner
            [-125, 49],  // NW corner
            [-125, 24]   // Close
        ])

        // Point in middle of USA (roughly Kansas)
        XCTAssertTrue(isPointInPolygon(lon: -98, lat: 38, polygon: usaBounds), "Kansas should be in USA bounds")

        // Point in Europe
        XCTAssertFalse(isPointInPolygon(lon: 2, lat: 48, polygon: usaBounds), "Paris should not be in USA bounds")

        // Point in Pacific Ocean
        XCTAssertFalse(isPointInPolygon(lon: -150, lat: 30, polygon: usaBounds), "Pacific Ocean should not be in USA bounds")
    }

    // Test coordinate conversion (3D to lat/lon)
    func testCoordinateConversion() {
        // Test equator, prime meridian (0, 0)
        let (lat1, lon1) = sphereToLatLon(x: 1, y: 0, z: 0)
        XCTAssertEqual(lat1, 0, accuracy: 0.1, "Lat should be 0 at equator")
        XCTAssertEqual(lon1, 0, accuracy: 0.1, "Lon should be 0 at prime meridian")

        // Test north pole (0, 90)
        let (lat2, lon2) = sphereToLatLon(x: 0, y: 1, z: 0)
        XCTAssertEqual(lat2, 90, accuracy: 0.1, "Lat should be 90 at north pole")

        // Test south pole (0, -90)
        let (lat3, lon3) = sphereToLatLon(x: 0, y: -1, z: 0)
        XCTAssertEqual(lat3, -90, accuracy: 0.1, "Lat should be -90 at south pole")

        // Test point at lon=90 (east)
        let (lat4, lon4) = sphereToLatLon(x: 0, y: 0, z: 1)
        XCTAssertEqual(lat4, 0, accuracy: 0.1, "Lat should be 0")
        XCTAssertEqual(lon4, 90, accuracy: 0.1, "Lon should be 90 at z=1")
    }

    // Test GeoJSON loading
    func testGeoJSONLoading() {
        let countries = GeoJSONParser.loadCountries()
        XCTAssertGreaterThan(countries.count, 0, "Should load at least some countries")

        // Check that countries have valid data
        for country in countries.prefix(10) {
            XCTAssertFalse(country.name.isEmpty, "Country should have a name")
            if country.isPointCountry {
                XCTAssertNotNil(country.pointCoordinate, "Point country should have coordinates")
            } else {
                XCTAssertGreaterThan(country.polygons.count, 0, "Polygon country should have at least one polygon")
            }
        }
    }

    // Dataset uses current official country names; saved user data with the
    // old names is migrated on load by GlobeState
    func testRenamedCountriesUseOfficialNamesAndMigrate() {
        let names = Set(GeoJSONParser.loadCountries().map { $0.name })

        for (old, current) in GlobeState.renamedCountries {
            XCTAssertTrue(names.contains(current), "Dataset should use \(current)")
            XCTAssertFalse(names.contains(old), "Dataset should no longer contain \(old)")
        }

        XCTAssertEqual(
            GlobeState.migrateRenamedCountries(in: ["Turkey", "Cape Verde", "France"]),
            ["Türkiye", "Cabo Verde", "France"]
        )
        XCTAssertEqual(
            GlobeState.migrateRenamedCountries(inKeysOf: [
                "Turkey": ["Istanbul"],
                "Türkiye": ["Ankara"],
                "France": ["Paris"]
            ]),
            ["Türkiye": ["Istanbul", "Ankara"], "France": ["Paris"]]
        )
    }

    // Checking a city or attraction marks its country visited; unchecking it,
    // or removing the visit, leaves the other alone (Android VoyageStateTest)
    func testCheckingAHighlightMarksTheCountryVisited() {
        let state = GlobeState(inMemory: true)
        state.addToWishlist("Peru")

        state.toggleCheckedCity("Oslo", for: "Norway")
        XCTAssertTrue(state.isVisited("Norway"))
        state.toggleCheckedCity("Oslo", for: "Norway")
        XCTAssertTrue(state.isVisited("Norway"), "Unchecking should not remove the visit")

        state.toggleCheckedAttraction("Machu Picchu", for: "Peru")
        XCTAssertTrue(state.isVisited("Peru"))
        XCTAssertTrue(state.isInWishlist("Peru"), "The wishlist is left as the Visited button leaves it")

        state.removeVisit("Peru")
        XCTAssertFalse(state.isVisited("Peru"))
        XCTAssertEqual(state.checkedAttractionsForCountry("Peru"), ["Machu Picchu"])
    }

    // Test finding country at known coordinates
    func testFindCountryAtCoordinates() {
        let countries = GeoJSONParser.loadCountries()

        // Test a few known locations
        let testCases: [(lat: Double, lon: Double, expectedCountry: String?)] = [
            (lat: 48.8566, lon: 2.3522, expectedCountry: "France"),      // Paris
            (lat: 51.5074, lon: -0.1278, expectedCountry: "United Kingdom"), // London (might be "England" depending on data)
            (lat: 35.6762, lon: 139.6503, expectedCountry: "Japan"),     // Tokyo
            (lat: 0, lon: 0, expectedCountry: nil),                       // Gulf of Guinea (ocean)
        ]

        for testCase in testCases {
            let found = findCountryAt(lat: testCase.lat, lon: testCase.lon, countries: countries)
            if let expected = testCase.expectedCountry {
                XCTAssertEqual(found, expected, "At (\(testCase.lat), \(testCase.lon)) expected \(expected) but got \(found ?? "nil")")
            } else {
                // Ocean - might or might not find a country depending on data precision
                print("At (\(testCase.lat), \(testCase.lon)) found: \(found ?? "nil")")
            }
        }
    }

    // MARK: - Tap ray → surface intersection (globe click accuracy)

    // latLonToSphere → sphereToLatLon must round-trip across the globe
    func testSphereToLatLonRoundTrip() {
        for lat in stride(from: -80.0, through: 80.0, by: 20.0) {
            for lon in stride(from: -170.0, through: 170.0, by: 30.0) {
                let v = PolygonTriangulator.latLonToSphere(lat: lat, lon: lon, radius: 1.0)
                let (outLat, outLon) = PolygonTriangulator.sphereToLatLon(
                    simd_double3(Double(v.x), Double(v.y), Double(v.z)))
                XCTAssertEqual(outLat, lat, accuracy: 0.001, "lat round trip at (\(lat), \(lon))")
                XCTAssertEqual(outLon, lon, accuracy: 0.001, "lon round trip at (\(lat), \(lon))")
            }
        }
    }

    // A ray aimed at a known surface point must recover exactly that point,
    // no matter how oblique the ray is (screen-edge taps at close zoom)
    func testTapRayRecoversExactSurfacePoint() {
        // Camera at the closest allowed zoom on the +X axis, which in the
        // latLonToSphere convention looks straight at lat/lon (0°, 0°)
        let cameraDistance = Double(GlobeCamera.minCameraDistance)
        let origin = simd_double3(cameraDistance, 0, 0)

        // Sample of surface targets from dead center out to very oblique
        let targets: [(lat: Double, lon: Double)] = [
            (0, 0),           // screen center
            (0.5, 0.5),       // near center
            (2.5, 4.0),       // Paris → Luxembourg scale offset
            (8, 10),          // strongly oblique
            (18, 12),         // near the visible limb at this zoom (~21.5° of ~24.6°)
        ]

        for target in targets {
            let surface = unitVector(lat: target.lat, lon: target.lon)
            guard let hit = PolygonTriangulator.raySphereSurfaceDirection(
                origin: origin, direction: surface - origin) else {
                XCTFail("Ray at (\(target.lat), \(target.lon)) should hit the sphere")
                continue
            }
            let (lat, lon) = PolygonTriangulator.sphereToLatLon(hit)
            XCTAssertEqual(lat, target.lat, accuracy: 1e-6, "lat at (\(target.lat), \(target.lon))")
            XCTAssertEqual(lon, target.lon, accuracy: 1e-6, "lon at (\(target.lat), \(target.lon))")
        }
    }

    // Near-misses clamp to the limb so taps just off the globe still resolve;
    // wide misses and rays pointing away return nil
    func testRaySphereLimbClampAndMisses() {
        let origin = simd_double3(0, 0, 4)

        // Passes 1.02 from center: within limb slack → clamped to closest approach
        let nearMiss = PolygonTriangulator.raySphereSurfaceDirection(
            origin: origin, direction: simd_double3(1.02, 0, -4))
        XCTAssertNotNil(nearMiss, "Near-miss within limb slack should clamp to the limb")
        if let nearMiss = nearMiss {
            XCTAssertEqual(simd_length(nearMiss), 1.0, accuracy: 1e-9, "Clamped point should be on the unit sphere")
        }

        // Passes 1.2 from center: outside slack → miss
        XCTAssertNil(PolygonTriangulator.raySphereSurfaceDirection(
            origin: origin, direction: simd_double3(1.2, 0, -4)),
            "Wide miss should not resolve to a surface point")

        // Sphere behind the ray → miss
        XCTAssertNil(PolygonTriangulator.raySphereSurfaceDirection(
            origin: origin, direction: simd_double3(0, 0, 1)),
            "Ray pointing away from the globe should not hit")
    }

    /// The zoom range, which is a two-platform constant: Android's
    /// `GlobeCameraTest` asserts the same 1.1…6.0 and that a pinch bottoms out
    /// there.
    ///
    /// The clamping itself lives in `handlePinch` and `handleDoubleTapDrag` —
    /// the only two ways to zoom — where a `UIPinchGestureRecognizer` cannot be
    /// driven from a unit test. Both read these constants and hold no literals
    /// of their own, so pinning the constants pins the behavior; Android's
    /// instrumented `zoomStaysWithinTheDistanceClamps` covers the gesture end.
    // Re-selecting Home deselects and asks the globe back to its launch pose,
    // where the idle spin resumes once it lands (GlobeView.Coordinator).
    func testReturningHomeDeselectsAndRequestsTheLaunchPose() {
        let state = GlobeState(inMemory: true)
        state.selectCountry("Norway", center: (lat: 61, lon: 8))
        let before = state.homeRequest

        state.returnHome()

        XCTAssertNil(state.selectedCountry)
        XCTAssertNil(state.targetCountryCenter)
        XCTAssertFalse(state.isAutoRotating, "the spin waits for the flight to land")
        XCTAssertEqual(state.homeRequest, before + 1)
        state.returnHome()
        XCTAssertEqual(state.homeRequest, before + 2, "each return is a new request")

        XCTAssertEqual(GlobeScene.homeLongitude, 15, accuracy: 1e-4,
                       "The globe opens facing Europe/Africa, ~15°E")
        XCTAssertEqual(GlobeCamera.returnHomeDuration, 1.2, accuracy: 0,
                       "Android's GlobeFlight.RETURN_HOME_SECONDS is the same")
    }

    @MainActor
    func testGlobeLightingMatchesSharedShader() throws {
        let state = GlobeState(inMemory: true)
        let scene = GlobeScene.createScene(globeState: state, coordinator: GlobeView.Coordinator(globeState: state))
        let camera = try XCTUnwrap(scene.rootNode.childNode(withName: "camera", recursively: false))
        let sun = try XCTUnwrap(camera.childNode(withName: "light", recursively: false))
        XCTAssertEqual(sun.light?.type, .directional)
        XCTAssertEqual(sun.light?.intensity, 800)
        XCTAssertLessThan(simd_distance(-sun.simdWorldFront, simd_normalize(SIMD3<Float>(1, 1, 2))), 0.0001)
        let ambient = try XCTUnwrap(scene.rootNode.childNode(withName: "ambientLight", recursively: false)?.light)
        XCTAssertEqual(ambient.type, .ambient)
        XCTAssertEqual(ambient.intensity, 600)
        var white: CGFloat = 0
        XCTAssertTrue((ambient.color as? UIColor)?.getWhite(&white, alpha: nil) == true)
        XCTAssertEqual(white, 0.4, accuracy: 0.001)
    }

    func testZoomRangeMatchesAndroid() {
        XCTAssertEqual(GlobeCamera.maxCameraDistance, 6.0, accuracy: 0,
                       "Zoom-out limit changed; Android clamps to the same value")
        XCTAssertEqual(GlobeCamera.minCameraDistance, 1.1, accuracy: 0,
                       "Zoom-in floor changed; Android clamps to the same value")

        // Far enough out that the whole globe is still comfortably in frame: its
        // silhouette spans about 40% of a 45-degree viewport at the limit.
        let globeDegrees = 2 * asin(1.0 / Double(GlobeCamera.maxCameraDistance)) * 180 / .pi
        XCTAssertGreaterThan(globeDegrees / 45.0, 0.35,
                             "At the zoom-out limit the globe should still fill much of the screen")
    }

    private func unitVector(lat: Double, lon: Double) -> simd_double3 {
        let latRad = lat * .pi / 180
        let lonRad = -lon * .pi / 180
        return simd_double3(cos(latRad) * cos(lonRad), sin(latRad), cos(latRad) * sin(lonRad))
    }

    // Helper functions for tests

    func isPointInPolygon(lon: Double, lat: Double, polygon: Ring) -> Bool {
        var inside = false
        var j = polygon.count - 1

        for i in 0..<polygon.count {
            let xi = polygon[i].lon, yi = polygon[i].lat
            let xj = polygon[j].lon, yj = polygon[j].lat

            if ((yi > lat) != (yj > lat)) &&
                (lon < (xj - xi) * (lat - yi) / (yj - yi) + xi) {
                inside = !inside
            }
            j = i
        }

        return inside
    }

    func sphereToLatLon(x: Float, y: Float, z: Float) -> (lat: Double, lon: Double) {
        let lat = Double(asin(y)) * 180.0 / .pi
        let lon = Double(atan2(z, x)) * 180.0 / .pi
        return (lat, lon)
    }

    func findCountryAt(lat: Double, lon: Double, countries: [GeoJSONCountry]) -> String? {
        for country in countries {
            for polygon in country.polygons {
                if isPointInPolygon(lon: lon, lat: lat, polygon: polygon) {
                    return country.name
                }
            }
        }
        return nil
    }
}

/// How far each layer of the globe sits above the textured ocean — see `GlobeLayer`.
/// Mirrors Android's `GlobeLayersTest`.
final class GlobeLayersTests: XCTestCase {

    /// Deepest dip of an ocean facet below radius 1: the centre of a quad spanning one
    /// segment in longitude and latitude.
    private var oceanFloor: Float {
        let halfStep = Float.pi / Float(GlobeLayer.oceanSegmentCount)
        return cos(halfStep) * cos(halfStep)
    }

    /// Screen drift at the closest zoom, as a fraction of distance from the centre.
    private func drift(_ radius: Float) -> Float {
        (radius - oceanFloor) / (GlobeCamera.minCameraDistance - 1)
    }

    func testFillsAndBordersStayOnTheTextureAtTheClosestZoom() {
        for radius in [GlobeLayer.fill, GlobeLayer.outline, GlobeLayer.outline + GlobeLayer.selectedOutlineRaise] {
            XCTAssertLessThan(drift(radius), 0.015, "layer at \(radius)")
        }
        XCTAssertLessThan(drift(GlobeLayer.capitalStar), 0.025)
    }

    func testLayersStackInDrawOrder() {
        let stack: [Float] = [
            1,
            GlobeLayer.fill,
            GlobeLayer.outline,
            GlobeLayer.outline + GlobeLayer.selectedOutlineRaise,
            GlobeLayer.dot,
            GlobeLayer.capitalStar,
        ]
        XCTAssertEqual(stack, stack.sorted())
        XCTAssertEqual(Set(stack).count, stack.count)
    }

    func testFillTrianglesClearTheOceanDespiteTheirChordSag() {
        // Fill triangles are subdivided until no edge is longer than 2.5°, so a
        // triangle's centre dips at most 1 - cos(circumradius) below its corners.
        let circumradius = 2.5 / 3.0.squareRoot() * .pi / 180
        let sag = Float(1 - cos(circumradius))
        XCTAssertGreaterThan(GlobeLayer.fill * (1 - sag), 1)
    }

    func testBuiltGeometryLandsOnTheLayerRadii() {
        let square = [Ring(geoJSON: [[10, 10], [12, 10], [12, 12], [10, 12], [10, 10]])]
        let fill = PolygonTriangulator.createCountryGeometry(polygons: square)!
        let outline = PolygonTriangulator.createBorderOutlineGeometry(polygons: square)!
        XCTAssertEqual(PolygonTriangulator.builtRadius(of: fill)!, GlobeLayer.fill, accuracy: 1e-5)
        XCTAssertEqual(PolygonTriangulator.builtRadius(of: outline)!, GlobeLayer.outline, accuracy: 1e-5)
    }

    /// Antarctica's ring is closed down 180° to the pole and along −90°, and
    /// Russia's and Fiji's are cut along the antimeridian. Those edges are seams of
    /// the data, not borders, so the outline must leave them out — otherwise a line
    /// runs from the Ross Ice Shelf to the South Pole. Android's
    /// `PolygonTriangulatorTest` pins the same cases.
    func testOutlineLeavesOutAntimeridianAndPoleSeams() {
        let antarctica = Ring(geoJSON: [
            [-180, -78], [-90, -72], [0, -70], [90, -66], [180, -78],
            [180, -84], [180, -90], [0, -90], [-180, -90], [-180, -84],
        ])
        let runs = PolygonTriangulator.borderRuns(antarctica)
        XCTAssertEqual(runs.count, 1)
        XCTAssertFalse(runs[0].closed)
        XCTAssertEqual(runs[0].coords.count, 5)
        XCTAssertEqual(runs[0].coords.first?.lon, -180)
        XCTAssertEqual(runs[0].coords.last?.lon, 180)

        let outline = PolygonTriangulator.createBorderOutlineGeometry(polygons: [antarctica])!
        let vertices = outline.sources(for: .vertex)[0]
        let positions: [SCNVector3] = vertices.data.withUnsafeBytes { raw in
            (0..<vertices.vectorCount).map { i in
                let base = vertices.dataOffset + i * vertices.dataStride
                let x = raw.load(fromByteOffset: base, as: Float.self)
                let y = raw.load(fromByteOffset: base + 4, as: Float.self)
                let z = raw.load(fromByteOffset: base + 8, as: Float.self)
                return SCNVector3(x, y, z)
            }
        }
        for p in positions {
            let lat = PolygonTriangulator.sphereToLatLon(simd_double3(Double(p.x), Double(p.y), Double(p.z))).lat
            XCTAssertGreaterThan(lat, -78.5)
        }
        // An open strip: one quad per segment, none closing the run
        XCTAssertEqual(outline.elements[0].primitiveCount, (positions.count / 2 - 1) * 2)

        let chukotka = Ring(geoJSON: [[170, 65], [180, 65], [180, 66], [175, 67], [180, 68], [180, 69], [170, 69]])
        XCTAssertEqual(PolygonTriangulator.borderRuns(chukotka).map(\.coords.count).sorted(), [3, 4])

        let square = Ring(geoJSON: [[10, 10], [12, 10], [12, 12], [10, 12]])
        XCTAssertEqual(PolygonTriangulator.borderRuns(square).map(\.closed), [true])
    }

    /// globe.scn may predate the current radii; loading it must settle every layer
    /// on them anyway.
    func testCachedGlobeSettlesOnTheLayerRadii() throws {
        guard let globe = GlobeCache.shared.loadBundledGlobe() else {
            throw XCTSkip("globe.scn is not in the test host's bundle")
        }
        GlobeScene.settleLayersOnGlobeLayerRadii(globe)

        XCTAssertEqual((globe.childNode(withName: "ocean", recursively: false)?.geometry as? SCNSphere)?.segmentCount,
                       GlobeLayer.oceanSegmentCount)

        var fills = 0, sectors = 0, dots = 0
        for node in globe.childNodes where node.name != "ocean" {
            if node.geometry is SCNCylinder || node.geometry is SCNTube {
                let p = simd_float3(Float(node.position.x), Float(node.position.y), Float(node.position.z))
                XCTAssertEqual(simd_length(p), GlobeLayer.dot, accuracy: 1e-5, node.name ?? "")
                dots += 1
            } else if let geometry = node.geometry, let built = PolygonTriangulator.builtRadius(of: geometry) {
                let isSector = node.name?.hasPrefix("outline_sector_") == true
                let expected = isSector ? GlobeLayer.outline : GlobeLayer.fill
                XCTAssertEqual(built * Float(node.scale.x), expected, accuracy: 1e-5, node.name ?? "")
                if isSector { sectors += 1 } else { fills += 1 }
            }
        }
        XCTAssertGreaterThan(fills, 150)
        XCTAssertGreaterThan(sectors, 0)
        XCTAssertGreaterThan(dots, 0)
    }
}

/// What selecting a country frames, and how far back the camera sits for it.
/// The same values as Android's `CountryHitTesterTest` and `GlobeCameraTest`, so
/// both platforms fly to the same place at the same zoom.
final class CountryFocusTests: XCTestCase {

    /// A portrait phone, about an iPhone 17 Pro's or a Pixel's width ÷ height.
    private let portrait = 0.46

    func testFocusIsTheSmallestCapAroundTheCountry() throws {
        let russia = try XCTUnwrap(CountryHitTester.shared.focus(of: "Russia"))
        XCTAssertEqual(russia.lat, 65.677, accuracy: 0.01)
        XCTAssertEqual(russia.lon, 90.205, accuracy: 0.01)
        XCTAssertEqual(russia.radiusDegrees, 35.859, accuracy: 0.01)

        let france = try XCTUnwrap(CountryHitTester.shared.focus(of: "France"))
        XCTAssertEqual(france.lat, 46.585, accuracy: 0.01)
        XCTAssertEqual(france.lon, 1.880, accuracy: 0.01)
        XCTAssertEqual(france.radiusDegrees, 4.882, accuracy: 0.01)
    }

    // Hawaii and the Azores would stretch these caps to 40° and 9.6°.
    func testFocusFramesTheMainLandmass() throws {
        let us = try XCTUnwrap(CountryHitTester.shared.focus(of: "United States of America"))
        XCTAssertEqual(us.radiusDegrees, 33.362, accuracy: 0.01)
        let portugal = try XCTUnwrap(CountryHitTester.shared.focus(of: "Portugal"))
        XCTAssertEqual(portugal.radiusDegrees, 2.658, accuracy: 0.01)
    }

    func testFocusAcrossTheAntimeridianStaysInThePacific() throws {
        let fiji = try XCTUnwrap(CountryHitTester.shared.focus(of: "Fiji"))
        XCTAssertEqual(fiji.lon, 178.676, accuracy: 0.01)
        XCTAssertEqual(fiji.radiusDegrees, 1.606, accuracy: 0.01)
    }

    func testPointCountryFocusIsItsCoordinate() throws {
        let singapore = try XCTUnwrap(CountryHitTester.shared.focus(of: "Singapore"))
        XCTAssertEqual(singapore.radiusDegrees, 0)
        XCTAssertNil(CountryHitTester.shared.focus(of: "Atlantis"))
    }

    /// Some dots overlap (Saint Lucia and Saint Vincent): a tap goes to the nearest.
    func testEveryDotIsTappableAtItsCentre() throws {
        let dots = CountryDataCache.shared.countries.filter(\.isPointCountry)
        XCTAssertFalse(dots.isEmpty)
        for dot in dots {
            let point = try XCTUnwrap(dot.pointCoordinate)
            XCTAssertEqual(CountryHitTester.shared.findCountry(lat: point.lat, lon: point.lon), dot.name)
        }
    }

    func testSelectionPullsBackToFitLargeCountries() {
        XCTAssertEqual(GlobeCamera.distanceToFit(radiusDegrees: 35.859, latitude: 65.677, aspect: portrait),
                       4.427, accuracy: 0.002)
        XCTAssertEqual(GlobeCamera.distanceToFit(radiusDegrees: 4.882, latitude: 46.585, aspect: portrait),
                       1.522, accuracy: 0.002)
    }

    func testLandscapeFitsToTheHeight() {
        let square = GlobeCamera.distanceToFit(radiusDegrees: 20, latitude: 0, aspect: 1)
        XCTAssertEqual(GlobeCamera.distanceToFit(radiusDegrees: 20, latitude: 0, aspect: 2.17), square)
        XCTAssertGreaterThan(GlobeCamera.distanceToFit(radiusDegrees: 20, latitude: 0, aspect: portrait), square)
    }

    func testCoveredGlobeShrinksOnlyOnceTheSpaceIsShorterThanTheNarrowerSide() {
        XCTAssertEqual(GlobeCamera.coveredScale(width: 402, height: 874, visibleHeight: 874), 1)
        XCTAssertEqual(GlobeCamera.coveredScale(width: 402, height: 874, visibleHeight: 538), 1)
        XCTAssertEqual(GlobeCamera.coveredScale(width: 400, height: 874, visibleHeight: 300), 0.75, accuracy: 1e-9)
        XCTAssertEqual(GlobeCamera.coveredScale(width: 874, height: 400, visibleHeight: 200), 0.5, accuracy: 1e-9)
    }

    func testFieldOfViewScalesTheGlobe() {
        func size(_ fieldOfView: Double) -> Double { 1 / tan(fieldOfView / 2 * .pi / 180) }
        XCTAssertEqual(GlobeCamera.fieldOfView(scale: 1), GlobeCamera.cameraFieldOfView, accuracy: 1e-9)
        XCTAssertEqual(size(GlobeCamera.fieldOfView(scale: 0.5)), size(GlobeCamera.cameraFieldOfView) / 2, accuracy: 1e-9)
    }

    func testFittedDistancesStayInTheSelectionRange() {
        XCTAssertEqual(GlobeCamera.distanceToFit(radiusDegrees: 0, latitude: 41.9, aspect: portrait),
                       GlobeCamera.minFitDistance)
        XCTAssertEqual(GlobeCamera.distanceToFit(radiusDegrees: 80, latitude: 0, aspect: portrait),
                       GlobeCamera.maxFitDistance)
        XCTAssertGreaterThan(GlobeCamera.minFitDistance, GlobeCamera.minCameraDistance)
        XCTAssertLessThan(GlobeCamera.maxFitDistance, GlobeCamera.maxCameraDistance)
    }

    func testRouteGetsMoreRoomThanACountryOutToTheZoomLimit() {
        XCTAssertEqual(GlobeCamera.distanceToFitRoute(radiusDegrees: 25, latitude: 0, aspect: portrait),
                       3.864, accuracy: 0.002)
        // Burkina Faso to Singapore: 54° of arc.
        XCTAssertEqual(GlobeCamera.distanceToFitRoute(radiusDegrees: 54, latitude: 0, aspect: portrait),
                       GlobeCamera.maxCameraDistance)
    }

    func testCapPastTheTiltLimitIsWidenedByTheShortfall() {
        let atLimit = GlobeCamera.distanceToFit(radiusDegrees: 10, latitude: 72, aspect: portrait)
        XCTAssertEqual(GlobeCamera.distanceToFit(radiusDegrees: 5, latitude: 77, aspect: portrait), atLimit,
                       accuracy: 1e-5)
        XCTAssertEqual(GlobeCamera.distanceToFit(radiusDegrees: 5, latitude: -77, aspect: portrait), atLimit,
                       accuracy: 1e-5)
    }
}

/// The Daily Challenge silhouette (issue #155): projected around the country's own
/// center, so countries across the antimeridian stay whole and northern ones keep
/// their shape. Width ÷ height of each outline; the old raw longitude-by-latitude
/// plot drew Russia at 8.9, the US at 6.8, New Zealand at 15 and Fiji at 54.
final class CountrySilhouetteTests: XCTestCase {

    private func aspect(_ name: String) throws -> Double {
        let country = try XCTUnwrap(CountryDataCache.shared.countries.first { $0.name == name })
        let silhouette = try XCTUnwrap(CountrySilhouette(country))
        return silhouette.bounds.width / silhouette.bounds.height
    }

    func testCountriesAcrossTheAntimeridianStayWhole() throws {
        XCTAssertEqual(try aspect("Russia"), 1.602, accuracy: 0.01)
        XCTAssertEqual(try aspect("United States of America"), 1.129, accuracy: 0.01)
        XCTAssertEqual(try aspect("New Zealand"), 0.707, accuracy: 0.01)
        XCTAssertEqual(try aspect("Fiji"), 1.462, accuracy: 0.01)
    }

    // Raw degrees drew Norway at 1.9 and Iceland at 3.5.
    func testHighLatitudesAreNotStretched() throws {
        XCTAssertEqual(try aspect("Norway"), 0.581, accuracy: 0.01)
        XCTAssertEqual(try aspect("Iceland"), 1.452, accuracy: 0.01)
    }

    func testDistantIslandsAreLeftOutAndNearOnesKept() throws {
        let us = try XCTUnwrap(CountryHitTester.shared.focus(of: "United States of America"))
        let alaska = Ring(geoJSON: [[-150, 61], [-149, 61], [-149, 62]])
        let hawaii = Ring(geoJSON: [[-155.5, 19.5], [-155, 19.5], [-155, 20]])
        let withHawaii = try XCTUnwrap(CountrySilhouette(rings: [alaska, hawaii], focus: us))
        let alaskaOnly = try XCTUnwrap(CountrySilhouette(rings: [alaska], focus: us))
        XCTAssertEqual(withHawaii.bounds, alaskaOnly.bounds)

        let focus = CountryFocus(lat: 0, lon: 0, radiusDegrees: 1)
        let near = Ring(geoJSON: [[2.5, 0], [3.5, 0], [3.5, 1]])  // 2.5° out: within the 2° margin
        let far = Ring(geoJSON: [[3.5, 0], [4.5, 0], [4.5, 1]])  // 3.5° out: beyond it
        XCTAssertNotNil(CountrySilhouette(rings: [near], focus: focus))
        XCTAssertNil(CountrySilhouette(rings: [far], focus: focus))
    }

    func testFittedPathIsCenteredInsideThePadding() throws {
        let country = try XCTUnwrap(CountryDataCache.shared.countries.first { $0.name == "Russia" })
        let silhouette = try XCTUnwrap(CountrySilhouette(country))
        let fitted = silhouette.fitted(in: CGSize(width: 300, height: 300), padding: 20).boundingRect
        // Wider than tall, so it spans the width and is centered vertically.
        XCTAssertEqual(fitted.minX, 20, accuracy: 0.5)
        XCTAssertEqual(fitted.maxX, 280, accuracy: 0.5)
        XCTAssertEqual(fitted.midY, 150, accuracy: 0.5)
        XCTAssertEqual(fitted.height, 260 / 1.602, accuracy: 2)
    }

    func testPointCountriesHaveNoSilhouette() throws {
        let singapore = try XCTUnwrap(CountryDataCache.shared.countries.first { $0.name == "Singapore" })
        XCTAssertNil(CountrySilhouette(singapore))
    }
}

/// The iCloud reconciliation rule for the synced sets (issue #152): the cloud
/// wins once a device has synced, so removals and resets reach other devices.
final class GlobeStateSyncTests: XCTestCase {
    private func resolve(local: Set<String>, cloud: Set<String>?, isFirstSync: Bool = false)
        -> GlobeState.SyncResolution<Set<String>> {
        GlobeState.resolveSynced(local: local, cloud: cloud, isFirstSync: isFirstSync,
                                 union: { $0.union($1) }, migrate: GlobeState.migrateRenamedCountries(in:))
    }

    func testRemovalOnAnotherDeviceSticks() {
        // Device A removed France; this device still has it locally.
        let r = resolve(local: ["France", "Spain"], cloud: ["Spain"])
        XCTAssertEqual(r.value, ["Spain"])
        XCTAssertTrue(r.writesLocal)
        XCTAssertFalse(r.writesCloud, "Writing back would undo the removal on device A")
    }

    func testResetOnAnotherDeviceSticks() {
        let r = resolve(local: ["France", "Spain"], cloud: [])
        XCTAssertEqual(r.value, [])
        XCTAssertTrue(r.writesLocal)
        XCTAssertFalse(r.writesCloud)
    }

    func testFirstSyncUnionsWhatTheDeviceHad() {
        let r = resolve(local: ["France"], cloud: ["Spain"], isFirstSync: true)
        XCTAssertEqual(r.value, ["France", "Spain"])
        XCTAssertTrue(r.writesLocal)
        XCTAssertTrue(r.writesCloud)
    }

    func testFreshInstallTakesTheCloud() {
        let r = resolve(local: [], cloud: ["Spain"], isFirstSync: true)
        XCTAssertEqual(r.value, ["Spain"])
        XCTAssertTrue(r.writesLocal)
        XCTAssertFalse(r.writesCloud)
    }

    func testLocalDataIsPushedWhenTheCloudHasNone() {
        let r = resolve(local: ["France"], cloud: nil)
        XCTAssertEqual(r.value, ["France"])
        XCTAssertFalse(r.writesLocal)
        XCTAssertTrue(r.writesCloud)
    }

    func testEmptyDeviceNeverWritesNothingOverACloudThatHasNotArrived() {
        let r = resolve(local: [], cloud: nil, isFirstSync: true)
        XCTAssertEqual(r.value, [])
        XCTAssertFalse(r.writesLocal)
        XCTAssertFalse(r.writesCloud)
    }

    func testInSyncWritesNothing() {
        let r = resolve(local: ["France"], cloud: ["France"])
        XCTAssertFalse(r.writesLocal)
        XCTAssertFalse(r.writesCloud)
    }

    func testRenamedCountriesAreMigratedAndWrittenToBoth() {
        let r = resolve(local: ["Turkey"], cloud: ["Turkey"])
        XCTAssertEqual(r.value, ["Türkiye"])
        XCTAssertTrue(r.writesLocal)
        XCTAssertTrue(r.writesCloud)
    }

    func testCheckedItemsFollowTheSameRule() {
        let local = GlobeState.setsByCountry(["France": ["Paris", "Lyon"], "Spain": []])
        let cloud = GlobeState.setsByCountry(["France": ["Paris"]])
        XCTAssertEqual(local, ["France": ["Paris", "Lyon"]], "Empty countries are dropped")

        let r = GlobeState.resolveSynced(local: local, cloud: cloud, isFirstSync: false,
                                         union: GlobeState.unionByCountry,
                                         migrate: GlobeState.migrateRenamedCountries(inKeysOf:))
        XCTAssertEqual(r.value, ["France": ["Paris"]])
        XCTAssertFalse(r.writesCloud)

        let first = GlobeState.resolveSynced(local: local, cloud: cloud, isFirstSync: true,
                                             union: GlobeState.unionByCountry,
                                             migrate: GlobeState.migrateRenamedCountries(inKeysOf:))
        XCTAssertEqual(first.value, ["France": ["Paris", "Lyon"]])
        XCTAssertTrue(first.writesCloud)
    }
}

/// The map's one-finger zoom drag — mirrors Android's `MapProjectionTest`, with
/// the direction flipped: dragging up zooms in on iOS, down on Android.
final class MapZoomDragTests: XCTestCase {

    func testZoomDoublesEveryHundredPointsDraggingUp() {
        XCTAssertEqual(MapView.zoomDragScale(from: 1, travel: -100), 2, accuracy: 1e-6)
        XCTAssertEqual(MapView.zoomDragScale(from: 2, travel: -100), 4, accuracy: 1e-6)
        XCTAssertEqual(MapView.zoomDragScale(from: 2, travel: 100), 1, accuracy: 1e-6)
    }

    func testZoomIsMeasuredFromTheStartOfTheDrag() {
        XCTAssertEqual(MapView.zoomDragScale(from: 3, travel: 0), 3, accuracy: 1e-6)
    }

    func testZoomStopsAtTheLimits() {
        XCTAssertEqual(MapView.zoomDragScale(from: 1, travel: -10_000), 10, accuracy: 1e-6)
        XCTAssertEqual(MapView.zoomDragScale(from: 5, travel: 10_000), 1, accuracy: 1e-6)
    }
}

/// `GlobeState` is `@Observable`: a view hears only about the properties it
/// reads (issue #161). The globe is a `UIViewRepresentable`, so this pins that
/// SwiftUI tracks the reads made in `updateUIView` too — what
/// `GlobeView.observeState` relies on.
@MainActor
final class GlobeStateObservationTests: XCTestCase {
    private struct Probe: UIViewRepresentable {
        let state: GlobeState
        let onUpdate: () -> Void

        func makeUIView(context: Context) -> UIView { UIView() }

        func updateUIView(_ uiView: UIView, context: Context) {
            _ = state.selectedCountry
            onUpdate()
        }
    }

    func testOnlyAPropertyTheViewReadsUpdatesIt() throws {
        let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let state = GlobeState(inMemory: true)
        var updates = 0
        let window = UIWindow(windowScene: scene)
        window.rootViewController = UIHostingController(rootView: Probe(state: state) { updates += 1 })
        window.isHidden = false
        defer { window.isHidden = true }

        func settle() { RunLoop.main.run(until: Date().addingTimeInterval(0.3)) }
        settle()
        let initial = updates
        XCTAssertGreaterThan(initial, 0)

        state.addVisit("Norway")
        state.isAutoRotating = false
        settle()
        XCTAssertEqual(updates, initial, "A property the view never read must not update it")

        state.selectCountry("Norway")
        settle()
        XCTAssertGreaterThan(updates, initial, "A property read in updateUIView must update it")
    }
}
