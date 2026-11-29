package com.anmol.voyage.account

import java.security.SecureRandom
import java.util.UUID
import kotlinx.serialization.Serializable

/**
 * The generated sign-in behind a player's Supabase account — iOS's
 * `DeviceCredential`. Only this syncs between devices; each device keeps its own
 * session (docs/DEVICE_IDENTITY.md).
 */
@Serializable
data class DeviceCredential(val email: String, val password: String) {
    companion object {
        const val EMAIL_DOMAIN = "device.voyage.invalid"

        fun generate(random: SecureRandom = SecureRandom()): DeviceCredential {
            val bytes = ByteArray(32).also(random::nextBytes)
            return DeviceCredential(
                email = "${UUID.randomUUID()}@$EMAIL_DOMAIN",
                password = bytes.joinToString("") { "%02x".format(it) },
            )
        }
    }
}
