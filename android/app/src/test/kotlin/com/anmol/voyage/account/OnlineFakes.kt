package com.anmol.voyage.account

import com.anmol.voyage.daily.DailyPuzzle
import com.anmol.voyage.daily.DailyResult
import kotlinx.coroutines.delay

class InMemoryCredentialStore : CredentialStore {
    var credential: DeviceCredential? = null

    override suspend fun load() = credential

    override suspend fun save(credential: DeviceCredential) {
        this.credential = credential
    }

    override suspend fun delete() {
        credential = null
    }
}

class MemoryNameCache : NameCache {
    override var name: String? = null
}

/** A server in memory — iOS's `FakeBackend`: records what the app asked for, and fails on request. */
class FakeBackend : OnlineBackend {
    override var isConfigured = true
    var session = false
    val users = mutableMapOf<String, String>()
    val signUps = mutableListOf<Pair<String, String>>()
    var signIns = 0
    var localSignOuts = 0
    var deletedUsers = 0
    var nextError: BackendError? = null
    val problems = mutableMapOf<String, DisplayNameProblem>()
    val submitted = mutableListOf<DailyResult>()
    val submitErrors = ArrayDeque<BackendError>()
    val puzzles = mutableMapOf<String, List<DailyPuzzle>>()
    var signInDelayMillis = 0L

    private fun failIfAsked() {
        nextError?.let {
            nextError = null
            throw it
        }
    }

    override suspend fun hasSession() = session

    override suspend fun signUp(credential: DeviceCredential, displayName: String) {
        failIfAsked()
        signUps += credential.email to displayName
        users[credential.email] = displayName
        session = true
    }

    override suspend fun signIn(credential: DeviceCredential) {
        if (signInDelayMillis > 0) delay(signInDelayMillis)
        failIfAsked()
        signIns++
        if (credential.email !in users) throw BackendError.Refused("Invalid login credentials")
        session = true
    }

    override suspend fun signOutLocally() {
        localSignOuts++
        session = false
    }

    override suspend fun deleteMyData() {
        failIfAsked()
        deletedUsers++
        users.clear()
    }

    override suspend fun displayNameProblem(name: String): DisplayNameProblem? {
        failIfAsked()
        return problems[name]
    }

    override suspend fun fetchDisplayName(): String {
        failIfAsked()
        return users.values.firstOrNull().orEmpty()
    }

    override suspend fun setDisplayName(name: String): String {
        failIfAsked()
        val cleaned = name.trim()
        users.keys.forEach { users[it] = cleaned }
        return cleaned
    }

    override suspend fun fetchPuzzles(day: String): List<DailyPuzzle> {
        failIfAsked()
        return puzzles[day].orEmpty()
    }

    override suspend fun submitResult(result: DailyResult) {
        submitErrors.removeFirstOrNull()?.let { throw it }
        submitted += result
    }
}
