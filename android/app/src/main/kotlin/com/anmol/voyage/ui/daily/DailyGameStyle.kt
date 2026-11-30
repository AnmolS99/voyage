package com.anmol.voyage.ui.daily

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anmol.voyage.R
import com.anmol.voyage.daily.DailyGame
import com.anmol.voyage.ui.theme.VoyagePalette

val DailyGame.icon: ImageVector
    get() = when (this) {
        DailyGame.ShortestRoute -> Icons.Rounded.Route
        DailyGame.Trivia -> Icons.Rounded.Lightbulb
        DailyGame.HotOrCold -> Icons.Rounded.LocalFireDepartment
    }

val DailyGame.badgeColor: Color
    get() = when (this) {
        DailyGame.ShortestRoute -> VoyagePalette.shortestRouteBadge
        DailyGame.Trivia -> VoyagePalette.triviaBadge
        DailyGame.HotOrCold -> VoyagePalette.hotOrColdBadge
    }

val DailyGame.symbolColor: Color
    get() = when (this) {
        DailyGame.ShortestRoute -> VoyagePalette.shortestRouteSymbol
        DailyGame.Trivia -> VoyagePalette.triviaSymbol
        DailyGame.HotOrCold -> VoyagePalette.hotOrColdSymbol
    }

@get:StringRes
val DailyGame.nameRes: Int
    get() = when (this) {
        DailyGame.ShortestRoute -> R.string.daily_game_shortest_route
        DailyGame.Trivia -> R.string.daily_game_trivia
        DailyGame.HotOrCold -> R.string.daily_game_hot_or_cold
    }

/** A game's symbol on its colored disc — iOS's `DailyGameBadge`. */
@Composable
fun DailyGameBadge(game: DailyGame, modifier: Modifier = Modifier, size: Dp = 58.dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size).background(game.badgeColor, CircleShape),
    ) {
        Icon(game.icon, contentDescription = null, tint = game.symbolColor, modifier = Modifier.size(size * 0.48f))
    }
}
