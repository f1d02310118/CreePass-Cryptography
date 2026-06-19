package com.razyntha.creepass.core.crypto

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.ceil

/** Cryptographic primitives prescribed by CRYPTO_SPEC.md. */
object CryptoEngine {
    const val MIN_ITERATIONS = 600_000
    const val MAX_ITERATIONS = 2_000_000
    const val KEY_LENGTH_BYTES = 32
    const val SALT_LENGTH_BYTES = 16

    private const val HEX = "0123456789abcdef"
    private val secureRandom = SecureRandom()

    fun generateSalt(): ByteArray = ByteArray(SALT_LENGTH_BYTES).also(secureRandom::nextBytes)

    fun generateKeyfile(): ByteArray = ByteArray(KEY_LENGTH_BYTES).also(secureRandom::nextBytes)

    /**
     * Byte-accurate PBKDF2-HMAC-SHA256.
     *
     * PBEKeySpec is intentionally not used because it accepts CharArray, while the prescribed
     * password material may contain an arbitrary SHA-256 keyfile digest. Converting that digest
     * through UTF-8 would be lossy.
     */
    fun deriveKey(
        masterPassword: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyfileBytes: ByteArray? = null
    ): ByteArray {
        val digest = keyfileBytes?.let { MessageDigest.getInstance("SHA-256").digest(it) }
        return try {
            deriveKeyWithDigest(masterPassword, salt, iterations, digest)
        } finally {
            digest?.fill(0)
        }
    }

    fun deriveKeyWithDigest(
        masterPassword: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyfileDigest: ByteArray? = null
    ): ByteArray {
        require(masterPassword.isNotEmpty()) { "Master password must not be empty" }
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) {
            "Iterations must be between $MIN_ITERATIONS and $MAX_ITERATIONS"
        }
        require(salt.size == SALT_LENGTH_BYTES) { "Salt must be 16 bytes" }
        require(keyfileDigest == null || keyfileDigest.size == 32) { "Keyfile digest must be SHA-256" }

        // Encode directly from the mutable CharArray. Avoid creating an immutable String that
        // cannot be explicitly wiped from memory.
        val passwordBytes = utf8Bytes(masterPassword)
        val combined = if (keyfileDigest == null) {
            passwordBytes.copyOf()
        } else {
            ByteArray(passwordBytes.size + keyfileDigest.size).also { out ->
                passwordBytes.copyInto(out)
                keyfileDigest.copyInto(out, destinationOffset = passwordBytes.size)
            }
        }

        return try {
            pbkdf2HmacSha256(combined, salt, iterations, KEY_LENGTH_BYTES)
        } finally {
            passwordBytes.fill(0)
            combined.fill(0)
        }
    }

    private fun utf8Bytes(chars: CharArray): ByteArray {
        val encoded = Charsets.UTF_8.newEncoder().encode(CharBuffer.wrap(chars))
        val result = ByteArray(encoded.remaining())
        encoded.get(result)
        if (encoded.hasArray()) encoded.array().fill(0)
        return result
    }

    private fun pbkdf2HmacSha256(
        password: ByteArray,
        salt: ByteArray,
        iterations: Int,
        outputLength: Int
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password, "HmacSHA256"))
        val zeroKey = ByteArray(KEY_LENGTH_BYTES)
        val hashLength = mac.macLength
        val blockCount = ceil(outputLength.toDouble() / hashLength).toInt()
        val output = ByteArray(blockCount * hashLength)

        return try {
            var outputOffset = 0
            for (blockIndex in 1..blockCount) {
                val blockIndexBytes = ByteBuffer.allocate(4).putInt(blockIndex).array()
                val saltBlock = ByteArray(salt.size + blockIndexBytes.size).also { input ->
                    salt.copyInto(input)
                    blockIndexBytes.copyInto(input, destinationOffset = salt.size)
                }
                var u = mac.doFinal(saltBlock)
                saltBlock.fill(0)
                val t = u.copyOf()
                repeat(iterations - 1) {
                    val next = mac.doFinal(u)
                    u.fill(0)
                    u = next
                    for (i in t.indices) t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
                }
                t.copyInto(output, destinationOffset = outputOffset)
                outputOffset += hashLength
                u.fill(0)
                t.fill(0)
                blockIndexBytes.fill(0)
            }
            output.copyOf(outputLength)
        } finally {
            // Best-effort overwrite of the provider's retained HMAC key material.
            mac.init(SecretKeySpec(zeroKey, "HmacSHA256"))
            zeroKey.fill(0)
            output.fill(0)
        }
    }

    fun keyfileDigest(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    fun toHex(bytes: ByteArray): String = buildString(bytes.size * 2) {
        bytes.forEach { append("%02x".format(it.toInt() and 0xff)) }
    }

    /** SQLCipher raw-key BLOB literal. Total payload is 67 ASCII bytes: x' + 64 hex + '. */
    fun rawKeyLiteral(key: ByteArray): String {
        require(key.size == KEY_LENGTH_BYTES) { "Raw SQLCipher key must be 32 bytes" }
        return "x'${toHex(key)}'"
    }

    fun rawKeyBytes(key: ByteArray): ByteArray {
        require(key.size == KEY_LENGTH_BYTES) { "Raw SQLCipher key must be 32 bytes" }
        val output = ByteArray(67)
        output[0] = 'x'.code.toByte()
        output[1] = '\''.code.toByte()
        var offset = 2
        key.forEach { byte ->
            val value = byte.toInt() and 0xff
            output[offset++] = HEX[value ushr 4].code.toByte()
            output[offset++] = HEX[value and 0x0f].code.toByte()
        }
        output[offset] = '\''.code.toByte()
        return output
    }

    fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean = MessageDigest.isEqual(a, b)

    fun purge(vararg values: ByteArray?) = values.forEach { it?.fill(0) }
}
