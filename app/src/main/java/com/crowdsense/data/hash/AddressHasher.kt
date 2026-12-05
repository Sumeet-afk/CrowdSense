package com.crowdsense.data.hash

import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Computes salted SHA-256 hashes of hardware MAC/BSSID addresses immediately at capture.
 * The random salt rotates on every scan session start, and raw addresses are never stored or logged.
 */
@Singleton
class AddressHasher @Inject constructor() {

    private val secureRandom = SecureRandom()

    @Volatile
    private var sessionSaltHex: String = generateSalt()

    fun rotateSalt() {
        sessionSaltHex = generateSalt()
    }

    fun hash(rawAddress: String): String {
        val normalized = rawAddress.trim().uppercase()
        val input = "$normalized:$sessionSaltHex"
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun generateSalt(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
