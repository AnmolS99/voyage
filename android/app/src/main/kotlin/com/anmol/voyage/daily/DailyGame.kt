package com.anmol.voyage.daily

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** The server's `daily_game` values (docs/DAILY_GAMES.md) — iOS's `DailyGame`. */
@Serializable
enum class DailyGame {
    @SerialName("shortest_route")
    ShortestRoute,

    @SerialName("trivia")
    Trivia,

    @SerialName("hot_or_cold")
    HotOrCold,
}

/** One day's puzzle for one game. Each game parses its own payload. */
@Serializable
data class DailyPuzzle(val date: String, val game: DailyGame, val payload: JsonObject)

/** A finished game, as `submit_result` takes it. */
@Serializable
data class DailyResult(
    val day: String,
    val game: DailyGame,
    val guesses: List<String>,
    @SerialName("hints_used") val hintsUsed: Int = 0,
    @SerialName("graph_version") val graphVersion: String? = null,
)
