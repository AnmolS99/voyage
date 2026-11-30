package com.anmol.voyage.account

import com.anmol.voyage.daily.DailyGame
import com.anmol.voyage.daily.DailyPuzzle
import com.anmol.voyage.daily.DailyRecordedResult
import com.anmol.voyage.daily.DailyResult
import com.anmol.voyage.daily.DailyWorldStats
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.MemoryCodeVerifierCache
import io.github.jan.supabase.auth.SignOutScope
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.rpc
import io.ktor.client.engine.HttpClientEngine
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** What a call to the server came to, as far as the app needs to know — iOS's `BackendError`. */
sealed class BackendError(message: String) : Exception(message) {
    data object NotConfigured : BackendError("The Supabase project isn't configured")
    data object NotSignedIn : BackendError("Not signed in")

    /** The server said no. Sending the same thing again won't help. */
    class Refused(reason: String) : BackendError(reason)

    /** The network or the server is having trouble. Try again later. */
    data object Unavailable : BackendError("The server can't be reached")
}

/** Why the server won't take a display name (`display_name_problem`). */
enum class DisplayNameProblem(val code: String) {
    TooShort("too_short"),
    TooLong("too_long"),
    InvalidCharacters("invalid_characters"),
    NotAllowed("not_allowed");

    companion object {
        fun of(code: String?): DisplayNameProblem? = entries.firstOrNull { it.code == code }
    }
}

interface AccountBackend {
    val isConfigured: Boolean
    suspend fun hasSession(): Boolean
    suspend fun signUp(credential: DeviceCredential, displayName: String)
    suspend fun signIn(credential: DeviceCredential)
    suspend fun signOutLocally()
    suspend fun deleteMyData()
    suspend fun displayNameProblem(name: String): DisplayNameProblem?
    suspend fun fetchDisplayName(): String
    suspend fun setDisplayName(name: String): String
}

interface DailyBackend {
    suspend fun fetchPuzzles(day: String): List<DailyPuzzle>
    suspend fun submitResult(result: DailyResult)
    suspend fun fetchStats(day: String, game: DailyGame): DailyWorldStats
    suspend fun fetchMyResults(): List<DailyRecordedResult>
}

/** Everything the app's one client serves. */
interface OnlineBackend : AccountBackend, DailyBackend

/**
 * The app's one Supabase client. Each online feature talks to it through its own
 * interface, so tests swap in a fake per feature.
 *
 * @param engine replaces the network, for tests.
 * @param sessionManager replaces the session's on-device storage (with the PKCE
 *   verifier's), for tests.
 */
class SupabaseBackend(
    url: String,
    publishableKey: String,
    engine: HttpClientEngine? = null,
    sessionManager: SessionManager? = null,
) : OnlineBackend {

    override val isConfigured = true

    private val client = createSupabaseClient(url, publishableKey) {
        engine?.let { httpEngine = it }
        install(Auth) {
            sessionManager?.let {
                this.sessionManager = it
                codeVerifierCache = MemoryCodeVerifierCache()
                enableLifecycleCallbacks = false
            }
        }
        install(Postgrest)
    }

    override suspend fun hasSession(): Boolean {
        client.auth.awaitInitialization()
        return client.auth.currentSessionOrNull() != null
    }

    override suspend fun signUp(credential: DeviceCredential, displayName: String) {
        mapErrors {
            client.auth.signUpWith(Email) {
                email = credential.email
                password = credential.password
                data = buildJsonObject { put("display_name", displayName) }
            }
        }
    }

    override suspend fun signIn(credential: DeviceCredential) {
        mapErrors {
            client.auth.signInWith(Email) {
                email = credential.email
                password = credential.password
            }
        }
    }

    /** Always the local scope, so the player's other devices stay signed in. */
    override suspend fun signOutLocally() {
        runCatching { client.auth.signOut(SignOutScope.LOCAL) }
    }

    override suspend fun deleteMyData() {
        mapErrors { client.postgrest.rpc("delete_my_data") }
    }

    override suspend fun displayNameProblem(name: String): DisplayNameProblem? = mapErrors {
        DisplayNameProblem.of(client.postgrest.rpc("display_name_problem", nameParams(name)).decodeAs<String?>())
    }

    override suspend fun fetchDisplayName(): String = mapErrors {
        client.postgrest.from("profiles").select(Columns.list("display_name")).decodeSingle<Profile>().displayName
    }

    override suspend fun setDisplayName(name: String): String = mapErrors {
        client.postgrest.rpc("set_display_name", nameParams(name)).decodeAs<String>()
    }

    override suspend fun fetchPuzzles(day: String): List<DailyPuzzle> = mapErrors {
        client.postgrest.from("daily_puzzles")
            .select(Columns.list("date", "game", "payload")) { filter { eq("date", day) } }
            .decodeList<DailyPuzzle>()
    }

    override suspend fun submitResult(result: DailyResult) {
        mapErrors {
            client.postgrest.rpc("submit_result", requestJson.encodeToJsonElement(DailyResult.serializer(), result).jsonObject)
        }
    }

    override suspend fun fetchStats(day: String, game: DailyGame): DailyWorldStats = mapErrors {
        coroutineScope {
            val stats = async {
                client.postgrest.rpc(
                    "get_daily_stats",
                    buildJsonObject {
                        put("day", day)
                        put("game", game.serialName)
                    },
                ).decodeList<Stats>().single()
            }
            val buckets = async {
                client.postgrest.from("daily_games")
                    .select(Columns.list("bucket_floors")) { filter { eq("game", game.serialName) } }
                    .decodeSingle<Buckets>()
            }
            val row = stats.await()
            DailyWorldStats(row.players, row.solved, row.histogram, buckets.await().bucketFloors)
        }
    }

    override suspend fun fetchMyResults(): List<DailyRecordedResult> = mapErrors {
        client.postgrest.from("daily_results")
            .select(Columns.list("date", "game", "score", "solved")) {
                filter { isIn("game", DailyGame.entries.map { it.serialName }) }
            }
            .decodeList<DailyRecordedResult>()
    }

    @Serializable
    private data class Stats(val players: Int, val solved: Int, val histogram: List<Int>)

    @Serializable
    private data class Buckets(@SerialName("bucket_floors") val bucketFloors: List<Int>)

    @Serializable
    private data class Profile(@SerialName("display_name") val displayName: String)

    private fun nameParams(name: String) = buildJsonObject { put("name", name) }

    private suspend fun <T> mapErrors(call: suspend () -> T): T = try {
        call()
    } catch (error: CancellationException) {
        throw error
    } catch (error: PostgrestRestException) {
        throw when (error.code) {
            "22023", "P0002" -> BackendError.Refused(error.error)
            "42501", "PGRST301", "PGRST302", "PGRST303" -> BackendError.NotSignedIn
            else -> BackendError.Unavailable
        }
    } catch (error: AuthRestException) {
        throw if (error.statusCode in 400..499) BackendError.Refused(error.errorDescription) else BackendError.Unavailable
    } catch (error: RestException) {
        throw if (error.statusCode == 401 || error.statusCode == 403) BackendError.NotSignedIn else BackendError.Unavailable
    } catch (error: Exception) {
        throw BackendError.Unavailable
    }

    private companion object {
        val requestJson = Json { encodeDefaults = true }
    }
}

/** Stands in when `secrets.properties` has no project, so the app still runs. */
object UnconfiguredBackend : OnlineBackend {
    override val isConfigured = false
    override suspend fun hasSession() = false
    override suspend fun signUp(credential: DeviceCredential, displayName: String) = throw BackendError.NotConfigured
    override suspend fun signIn(credential: DeviceCredential) = throw BackendError.NotConfigured
    override suspend fun signOutLocally() {}
    override suspend fun deleteMyData() = throw BackendError.NotConfigured
    override suspend fun displayNameProblem(name: String): DisplayNameProblem? = throw BackendError.NotConfigured
    override suspend fun fetchDisplayName(): String = throw BackendError.NotConfigured
    override suspend fun setDisplayName(name: String): String = throw BackendError.NotConfigured
    override suspend fun fetchPuzzles(day: String): List<DailyPuzzle> = throw BackendError.NotConfigured
    override suspend fun submitResult(result: DailyResult) = throw BackendError.NotConfigured
    override suspend fun fetchStats(day: String, game: DailyGame): DailyWorldStats = throw BackendError.NotConfigured
    override suspend fun fetchMyResults(): List<DailyRecordedResult> = throw BackendError.NotConfigured
}
