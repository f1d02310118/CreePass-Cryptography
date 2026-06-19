import com.razyntha.creepass.core.crypto.CryptoEngine
import com.razyntha.creepass.core.crypto.PasswordGenerator
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

fun main() {
    val password = "correct horse battery staple".toCharArray()
    val salt = ByteArray(16) { it.toByte() }
    val expected = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        .generateSecret(PBEKeySpec(password, salt, 600_000, 256)).encoded
    val actual = CryptoEngine.deriveKeyWithDigest(password, salt, 600_000)
    check(expected.contentEquals(actual)) { "PBKDF2 mismatch" }
    check(CryptoEngine.rawKeyBytes(actual).size == 67)

    val unicodePassword = "päss🔐".toCharArray()
    val keyfileDigest = "43edf5182d8ac95c07068aa28ce9641dc973f140506327ee5f215e36e441fc42"
        .chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    val expectedCombined = "416dff82b50ea76f36a5ad56185bb8c73bed9d258189d6b01a64d1871602c85b"
        .chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    val actualCombined = CryptoEngine.deriveKeyWithDigest(
        unicodePassword, salt, 600_000, keyfileDigest
    )
    check(expectedCombined.contentEquals(actualCombined)) { "PBKDF2 keyfile vector mismatch" }

    repeat(100) {
        val generated = PasswordGenerator.generatePassword(
            PasswordGenerator.PasswordOptions(length = 32, excludeAmbiguous = true)
        )
        check(generated.length == 32)
        check(generated.any(Char::isUpperCase))
        check(generated.any(Char::isLowerCase))
        check(generated.any(Char::isDigit))
        check(generated.any { it in "!@#$%^&*()-_=+[]{}|;:,.<>?" })
        check(generated.none { it in "0OIl1" })
    }

    val words = List(2048) { "word$it" }
    val phrase = PasswordGenerator.generatePassphrase(
        words,
        PasswordGenerator.PassphraseOptions(5, "-", true, true)
    )
    check(phrase.dropLast(1).split('-').size == 5)
    check(phrase.last().isDigit())

    password.fill('\u0000')
    expected.fill(0)
    actual.fill(0)
    unicodePassword.fill('\u0000')
    keyfileDigest.fill(0)
    expectedCombined.fill(0)
    actualCombined.fill(0)
    println("CreePass crypto self-check: PASS")
}
