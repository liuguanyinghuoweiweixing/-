package com.family.tutor

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import java.util.Base64

/** Salted, deliberately slow PIN verifier; accepts legacy SHA-256 once for in-place upgrade. */
object ParentPinHasher {
    private const val PREFIX = "pbkdf2-sha256\$"
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256

    fun hash(pin: String): String {
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        val derived = derive(pin, salt, ITERATIONS)
        val saltText = Base64.getEncoder().withoutPadding().encodeToString(salt)
        val derivedText = Base64.getEncoder().withoutPadding().encodeToString(derived)
        return "${PREFIX}${ITERATIONS}\$${saltText}\$${derivedText}"
    }

    fun verify(pin: String, stored: String): Boolean {
        if (!stored.startsWith(PREFIX)) return MessageDigest.isEqual(legacy(pin), stored.toByteArray(Charsets.UTF_8))
        val parts = stored.removePrefix(PREFIX).split('$')
        if (parts.size != 3) return false
        val iterations = parts[0].toIntOrNull()?.takeIf { it in 50_000..1_000_000 } ?: return false
        val salt = runCatching { Base64.getDecoder().decode(parts[1]) }.getOrNull() ?: return false
        val expected = runCatching { Base64.getDecoder().decode(parts[2]) }.getOrNull() ?: return false
        return MessageDigest.isEqual(derive(pin, salt, iterations), expected)
    }

    fun needsUpgrade(stored: String): Boolean = !stored.startsWith(PREFIX)

    private fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun legacy(pin: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256").digest(pin.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.toByteArray(Charsets.UTF_8)
    }
}
