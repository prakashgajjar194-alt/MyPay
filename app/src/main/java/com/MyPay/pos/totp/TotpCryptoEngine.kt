package com.MyPay.pos.totp

import java.net.URLEncoder
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.pow

/**
 * Pure RFC 4648 Base32 + RFC 6238 TOTP (HMAC-SHA1) cryptographic engine
 * with constant-time comparison and single-use SHA-256 recovery code support.
 *
 * Self-contained standalone module — zero dependency on Catalog, GST, Invoice,
 * Offline Sync, or Tenant Isolation modules.
 */
object TotpCryptoEngine {

    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    private const val RECOVERY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val DEFAULT_PERIOD_SECONDS = 30L
    private const val DEFAULT_DIGITS = 6
    const val DEFAULT_WINDOW_STEPS = 2
    private val secureRandom = SecureRandom()

    fun generateBase32Secret(byteLength: Int = 20): String {
        val safeLen = byteLength.coerceIn(16, 64)
        val bytes = ByteArray(safeLen)
        secureRandom.nextBytes(bytes)
        return encodeBase32(bytes)
    }

    fun encodeBase32(data: ByteArray): String {
        if (data.isEmpty()) return ""
        val out = StringBuilder((data.size * 8 + 4) / 5)
        var buffer = 0
        var bitsLeft = 0
        for (b in data) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                val index = (buffer shr (bitsLeft - 5)) and 0x1F
                out.append(BASE32_ALPHABET[index])
                bitsLeft -= 5
            }
        }
        if (bitsLeft > 0) {
            val index = (buffer shl (5 - bitsLeft)) and 0x1F
            out.append(BASE32_ALPHABET[index])
        }
        return out.toString()
    }

    fun decodeBase32(input: String): ByteArray {
        val clean = input
            .uppercase(Locale.ENGLISH)
            .replace("=", "")
            .replace(" ", "")
            .replace("-", "")
            .trim()
        if (clean.isEmpty()) return ByteArray(0)
        val out = ByteArray((clean.length * 5) / 8)
        var buffer = 0
        var bitsLeft = 0
        var outIndex = 0
        for (ch in clean) {
            val val5 = BASE32_ALPHABET.indexOf(ch)
            if (val5 < 0) {
                throw IllegalArgumentException("Invalid Base32 character: '$ch'")
            }
            buffer = (buffer shl 5) or val5
            bitsLeft += 5
            if (bitsLeft >= 8) {
                if (outIndex < out.size) {
                    out[outIndex++] = ((buffer shr (bitsLeft - 8)) and 0xFF).toByte()
                }
                bitsLeft -= 8
            }
        }
        return if (outIndex == out.size) out else out.copyOf(outIndex)
    }

    fun currentTimeStep(
        timeMillis: Long = System.currentTimeMillis(),
        periodSeconds: Long = DEFAULT_PERIOD_SECONDS
    ): Long {
        val safePeriod = periodSeconds.coerceAtLeast(1L)
        return (timeMillis / 1000L) / safePeriod
    }

    fun remainingSeconds(
        timeMillis: Long = System.currentTimeMillis(),
        periodSeconds: Long = DEFAULT_PERIOD_SECONDS
    ): Int {
        val safePeriod = periodSeconds.coerceAtLeast(1L)
        val elapsed = ((timeMillis / 1000L) % safePeriod).coerceAtLeast(0L)
        return (safePeriod - elapsed).toInt()
    }

    /**
     * Generates an RFC 6238 TOTP code for a Base32-encoded secret.
     */
    fun generateCode(
        base32Secret: String,
        timeMillis: Long = System.currentTimeMillis(),
        periodSeconds: Long = DEFAULT_PERIOD_SECONDS,
        digits: Int = DEFAULT_DIGITS
    ): String {
        val keyBytes = decodeBase32(base32Secret)
        require(keyBytes.isNotEmpty()) { "TOTP secret cannot be empty" }
        val step = currentTimeStep(timeMillis, periodSeconds)
        return generateHotp(keyBytes, step, digits)
    }

    /**
     * Generates an RFC 4226 HOTP / RFC 6238 TOTP code from raw key bytes and counter step.
     */
    fun generateHotp(
        keyBytes: ByteArray,
        counter: Long,
        digits: Int = DEFAULT_DIGITS
    ): String {
        val safeDigits = digits.coerceIn(6, 8)
        val counterBytes = ByteBuffer.allocate(8).putLong(counter).array()
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA1"))
        val hash = mac.doFinal(counterBytes)
        val offset = hash[hash.size - 1].toInt() and 0x0F
        val binary =
            ((hash[offset].toInt() and 0x7F) shl 24) or
                ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                (hash[offset + 3].toInt() and 0xFF)
        val modulus = 10.0.pow(safeDigits.toDouble()).toInt()
        val otp = binary % modulus
        return otp.toString().padStart(safeDigits, '0')
    }

    /**
     * Verifies a user-supplied TOTP code within [-windowSteps, +windowSteps] clock skew
     * (default ±2 steps / up to 90s grace window).
     * Enforces replay protection by rejecting any matched step <= [lastVerifiedStep].
     *
     * @return The matched time step if valid, or null if invalid / replayed.
     */
    fun verifyCode(
        base32Secret: String,
        userCode: String,
        timeMillis: Long = System.currentTimeMillis(),
        periodSeconds: Long = DEFAULT_PERIOD_SECONDS,
        digits: Int = DEFAULT_DIGITS,
        windowSteps: Int = DEFAULT_WINDOW_STEPS,
        lastVerifiedStep: Long = Long.MIN_VALUE
    ): Long? {
        val clean = normalizeDigits(userCode)
        if (clean.length != digits || !clean.all { it in '0'..'9' }) return null
        val keyBytes = runCatching { decodeBase32(base32Secret) }.getOrNull() ?: return null
        if (keyBytes.isEmpty()) return null

        val currentStep = currentTimeStep(timeMillis, periodSeconds)
        val safeWindow = windowSteps.coerceIn(0, 3)
        for (offset in -safeWindow..safeWindow) {
            val candidateStep = currentStep + offset
            if (candidateStep < 0L || candidateStep <= lastVerifiedStep) continue
            val expected = generateHotp(keyBytes, candidateStep, digits)
            if (constantTimeEquals(expected, clean)) {
                return candidateStep
            }
        }
        return null
    }

    /**
     * Builds a standard otpauth:// URI compatible with Google Authenticator, Authy,
     * Microsoft Authenticator, and 1Password.
     */
    fun buildOtpAuthUri(
        base32Secret: String,
        accountLabel: String,
        issuer: String = "MyPayPOS",
        digits: Int = DEFAULT_DIGITS,
        periodSeconds: Long = DEFAULT_PERIOD_SECONDS
    ): String {
        val cleanSecret = base32Secret.uppercase(Locale.ENGLISH).replace(" ", "").trim()
        val cleanIssuer = issuer.trim().ifBlank { "MyPayPOS" }
        val cleanAccount = accountLabel.trim().ifBlank { "Account" }
        val encIssuer = URLEncoder.encode(cleanIssuer, "UTF-8").replace("+", "%20")
        val encAccount = URLEncoder.encode(cleanAccount, "UTF-8").replace("+", "%20")
        return "otpauth://totp/$encIssuer:$encAccount?secret=$cleanSecret&issuer=$encIssuer&algorithm=SHA1&digits=$digits&period=$periodSeconds"
    }

    /**
     * Generates single-use human-readable recovery codes (e.g. "A7K9-M2P4").
     */
    fun generateRecoveryCodes(count: Int = 8): List<String> {
        val safeCount = count.coerceIn(4, 16)
        val codes = LinkedHashSet<String>(safeCount)
        while (codes.size < safeCount) {
            val sb = StringBuilder(9)
            for (i in 0 until 8) {
                if (i == 4) sb.append('-')
                sb.append(RECOVERY_ALPHABET[secureRandom.nextInt(RECOVERY_ALPHABET.length)])
            }
            codes.add(sb.toString())
        }
        return codes.toList()
    }

    /**
     * Generates a cryptographically strong 256-bit (64 lowercase hex chars) per-batch salt.
     */
    fun generateRecoverySalt(byteLength: Int = 32): String {
        val safeLen = byteLength.coerceIn(16, 64)
        val bytes = ByteArray(safeLen)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun normalizeRecoveryCode(raw: String): String {
        val stripped = raw.uppercase(Locale.ENGLISH).filter { it.isLetterOrDigit() }
        return if (stripped.length == 8) "${stripped.substring(0, 4)}-${stripped.substring(4)}" else stripped
    }

    fun hashRecoveryCode(code: String, salt: String): String {
        val normalized = normalizeRecoveryCode(code)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$salt::$normalized".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun constantTimeEquals(a: String, b: String): Boolean {
        val aBytes = a.toByteArray(Charsets.UTF_8)
        val bBytes = b.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(aBytes, bBytes)
    }

    fun formatSecretForDisplay(secret: String): String {
        val clean = secret.uppercase(Locale.ENGLISH).replace(" ", "").trim()
        return clean.chunked(4).joinToString(" ")
    }

    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input.trim()) {
            when (ch) {
                in '0'..'9' -> sb.append(ch)
                in '\u0AE6'..'\u0AEF' -> sb.append(('0'.code + (ch.code - '\u0AE6'.code)).toChar())
                in '\u0966'..'\u096F' -> sb.append(('0'.code + (ch.code - '\u0966'.code)).toChar())
            }
        }
        return sb.toString()
    }
}
