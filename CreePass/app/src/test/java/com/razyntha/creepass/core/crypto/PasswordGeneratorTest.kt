package com.razyntha.creepass.core.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordGeneratorTest {
    @Test
    fun `password includes every enabled category`() {
        repeat(20) {
            val password = PasswordGenerator.generatePassword(
                PasswordGenerator.PasswordOptions(length = 32, excludeAmbiguous = true)
            )
            assertEquals(32, password.length)
            assertTrue(password.any(Char::isUpperCase))
            assertTrue(password.any(Char::isLowerCase))
            assertTrue(password.any(Char::isDigit))
            assertTrue(password.any { it in "!@#$%^&*()-_=+[]{}|;:,.<>?" })
            assertFalse(password.any { it in "0OIl1" })
        }
    }

    @Test
    fun `passphrase uses requested count separator capitalization and number`() {
        val words = List(2048) { "word$it" }
        val phrase = PasswordGenerator.generatePassphrase(
            words,
            PasswordGenerator.PassphraseOptions(
                wordCount = 5,
                separator = "-",
                capitalize = true,
                appendNumber = true
            )
        )
        assertEquals(5, phrase.dropLast(1).split('-').size)
        assertTrue(phrase.last().isDigit())
        assertTrue(phrase.substringBefore('-').first().isUpperCase())
    }
}
