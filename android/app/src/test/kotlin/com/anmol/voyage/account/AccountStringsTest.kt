package com.anmol.voyage.account

import com.anmol.voyage.data.SharedFiles
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The account screens say what `shared/fixtures/account_disclosure.json` says,
 * as iOS's `AccountStrings` must too (`UserAccountTests`).
 */
class AccountStringsTest {

    private val strings: Map<String, String> = run {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(SharedFiles.file("android/app/src/main/res/values/strings.xml"))
        val nodes = document.getElementsByTagName("string")
        (0 until nodes.length).associate { i ->
            val node = nodes.item(i)
            node.attributes.getNamedItem("name").nodeValue to
                node.textContent.replace("\\'", "'").replace("\\\"", "\"")
        }
    }

    private val fixture = Json.parseToJsonElement(
        SharedFiles.file("shared/fixtures/account_disclosure.json").readText(),
    ).jsonObject

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
    private fun JsonObject.texts(key: String) = (getValue(key) as JsonArray).map { it.jsonPrimitive.content }

    @Test
    fun `the setup screen matches the fixture`() {
        assertEquals(fixture.text("title"), strings["account_title"])
        assertEquals(fixture.text("intro"), strings["account_intro"])
        assertEquals(fixture.text("accountNote"), strings["account_note"])
        assertEquals(fixture.text("storedTitle"), strings["account_stored_title"])
        assertEquals(fixture.text("sentTitle"), strings["account_sent_title"])
        assertEquals(fixture.texts("sent"), (1..3).map { strings["account_sent_$it"] })
        assertEquals(fixture.text("notSentTitle"), strings["account_not_sent_title"])
        assertEquals(fixture.texts("notSent"), (1..3).map { strings["account_not_sent_$it"] })
        assertEquals(fixture.text("syncAndroid"), strings["account_sync"])
        assertEquals(fixture.text("nameLabel"), strings["account_name_label"])
        assertEquals(fixture.text("nameAccepted"), strings["account_name_accepted"])
        assertEquals(fixture.text("setUp"), strings["account_set_up"])
        assertEquals(fixture.text("notNow"), strings["account_not_now"])
        assertEquals(fixture.text("cantCheck"), strings["account_cant_check"])
        assertEquals(fixture.text("setUpFailed"), strings["account_set_up_failed"])
        DisplayNameProblem.entries.forEach {
            assertEquals(fixture.getValue("problems").jsonObject.text(it.code), strings["account_problem_${it.code}"])
        }
    }

    @Test
    fun `the settings section matches the fixture`() {
        val settings = fixture.getValue("settings").jsonObject
        mapOf(
            "section" to "settings_online_account",
            "footer" to "settings_online_account_footer",
            "name" to "settings_online_name",
            "changeName" to "settings_online_change_name",
            "save" to "settings_online_save",
            "cancel" to "settings_online_cancel",
            "renameFailed" to "settings_online_rename_failed",
            "delete" to "settings_online_delete",
            "deleteTitle" to "settings_online_delete_title",
            "deleteMessage" to "settings_online_delete_message",
            "deleteConfirm" to "settings_online_delete_confirm",
            "deleteFailed" to "settings_online_delete_failed",
        ).forEach { (key, name) -> assertEquals(key, settings.text(key), strings[name]) }
    }
}
