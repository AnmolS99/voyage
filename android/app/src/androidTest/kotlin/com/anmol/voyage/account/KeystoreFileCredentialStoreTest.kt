package com.anmol.voyage.account

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** The fallback store needs the real Android Keystore, so it runs on a device. */
class KeystoreFileCredentialStoreTest {
    private val file = File(InstrumentationRegistry.getInstrumentation().targetContext.noBackupFilesDir, "credential_test.bin")
    private val store = KeystoreFileCredentialStore(file)

    @After
    fun deleteFile() {
        file.delete()
    }

    @Test
    fun roundTripsACredentialEncrypted() = runBlocking {
        val credential = DeviceCredential.generate()

        store.save(credential)

        assertEquals(credential, KeystoreFileCredentialStore(file).load())
        assertFalse("the file holds no plain text", file.readBytes().decodeToString(throwOnInvalidSequence = false).contains(credential.password))
    }

    @Test
    fun deletingLeavesNothing() = runBlocking {
        store.save(DeviceCredential.generate())

        store.delete()

        assertNull(store.load())
    }
}
