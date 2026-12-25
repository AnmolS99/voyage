import UIKit

/// How one country is drawn, on the globe and on the map alike: which paint its
/// fill takes and which its border.
///
/// This is the one place the priority rules live (see "Globe and Map
/// Consistency" in CLAUDE.md): an override beats visited and wishlist, and a
/// selected country gives its paint up to its border and shows plain land
/// inside. Android's `ui/map/CountryStyle.kt` holds the same rules.
///
/// It is `Equatable` so a renderer can remember the style it last applied to a
/// country and skip the ones that did not change.
struct CountryStyle: Equatable {
    enum Paint: Equatable {
        /// Plain land for a fill (nothing at all over an Earth texture), black
        /// for a border.
        case plain
        case visited
        case wishlist
        /// Visited and on the wishlist: the yellow-to-purple gradient.
        case visitedAndWishlist
        /// A color a challenge game gives a country (`GlobeState.countryHighlightColors`).
        case custom(UIColor)
        /// A border not drawn at all: a game showing only some outlines
        /// (`GlobeState.outlinedCountries`).
        case none
    }

    let fill: Paint
    let border: Paint
    let isSelected: Bool

    /// `isOutlined` false hides the border, for a game that draws only some
    /// countries' outlines; a selected country keeps its border.
    init(isVisited: Bool, isWishlist: Bool, isSelected: Bool, override: UIColor? = nil, isOutlined: Bool = true, landColor: UIColor? = nil) {
        let status: Paint
        if let override {
            status = .custom(override)
        } else if isVisited && isWishlist {
            status = .visitedAndWishlist
        } else if isVisited {
            status = .visited
        } else if isWishlist {
            status = .wishlist
        } else {
            status = .plain
        }

        let land = landColor.map(Paint.custom) ?? .plain
        self.fill = isSelected || status == .plain ? land : status
        self.border = isSelected ? status : isOutlined ? .plain : .none
        self.isSelected = isSelected
    }
}

extension CountryStyle.Paint {
    /// The one color a border in this paint is drawn in, or nil for the gradient and no border.
    private var solidBorderColor: UIColor? {
        switch self {
        case .plain: return .black
        case .visited: return AppColors.visitedUI
        case .wishlist: return AppColors.wishlistUI
        case .custom(let color): return color
        case .visitedAndWishlist, .none: return nil
        }
    }

    /// This border paint on its way to `other`. The gradient swaps halfway.
    func blended(to other: CountryStyle.Paint, by progress: Double) -> CountryStyle.Paint {
        if progress <= 0 { return self }
        if progress >= 1 { return other }
        guard let from = solidBorderColor, let to = other.solidBorderColor else {
            return progress < 0.5 ? self : other
        }
        return .custom(from.mixed(with: to, by: progress))
    }
}

private extension UIColor {
    func mixed(with other: UIColor, by progress: Double) -> UIColor {
        var (r1, g1, b1, a1): (CGFloat, CGFloat, CGFloat, CGFloat) = (0, 0, 0, 0)
        var (r2, g2, b2, a2): (CGFloat, CGFloat, CGFloat, CGFloat) = (0, 0, 0, 0)
        getRed(&r1, green: &g1, blue: &b1, alpha: &a1)
        other.getRed(&r2, green: &g2, blue: &b2, alpha: &a2)
        let t = CGFloat(progress)
        return UIColor(red: r1 + (r2 - r1) * t, green: g1 + (g2 - g1) * t,
                       blue: b1 + (b2 - b1) * t, alpha: a1 + (a2 - a1) * t)
    }
}
