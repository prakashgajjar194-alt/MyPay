package com.MyPay.pos

import android.app.Application
import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.sync.AuthSession
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.security.AndroidKeystoreAuthCipherProvider
import com.MyPay.pos.security.AuthKeystoreUnavailableException
import com.MyPay.pos.security.AuthTokenCipherProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AuthTokenEncryptionAndBackupRulesTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences(SupabaseAuthManager.AUTH_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    private fun buildJwt(uid: String, email: String, aal: String = "aal1"): String {
        val header = Base64.encodeToString(
            """{"alg":"HS256","typ":"JWT"}""".toByteArray(),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        val exp = (System.currentTimeMillis() / 1000L) + 3600L
        val payload = Base64.encodeToString(
            """{"sub":"$uid","email":"$email","aal":"$aal","exp":$exp}""".toByteArray(),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        return "$header.$payload.sig_secret_part"
    }

    @Test
    fun test1_authTokensAndPkceVerifierStoredEncrypted_zeroPlaintextInPrefs() {
        val accessJwt = buildJwt("uid-merchant-101", "hpgajjar194@gmail.com", "aal1")
        val refreshTok = "rt_live_super_secret_refresh_99887766"
        val expiresAt = System.currentTimeMillis() + 3600_000L

        val auth1 = SupabaseAuthManager(app)
        auth1.saveSession(
            AuthSession(
                accessToken = accessJwt,
                refreshToken = refreshTok,
                expiresAtEpochMs = expiresAt,
                authUid = "uid-merchant-101",
                email = "hpgajjar194@gmail.com",
                aal = "aal1"
            )
        )
        auth1.savePkceCodeVerifier("pkce_secret_verifier_1234567890")

        val rawPrefs = app.getSharedPreferences(SupabaseAuthManager.AUTH_PREFS_NAME, Context.MODE_PRIVATE).all
        val encSession = rawPrefs[SupabaseAuthManager.KEY_ENC_SESSION] as? String
        val encPkce = rawPrefs[SupabaseAuthManager.KEY_ENC_PKCE_VERIFIER] as? String
        val rawDump = rawPrefs.toString()

        assertNotNull("Encrypted auth session key MUST be persisted", encSession)
        assertTrue("Encrypted auth session MUST use AKSGCM1 header", encSession!!.startsWith(AndroidKeystoreAuthCipherProvider.PREFIX_GCM))
        assertNotNull("Encrypted PKCE verifier MUST be persisted", encPkce)
        assertTrue("Encrypted PKCE verifier MUST use AKSGCM1 header", encPkce!!.startsWith(AndroidKeystoreAuthCipherProvider.PREFIX_GCM))

        // Strictly zero plaintext leaks
        assertFalse("Plaintext access_token key MUST NOT exist", rawPrefs.containsKey("access_token"))
        assertFalse("Plaintext refresh_token key MUST NOT exist", rawPrefs.containsKey("refresh_token"))
        assertFalse("Plaintext pkce_code_verifier key MUST NOT exist", rawPrefs.containsKey("pkce_code_verifier"))
        assertFalse("Raw prefs MUST NOT contain plaintext access JWT", rawDump.contains(accessJwt))
        assertFalse("Raw prefs MUST NOT contain plaintext refresh token", rawDump.contains(refreshTok))
        assertFalse("Raw prefs MUST NOT contain plaintext PKCE verifier", rawDump.contains("pkce_secret_verifier_1234567890"))

        // Simulate app restart with fresh SupabaseAuthManager instance
        val auth2 = SupabaseAuthManager(app)
        val restored = auth2.loadSavedSession()
        assertNotNull("Restored session after app restart MUST succeed", restored)
        assertEquals(accessJwt, restored!!.accessToken)
        assertEquals(refreshTok, restored.refreshToken)
        assertEquals("uid-merchant-101", restored.authUid)
        assertEquals("hpgajjar194@gmail.com", restored.email)
        assertEquals("aal1", restored.aal)
        assertEquals(expiresAt, restored.expiresAtEpochMs)

        // PKCE verifier decrypted and consumed once
        assertEquals("pkce_secret_verifier_1234567890", auth2.consumePkceCodeVerifier())
        assertEquals("", auth2.consumePkceCodeVerifier())
    }

    @Test
    fun test2_legacyPlaintextSessionMigratesSeamlesslyWithoutBreakingLoginOrOfflineSync() {
        val legacyJwt = buildJwt("uid-legacy-shop", "legacy.merchant@mypay.in", "aal1")
        val legacyRefresh = "rt_legacy_offline_sync_token_554433"
        val legacyExpiry = System.currentTimeMillis() + 7200_000L

        // Pre-populate legacy plaintext SharedPreferences exactly as older app versions stored it
        val prefs = app.getSharedPreferences(SupabaseAuthManager.AUTH_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString("access_token", legacyJwt)
            .putString("refresh_token", legacyRefresh)
            .putString("auth_uid", "uid-legacy-shop")
            .putString("auth_email", "legacy.merchant@mypay.in")
            .putString("auth_aal", "aal1")
            .putLong("expires_at_ms", legacyExpiry)
            .putString("pkce_code_verifier", "legacy_pkce_inflight_987")
            .commit()

        val authManager = SupabaseAuthManager(app)
        val migratedSession = authManager.loadSavedSession()

        // 1. Existing logged-in session is preserved 100% intact for Login & Offline Sync
        assertNotNull("Legacy session MUST load transparently during migration", migratedSession)
        assertEquals(legacyJwt, migratedSession!!.accessToken)
        assertEquals(legacyRefresh, migratedSession.refreshToken)
        assertEquals("uid-legacy-shop", migratedSession.authUid)
        assertEquals("legacy.merchant@mypay.in", migratedSession.email)
        assertEquals("aal1", migratedSession.aal)
        assertEquals(legacyExpiry, migratedSession.expiresAtEpochMs)

        // 2. Legacy plaintext keys were immediately wiped and replaced with AKSGCM1 ciphertext
        val afterPrefs = prefs.all
        val encPayload = afterPrefs[SupabaseAuthManager.KEY_ENC_SESSION] as? String
        assertNotNull("Migrated encrypted session payload MUST be written", encPayload)
        assertTrue(encPayload!!.startsWith(AndroidKeystoreAuthCipherProvider.PREFIX_GCM))
        assertFalse("Legacy access_token key MUST be scrubbed", afterPrefs.containsKey("access_token"))
        assertFalse("Legacy refresh_token key MUST be scrubbed", afterPrefs.containsKey("refresh_token"))
        assertFalse("Legacy auth_uid key MUST be scrubbed", afterPrefs.containsKey("auth_uid"))
        assertFalse("Legacy auth_email key MUST be scrubbed", afterPrefs.containsKey("auth_email"))
        assertFalse("Legacy auth_aal key MUST be scrubbed", afterPrefs.containsKey("auth_aal"))
        assertFalse("Legacy expires_at_ms key MUST be scrubbed", afterPrefs.containsKey("expires_at_ms"))
        assertFalse("Raw prefs MUST NOT leak legacy access token", afterPrefs.toString().contains(legacyJwt))
        assertFalse("Raw prefs MUST NOT leak legacy refresh token", afterPrefs.toString().contains(legacyRefresh))

        // 3. Subsequent restart loads directly from encrypted storage
        val reloaded = SupabaseAuthManager(app).loadSavedSession()
        assertNotNull(reloaded)
        assertEquals(legacyJwt, reloaded!!.accessToken)
        assertEquals(legacyRefresh, reloaded.refreshToken)

        // 4. Legacy in-flight PKCE verifier is consumed once and immediately deleted
        assertEquals("legacy_pkce_inflight_987", authManager.consumePkceCodeVerifier())
        assertFalse(prefs.contains("pkce_code_verifier"))
    }

    @Test
    fun test3_failClosedWhenKeystoreUnavailable_andCorruptedCiphertextHandledGracefully() {
        val failingCipher = object : AuthTokenCipherProvider {
            override fun encrypt(plainText: String): String {
                throw AuthKeystoreUnavailableException("Simulated Keystore failure")
            }

            override fun decrypt(encoded: String): String {
                throw AuthKeystoreUnavailableException("Simulated Keystore decryption failure")
            }
        }

        val auth = SupabaseAuthManager(app, cipherProvider = failingCipher)
        val jwt = buildJwt("uid-failclosed", "admin@mypay.in", "aal2")
        auth.saveSession(
            AuthSession(
                accessToken = jwt,
                refreshToken = "rt_never_plaintext_000",
                expiresAtEpochMs = System.currentTimeMillis() + 3600_000L,
                authUid = "uid-failclosed",
                email = "admin@mypay.in",
                aal = "aal2"
            )
        )

        val prefs = app.getSharedPreferences(SupabaseAuthManager.AUTH_PREFS_NAME, Context.MODE_PRIVATE)
        assertTrue("Fail-closed saveSession MUST NEVER write plaintext tokens to disk", prefs.all.isEmpty())
        assertNull("loadSavedSession MUST return null when nothing was written", auth.loadSavedSession())

        // Corrupted ciphertext in prefs must clear safely without crashing
        prefs.edit().putString(SupabaseAuthManager.KEY_ENC_SESSION, "AKSGCM1:invalid_iv:corrupted_ct").commit()
        val healthyAuth = SupabaseAuthManager(app)
        assertNull("Corrupted ciphertext MUST safely return null", healthyAuth.loadSavedSession())
        assertFalse("Corrupted ciphertext MUST be scrubbed after failed decryption", prefs.contains(SupabaseAuthManager.KEY_ENC_SESSION))

        // Production AndroidKeystoreAuthCipherProvider MUST fail-closed (never silently fall back to plaintext) when AndroidKeyStore is absent on JVM
        val prodKeystoreProvider = AndroidKeystoreAuthCipherProvider()
        var threwFailClosed = false
        try {
            prodKeystoreProvider.encrypt("sensitive-token")
        } catch (_: AuthKeystoreUnavailableException) {
            threwFailClosed = true
        }
        assertTrue("Production AndroidKeystoreAuthCipherProvider MUST throw AuthKeystoreUnavailableException when Keystore is unavailable", threwFailClosed)
    }

    @Test
    fun test4_backupRulesAndDataExtractionRulesExcludeAllAuthAndSessionPrefs() {
        fun locate(relPath: String): File {
            val candidates = listOf(File(relPath), File("app/$relPath"), File("../app/$relPath"))
            return candidates.firstOrNull { it.exists() }
                ?: error("Expected project file not found: $relPath")
        }

        val manifestXml = locate("src/main/AndroidManifest.xml").readText()
        assertTrue(
            "AndroidManifest must wire fullBackupContent to @xml/backup_rules",
            manifestXml.contains("""android:fullBackupContent="@xml/backup_rules"""")
        )
        assertTrue(
            "AndroidManifest must wire dataExtractionRules to @xml/data_extraction_rules",
            manifestXml.contains("""android:dataExtractionRules="@xml/data_extraction_rules"""")
        )

        val requiredExclusions = listOf(
            "mypay_auth_session_prefs.xml",
            "mypay_totp_module_prefs.xml",
            "mypay_quick_unlock_prefs.xml",
            "mypay_pending_reg_prefs.xml"
        )

        val backupRulesXml = locate("src/main/res/xml/backup_rules.xml").readText()
        requiredExclusions.forEach { fileName ->
            assertTrue(
                "backup_rules.xml MUST exclude $fileName",
                backupRulesXml.contains("""<exclude domain="sharedpref" path="$fileName" />""")
            )
        }

        val extractionXml = locate("src/main/res/xml/data_extraction_rules.xml").readText()
        assertTrue(
            "data_extraction_rules.xml MUST enforce disableIfNoEncryptionCapabilities on cloud-backup",
            extractionXml.contains("""<cloud-backup disableIfNoEncryptionCapabilities="true">""")
        )
        val cloudBlock = extractionXml.substringAfter("<cloud-backup").substringBefore("</cloud-backup>")
        val transferBlock = extractionXml.substringAfter("<device-transfer>").substringBefore("</device-transfer>")

        requiredExclusions.forEach { fileName ->
            assertTrue(
                "cloud-backup MUST exclude $fileName",
                cloudBlock.contains("""<exclude domain="sharedpref" path="$fileName" />""")
            )
            assertTrue(
                "device-transfer MUST exclude $fileName",
                transferBlock.contains("""<exclude domain="sharedpref" path="$fileName" />""")
            )
        }
    }
}
