import Foundation

/// The selected country lighting up as it is marked: its color floods out from
/// the capital, holds, then fades and leaves the border. Removing a mark only
/// fades. Drawn by the globe and the map, and the same as Android's
/// `ui/map/CountryMark.kt`.
struct CountryMark: Equatable {
    /// How fast the front crosses the globe, in chords of the unit sphere per second.
    static let spreadSpeed = 2.05
    /// Small countries take this long, or theirs would be over in a blink.
    static let minSpreadDuration = 0.35
    static let holdDuration = 0.1
    static let settleDuration = 0.25
    static let removalDuration = 0.15
    static let borderDuration = 0.15
    /// Width of the flood's soft front, as a share of the country's extent.
    static let edge = 0.3
    static let dotPulse = 0.35

    struct Flood: Equatable {
        let paint: CountryStyle.Paint
        /// How far the front has come, in extents. The country is covered at `1 + edge`.
        var reach: Double
        var opacity: Double

        /// Land beyond the main landmass lights up with its far edge.
        func alpha(at distance: Double) -> Double {
            min(max((reach - min(distance, 1)) / CountryMark.edge, 0), 1) * opacity
        }

        /// `alpha(at:)` as the stops of a radial gradient one extent wide.
        var stops: [(location: Double, alpha: Double)] {
            [0, min(max(reach - CountryMark.edge, 0), 1), min(reach, 1), 1].map { ($0, alpha(at: $0)) }
        }

        /// A microstate's flood is a disc: its radius, as a share of the dot's.
        var dotRadius: Double { min(reach, 1) * opacity }
    }

    struct Frame: Equatable {
        /// Bottom to top.
        let floods: [Flood]
        let border: CountryStyle.Paint
        let dotScale: Double
    }

    let country: String
    /// Nil when a mark was removed.
    let paint: CountryStyle.Paint?
    let fromBorder: CountryStyle.Paint
    let toBorder: CountryStyle.Paint
    /// What an interrupted mark had on screen, fading out under this one.
    let residual: Flood?
    let start: TimeInterval
    let spreadDuration: TimeInterval

    /// `extent` is the country's `CountryMarkShape.extentChord`, nil for a dot.
    init(country: String, extent: Double?, paint: CountryStyle.Paint?, fromBorder: CountryStyle.Paint, toBorder: CountryStyle.Paint,
         interrupting previous: CountryMark?, at time: TimeInterval) {
        self.country = country
        self.paint = paint
        self.toBorder = toBorder
        start = time
        spreadDuration = max(Self.minSpreadDuration, (1 + Self.edge) * (extent ?? 0) / Self.spreadSpeed)
        if let previous, previous.country == country, !previous.isFinished(at: time) {
            let shown = previous.frame(at: time)
            self.fromBorder = shown.border
            residual = shown.floods.last
        } else {
            self.fromBorder = fromBorder
            residual = nil
        }
    }

    var duration: TimeInterval {
        paint == nil ? Self.removalDuration : spreadDuration + Self.holdDuration + Self.settleDuration
    }

    func isFinished(at time: TimeInterval) -> Bool {
        time - start >= duration
    }

    /// `calm`, for Reduce Motion, fades the color in place.
    func frame(at time: TimeInterval, calm: Bool = false) -> Frame {
        let elapsed = max(time - start, 0)
        let covered = 1 + Self.edge
        var floods: [Flood] = []

        if var residual, elapsed < Self.removalDuration {
            residual.opacity *= 1 - elapsed / Self.removalDuration
            if calm { residual.reach = covered }
            floods.append(residual)
        }

        guard let paint else {
            return Frame(floods: floods,
                         border: fromBorder.blended(to: toBorder, by: elapsed / Self.removalDuration),
                         dotScale: 1)
        }

        let spread = min(elapsed / spreadDuration, 1)
        let fadeIn = Self.easeOut(min(elapsed / Self.minSpreadDuration, 1))
        let settle = min(max((elapsed - spreadDuration - Self.holdDuration) / Self.settleDuration, 0), 1)
        floods.append(Flood(paint: paint,
                            reach: calm ? covered : covered * spread,
                            opacity: (calm ? fadeIn : 1) * (1 - Self.easeOut(settle))))
        let borderProgress = (elapsed - spreadDuration + Self.borderDuration) / Self.borderDuration
        return Frame(floods: floods,
                     border: fromBorder.blended(to: toBorder, by: borderProgress),
                     dotScale: calm ? 1 : 1 + Self.dotPulse * sin(.pi * spread))
    }

    private static func easeOut(_ progress: Double) -> Double {
        1 - pow(1 - progress, 3)
    }
}

/// Where a country's flood starts and how far it has to go.
struct CountryMarkShape {
    let origin: LonLat
    /// To the main landmass's farthest point, in map degrees and as a chord of the unit globe.
    let extentDegrees: Double
    let extentChord: Double

    init?(country: GeoJSONCountry) {
        // Overseas land is left out, or French Guiana would set the pace for France.
        guard let main = country.polygons.max(by: { Self.area($0) < Self.area($1) }),
              let box = Self.box(main) else { return nil }
        let origin = country.capital.map { LonLat(lon: $0.lon, lat: $0.lat) }
            ?? LonLat(lon: (box.west + box.east) / 2, lat: (box.south + box.north) / 2)
        let center = PolygonTriangulator.latLonToSphere(lat: origin.lat, lon: origin.lon, radius: 1)

        var degrees = 0.0
        var chord = 0.0
        for point in main {
            degrees = max(degrees, hypot(point.lon - origin.lon, point.lat - origin.lat))
            let p = PolygonTriangulator.latLonToSphere(lat: point.lat, lon: point.lon, radius: 1)
            let (dx, dy, dz) = (Double(p.x - center.x), Double(p.y - center.y), Double(p.z - center.z))
            chord = max(chord, (dx * dx + dy * dy + dz * dz).squareRoot())
        }
        guard degrees > 0, chord > 0 else { return nil }
        self.origin = origin
        extentDegrees = degrees
        extentChord = chord
    }

    private static func box(_ ring: Ring) -> (west: Double, east: Double, south: Double, north: Double)? {
        guard let west = ring.map(\.lon).min(), let east = ring.map(\.lon).max(),
              let south = ring.map(\.lat).min(), let north = ring.map(\.lat).max() else { return nil }
        return (west, east, south, north)
    }

    private static func area(_ ring: Ring) -> Double {
        box(ring).map { ($0.east - $0.west) * ($0.north - $0.south) } ?? 0
    }
}
