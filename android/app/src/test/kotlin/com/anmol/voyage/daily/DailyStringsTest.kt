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
        assertEquals(fixture.text("done"), strings["daily_done"])
        assertEquals(fill(fixture.text("streak"), "current" to 3, "best" to 12), format("daily_streak", 3, 12))
        assertEquals(fill(fixture.text("percentile"), "percent" to 78), format("daily_percentile", 78))
        assertEquals(fill(fixture.text("players"), "players" to "12,340", "percent" to 64), format("daily_players", "12,340", 64))
        assertEquals(
            fill(fixture.text("shareText"), "game" to "Hot or Cold", "day" to "2026-11-30", "summary" to "Solved in 2"),
            format("daily_share_text", "Hot or Cold", "2026-11-30", "Solved in 2"),
        )
        assertEquals(fill(fixture.text("countdown"), "hours" to 5, "minutes" to 12), format("daily_countdown", 5, 12))
        assertEquals(fill(fixture.text("countdownMinutes"), "minutes" to 1), format("daily_countdown_minutes", 1))
    }

    @Test
    fun `Hot or Cold matches the fixture`() {
        val hotOrCold = fixture.getValue("hotOrCold").jsonObject
        assertEquals(hotOrCold.text("prompt"), strings["daily_hot_or_cold_prompt"])
        assertEquals(hotOrCold.text("start"), strings["daily_hot_or_cold_start"])
        assertEquals(hotOrCold.text("confirm"), strings["challenge_tap_to_confirm"])
        assertEquals(hotOrCold.text("giveUp"), strings["daily_hot_or_cold_give_up"])
        assertEquals(hotOrCold.text("giveUpTitle"), strings["daily_hot_or_cold_give_up_title"])
        assertEquals(hotOrCold.text("giveUpMessage"), strings["daily_hot_or_cold_give_up_message"])
        assertEquals(hotOrCold.text("keepPlaying"), strings["daily_hot_or_cold_keep_playing"])
        assertEquals(hotOrCold.text("neighbour"), strings["daily_hot_or_cold_neighbour"])
        assertEquals(fill(hotOrCold.text("km"), "km" to "554"), format("daily_hot_or_cold_km", "554"))
        assertEquals(fill(hotOrCold.text("itWas"), "country" to "Peru"), format("daily_hot_or_cold_it_was", "Peru"))
        listOf("found" to "daily_hot_or_cold_found", "gaveUp" to "daily_hot_or_cold_gave_up").forEach { (key, name) ->
            val expected = hotOrCold.getValue(key).jsonObject
            val items = plurals.getValue(name)
            assertEquals(fill(expected.text("one"), "n" to 1), String.format(items.getValue("one"), 1))
            assertEquals(fill(expected.text("other"), "n" to 4), String.format(items.getValue("other"), 4))
        }
    }

    @Test
    fun `Shortest Route matches the fixture`() {
        val route = fixture.getValue("shortestRoute").jsonObject
        assertEquals(fill(route.text("prompt"), "start" to "Portugal", "end" to "Poland"), format("daily_shortest_route_prompt", "Portugal", "Poland"))
        assertEquals(route.text("placeholder"), strings["daily_shortest_route_placeholder"])
        assertEquals(route.text("perfect"), strings["daily_shortest_route_perfect"])
        assertEquals(fill(route.text("over"), "n" to 2), format("daily_shortest_route_over", 2))
        assertEquals(route.text("outOfGuesses"), strings["daily_shortest_route_out_of_guesses"])
        assertEquals(fill(route.text("alreadyGuessed"), "country" to "Spain"), format("daily_shortest_route_already_guessed", "Spain"))
        assertEquals(fill(route.text("startOrEnd"), "country" to "Poland"), format("daily_shortest_route_start_or_end", "Poland"))
        assertEquals(fill(route.text("unknown"), "name" to "Atlantis"), format("daily_shortest_route_unknown", "Atlantis"))
        assertEquals(route.text("nextCountry"), strings["daily_shortest_route_next_country"])
        assertEquals(route.text("allOutlines"), strings["daily_shortest_route_all_outlines"])
        assertEquals(route.text("initials"), strings["daily_shortest_route_initials"])
        listOf("guessesLeft" to "daily_shortest_route_guesses_left", "hintsUsed" to "daily_shortest_route_hints_used").forEach { (key, name) ->
            val expected = route.getValue(key).jsonObject
            val items = plurals.getValue(name)
            assertEquals(fill(expected.text("one"), "n" to 1), String.format(items.getValue("one"), 1))
            assertEquals(fill(expected.text("other"), "n" to 4), String.format(items.getValue("other"), 4))
        }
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
