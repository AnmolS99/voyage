package com.anmol.voyage.daily

import com.anmol.voyage.data.SharedFiles
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * What the Daily tab says matches `shared/fixtures/daily/strings.json`, as iOS's
 * `DailyStringsTests` checks too.
 */
class DailyStringsTest {

    private val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(SharedFiles.file("android/app/src/main/res/values/strings.xml"))

    private fun text(node: Node) = node.textContent.replace("\\'", "'").replace("\\n", "\n")

    private fun nodes(tag: String): List<Element> = document.getElementsByTagName(tag).let { list ->
        (0 until list.length).map { list.item(it) as Element }
    }

    private val strings: Map<String, String> = nodes("string").associate { it.getAttribute("name") to text(it) }

    /** Each `<plurals>`, by name, then quantity. */
    private val plurals: Map<String, Map<String, String>> = nodes("plurals").associate { plural ->
        val items = plural.getElementsByTagName("item")
        plural.getAttribute("name") to (0 until items.length).associate {
            val item = items.item(it) as Element
            item.getAttribute("quantity") to text(item)
        }
    }

    private val fixture = Json.parseToJsonElement(
        SharedFiles.file("shared/fixtures/daily/strings.json").readText(),
    ).jsonObject

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private fun fill(template: String, vararg values: Pair<String, Any>) =
        values.fold(template) { text, (key, value) -> text.replace("{$key}", "$value") }

    private fun format(key: String, vararg args: Any) = String.format(strings.getValue(key), *args)

    @Test
    fun `the Daily tab matches the fixture`() {
        val games = fixture.getValue("games").jsonObject
        DailyGame.entries.forEach {
            assertEquals(games.text(it.serialName), strings["daily_game_${it.serialName}"])
        }
        assertEquals(fixture.text("title"), strings["destination_daily"])
        assertEquals(fixture.text("notStarted"), strings["daily_not_started"])
        assertEquals(fixture.text("inProgress"), strings["daily_in_progress"])
        assertEquals(fixture.text("unavailable"), strings["daily_unavailable"])
        assertEquals(fixture.text("locked"), strings["daily_locked"])
        assertEquals(fixture.text("toast"), strings["daily_toast"])
        assertEquals(fixture.text("share"), strings["daily_share"])
        assertEquals(fixture.text("readMore"), strings["daily_read_more"])
        assertEquals(fixture.text("outOfGuesses"), strings["daily_out_of_guesses"])
        assertEquals(fill(fixture.text("alreadyGuessed"), "country" to "Spain"), format("daily_already_guessed", "Spain"))
        assertEquals(fill(fixture.text("unknownCountry"), "name" to "Atlantis"), format("daily_unknown_country", "Atlantis"))
        assertEquals(fill(fixture.text("itWas"), "answer" to "Peru"), format("daily_it_was", "Peru"))
        assertEquals(fixture.text("revealAnswer"), strings["daily_reveal_answer"])
        assertEquals(fixture.text("revealTitle"), strings["daily_reveal_title"])
        assertEquals(fixture.text("revealMessage"), strings["daily_reveal_message"])
        assertEquals(fixture.text("keepPlaying"), strings["daily_keep_playing"])
        assertEquals(fixture.text("gaveUp"), strings["daily_gave_up"])
        assertPlural(fixture.getValue("gaveUpAfter").jsonObject, "daily_gave_up_after")
        assertPlural(fixture.getValue("guessesLeft").jsonObject, "daily_guesses_left")
        assertPlural(fixture.getValue("streak").jsonObject, "daily_streak")
        assertEquals(fill(fixture.text("betterThan"), "percent" to 12), format("daily_better_than", 12))
        assertEquals(fill(fixture.text("players"), "players" to "12,340", "percent" to 64), format("daily_players", "12,340", 64))
        DailyGame.entries.forEach { game ->
            val name = games.text(game.serialName)
            assertEquals(
                fill(fixture.text("shareText"), "game" to name, "gameId" to game.serialName, "day" to "2026-11-30", "summary" to "Solved in 2"),
                format("daily_share_text", name, "2026-11-30", "Solved in 2", game.serialName),
            )
        }
        assertEquals(fill(fixture.text("countdown"), "hours" to 5, "minutes" to 12), format("daily_countdown", 5, 12))
        assertEquals(fill(fixture.text("countdownMinutes"), "minutes" to 1), format("daily_countdown_minutes", 1))
    }

    @Test
    fun `Hot or Cold matches the fixture`() {
        val hotOrCold = fixture.getValue("hotOrCold").jsonObject
        assertEquals(hotOrCold.text("prompt"), strings["daily_hot_or_cold_prompt"])
        assertEquals(hotOrCold.text("start"), strings["daily_hot_or_cold_start"])
        assertEquals(hotOrCold.text("confirm"), strings["challenge_tap_to_confirm"])
        assertEquals(hotOrCold.text("neighbour"), strings["daily_hot_or_cold_neighbour"])
        assertEquals(fill(hotOrCold.text("km"), "km" to "554"), format("daily_hot_or_cold_km", "554"))
        assertPlural(hotOrCold.getValue("found").jsonObject, "daily_hot_or_cold_found")
    }

    @Test
    fun `Shortest Route matches the fixture`() {
        val route = fixture.getValue("shortestRoute").jsonObject
        assertEquals(fill(route.text("prompt"), "start" to "Portugal", "end" to "Poland"), format("daily_shortest_route_prompt", "Portugal", "Poland"))
        assertEquals(fill(route.text("flagPrompt"), "start" to "🇵🇹", "end" to "🇵🇱"), format("daily_shortest_route_flag_prompt", "🇵🇹", "🇵🇱"))
        assertEquals(route.text("placeholder"), strings["daily_shortest_route_placeholder"])
        assertEquals(route.text("perfect"), strings["daily_shortest_route_perfect"])
        assertEquals(fill(route.text("over"), "n" to 2), format("daily_shortest_route_over", 2))
        assertEquals(fill(route.text("startOrEnd"), "country" to "Poland"), format("daily_shortest_route_start_or_end", "Poland"))
        assertEquals(route.text("nextCountry"), strings["daily_shortest_route_next_country"])
        assertEquals(route.text("allOutlines"), strings["daily_shortest_route_all_outlines"])
        assertEquals(route.text("initials"), strings["daily_shortest_route_initials"])
        assertPlural(route.getValue("hintsUsed").jsonObject, "daily_shortest_route_hints_used")
        assertEquals(route.text("resultPerfect"), strings["daily_shortest_route_result_perfect"])
        assertPlural(route.getValue("extraGuesses").jsonObject, "daily_shortest_route_extra_guesses")
        assertEquals(fill(route.text("noExtraGuesses"), "hints" to "2 hints used"), format("daily_shortest_route_no_extra_guesses", "2 hints used"))
        assertEquals(route.text("someHintsUsed"), strings["daily_shortest_route_some_hints_used"])
        assertEquals(
            fill(route.text("extraGuessesAndHints"), "guesses" to "1 extra guess", "hints" to "1 hint used"),
            format("daily_shortest_route_extra_guesses_and_hints", "1 extra guess", "1 hint used"),
        )
    }

    @Test
    fun `Trivia matches the fixture`() {
        val trivia = fixture.getValue("trivia").jsonObject
        assertEquals(trivia.text("countryPlaceholder"), strings["daily_trivia_country_placeholder"])
        assertEquals(trivia.text("capitalPlaceholder"), strings["daily_trivia_capital_placeholder"])
        assertEquals(fill(trivia.text("unknownCapital"), "name" to "Atlantis"), format("daily_trivia_unknown_capital", "Atlantis"))
        assertEquals(trivia.text("showHint"), strings["daily_trivia_show_hint"])
        assertEquals(trivia.text("hintLocked"), strings["daily_trivia_hint_locked"])
        assertEquals(trivia.text("hintUsed"), strings["daily_trivia_hint_used"])
        assertPlural(trivia.getValue("solved").jsonObject, "daily_trivia_solved")
    }

    private fun assertPlural(expected: JsonObject, name: String) {
        val items = plurals.getValue(name)
        assertEquals(fill(expected.text("one"), "n" to 1), String.format(items.getValue("one"), 1))
        assertEquals(fill(expected.text("other"), "n" to 4), String.format(items.getValue("other"), 4))
    }

    @Test
    fun `the countdown rounds up to the minute`() {
        fixture.getValue("countdownVectors").jsonArray.forEach {
            val vector = it.jsonObject
            val text = DailyCountdown.text(
                vector.getValue("seconds").jsonPrimitive.doubleOrNull!!,
                hoursAndMinutes = { h, m -> format("daily_countdown", h, m) },
                minutesOnly = { m -> format("daily_countdown_minutes", m) },
            )
            assertEquals(vector.text("text"), text)
        }
    }
}
