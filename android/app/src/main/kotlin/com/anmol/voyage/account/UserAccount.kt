package com.anmol.voyage.account

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Where this device remembers the account's display name between launches. */
interface NameCache {
    var name: String?
}

/**
 * The player's online account — iOS's `UserAccount`: one anonymous Supabase user,
 * set up only when the player agrees (`AccountSetupScreen`), shared by every
 * online feature. Daily games are the first; friends and sharing come later.
 */
class UserAccount(
    private val store: CredentialStore,
    private val backend: AccountBackend,
    private val nameCache: NameCache,
) {
    private val _hasAccount = MutableStateFlow(false)

    /** Whether this device holds the account's credential, which syncs between the player's devices. */
    val hasAccount: StateFlow<Boolean> = _hasAccount.asStateFlow()

    private val _displayName = MutableStateFlow(nameCache.name)
    val displayName: StateFlow<String?> = _displayName.asStateFlow()

    val isConfigured: Boolean get() = backend.isConfigured

    private val signingIn = Mutex()
    private val clearers = mutableListOf<() -> Unit>()

    /** Re-reads the credential, which another device may have added or deleted. */
    suspend fun refresh() {
        val found = runCatching { store.load() }.getOrNull() != null
        if (_hasAccount.value && !found) forgetLocally()
        _hasAccount.value = found
    }

    /** Runs when the account goes away, so each feature can drop what it keeps locally. */
    fun addLocalDataClearer(clear: () -> Unit) {
        clearers += clear
    }

    suspend fun problem(name: String): DisplayNameProblem? = backend.displayNameProblem(name)

    /** Makes the account. Only the setup screen calls this, once the player has agreed. */
    suspend fun create(displayName: String) {
        if (_hasAccount.value) return
        val credential = DeviceCredential.generate()
        store.save(credential)
        try {
            backend.signUp(credential, displayName)
        } catch (error: Exception) {
            runCatching { store.delete() }
            throw error
        }
        _hasAccount.value = true
        loadDisplayName()
    }

    /** Signs in with the stored credential unless this device already has a session. Never makes an account. */
    suspend fun ensureSignedIn() = signingIn.withLock {
        val credential = store.load() ?: run {
            refresh()
            throw BackendError.NotSignedIn
        }
        if (!backend.hasSession()) {
            try {
                backend.signIn(credential)
            } catch (error: BackendError.Refused) {
                forgetLocally()
                throw BackendError.NotSignedIn
            }
        }
        if (_displayName.value == null) loadDisplayName()
    }

    suspend fun rename(name: String) {
        ensureSignedIn()
        setDisplayName(backend.setDisplayName(name))
    }

    suspend fun signOut() = backend.signOutLocally()

    /** Deletes the user on the server (and so everything stored under it), then everything this device keeps for it. */
    suspend fun deleteOnlineData() {
        if (_hasAccount.value) {
            try {
                ensureSignedIn()
                backend.deleteMyData()
            } catch (error: BackendError.NotSignedIn) {
                // The server no longer knew the credential: already deleted elsewhere.
                if (_hasAccount.value) throw error
            }
        }
        backend.signOutLocally()
        forgetLocally()
    }

    private suspend fun loadDisplayName() {
        runCatching { backend.fetchDisplayName() }.onSuccess(::setDisplayName)
    }

    private fun setDisplayName(name: String?) {
        _displayName.value = name
        nameCache.name = name
    }

    private suspend fun forgetLocally() {
        runCatching { store.delete() }
        _hasAccount.value = false
        setDisplayName(null)
        clearers.forEach { it() }
    }
}
