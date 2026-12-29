package com.anmol.voyage.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Centralized color palette for the app — the Android counterpart of the iOS
 * `AppColors` enum (`ios/voyage/ColorPalette.swift`).
 *
 * Every value here is the exact same color as its iOS twin (the iOS file stores
 * fractional sRGB components; the hex literals below are those components
 * scaled to 8 bits). Colors are defined once here and referenced throughout the
 * codebase — never hardcode a hex value elsewhere, and when a color changes on
 * one platform, change it on the other in the same PR.
 *
 * Country-status colors (land / visited / wishlist / selected variants) are
 * *semantic*: they must never be replaced by Material You dynamic colors, which
 * apply to app chrome only. See [VoyageTheme].
 *
 * Note on ordering: colors that derive from another color are declared after it,
 * because properties of a Kotlin object initialize in declaration order.
 */
object VoyagePalette {
    val postcardAccent = Color(0xFF88401F)
    val postcardShade = Color(0xFF0C0F1E)


    // region UI button colors

    /** Primary button color — warm orange #D98C59 */
    val buttonColor = Color(0xFFD98C59)

    /** Visited/success button green */
    val buttonVisited = Color(0xFF4CB266)

    // endregion

    // region Map/globe colors

    /** Ocean blue — #2F86A6 */
    val ocean = Color(0xFF2F86A6)

    /** Land green (unvisited) — #34BE82 */
    val land = Color(0xFF34BE82)

    /** Land when selected (brighter green) */
    val landSelected = Color(0xFF73D999)

    /** Visited yellow — #F2F013 */
    val visited = Color(0xFFF2F013)

    /** Visited when selected (brighter yellow) */
    val visitedSelected = Color(0xFFFFFF4C)

    /** Wishlist purple */
    val wishlist = Color(0xFF9966CC)

    /** Wishlist when selected (brighter purple) */
    val wishlistSelected = Color(0xFFBF8CF2)

    /** Ocean for the flat map view (slightly darker than the globe's) */
    val oceanMap = Color(0xFF31739B)

    /** Dark mode ocean */
    val oceanDark = Color(0xFF1A2640)

    /** Capital seal marker — reuses the theme orange, as on iOS */
    val capitalMarker = buttonColor

    /**
     * Ink rim around the capital seal, lifting it off the country fill — the
     * warm brown of light-mode text, like the app icon's ink line.
     */
    val capitalMarkerOutline: Color get() = textPrimaryLight

    /** Cream star cut out of the capital seal's centre */
    val capitalMarkerInset = Color(0xFFFFF7EC)

    // endregion

    // region Background colors

    /** Light mode warm gradient top */
    val backgroundLightTop = Color(0xFFFAF5ED)

    /** Light mode warm gradient bottom */
    val backgroundLightBottom = Color(0xFFF2E8DE)

    /** Dark mode card/panel background */
    val cardDark = Color(0xFF333340)

    /** Dark mode secondary background */
    val cardDarkSecondary = Color(0xFF262633)

    /** Light mode track/divider */
    val trackLight = Color(0xFFE6E0D9)

    /** Dark mode track/divider */
    val trackDark = Color(0xFF40404C)

    /** Close button background (dark mode) */
    val closeButtonDark = Color(0xFF4C4C59)

    /** Close button background (light mode) */
    val closeButtonLight = Color(0xFFE6E6E6)

    /** Page background (dark mode) */
    val pageBgDark = Color(0xFF1A1A1F)

    /** Page background (light mode) */
    val pageBgLight = Color(0xFFF5F2ED)

    // endregion

    // region Text colors

    /** Primary text (light mode) — warm brown */
    val textPrimaryLight = Color(0xFF33261A)

    /** Secondary text (light mode) */
    val textSecondaryLight = Color(0xFF66594C)

    /** Tertiary text (light mode) */
    val textTertiaryLight = Color(0xFF786B5E)

    /** Muted (light mode) — icons, chevrons and disabled states at 3:1; readable text uses textTertiary */
    val textMutedLight = Color(0xFF918578)

    /** Secondary text (dark mode) */
    val textSecondaryDark = Color(0xFFB2B2BF)

    /** Tertiary text (dark mode) */
    val textTertiaryDark = Color(0xFF9E9EAB)

    /** Muted (dark mode) — icons, chevrons and disabled states at 3:1; readable text uses textTertiary */
    val textMutedDark = Color(0xFF858591)

    /** Close button text (light mode) */
    val closeButtonText = Color(0xFF4C4C4C)

    /** Badge text (dark mode) */
    val badgeTextDark = Color(0xFFCCCCD9)

    /** Badge text (light mode) */
    val badgeTextLight = Color(0xFF4C4033)

    // endregion

    // region Progress bar colors

    /** Progress gradient (dark mode) */
    val progressDarkStart = Color(0xFF8066CC)
    val progressDarkEnd = Color(0xFF9980E6)

    /** Progress gradient (light mode) */
    val progressLightStart = Color(0xFFD9804C)
    val progressLightEnd = Color(0xFFF29966)

    // endregion

    // region Challenge game colors

    /** Correct guess fill (deep green, distinct from unvisited land) */
    val challengeCorrect = Color(0xFF1A8C40)

    /** Missed country fill and wrong-guess/reveal banners */
    val challengeWrong = Color(0xFFD94033)

    /**
     * Hot or Cold: a guess's fill by heat step (`HotOrColdGame.step`), neighbours
     * deep red, warming down through orange and yellow to blue for the far side of
     * the world.
     */
    val heat = listOf(
        Color(0xFFA11D1D),
        Color(0xFFD63A2A),
        Color(0xFFEE6A2C),
        Color(0xFFF59A3A),
        Color(0xFFE9D27A),
        Color(0xFF9CC3DE),
        Color(0xFF5E86B8),
    )

    /** Hot or Cold's answer, once found or given up. */
    val hotOrColdAnswer = challengeCorrect

    /**
     * Shortest Route: a guess's fill by its steps from a shortest route
     * (`ShortestRouteGame.distance`) — on one green, one step off yellow, two
     * orange, further red.
     */
    val route = listOf(Color(0xFF39D6A0), Color(0xFFFFD166), Color(0xFFFF945C), Color(0xFFFF647C))
    val routeEnds = Color(0xFFFFE2B8)
    val gameLand = Color(0xFFB9A88A)
    val gameOcean = Color(0xFF2A6173)
    val gameGrid = Color(0xFF447988)

    /**
     * Confetti for a new best. iOS draws it in SwiftUI's system colors (`.red`,
     * `.orange`, … `.cyan`), which are these in light mode.
     */
    val confetti = listOf(
        Color(0xFFFF3B30),
        Color(0xFFFF9500),
        Color(0xFFFFCC00),
        Color(0xFF34C759),
        Color(0xFF007AFF),
        Color(0xFFAF52DE),
        Color(0xFFFF2D55),
        Color(0xFF32ADE6),
    )

    // endregion

    // region Medal colors (achievement medals)

    /** Bronze face gradient (bronze medal) */
    val medalBronzeCenter = Color(0xFFD98F4C)
    val medalBronzeEdge = Color(0xFF8C5426)
    val medalBronzeRim = Color(0xFF73421A)

    /** Gold face gradient (gold medal) */
    val medalGoldCenter = Color(0xFFFFDE6B)
    val medalGoldEdge = Color(0xFFC78F26)
    val medalGoldRim = Color(0xFFA6731A)

    /** Silver face gradient (silver medal) */
    val medalSilverCenter = Color(0xFFD1D1D6)
    val medalSilverEdge = Color(0xFF8C8C94)
    val medalSilverRim = Color(0xFF73737A)

    /**
     * A medal not yet earned: one flat dark coin with the symbol a darker
     * silhouette on it, like a locked character in a game.
     */
    val medalShadowFace = Color(0xFF4C4C54)
    val medalShadowSymbol = Color(0xFF2B2B30)

    /**
     * Progress ring, ticks and percentage per medal tier. Silver and gold use
     * their coins' edge color; bronze is a shade browner than its coin, so it
     * does not read as the theme orange ([buttonColor]) of a ring short of
     * bronze.
     */
    val medalBronzeAccent = Color(0xFFB0703B)
    val medalSilverAccent = medalSilverEdge

    /**
     * Silver and gold text and beams on a light background, where the coins'
     * own edge colors are too pale to read. iOS's medal overlay sits on a light blur in
     * light mode and uses it; Android's always has a dark scrim, so this is
     * kept for parity with `AppColors`.
     */
    val medalSilverInk = Color(0xFF666673)
    val medalGoldInk = Color(0xFF8C610D)
    val medalGoldAccent = medalGoldEdge

    // endregion

    // region Trophy colors (challenge trophies)

    /** Trophy gradients reuse the medal palette */
    val trophyBronzeLight = medalBronzeCenter
    val trophyBronzeDark = medalBronzeEdge
    val trophySilverLight = medalSilverCenter
    val trophySilverDark = medalSilverEdge
    val trophyGoldLight = medalGoldCenter
    val trophyGoldDark = medalGoldEdge

    // endregion

    // region Journey art

    /** The strip behind the dock's card, a tone apart from it */
    val dockLedgeDark = Color(0xFF40404D)
    val dockLedgeLight = Color(0xFFEFE2D6)

    /**
     * The place button over the Journey art: a faint dark glass that reads on
     * both the day and the night painting without drawing the eye.
     */
    val journeyChipBackground = Color(0x52000000)
    val journeyChipContent = Color(0xEBFFFFFF)

    // endregion

    // region Account setup

    /** The daily games on the account setup screen: a badge and its symbol each. */
    val shortestRouteBadge = Color(0xFFF5C4B3)
    val shortestRouteSymbol = Color(0xFF712B13)
    val triviaBadge = Color(0xFFFAC775)
    val triviaSymbol = Color(0xFF633806)
    val hotOrColdBadge = Color(0xFFF0997B)
    val hotOrColdSymbol = Color(0xFF4A1B0C)
    /** What an online account sends (teal) and never sends (gray). */
    val sentChipLight = Color(0xFFE1F5EE)
    val sentChipTextLight = Color(0xFF085041)
    val sentChipDark = Color(0xFF085041)
    val sentChipTextDark = Color(0xFF9FE1CB)
    val notSentChipLight = Color(0xFFF1EFE8)
    val notSentChipTextLight = Color(0xFF444441)
    /** A display name the server has accepted. */
    val nameAcceptedLight = Color(0xFF3B6D11)
    val nameAcceptedDark = Color(0xFF97C459)
    /** A display name the server has refused. */
    val nameRejectedLight = Color(0xFFA32D2D)
    val nameRejectedDark = Color(0xFFF09595)

    fun sentChip(isDark: Boolean): Pair<Color, Color> =
        if (isDark) sentChipDark to sentChipTextDark else sentChipLight to sentChipTextLight

    fun notSentChip(isDark: Boolean): Pair<Color, Color> =
        if (isDark) trackDark to textSecondaryDark else notSentChipLight to notSentChipTextLight

    fun nameAccepted(isDark: Boolean): Color = if (isDark) nameAcceptedDark else nameAcceptedLight

    fun nameRejected(isDark: Boolean): Color = if (isDark) nameRejectedDark else nameRejectedLight

    // endregion

    // region Daily

    /** A daily game's card on the hub: outline, status and icon (`DailyCardMark`). */
    fun dailySolved(isDark: Boolean): Color = if (isDark) buttonVisited else challengeCorrect

    val dailyFailed = challengeWrong
    val dailyInProgress = buttonColor

    // endregion

    // region Dark-mode helpers (mirror the iOS helper functions)

    fun textPrimary(isDark: Boolean): Color = if (isDark) Color.White else textPrimaryLight

    fun textSecondary(isDark: Boolean): Color = if (isDark) textSecondaryDark else textSecondaryLight

    fun textTertiary(isDark: Boolean): Color = if (isDark) textTertiaryDark else textTertiaryLight

    fun textMuted(isDark: Boolean): Color = if (isDark) textMutedDark else textMutedLight

    fun track(isDark: Boolean): Color = if (isDark) trackDark else trackLight

    fun dockLedge(isDark: Boolean): Color = if (isDark) dockLedgeDark else dockLedgeLight

    fun postcardAccent(isDark: Boolean): Color = if (isDark) buttonColor else postcardAccent

    fun postcardPaper(isDark: Boolean): Color = if (isDark) cardDark else backgroundLightTop

    fun postcardFooter(isDark: Boolean): Color = if (isDark) trackDark else backgroundLightBottom

    fun cardBackground(isDark: Boolean): Color = if (isDark) cardDark else Color.White

    fun pageBackground(isDark: Boolean): Color = if (isDark) pageBgDark else pageBgLight

    // endregion
}
