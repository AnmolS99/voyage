package com.anmol.voyage.daily

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.anmol.voyage.data.CountryGraph
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Shortest Route's rules (#206) — iOS's `ShortestRouteGame`: get from the start to
 * the end through neighbouring countries in as few guesses as possible. Everything
 * about routes comes from [CountryGraph.borderCrossings], never a route search.
 * Pinned by `shared/fixtures/daily/shortest_route.json`.
 *
 * [resumed], [resumedHints] and [resumedReveal] restore a game in progress.
 */
class ShortestRouteGame(
    val puzzle: Puzzle,
    private val graph: CountryGraph,
    resumed: List<String> = emptyList(),
    resumedHints: Int = 0,
    resumedReveal: String? = null,
) {
    /** [shortest] is the countries in between on a shortest route, as the server scores it. */
    data class Puzzle(val start: String, val end: String, val shortest: Int) {
        companion object {
            fun of(puzzle: DailyPuzzle): Puzzle? {
                val start = (puzzle.payload["start"] as? JsonPrimitive)?.contentOrNull ?: return null
                val end = (puzzle.payload["end"] as? JsonPrimitive)?.contentOrNull ?: return null
                val shortest = (puzzle.payload["shortest"] as? JsonPrimitive)?.intOrNull ?: return null
                return Puzzle(start, end, shortest)
            }
        }
    }

    /** Each one usable once. [bit] is its bit of `hintsUsed`, as the server takes it. */
    enum class Hint(val bit: Int) { NextCountry(1), AllOutlines(2), Initials(4) }

    sealed interface Entry {
        /** [detour] is the guess's [ShortestRouteGame.detour]. */
        data class Guessed(val detour: Int) : Entry
        data object Solved : Entry
        data object OutOfGuesses : Entry

        /** Refused without costing a guess. */
        data class Rejected(val why: Rejection) : Entry
    }

    enum class Rejection { Unknown, AlreadyGuessed, StartOrEnd, GameOver }

    var guesses: List<String> by mutableStateOf(emptyList())
        private set
    var hintsUsed: Int by mutableStateOf(resumedHints)
        private set

    /** The country the next-country hint showed, kept so a resumed game shows the same one. */
    var revealed: String? by mutableStateOf(resumedReveal)
        private set
    var outcome: DailyOutcome? by mutableStateOf(null)
        private set

    val budget: Int get() = puzzle.shortest + SPARE_GUESSES
    val guessesLeft: Int get() = budget - guesses.size

    init {
        resumed.forEach(::guess)
    }

    fun hasUsed(hint: Hint): Boolean = hintsUsed and hint.bit != 0

    fun guess(code: String): Entry {
        if (outcome != null) return Entry.Rejected(Rejection.GameOver)
        if (graph.borderCrossings(code, code) != 0) return Entry.Rejected(Rejection.Unknown)
        if (code == puzzle.start || code == puzzle.end) return Entry.Rejected(Rejection.StartOrEnd)
        if (code in guesses) return Entry.Rejected(Rejection.AlreadyGuessed)

        guesses = guesses + code
        if (connects(guesses)) {
            outcome = DailyOutcome(score(maxOf(guesses.size - puzzle.shortest, 0), hintsUsed), solved = true)
            return Entry.Solved
        }
        if (guesses.size >= budget) {
            outcome = DailyOutcome(score(guesses.size - puzzle.shortest, hintsUsed), solved = false)
            return Entry.OutOfGuesses
        }
        return Entry.Guessed(detour(code))
    }

    /**
     * Marks [hint] used. The next-country hint also picks its country, or does
     * nothing when every country of the route is found.
     */
    fun use(hint: Hint): Boolean {
        if (outcome != null || hasUsed(hint)) return false
        if (hint == Hint.NextCountry) revealed = nextCountry ?: return false
        hintsUsed = hintsUsed or hint.bit
        return true
    }

    val canGiveUp: Boolean get() = outcome == null

    /** Ends the game unsolved. */
    fun giveUp(): DailyOutcome? {
        if (!canGiveUp) return null
        hintsUsed = hintsUsed or REVEALED_ANSWER_BIT
        return DailyOutcome(score(maxOf(guesses.size - puzzle.shortest, 0), hintsUsed), solved = false).also { outcome = it }
    }

    /** Whether [code] is on some shortest route from start to end (both ends included). */
    fun isOnRoute(code: String): Boolean = extraCountries(code) == 0

    /**
     * How many more countries the shortest route through [code] needs than a
     * shortest route, capped at [MAX_DETOUR]: 0 on one, [MAX_DETOUR] when there is none.
     */
    fun detour(code: String): Int = minOf(extraCountries(code) ?: MAX_DETOUR, MAX_DETOUR)

    private fun extraCountries(via: String): Int? {
        val total = graph.borderCrossings(puzzle.start, puzzle.end) ?: return null
        val fromStart = graph.borderCrossings(puzzle.start, via) ?: return null
        val toEnd = graph.borderCrossings(via, puzzle.end) ?: return null
        return fromStart + toEnd - total
    }

    /**
     * The countries in between on the shortest route through the most guessed
     * countries, start's side first; a tie takes the earliest country by ISO code.
     */
    val route: List<String>
        get() {
            val found = guesses.toSet()
            val best = HashMap<String, Pair<Int, List<String>>>()

            fun bestFrom(code: String): Pair<Int, List<String>> {
                if (code == puzzle.end) return 0 to emptyList()
                best[code]?.let { return it }
                val step = (graph.borderCrossings(puzzle.start, code) ?: 0) + 1
                var top: Pair<Int, List<String>>? = null
                for (next in graph.neighbors(code)) {
                    if (!isOnRoute(next) || graph.borderCrossings(puzzle.start, next) != step) continue
                    val rest = bestFrom(next)
                    val count = rest.first + if (next in found) 1 else 0
                    if (count > (top?.first ?: -1)) top = count to listOf(next) + rest.second
                }
                return (top ?: (0 to emptyList())).also { best[code] = it }
            }

            return bestFrom(puzzle.start).second.dropLast(1)
        }

    val revealRoute: List<String> get() = listOf(puzzle.start) + (foundRoute ?: route) + puzzle.end

    /**
     * The countries in between on the shortest chain of neighbours the guesses
     * make from start to end, start's side first; a tie takes the earliest country
     * by ISO code. Null until the guesses connect them.
     */
    val foundRoute: List<String>?
        get() {
            val allowed = guesses.toSet() + puzzle.start + puzzle.end
            val distance = hashMapOf(puzzle.end to 0)
            var frontier = listOf(puzzle.end)
            while (frontier.isNotEmpty()) {
                val next = mutableListOf<String>()
                for (code in frontier) {
                    for (neighbor in graph.neighbors(code)) {
                        if (neighbor in allowed && neighbor !in distance) {
                            distance[neighbor] = distance.getValue(code) + 1
                            next += neighbor
                        }
                    }
                }
                frontier = next
            }
            var steps = distance[puzzle.start] ?: return null
            var code = puzzle.start
            val path = mutableListOf<String>()
            while (steps > 1) {
                steps -= 1
                code = graph.neighbors(code).filter { distance[it] == steps }.minOrNull() ?: return null
                path += code
            }
            return path
        }

    /** What the next-country hint shows: the route's first country not guessed yet. */
    val nextCountry: String? get() = route.firstOrNull { it !in guesses }

    /** The hint's country while it is still to be guessed, which the globe marks. */
    val hinted: String? get() = revealed?.takeIf { it !in guesses }

    /** Whether [codes], with the start and end, hold a chain of neighbours from one to the other. */
    private fun connects(codes: List<String>): Boolean {
        val allowed = codes.toSet() + puzzle.start + puzzle.end
        val reached = mutableSetOf(puzzle.start)
        val frontier = ArrayDeque(listOf(puzzle.start))
        while (frontier.isNotEmpty()) {
            for (next in graph.neighbors(frontier.removeLast())) {
                if (next in allowed && reached.add(next)) frontier.addLast(next)
            }
        }
        return puzzle.end in reached
    }

    companion object {
        /** Guesses allowed beyond the shortest route; the server's `spare`. */
        const val SPARE_GUESSES = 5

        /** The highest [detour]: three extra countries, or more, or no route at all. */
        const val MAX_DETOUR = 3
        val SHARE_MARKS = listOf("🟩", "🟨", "🟧", "🟥")
        const val HINT_MARK = "💡"

        /** The bit of [hintsUsed] that tells the server the player gave up. */
        const val REVEALED_ANSWER_BIT = 8

        /** The shortest route with no hints. With a hint the same game scores 1, "+0". */
        const val PERFECT = 0

        /** As the server scores it: [PERFECT], or the guesses beyond the shortest route plus one. */
        fun score(extraGuesses: Int, hintsUsed: Int): Int =
            if (extraGuesses == 0 && hintsUsed == 0) PERFECT else extraGuesses + 1

        fun extraGuesses(score: Int): Int = score - 1

        /** Whether an unsolved game ended with guesses left. */
        fun gaveUp(outcome: DailyOutcome): Boolean = !outcome.solved && extraGuesses(outcome.score) < SPARE_GUESSES

        /** [hints] is how many were used, null when the game was played on another device. */
        fun resultLine(outcome: DailyOutcome, hints: Int?): ResultLine = when {
            gaveUp(outcome) -> ResultLine.GaveUp
            !outcome.solved -> ResultLine.OutOfGuesses
            outcome.score == PERFECT -> ResultLine.Perfect
            else -> ResultLine.Extra(extraGuesses(outcome.score), hints?.takeIf { it > 0 })
        }

        fun hintCount(hintsUsed: Int): Int = Hint.entries.count { hintsUsed and it.bit != 0 }

        /** The first letters of the words in [name] that start with a capital: "DRC". */
        fun initials(name: String): String =
            name.split(' ', '-').mapNotNull { it.firstOrNull() }.filter { it.isUpperCase() }.joinToString("")

        /** [score], then a mark per guess by its detour, and a bulb per hint. */
        fun shareSummary(score: String, puzzle: Puzzle, guesses: List<String>, hintsUsed: Int, graph: CountryGraph): String {
            val game = ShortestRouteGame(puzzle, graph)
            val marks = guesses.joinToString("") { SHARE_MARKS[game.detour(it)] }
            val hints = HINT_MARK.repeat(hintCount(hintsUsed))
            val line = listOf(marks, hints).filter { it.isNotEmpty() }.joinToString(" ")
            return if (line.isEmpty()) score else "$score\n$line"
        }
    }
}

/** The result screen's line under the route — iOS `ShortestRouteGame.ResultLine`. */
sealed interface ResultLine {
    data object Perfect : ResultLine
    data object OutOfGuesses : ResultLine
    data object GaveUp : ResultLine

    /** [hints] is null when none were used, or this device doesn't know. */
    data class Extra(val guesses: Int, val hints: Int?) : ResultLine
}
