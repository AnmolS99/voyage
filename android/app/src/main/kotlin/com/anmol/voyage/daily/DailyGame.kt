package com.anmol.voyage.daily

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * The server's `daily_game` values (docs/DAILY_GAMES.md) — iOS's `DailyGame` — in
 * the order the Daily tab lists them.
 */
@Serializable
enum class DailyGame {
    @SerialName("trivia")
    Trivia,

    @SerialName("shortest_route")
    ShortestRoute,

    @SerialName("hot_or_cold")
    HotOrCold,
    ;

    /** The server's name for it, as iOS's raw value. */
    val serialName: String get() = serializer().descriptor.getElementName(ordinal)

    /** Its page under myvoyage.app/daily. */
    val slug: String get() = serialName.replace('_', '-')
}

/** One day's puzzle for one game. Each game parses its own payload. */
@Serializable
data class DailyPuzzle(val date: String, val game: DailyGame, val payload: JsonObject)

/** How a finished game went, as `submit_result` scores it: lower is better — iOS's `DailyOutcome`. */
@Serializable
data class DailyOutcome(val score: Int, val solved: Boolean)

/** One of the player's results as the server keeps it (`daily_results`). */
@Serializable
data class DailyRecordedResult(val date: String, val game: DailyGame, val score: Int, val solved: Boolean) {
    val outcome: DailyOutcome get() = DailyOutcome(score, solved)
}

/** A finished game, as `submit_result` takes it. */
@Serializable
data class DailyResult(
    val day: String,
    val game: DailyGame,
    val guesses: List<String>,
    @SerialName("hints_used") val hintsUsed: Int = 0,
    @SerialName("graph_version") val graphVersion: String? = null,
)
