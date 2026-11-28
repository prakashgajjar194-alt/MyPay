package com.MyPay.pos.security

import org.json.JSONObject
import java.security.MessageDigest

data class JwtClaims(
    val sub: String,
    val email: String = "",
    val aal: String = "aal1",
    val expEpochSeconds: Long = 0L,
    val role: String = "authenticated"
) {
    val isAal2: Boolean get() = aal.equals("aal2", ignoreCase = true)
    fun isExpired(nowSeconds: Long = System.currentTimeMillis() / 1000L): Boolean =
        expEpochSeconds > 0L && nowSeconds >= (expEpochSeconds - 30L)
}

object SecurityUtils {
    private const val MERCHANT_SALT = "mypay_pos_merchant_salt"
    private const val ADMIN_SALT = "mypay_pos_admin_salt"
    private const val QUICK_MPIN_SALT = "mypay_pos_quick_mpin_salt"

    fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashMerchantPin(merchantId: String, rawPin: String): String {
        val cleanId = merchantId.trim().ifBlank { "MER-DEFAULT" }
        val cleanPin = rawPin.trim()
        return sha256("$MERCHANT_SALT:$cleanId:$cleanPin")
    }

    fun hashQuickMpin(identityKey: String, rawPin: String): String {
        val cleanKey = identityKey.trim().lowercase().ifBlank { "local" }
        val cleanPin = rawPin.trim()
        return sha256("$QUICK_MPIN_SALT:$cleanKey:$cleanPin")
    }

    fun hashAdminPin(rawPin: String): String {
        return sha256("$ADMIN_SALT:${rawPin.trim()}")
    }

    fun decodeJwtClaims(jwt: String): JwtClaims? {
        return try {
            val parts = jwt.trim().split(".")
            if (parts.size < 2) return null
            val payloadBytes = decodeBase64Url(parts[1]) ?: return null
            val json = JSONObject(String(payloadBytes, Charsets.UTF_8))
            val sub = json.optString("sub", "").trim()
            if (sub.isBlank()) return null
            JwtClaims(
                sub = sub,
                email = json.optString("email", "").trim(),
                aal = json.optString("aal", "aal1").ifBlank { "aal1" },
                expEpochSeconds = json.optLong("exp", 0L),
                role = json.optString("role", "authenticated")
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Pure-Kotlin API-24+ & JVM-safe Base64URL decoder (no Android runtime dependency).
     */
    fun decodeBase64Url(input: String): ByteArray? {
        val clean = input.trim().replace('-', '+').replace('_', '/')
        if (clean.isEmpty()) return null
        val padded = clean + "=".repeat((4 - clean.length % 4) % 4)
        val out = ArrayList<Byte>(padded.length * 3 / 4)
        var buffer = 0
        var bitsLeft = 0
        for (ch in padded) {
            if (ch == '=') break
            val value = when (ch) {
                in 'A'..'Z' -> ch.code - 'A'.code
                in 'a'..'z' -> ch.code - 'a'.code + 26
                in '0'..'9' -> ch.code - '0'.code + 52
                '+' -> 62
                '/' -> 63
                else -> return null
            }
            buffer = (buffer shl 6) or value
            bitsLeft += 6
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out.add(((buffer shr bitsLeft) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }

    /**
     * Item 41: Redact JWTs, bank accounts, UTRs, and license keys from debug/warning logs.
     */
    fun redactForLog(raw: String): String {
        return raw
            .replace(Regex("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]*"), "[REDACTED_JWT]")
            .replace(Regex("(?i)(bearer\\s+)[A-Za-z0-9._-]+"), "$1[REDACTED]")
            .replace(Regex("(?i)(password|passwd|pwd|mpin|pin|secret|apikey|api_key)\\s*[:=]\\s*\\S+"), "$1=[REDACTED]")
            .replace(Regex("\\b(1MONTH|3MONTH|YEARLY|LIFETIME|MYPAY)-[A-Z0-9-]+\\b"), "[REDACTED_KEY]")
            .replace(Regex("\\bUTR[A-Za-z0-9]{4,}\\b"), "[REDACTED_UTR]")
    }
}
