package com.anmol.voyage.account

import io.github.jan.supabase.auth.MemorySessionManager
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

/** The real backend against a stubbed network: what it actually sends — iOS's `SupabaseBackendRequestTests`. */
class SupabaseBackendRequestTest {
    private val requests = mutableListOf<HttpRequestData>()

    private val session = """
        {"access_token":"token","token_type":"bearer","expires_in":3600,
         "expires_at":${System.currentTimeMillis() / 1000 + 3600},"refresh_token":"refresh",
         "user":{"id":"11111111-1111-4111-8111-111111111111","aud":"authenticated","role":"authenticated",
         "email":"x@device.voyage.invalid","app_metadata":{},"user_metadata":{},
         "created_at":"2026-11-28T00:00:00Z","updated_at":"2026-11-28T00:00:00Z","identities":[]}}
    """.trimIndent()

    private val backend = SupabaseBackend(
        url = "https://example.supabase.co",
        publishableKey = "sb_publishable_test",
        engine = MockEngine { request ->
            requests += request
            if (request.url.encodedPath.endsWith("/logout")) {
                respond("", HttpStatusCode.NoContent)
            } else {
                respond(session, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
            }
        },
        sessionManager = MemorySessionManager(),
    )

    @Test
    fun `sign-up sends the display name`() = runTest {
        backend.signUp(DeviceCredential.generate(), "Anna")

        val signUp = requests.first { it.url.encodedPath.endsWith("/signup") }
        val body = Json.parseToJsonElement(String((signUp.body as OutgoingContent.ByteArrayContent).bytes())).jsonObject
        assertEquals("Anna", body["data"]?.jsonObject?.get("display_name")?.jsonPrimitive?.content)
    }

    @Test
    fun `sign-out uses the local scope`() = runTest {
        backend.signUp(DeviceCredential.generate(), "Anna")

        backend.signOutLocally()

        val logout = requests.first { it.url.encodedPath.endsWith("/logout") }
        assertEquals("local", logout.url.parameters["scope"])
    }
}
