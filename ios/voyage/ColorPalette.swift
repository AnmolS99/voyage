import SwiftUI
import UIKit

/// Centralized color palette for the app
/// All colors are defined once here and referenced throughout the codebase
enum AppColors {
    static let postcardAccent = Color(red: 136/255, green: 64/255, blue: 31/255)
    static let postcardShade = Color(red: 12/255, green: 15/255, blue: 30/255)

    // MARK: - Map/Globe Colors

    /// Ocean blue - #2F86A6
    static let ocean = Color(red: 0.184, green: 0.525, blue: 0.651)
    static let oceanUI = UIColor(red: 0.184, green: 0.525, blue: 0.651, alpha: 1.0)

    /// Land green - #34BE82
    static let land = Color(red: 0.204, green: 0.745, blue: 0.510)
    static let landUI = UIColor(red: 0.204, green: 0.745, blue: 0.510, alpha: 1.0)

    /// Land when selected (brighter green)
    static let landSelected = Color(red: 0.45, green: 0.85, blue: 0.60)
    static let landSelectedUI = UIColor(red: 0.45, green: 0.85, blue: 0.60, alpha: 1.0)

    /// Visited yellow - #F2F013
    static let visited = Color(red: 0.949, green: 0.941, blue: 0.075)
    static let visitedUI = UIColor(red: 0.949, green: 0.941, blue: 0.075, alpha: 1.0)

    /// Visited when selected (brighter yellow)
    static let visitedSelected = Color(red: 1.0, green: 1.0, blue: 0.3)
    static let visitedSelectedUI = UIColor(red: 1.0, green: 1.0, blue: 0.3, alpha: 1.0)

    /// Wishlist purple
    static let wishlist = Color(red: 0.6, green: 0.4, blue: 0.8)
    static let wishlistUI = UIColor(red: 0.6, green: 0.4, blue: 0.8, alpha: 1.0)

    /// Wishlist when selected (brighter purple)
    static let wishlistSelected = Color(red: 0.75, green: 0.55, blue: 0.95)
    static let wishlistSelectedUI = UIColor(red: 0.75, green: 0.55, blue: 0.95, alpha: 1.0)

    /// Diagonal gradient image (yellow→purple) for visited+wishlist countries
    static let visitedWishlistGradient: UIImage = {
        let size = 64
        let renderer = UIGraphicsImageRenderer(size: CGSize(width: size, height: size))
        return renderer.image { ctx in
            let cgContext = ctx.cgContext
            let colors = [visitedUI.cgColor, wishlistUI.cgColor] as CFArray
            let gradient = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: colors, locations: [0.0, 1.0])!
            // Yellow at bottom-left, purple at top-right (UIImage coords: origin at top-left)
            cgContext.drawLinearGradient(gradient,
                                         start: CGPoint(x: 0, y: CGFloat(size)),
                                         end: CGPoint(x: CGFloat(size), y: 0),
                                         options: [.drawsBeforeStartLocation, .drawsAfterEndLocation])
        }
    }()

    /// Capital seal marker — shared by the globe and the map so both match.
    /// Uses the app's theme orange rather than restating its RGB.
    static let capitalMarker = buttonColor
    static let capitalMarkerUI = UIColor(buttonColor)
    /// Ink rim around the seal, lifting it off the country fill — the warm brown
    /// of light-mode text, like the app icon's ink line.
    static let capitalMarkerOutlineUI = UIColor(textPrimaryLight)
    /// Cream star cut out of the seal's centre.
    static let capitalMarkerInsetUI = UIColor(red: 1.0, green: 0.969, blue: 0.925, alpha: 1)

    /// Ocean for map view (slightly darker)
    static let oceanMap = Color(red: 0.192, green: 0.451, blue: 0.608)

    /// Dark mode ocean
    static let oceanDark = Color(red: 0.1, green: 0.15, blue: 0.25)

    // MARK: - UI Button Colors

    /// Primary button color - warm orange
    static let buttonColor = Color(red: 0.85, green: 0.55, blue: 0.35)

    /// Visited/success button green
    static let buttonVisited = Color(red: 0.3, green: 0.7, blue: 0.4)

    // MARK: - UI Background Colors

    /// Light mode warm gradient top
    static let backgroundLightTop = Color(red: 0.98, green: 0.96, blue: 0.93)

    /// Light mode warm gradient bottom
    static let backgroundLightBottom = Color(red: 0.95, green: 0.91, blue: 0.87)

    /// Dark mode card/panel background
    static let cardDark = Color(red: 0.2, green: 0.2, blue: 0.25)

    /// Dark mode secondary background
    static let cardDarkSecondary = Color(red: 0.15, green: 0.15, blue: 0.2)

    /// Light mode track/divider
    static let trackLight = Color(red: 0.9, green: 0.88, blue: 0.85)

    /// Dark mode track/divider
    static let trackDark = Color(red: 0.25, green: 0.25, blue: 0.3)

    /// Close button background (dark mode)
    static let closeButtonDark = Color(red: 0.3, green: 0.3, blue: 0.35)

    /// Close button background (light mode)
    static let closeButtonLight = Color(red: 0.9, green: 0.9, blue: 0.9)

    // MARK: - UI Text Colors

    /// Primary text (light mode) - warm brown
    static let textPrimaryLight = Color(red: 0.2, green: 0.15, blue: 0.1)

    /// Secondary text (light mode)
    static let textSecondaryLight = Color(red: 0.4, green: 0.35, blue: 0.3)

    /// Tertiary text (light mode)
    static let textTertiaryLight = Color(red: 0.47, green: 0.42, blue: 0.37)

    /// Muted (light mode) — icons, chevrons and disabled states at 3:1; readable text uses textTertiary
    static let textMutedLight = Color(red: 0.57, green: 0.52, blue: 0.47)

    /// Secondary text (dark mode)
    static let textSecondaryDark = Color(red: 0.7, green: 0.7, blue: 0.75)

    /// Tertiary text (dark mode)
    static let textTertiaryDark = Color(red: 0.62, green: 0.62, blue: 0.67)

    /// Muted (dark mode) — icons, chevrons and disabled states at 3:1; readable text uses textTertiary
    static let textMutedDark = Color(red: 0.52, green: 0.52, blue: 0.57)

    /// Close button text (light mode)
    static let closeButtonText = Color(red: 0.3, green: 0.3, blue: 0.3)

    // MARK: - Progress Bar Colors

    /// Progress gradient (dark mode)
    static let progressDarkStart = Color(red: 0.5, green: 0.4, blue: 0.8)
    static let progressDarkEnd = Color(red: 0.6, green: 0.5, blue: 0.9)

    /// Progress gradient (light mode)
    static let progressLightStart = Color(red: 0.85, green: 0.5, blue: 0.3)
    static let progressLightEnd = Color(red: 0.95, green: 0.6, blue: 0.4)

    // MARK: - Page Background Colors

    /// Page background (dark mode)
    static let pageBgDark = Color(red: 0.1, green: 0.1, blue: 0.12)

    /// Page background (light mode)
    static let pageBgLight = Color(red: 0.96, green: 0.95, blue: 0.93)

    /// Badge text (dark mode)
    static let badgeTextDark = Color(red: 0.8, green: 0.8, blue: 0.85)

    /// Badge text (light mode)
    static let badgeTextLight = Color(red: 0.3, green: 0.25, blue: 0.2)

    // MARK: - Trophy Colors (challenge trophies)

    /// Trophy gradients reuse the 3D medal palette
    static let trophyBronzeLight = Color(medalBronzeCenterUI)
    static let trophyBronzeDark = Color(medalBronzeEdgeUI)
    static let trophySilverLight = Color(medalSilverCenterUI)
    static let trophySilverDark = Color(medalSilverEdgeUI)
    static let trophyGoldLight = Color(medalGoldCenterUI)
    static let trophyGoldDark = Color(medalGoldEdgeUI)

    // MARK: - Challenge Game Colors

    /// Correct guess fill (deep green, distinct from unvisited land)
    static let challengeCorrect = Color(red: 0.1, green: 0.55, blue: 0.25)
    static let challengeCorrectUI = UIColor(red: 0.1, green: 0.55, blue: 0.25, alpha: 1.0)

    /// Missed country fill and wrong-guess/reveal banners (red)
    static let challengeWrong = Color(red: 0.85, green: 0.25, blue: 0.2)
    static let challengeWrongUI = UIColor(red: 0.85, green: 0.25, blue: 0.2, alpha: 1.0)

    // MARK: - Hot or Cold

    /// A guess's fill by heat step (`HotOrColdGame.step`): neighbours deep red,
    /// warming down through orange and yellow to blue for the far side of the world.
    static let heatUI = [
        UIColor(red: 0.6314, green: 0.1137, blue: 0.1137, alpha: 1.0),
        UIColor(red: 0.8392, green: 0.2275, blue: 0.1647, alpha: 1.0),
        UIColor(red: 0.9333, green: 0.4157, blue: 0.1725, alpha: 1.0),
        UIColor(red: 0.9608, green: 0.6039, blue: 0.2275, alpha: 1.0),
        UIColor(red: 0.9137, green: 0.8235, blue: 0.4784, alpha: 1.0),
        UIColor(red: 0.6118, green: 0.7647, blue: 0.8706, alpha: 1.0),
        UIColor(red: 0.3686, green: 0.5255, blue: 0.7216, alpha: 1.0),
    ]
    static let heat = heatUI.map(Color.init)
    /// The answer, once found or given up.
    static let hotOrColdAnswerUI = challengeCorrectUI
    static let hotOrColdAnswer = challengeCorrect

    // MARK: - Shortest Route

    /// A guess's fill by its steps from a shortest route (`ShortestRouteGame.distance`):
    /// on one green, one step off yellow, two orange, further red.
    static let routeUI = [
        UIColor(red: 57 / 255, green: 214 / 255, blue: 160 / 255, alpha: 1),
        UIColor(red: 255 / 255, green: 209 / 255, blue: 102 / 255, alpha: 1),
        UIColor(red: 255 / 255, green: 148 / 255, blue: 92 / 255, alpha: 1),
        UIColor(red: 255 / 255, green: 100 / 255, blue: 124 / 255, alpha: 1),
    ]
    static let route = routeUI.map(Color.init)
    static let routeEndsUI = UIColor(red: 255 / 255, green: 226 / 255, blue: 184 / 255, alpha: 1)
    static let routeEnds = Color(routeEndsUI)
    static let gameLand = UIColor(red: 185 / 255, green: 168 / 255, blue: 138 / 255, alpha: 1)
    static let gameOcean = UIColor(red: 42 / 255, green: 97 / 255, blue: 115 / 255, alpha: 1)
    static let gameGrid = UIColor(red: 68 / 255, green: 121 / 255, blue: 136 / 255, alpha: 1)

    // MARK: - Medal Colors (3D achievement medals)

    /// Bronze face gradient (bronze medal)
    static let medalBronzeCenterUI = UIColor(red: 0.85, green: 0.56, blue: 0.30, alpha: 1.0)
    static let medalBronzeEdgeUI = UIColor(red: 0.55, green: 0.33, blue: 0.15, alpha: 1.0)
    static let medalBronzeRimUI = UIColor(red: 0.45, green: 0.26, blue: 0.10, alpha: 1.0)

    /// Gold face gradient (gold medal)
    static let medalGoldCenterUI = UIColor(red: 1.0, green: 0.87, blue: 0.42, alpha: 1.0)
    static let medalGoldEdgeUI = UIColor(red: 0.78, green: 0.56, blue: 0.15, alpha: 1.0)
    static let medalGoldRimUI = UIColor(red: 0.65, green: 0.45, blue: 0.1, alpha: 1.0)

    /// Silver face gradient (silver medal)
    static let medalSilverCenterUI = UIColor(red: 0.82, green: 0.82, blue: 0.84, alpha: 1.0)
    static let medalSilverEdgeUI = UIColor(red: 0.55, green: 0.55, blue: 0.58, alpha: 1.0)
    static let medalSilverRimUI = UIColor(red: 0.45, green: 0.45, blue: 0.48, alpha: 1.0)

    /// A medal not yet earned: one flat dark coin with the symbol a darker
    /// silhouette on it, like a locked character in a game.
    static let medalShadowFaceUI = UIColor(red: 0.30, green: 0.30, blue: 0.33, alpha: 1.0)
    static let medalShadowSymbolUI = UIColor(red: 0.17, green: 0.17, blue: 0.19, alpha: 1.0)

    /// Progress ring, ticks and percentage per medal tier. Silver and gold
    /// use their coins' edge color; bronze is a shade browner than its coin,
    /// so it does not read as the theme orange (`buttonColor`) of a ring short
    /// of bronze.
    static let medalBronzeAccent = Color(red: 0.69, green: 0.44, blue: 0.23)
    static let medalSilverAccent = Color(medalSilverEdgeUI)

    /// Silver and gold text and beams on a light background (the medal
    /// overlay's light blur), where the coins' own edge colors are too pale
    /// to read.
    static let medalSilverInk = Color(red: 0.40, green: 0.40, blue: 0.45)
    static let medalGoldInk = Color(red: 0.55, green: 0.38, blue: 0.05)
    static let medalGoldAccent = Color(medalGoldEdgeUI)

    // MARK: - Visits

    static let dockLedgeDark = Color(red: 64/255, green: 64/255, blue: 77/255)
    static let dockLedgeLight = Color(red: 239/255, green: 226/255, blue: 214/255)

    // MARK: - Journey Art

    /// The place button over the Journey art: a faint dark glass that reads on
    /// both the day and the night painting without drawing the eye.
    static let journeyChipBackground = Color.black.opacity(0.32)
    static let journeyChipContent = Color.white.opacity(0.92)

    // MARK: - Account Setup

    /// The daily games on the account setup screen: a badge and its symbol each.
    static let shortestRouteBadge = Color(red: 0.9608, green: 0.7686, blue: 0.7020)
    static let shortestRouteSymbol = Color(red: 0.4431, green: 0.1686, blue: 0.0745)
    static let triviaBadge = Color(red: 0.9804, green: 0.7804, blue: 0.4588)
    static let triviaSymbol = Color(red: 0.3882, green: 0.2196, blue: 0.0235)
    static let hotOrColdBadge = Color(red: 0.9412, green: 0.6000, blue: 0.4824)
    static let hotOrColdSymbol = Color(red: 0.2902, green: 0.1059, blue: 0.0471)
    /// What an online account sends (teal) and never sends (gray).
    static let sentChipLight = Color(red: 0.8824, green: 0.9608, blue: 0.9333)
    static let sentChipTextLight = Color(red: 0.0314, green: 0.3137, blue: 0.2549)
    static let sentChipDark = Color(red: 0.0314, green: 0.3137, blue: 0.2549)
    static let sentChipTextDark = Color(red: 0.6235, green: 0.8824, blue: 0.7961)
    static let notSentChipLight = Color(red: 0.9451, green: 0.9373, blue: 0.9098)
    static let notSentChipTextLight = Color(red: 0.2667, green: 0.2667, blue: 0.2549)
    /// A display name the server has accepted.
    static let nameAcceptedLight = Color(red: 0.2314, green: 0.4275, blue: 0.0667)
    static let nameAcceptedDark = Color(red: 0.5922, green: 0.7686, blue: 0.3490)
    /// A display name the server has refused.
    static let nameRejectedLight = Color(red: 0.6392, green: 0.1765, blue: 0.1765)
    static let nameRejectedDark = Color(red: 0.9412, green: 0.5843, blue: 0.5843)

    static func sentChip(isDarkMode: Bool) -> (background: Color, text: Color) {
        isDarkMode ? (sentChipDark, sentChipTextDark) : (sentChipLight, sentChipTextLight)
    }

    static func notSentChip(isDarkMode: Bool) -> (background: Color, text: Color) {
        isDarkMode ? (trackDark, textSecondaryDark) : (notSentChipLight, notSentChipTextLight)
    }

    static func nameAccepted(isDarkMode: Bool) -> Color {
        isDarkMode ? nameAcceptedDark : nameAcceptedLight
    }

    static func nameRejected(isDarkMode: Bool) -> Color {
        isDarkMode ? nameRejectedDark : nameRejectedLight
    }

    // MARK: - Daily

    /// A daily game's card on the hub: outline, status and icon (`DailyCardMark`).
    static func dailySolved(isDarkMode: Bool) -> Color {
        isDarkMode ? buttonVisited : challengeCorrect
    }

    static let dailyFailed = challengeWrong
    static let dailyInProgress = buttonColor

    // MARK: - Helper Functions


    /// Returns the appropriate text color based on dark mode
    static func textPrimary(isDarkMode: Bool) -> Color {
        isDarkMode ? .white : textPrimaryLight
    }

    /// Returns the appropriate secondary text color based on dark mode
    static func textSecondary(isDarkMode: Bool) -> Color {
        isDarkMode ? textSecondaryDark : textSecondaryLight
    }

    /// Returns the appropriate tertiary text color based on dark mode
    static func textTertiary(isDarkMode: Bool) -> Color {
        isDarkMode ? textTertiaryDark : textTertiaryLight
    }

    /// Returns the appropriate muted text color based on dark mode
    static func textMuted(isDarkMode: Bool) -> Color {
        isDarkMode ? textMutedDark : textMutedLight
    }

    /// Returns the appropriate track color based on dark mode
    static func track(isDarkMode: Bool) -> Color {
        isDarkMode ? trackDark : trackLight
    }

    /// The strip behind the dock's card, a tone apart from it.
    static func dockLedge(isDarkMode: Bool) -> Color {
        isDarkMode ? dockLedgeDark : dockLedgeLight
    }

    static func postcardAccent(isDarkMode: Bool) -> Color {
        isDarkMode ? buttonColor : postcardAccent
    }

    static func postcardPaper(isDarkMode: Bool) -> Color {
        isDarkMode ? cardDark : backgroundLightTop
    }

    static func postcardFooter(isDarkMode: Bool) -> Color {
        isDarkMode ? trackDark : backgroundLightBottom
    }

    /// Returns the appropriate card background based on dark mode
    static func cardBackground(isDarkMode: Bool) -> Color {
        isDarkMode ? cardDark : .white
    }

    /// Returns the appropriate page background based on dark mode
    static func pageBackground(isDarkMode: Bool) -> Color {
        isDarkMode ? pageBgDark : pageBgLight
    }
}
