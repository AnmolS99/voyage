package com.anmol.voyage.account

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.google.android.gms.auth.blockstore.Blockstore
import com.google.android.gms.auth.blockstore.DeleteBytesRequest
import com.google.android.gms.auth.blockstore.RetrieveBytesRequest
import com.google.android.gms.auth.blockstore.StoreBytesData
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Where the device credential lives — iOS's `CredentialStore`. */
interface CredentialStore {
    suspend fun load(): DeviceCredential?
    suspend fun save(credential: DeviceCredential)
    suspend fun delete()
}

/**
 * Google Block Store, backed up to the Google account, so the player's next
 * Android device signs in as the same user.
 */
class BlockStoreCredentialStore(context: Context) : CredentialStore {
    private val client = Blockstore.getClient(context)

    override suspend fun load(): DeviceCredential? {
        val request = RetrieveBytesRequest.Builder().setKeys(listOf(KEY)).build()
        val data = client.retrieveBytes(request).await().blockstoreDataMap[KEY] ?: return null
        return Json.decodeFromString(data.bytes.decodeToString())
    }

    override suspend fun save(credential: DeviceCredential) {
        val data = StoreBytesData.Builder()
            .setKey(KEY)
            .setBytes(Json.encodeToString(credential).encodeToByteArray())
            .setShouldBackupToCloud(true)
            .build()
        client.storeBytes(data).await()
    }

    override suspend fun delete() {
        client.deleteBytes(DeleteBytesRequest.Builder().setKeys(listOf(KEY)).build()).await()
    }

    private companion object {
        const val KEY = "com.anmol.voyage.device-credential"
    }
}

/**
 * For devices without Block Store (no Google Play services): the credential,
 * encrypted with an AES-GCM key that never leaves the Android Keystore, in a file
 * outside Auto Backup. It stays on this device.
 */
class KeystoreFileCredentialStore(private val file: File) : CredentialStore {

    override suspend fun load(): DeviceCredential? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        val bytes = file.readBytes()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
        val plain = cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES)
        Json.decodeFromString<DeviceCredential>(plain.decodeToString())
    }

    override suspend fun save(credential: DeviceCredential) = withContext(Dispatchers.IO) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val sealed = cipher.doFinal(Json.encodeToString(credential).encodeToByteArray())
        file.parentFile?.mkdirs()
        file.writeBytes(cipher.iv + sealed)
    }

    override suspend fun delete() {
        withContext(Dispatchers.IO) { file.delete() }
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
        }.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "com.anmol.voyage.device-credential"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}

/** Block Store when the device has it, the Keystore file when it doesn't. */
class FallbackCredentialStore(
    private val preferred: CredentialStore,
    private val fallback: CredentialStore,
) : CredentialStore {

    override suspend fun load(): DeviceCredential? =
        runCatching { preferred.load() }.getOrNull() ?: fallback.load()

    override suspend fun save(credential: DeviceCredential) {
        if (runCatching { preferred.save(credential) }.isFailure) fallback.save(credential)
    }

    override suspend fun delete() {
        runCatching { preferred.delete() }
        fallback.delete()
    }
}
