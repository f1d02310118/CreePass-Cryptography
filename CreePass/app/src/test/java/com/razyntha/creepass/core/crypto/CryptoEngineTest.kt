package com.razyntha.creepass.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class CryptoEngineTest {
    @Test
    fun `byte accurate PBKDF2 matches Java provider without keyfile`() {
        val password = "correct horse battery staple".toCharArray()
        val salt = ByteArray(16) { it.toByte() }
        val expected = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(password, salt, 600_000, 256))
            .encoded
        val actual = CryptoEngine.deriveKeyWithDigest(password, salt, 600_000)

        assertArrayEquals(expected, actual)
        password.fill('\u0000')
        expected.fill(0)
        actual.fill(0)
    }

    @Test
    fun `PBKDF2 preserves UTF8 password and binary keyfile digest`() {
        val password = "päss🔐".toCharArray()
        val salt = ByteArray(16) { it.toByte() }
        val digest = hex("43edf5182d8ac95c07068aa28ce9641dc973f140506327ee5f215e36e441fc42")
        val expected = hex("416dff82b50ea76f36a5ad56185bb8c73bed9d258189d6b01a64d1871602c85b")
        val actual = CryptoEngine.deriveKeyWithDigest(password, salt, 600_000, digest)

        assertArrayEquals(expected, actual)
        password.fill('\u0000')
        digest.fill(0)
        expected.fill(0)
        actual.fill(0)
    }

    @Test
    fun `generated salt and keyfile have prescribed sizes`() {
        val saltA = CryptoEngine.generateSalt()
        val saltB = CryptoEngine.generateSalt()
        val keyfile = CryptoEngine.generateKeyfile()

        assertEquals(16, saltA.size)
        assertEquals(16, saltB.size)
        assertEquals(32, keyfile.size)
        assertFalse(saltA.contentEquals(saltB))
    }

    @Test
    fun `SQLCipher raw key is a 67 byte blob literal`() {
        val key = ByteArray(32) { it.toByte() }
        val literal = CryptoEngine.rawKeyLiteral(key)
        val rawBytes = CryptoEngine.rawKeyBytes(key)
        assertEquals(67, rawBytes.size)
        assertArrayEquals(literal.toByteArray(Charsets.US_ASCII), rawBytes)
        assertEquals("x'", literal.take(2))
        assertEquals("'", literal.takeLast(1))
        rawBytes.fill(0)
        key.fill(0)
    }

    private fun hex(value: String): ByteArray =
        value.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
