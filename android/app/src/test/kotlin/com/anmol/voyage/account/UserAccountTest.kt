package com.anmol.voyage.account

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The same cases as iOS's `UserAccountTests`. */
class UserAccountTest {
    private val store = InMemoryCredentialStore()
    private val backend = FakeBackend()
    private val names = MemoryNameCache()

    private fun account() = UserAccount(store, backend, names)

    private suspend fun assertFails(block: suspend () -> Unit) {
        try {
            block()
        } catch (expected: Exception) {
            return
        }
        fail("expected an error")
    }

    @Test
    fun `the credential is a device address and a 64-hex password`() {
        val credential = DeviceCredential.generate()
        assertTrue(
            credential.email.matches(
                Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}@device\\.voyage\\.invalid$"),
            ),
        )
        assertTrue(credential.password.matches(Regex("^[0-9a-f]{64}$")))
        assertNotEquals(credential, DeviceCredential.generate())
    }

    @Test
    fun `there is no account until the player makes one`() = runTest {
        val account = account()
        account.refresh()
        assertFalse(account.hasAccount.value)

        account.create("Anna")

        assertTrue(account.hasAccount.value)
        assertEquals(listOf("Anna"), backend.signUps.map { it.second })
        assertEquals(store.credential?.email, backend.signUps.first().first)
        assertEquals("Anna", account.displayName.value)
    }

    @Test
    fun `a failed sign-up leaves no credential`() = runTest {
        val account = account()
        backend.nextError = BackendError.Refused("display_name not_allowed")

        assertFails { account.create("Anna") }

        assertNull(store.credential)
        assertFalse(account.hasAccount.value)
    }

    @Test
    fun `ensureSignedIn uses the stored credential`() = runTest {
        val credential = DeviceCredential.generate()
        store.credential = credential
        backend.users[credential.email] = "Anna"
        val account = account()

        account.ensureSignedIn()
        account.ensureSignedIn()

        assertEquals("a device with a session doesn't sign in again", 1, backend.signIns)
        assertEquals("the name set on another device is fetched", "Anna", account.displayName.value)
    }

    @Test
    fun `ensureSignedIn never makes an account`() = runTest {
        val account = account()

        assertFails { account.ensureSignedIn() }

        assertTrue(backend.signUps.isEmpty())
        assertNull(store.credential)
    }

    @Test
    fun `concurrent sign-ins share one request`() = runTest {
        val credential = DeviceCredential.generate()
        store.credential = credential
        backend.users[credential.email] = "Anna"
        backend.signInDelayMillis = 50
        val account = account()

        listOf(async { account.ensureSignedIn() }, async { account.ensureSignedIn() }).awaitAll()

        assertEquals(1, backend.signIns)
    }

    @Test
    fun `a credential the server no longer knows is forgotten`() = runTest {
        store.credential = DeviceCredential.generate()
        val account = account()
        account.refresh()
        var cleared = false
        account.addLocalDataClearer { cleared = true }

        assertFails { account.ensureSignedIn() }

        assertFalse(account.hasAccount.value)
        assertNull(store.credential)
        assertTrue(cleared)
    }

    @Test
    fun `rename stores the server's name`() = runTest {
        val account = account()
        account.create("Anna")

        account.rename(" Ånne ")

        assertEquals("Ånne", account.displayName.value)
        assertEquals("Ånne", names.name)
    }

    @Test
    fun `deleting removes the user, then everything local`() = runTest {
        val account = account()
        account.create("Anna")
        var cleared = false
        account.addLocalDataClearer { cleared = true }

        account.deleteOnlineData()

        assertEquals(1, backend.deletedUsers)
        assertEquals(1, backend.localSignOuts)
        assertNull(store.credential)
        assertFalse(account.hasAccount.value)
        assertNull(account.displayName.value)
        assertTrue(cleared)
    }

    @Test
    fun `a failed delete keeps everything`() = runTest {
        val account = account()
        account.create("Anna")
        backend.nextError = BackendError.Unavailable

        assertFails { account.deleteOnlineData() }

        assertTrue(account.hasAccount.value)
        assertNotNull(store.credential)
    }

    @Test
    fun `an account deleted on another device clears this one`() = runTest {
        val account = account()
        account.create("Anna")
        var cleared = false
        account.addLocalDataClearer { cleared = true }

        store.credential = null
        account.refresh()

        assertFalse(account.hasAccount.value)
        assertTrue(cleared)
    }
}
