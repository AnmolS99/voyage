package com.anmol.voyage.daily

import com.anmol.voyage.data.SharedFiles
import javax.xml.parsers.DocumentBuilderFactory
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

    private val strings: Map<String, String> = run {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(SharedFiles.file("android/app/src/main/res/values/strings.xml"))
        val nodes = document.getElementsByTagName("string")
        (0 until nodes.length).associate { i ->
            val node = nodes.item(i)
            node.attributes.getNamedItem("name").nodeValue to
                node.textContent.replace("\\'", "'").replace("\\n", "\n")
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
