package com.razyntha.creepass.core.crypto

import java.security.SecureRandom
import kotlin.math.log2

object PasswordGenerator {
    private const val UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val LOWER = "abcdefghijklmnopqrstuvwxyz"
    private const val DIGITS = "0123456789"
    private const val SYMBOLS = "!@#$%^&*()-_=+[]{}|;:,.<>?"
    private const val AMBIGUOUS = "0OIl1"
    private val random = SecureRandom()

    data class PasswordOptions(
        val length: Int = 20,
        val uppercase: Boolean = true,
        val lowercase: Boolean = true,
        val digits: Boolean = true,
        val symbols: Boolean = true,
        val excludeAmbiguous: Boolean = true
    )

    data class PassphraseOptions(
        val wordCount: Int = 5,
        val separator: String = "-",
        val capitalize: Boolean = false,
        val appendNumber: Boolean = false
    )

    fun generatePassword(options: PasswordOptions): String {
        require(options.length in 8..128)
        val enabled = buildList {
            if (options.uppercase) add(UPPER)
            if (options.lowercase) add(LOWER)
            if (options.digits) add(DIGITS)
            if (options.symbols) add(SYMBOLS)
        }.map { category ->
            if (options.excludeAmbiguous) category.filterNot(AMBIGUOUS::contains) else category
        }.filter(String::isNotEmpty)
        require(enabled.isNotEmpty()) { "At least one character category must be enabled" }
        require(options.length >= enabled.size)

        val chars = mutableListOf<Char>()
        enabled.forEach { chars += it[random.nextInt(it.length)] }
        val pool = enabled.joinToString("")
        repeat(options.length - chars.size) { chars += pool[random.nextInt(pool.length)] }

        // Fisher-Yates using SecureRandom.
        for (i in chars.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return chars.joinToString("")
    }

    fun generatePassphrase(words: List<String>, options: PassphraseOptions): String {
        require(words.size >= 2048) { "A 2048-word list is required" }
        require(options.wordCount in 3..10)
        val selected = List(options.wordCount) {
            val word = words[random.nextInt(words.size)]
            if (options.capitalize) word.replaceFirstChar(Char::uppercaseChar) else word
        }
        val base = selected.joinToString(options.separator)
        return if (options.appendNumber) "$base${random.nextInt(10)}" else base
    }

    fun passwordEntropy(options: PasswordOptions): Double {
        var charset = 0
        if (options.uppercase) charset += UPPER.length
        if (options.lowercase) charset += LOWER.length
        if (options.digits) charset += DIGITS.length
        if (options.symbols) charset += SYMBOLS.length
        if (options.excludeAmbiguous) charset -= AMBIGUOUS.count { c ->
            (options.uppercase && c in UPPER) || (options.lowercase && c in LOWER) ||
                (options.digits && c in DIGITS) || (options.symbols && c in SYMBOLS)
        }
        return if (charset <= 1) 0.0 else options.length * log2(charset.toDouble())
    }

    fun estimateTextEntropy(value: String): Double {
        if (value.isEmpty()) return 0.0
        var charset = 0
        if (value.any(Char::isUpperCase)) charset += UPPER.length
        if (value.any(Char::isLowerCase)) charset += LOWER.length
        if (value.any(Char::isDigit)) charset += DIGITS.length
        if (value.any { it in SYMBOLS }) charset += SYMBOLS.length
        if (value.any { !it.isLetterOrDigit() && it !in SYMBOLS }) charset += 32
        return if (charset <= 1) 0.0 else value.length * log2(charset.toDouble())
    }

    fun passphraseEntropy(wordlistSize: Int, wordCount: Int, appendNumber: Boolean): Double =
        wordCount * log2(wordlistSize.toDouble()) + if (appendNumber) log2(10.0) else 0.0

    fun entropyLabel(bits: Double): String = when {
        bits < 28 -> "Sangat Lemah"
        bits < 36 -> "Lemah"
        bits < 60 -> "Sedang"
        bits < 128 -> "Kuat"
        else -> "Sangat Kuat"
    }
}
