package com.MyPay.pos.totp

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

data class TotpUiState(
    val isLoading: Boolean = false,
    val isEnabled: Boolean = false,
    val isCloudBacked: Boolean = false,
    val activeFactorId: String = "",
    val activeFriendlyName: String = "",
    val aalStatus: TotpAalStatus = TotpAalStatus("aal1", "aal1"),
    val isLocalTotpVerified: Boolean = false,
    val isRecoveryCodeVerified: Boolean = false,
    val pendingEnrollment: TotpEnrollment? = null,
    val generatedRecoveryCodes: List<String> = emptyList(),
    val remainingRecoveryCodesCount: Int = 0,
    val isLastVerificationSuccess: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

/**
 * Hardened standalone controller for the TOTP 2FA Module:
 * - Strictly separates Server-Verified Cloud AAL2 JWT (`aalStatus.isAal2`) from Local TOTP checks (`isLocalTotpVerified`).
 *   Local/offline TOTP verification NEVER claims `aal2`.
 * - Enforces Fail-Closed AndroidKeyStore encryption via [TotpVaultStore] (no plaintext/Base64 fallback).
 * - Uses server-side PostgreSQL RPC verification for Cloud Recovery Codes.
 * - Serializes concurrent OTP & Recovery Code verification via [Mutex] to prevent race-condition replay attacks.
 * - Exposes [resetSessionState] for immediate 2FA state wipe on Logout & Session Expiry.
 */
class TotpModuleController(
    context: Context,
    val cloudService: SupabaseTotpService = SupabaseTotpService(),
    private val vaultStore: TotpVaultStore = TotpVaultStore(context),
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) {
    private val _uiState = MutableStateFlow(TotpUiState())
    val uiState: StateFlow<TotpUiState> = _uiState.asStateFlow()

    private val verificationMutex = Mutex()

    suspend fun refreshStatus(
        accessToken: String = "",
        userKey: String
    ) {
        val cleanUser = userKey.trim().ifBlank { "local_default" }
        _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)

        val local = vaultStore.load(cleanUser)
        val canUseCloud = cloudService.isConfigured() && accessToken.isNotBlank()
        if (canUseCloud) {
            val factorsRes = cloudService.listFactors(accessToken)
            val aalRes = cloudService.getAalStatus(accessToken)
            val aal = aalRes.getOrDefault(TotpAalStatus("aal1", "aal1"))
            if (factorsRes.isSuccess) {
                val verified = factorsRes.getOrThrow().firstOrNull { it.isVerified }
                if (verified != null) {
                    val serverRecoveryCount = cloudService.getCloudRecoveryCodeCount(accessToken).getOrNull()
                        ?: _uiState.value.remainingRecoveryCodesCount
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isEnabled = true,
                        isCloudBacked = true,
                        activeFactorId = verified.id,
                        activeFriendlyName = verified.friendlyName,
                        aalStatus = aal,
                        isLocalTotpVerified = false,
                        remainingRecoveryCodesCount = serverRecoveryCount
                    )
                    return
                }
            }
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                isEnabled = local?.isEnabled == true && local.secret.isNotBlank() && !local.isCloudBacked,
                isCloudBacked = false,
                activeFactorId = if (local?.isCloudBacked == false) local.factorId else "",
                activeFriendlyName = if (local?.isCloudBacked == false) local.friendlyName else "",
                aalStatus = aal,
                isLocalTotpVerified = false,
                remainingRecoveryCodesCount = if (local?.isCloudBacked == false) local.recoveryCodeHashes.size else 0
            )
            return
        }

        // Offline/Local mode ALWAYS reports AAL1 (never falsely displays AAL2!)
        _uiState.value = _uiState.value.copy(
            isLoading = false,
            isEnabled = local?.isEnabled == true && local.secret.isNotBlank(),
            isCloudBacked = false,
            activeFactorId = local?.factorId.orEmpty(),
            activeFriendlyName = local?.friendlyName.orEmpty(),
            aalStatus = TotpAalStatus(currentLevel = "aal1", nextLevel = "aal1"),
            remainingRecoveryCodesCount = local?.recoveryCodeHashes?.size ?: 0
        )
    }

    suspend fun startEnrollment(
        accessToken: String = "",
        userKey: String,
        accountLabel: String,
        friendlyName: String = "MyPay Authenticator"
    ): Result<TotpEnrollment> {
        _uiState.value = _uiState.value.copy(
            isLoading = true,
            errorMessage = null,
            statusMessage = null,
            generatedRecoveryCodes = emptyList()
        )
        val cleanAccount = accountLabel.trim().ifBlank { userKey.trim().ifBlank { "Account" } }
        val cleanFriendly = friendlyName.trim().ifBlank { "MyPay Authenticator" }

        if (cloudService.isConfigured() && accessToken.isNotBlank()) {
            val cloudEnroll = cloudService.enrollTotpFactor(
                accessToken = accessToken,
                friendlyName = cleanFriendly,
                issuer = "MyPayPOS"
            )
            if (cloudEnroll.isSuccess) {
                val enrollment = cloudEnroll.getOrThrow()
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    pendingEnrollment = enrollment
                )
                return Result.success(enrollment)
            }
        }

        // Local RFC 6238 TOTP enrollment (offline-only, strictly AAL1)
        val secret = TotpCryptoEngine.generateBase32Secret(20)
        val uri = TotpCryptoEngine.buildOtpAuthUri(
            base32Secret = secret,
            accountLabel = cleanAccount,
            issuer = "MyPayPOS"
        )
        val localEnrollment = TotpEnrollment(
            factorId = "local_totp_${UUID.randomUUID()}",
            friendlyName = cleanFriendly,
            secret = secret,
            otpAuthUri = uri,
            isCloudBacked = false
        )
        _uiState.value = _uiState.value.copy(
            isLoading = false,
            pendingEnrollment = localEnrollment
        )
        return Result.success(localEnrollment)
    }

    suspend fun confirmEnrollment(
        accessToken: String = "",
        userKey: String,
        verificationCode: String,
        onSessionElevated: ((TotpVerificationResult) -> Unit)? = null
    ): Result<TotpVerificationResult> = verificationMutex.withLock {
        val cleanUser = userKey.trim().ifBlank { "local_default" }
        val pending = _uiState.value.pendingEnrollment
            ?: return@withLock Result.failure(IllegalStateException("Start TOTP setup first"))
        val cleanCode = TotpCryptoEngine.normalizeDigits(verificationCode)
        if (cleanCode.length != 6) {
            val err = "6 અંકનો માન્ય TOTP કોડ દાખલ કરો"
            _uiState.value = _uiState.value.copy(errorMessage = err)
            return@withLock Result.failure(IllegalArgumentException(err))
        }

        _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)

        val recoveryCodes = TotpCryptoEngine.generateRecoveryCodes(8)
        val salt = TotpCryptoEngine.generateRecoverySalt(32)
        val hashes = recoveryCodes.map { TotpCryptoEngine.hashRecoveryCode(it, salt) }

        if (pending.isCloudBacked && cloudService.isConfigured() && accessToken.isNotBlank()) {
            val verifyRes = cloudService.challengeAndVerify(accessToken, pending.factorId, cleanCode)
            if (verifyRes.isFailure) {
                val err = verifyRes.exceptionOrNull()?.message ?: "TOTP ચકાસણી નિષ્ફળ"
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err)
                return@withLock verifyRes
            }
            val result = verifyRes.getOrThrow()
            // Store hashed recovery codes strictly on Supabase server using the newly elevated AAL2 JWT
            val effectiveToken = result.accessToken.ifBlank { accessToken }
            val storedServerRes = cloudService.storeCloudRecoveryCodes(
                accessToken = effectiveToken,
                factorId = pending.factorId,
                salt = salt,
                codeHashes = hashes
            )
            val storedCount = storedServerRes.getOrDefault(0)
            val recoveryStoreError = if (storedServerRes.isFailure) {
                storedServerRes.exceptionOrNull()?.message ?: "Cloud recovery codes store failed"
            } else {
                null
            }

            _uiState.value = _uiState.value.copy(
                isLoading = false,
                isEnabled = true,
                isCloudBacked = true,
                activeFactorId = pending.factorId,
                activeFriendlyName = pending.friendlyName,
                aalStatus = TotpAalStatus(currentLevel = result.aal, nextLevel = "aal2"),
                isLocalTotpVerified = false,
                pendingEnrollment = null,
                generatedRecoveryCodes = if (storedServerRes.isSuccess && storedCount > 0) recoveryCodes else emptyList(),
                remainingRecoveryCodesCount = storedCount,
                isLastVerificationSuccess = true,
                errorMessage = recoveryStoreError,
                statusMessage = if (result.isAal2) {
                    "Cloud TOTP 2FA સક્રિય થઈ ગયું છે (Server AAL2 Verified)"
                } else {
                    "Cloud TOTP 2FA સક્રિય થઈ ગયું છે (AAL1)"
                }
            )
            if (result.isAal2) {
                onSessionElevated?.invoke(result)
            }
            return@withLock Result.success(result.copy(remainingRecoveryCodes = storedCount))
        }

        // Local RFC 6238 verification -> MUST persist via Fail-Closed Keystore and NEVER claim AAL2!
        val matchedStep = TotpCryptoEngine.verifyCode(
            base32Secret = pending.secret,
            userCode = cleanCode,
            timeMillis = clockMillis(),
            windowSteps = TotpCryptoEngine.DEFAULT_WINDOW_STEPS
        )
        if (matchedStep == null) {
            val err = "ખોટો 6-અંકનો TOTP કોડ. Authenticator App નો નવો કોડ નાખો."
            _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err)
            return@withLock Result.failure(IllegalArgumentException(err))
        }

        val saveRes = vaultStore.save(
            LocalTotpRecord(
                userKey = cleanUser,
                factorId = pending.factorId,
                friendlyName = pending.friendlyName,
                secret = pending.secret,
                isEnabled = true,
                isCloudBacked = false,
                lastVerifiedStep = matchedStep,
                recoveryCodeSalt = salt,
                recoveryCodeHashes = hashes
            )
        )
        if (saveRes.isFailure) {
            val err = "સુરક્ષિત Keystore Encryption ઉપલબ્ધ નથી — Local TOTP સેવ કરી શકાતું નથી (Fail-Closed)"
            _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err)
            return@withLock Result.failure(saveRes.exceptionOrNull() ?: TotpKeystoreUnavailableException(err))
        }

        // Strictly AAL1 (isAal2 = false, isLocalVerified = true)
        val localResult = TotpVerificationResult(
            aal = "aal1",
            isAal2 = false,
            isLocalVerified = true,
            remainingRecoveryCodes = hashes.size
        )
        _uiState.value = _uiState.value.copy(
            isLoading = false,
            isEnabled = true,
            isCloudBacked = false,
            activeFactorId = pending.factorId,
            activeFriendlyName = pending.friendlyName,
            aalStatus = TotpAalStatus(currentLevel = "aal1", nextLevel = "aal1"),
            isLocalTotpVerified = true,
            pendingEnrollment = null,
            generatedRecoveryCodes = recoveryCodes,
            remainingRecoveryCodesCount = hashes.size,
            isLastVerificationSuccess = true,
            statusMessage = "Local TOTP 2FA સક્રિય થઈ ગયું છે (Local Only • AAL1)"
        )
        return@withLock Result.success(localResult)
    }

    /**
     * Serialized (Mutex-protected) verification of 6-digit TOTP or single-use Recovery Code.
     * - Cloud MFA verifies TOTP via Supabase Auth MFA (grants real AAL2 JWT) and Recovery Codes via server RPC.
     * - Local MFA verifies RFC 6238 TOTP with strict step replay protection and ALWAYS stays AAL1 (`isAal2 = false`).
     */
    suspend fun verifyCode(
        accessToken: String = "",
        userKey: String,
        inputCode: String,
        onSessionElevated: ((TotpVerificationResult) -> Unit)? = null
    ): Result<TotpVerificationResult> = verificationMutex.withLock {
        val cleanUser = userKey.trim().ifBlank { "local_default" }
        val trimmed = inputCode.trim()
        if (trimmed.isBlank()) {
            val err = "TOTP અથવા Recovery કોડ દાખલ કરો"
            _uiState.value = _uiState.value.copy(errorMessage = err)
            return@withLock Result.failure(IllegalArgumentException(err))
        }

        _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null, statusMessage = null)
        val local = vaultStore.load(cleanUser)
        val digitsOnly = TotpCryptoEngine.normalizeDigits(trimmed)
        val normalizedRecovery = TotpCryptoEngine.normalizeRecoveryCode(trimmed)
        val isCloudMode = _uiState.value.isCloudBacked && cloudService.isConfigured() && accessToken.isNotBlank()

        val isPure6DigitOtp = digitsOnly.length == 6 && trimmed.all {
            it.isDigit() || it.isWhitespace() || it in '\u0AE6'..'\u0AEF' || it in '\u0966'..'\u096F'
        }

        // 1. Recovery Code Path
        if (!isPure6DigitOtp && normalizedRecovery.length == 9) {
            if (isCloudMode) {
                // Strictly Server-Side Cloud Recovery Verification (NEVER local fallback for cloud MFA!)
                val serverRes = cloudService.verifyCloudRecoveryCode(accessToken, normalizedRecovery)
                if (serverRes.isFailure) {
                    val err = serverRes.exceptionOrNull()?.message ?: "અમાન્ય અથવા પહેલાં વપરાયેલ Cloud Recovery Code"
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err, isLastVerificationSuccess = false)
                    return@withLock Result.failure(serverRes.exceptionOrNull() ?: SecurityException(err))
                }
                val verified = serverRes.getOrThrow()
                // Recovery code verification NEVER claims or elevates to AAL2!
                val res = TotpVerificationResult(
                    aal = "aal1",
                    isAal2 = false,
                    isLocalVerified = false,
                    usedRecoveryCode = true,
                    isServerVerifiedRecovery = true,
                    remainingRecoveryCodes = verified.remainingCount
                )
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRecoveryCodeVerified = true,
                    remainingRecoveryCodesCount = verified.remainingCount,
                    isLastVerificationSuccess = true,
                    statusMessage = "Server Recovery Code માન્ય થયો (બાકી કોડ: ${verified.remainingCount})"
                )
                return@withLock Result.success(res)
            }

            // Local-only recovery code path (strictly AAL1!)
            if (local != null && !local.isCloudBacked && local.recoveryCodeHashes.isNotEmpty()) {
                val candidateHash = TotpCryptoEngine.hashRecoveryCode(normalizedRecovery, local.recoveryCodeSalt)
                val matchedIndex = local.recoveryCodeHashes.indexOfFirst { TotpCryptoEngine.constantTimeEquals(it, candidateHash) }
                if (matchedIndex >= 0) {
                    val remaining = local.recoveryCodeHashes.toMutableList().apply { removeAt(matchedIndex) }
                    val saveRes = vaultStore.save(local.copy(recoveryCodeHashes = remaining))
                    if (saveRes.isFailure) {
                        val err = "Keystore Error: Recovery Code અપડેટ ન થઈ શક્યો (Fail-Closed)"
                        _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err, isLastVerificationSuccess = false)
                        return@withLock Result.failure(saveRes.exceptionOrNull() ?: TotpKeystoreUnavailableException(err))
                    }
                    val res = TotpVerificationResult(
                        aal = "aal1",
                        isAal2 = false,
                        isLocalVerified = true,
                        usedRecoveryCode = true,
                        isServerVerifiedRecovery = false,
                        remainingRecoveryCodes = remaining.size
                    )
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        aalStatus = TotpAalStatus("aal1", "aal1"),
                        isLocalTotpVerified = true,
                        isRecoveryCodeVerified = true,
                        remainingRecoveryCodesCount = remaining.size,
                        isLastVerificationSuccess = true,
                        statusMessage = "Local Recovery Code માન્ય થયો (AAL1 • બાકી કોડ: ${remaining.size})"
                    )
                    return@withLock Result.success(res)
                }
            }
            val err = "અમાન્ય અથવા પહેલાં વપરાયેલ Recovery Code"
            _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err, isLastVerificationSuccess = false)
            return@withLock Result.failure(IllegalArgumentException(err))
        }

        if (digitsOnly.length != 6) {
            val err = "6 અંકનો માન્ય TOTP કોડ દાખલ કરો"
            _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err, isLastVerificationSuccess = false)
            return@withLock Result.failure(IllegalArgumentException(err))
        }

        // 2. Cloud Supabase MFA Verification (Grants real server-signed AAL2 JWT)
        val factorId = _uiState.value.activeFactorId.ifBlank { local?.factorId.orEmpty() }
        if (isCloudMode && factorId.isNotBlank()) {
            val res = cloudService.challengeAndVerify(accessToken, factorId, digitsOnly)
            if (res.isSuccess) {
                val verified = res.getOrThrow()
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    aalStatus = TotpAalStatus(currentLevel = verified.aal, nextLevel = "aal2"),
                    isLastVerificationSuccess = true,
                    statusMessage = if (verified.isAal2) {
                        "Cloud TOTP Verify થયું (Server AAL2 Elevated)"
                    } else {
                        "Cloud TOTP Verify થયું"
                    }
                )
                if (verified.isAal2) {
                    onSessionElevated?.invoke(verified)
                }
                return@withLock res
            } else {
                val err = res.exceptionOrNull()?.message ?: "TOTP કોડ અમાન્ય છે"
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err, isLastVerificationSuccess = false)
                return@withLock res
            }
        }

        // 3. Local RFC 6238 Verification (Strict replay protection, NEVER claims AAL2)
        if (local == null || !local.isEnabled || local.secret.isBlank()) {
            val err = "આ એકાઉન્ટ માટે TOTP 2FA સક્રિય નથી"
            _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err, isLastVerificationSuccess = false)
            return@withLock Result.failure(IllegalStateException(err))
        }

        val matchedStep = TotpCryptoEngine.verifyCode(
            base32Secret = local.secret,
            userCode = digitsOnly,
            timeMillis = clockMillis(),
            windowSteps = TotpCryptoEngine.DEFAULT_WINDOW_STEPS,
            lastVerifiedStep = local.lastVerifiedStep
        )
        if (matchedStep == null) {
            val err = "TOTP કોડ અમાન્ય છે અથવા પહેલાં વપરાઈ ચૂક્યો છે"
            _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err, isLastVerificationSuccess = false)
            return@withLock Result.failure(IllegalArgumentException(err))
        }

        val saveRes = vaultStore.save(local.copy(lastVerifiedStep = matchedStep))
        if (saveRes.isFailure) {
            val err = "Keystore Error: Replay state સેવ ન થઈ શક્યો (Fail-Closed)"
            _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err, isLastVerificationSuccess = false)
            return@withLock Result.failure(saveRes.exceptionOrNull() ?: TotpKeystoreUnavailableException(err))
        }

        val res = TotpVerificationResult(
            aal = "aal1",
            isAal2 = false,
            isLocalVerified = true
        )
        _uiState.value = _uiState.value.copy(
            isLoading = false,
            aalStatus = TotpAalStatus(currentLevel = "aal1", nextLevel = "aal1"),
            isLocalTotpVerified = true,
            isLastVerificationSuccess = true,
            statusMessage = "Local TOTP કોડ Verify થયો (Local Only • AAL1)"
        )
        return@withLock Result.success(res)
    }

    suspend fun disableTotp(
        accessToken: String = "",
        userKey: String
    ): Result<Unit> = verificationMutex.withLock {
        val cleanUser = userKey.trim().ifBlank { "local_default" }
        _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null, statusMessage = null)

        val local = vaultStore.load(cleanUser)
        val factorId = _uiState.value.activeFactorId.ifBlank { local?.factorId.orEmpty() }
        if (_uiState.value.isCloudBacked &&
            cloudService.isConfigured() &&
            accessToken.isNotBlank() &&
            factorId.isNotBlank()
        ) {
            // Security Fix #4: Server-side AAL2 + Factor Ownership enforcement before MFA unenroll
            val authGate = cloudService.authorizeSensitiveAction(
                accessToken = accessToken,
                action = SensitiveActionAllowlist.MFA_UNENROLL,
                factorId = factorId
            )
            if (authGate.isFailure) {
                val err = authGate.exceptionOrNull()?.message ?: "MFA બંધ કરવા માટે AAL2 વેરિફિકેશન અને ફેક્ટર ઓનરશિપ જરૂરી છે"
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err)
                return@withLock Result.failure(authGate.exceptionOrNull() ?: SecurityException(err))
            }

            // Purge all server-side recovery codes for this factor BEFORE unenrolling (fail-closed)
            val revokeRes = cloudService.revokeCloudRecoveryCodes(accessToken, factorId)
            if (revokeRes.isFailure) {
                val err = revokeRes.exceptionOrNull()?.message ?: "Recovery codes રદ કરવામાં નિષ્ફળ"
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err)
                return@withLock Result.failure(revokeRes.exceptionOrNull() ?: SecurityException(err))
            }

            val unenrollRes = cloudService.unenrollFactor(accessToken, factorId)
            if (unenrollRes.isFailure) {
                val err = unenrollRes.exceptionOrNull()?.message ?: "TOTP બંધ કરવામાં નિષ્ફળ"
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err)
                return@withLock unenrollRes
            }
        }

        vaultStore.clear(cleanUser)
        _uiState.value = TotpUiState(
            isLoading = false,
            isEnabled = false,
            isCloudBacked = false,
            aalStatus = TotpAalStatus("aal1", "aal1"),
            statusMessage = "TOTP 2FA બંધ કરવામાં આવ્યું છે"
        )
        return@withLock Result.success(Unit)
    }

    /**
     * Regenerates a fresh batch of 8 single-use recovery codes using a fresh 256-bit SecureRandom salt.
     * For Cloud MFA: strictly enforces server-side `mfa_recovery_reset` (AAL2 + factor ownership) first.
     */
    suspend fun regenerateRecoveryCodes(
        accessToken: String = "",
        userKey: String
    ): Result<List<String>> = verificationMutex.withLock {
        val cleanUser = userKey.trim().ifBlank { "local_default" }
        _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null, statusMessage = null)

        val freshCodes = TotpCryptoEngine.generateRecoveryCodes(8)
        val freshSalt = TotpCryptoEngine.generateRecoverySalt(32)
        val freshHashes = freshCodes.map { TotpCryptoEngine.hashRecoveryCode(it, freshSalt) }

        val local = vaultStore.load(cleanUser)
        val factorId = _uiState.value.activeFactorId.ifBlank { local?.factorId.orEmpty() }
        if (_uiState.value.isCloudBacked && cloudService.isConfigured() && accessToken.isNotBlank()) {
            if (factorId.isBlank()) {
                val err = "સક્રિય Cloud TOTP ફેક્ટર મળ્યું નથી"
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err)
                return@withLock Result.failure(IllegalStateException(err))
            }
            val authGate = cloudService.authorizeSensitiveAction(
                accessToken = accessToken,
                action = SensitiveActionAllowlist.MFA_RECOVERY_RESET,
                factorId = factorId
            )
            if (authGate.isFailure) {
                val err = authGate.exceptionOrNull()?.message ?: "Recovery codes બદલવા માટે AAL2 અને factor ownership જરૂરી છે"
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err)
                return@withLock Result.failure(authGate.exceptionOrNull() ?: SecurityException(err))
            }
            val storeRes = cloudService.storeCloudRecoveryCodes(
                accessToken = accessToken,
                factorId = factorId,
                salt = freshSalt,
                codeHashes = freshHashes
            )
            if (storeRes.isFailure) {
                val err = storeRes.exceptionOrNull()?.message ?: "નવા Recovery codes સર્વર પર સેવ ન થઈ શક્યા"
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err)
                return@withLock Result.failure(storeRes.exceptionOrNull() ?: SecurityException(err))
            }
            val storedCount = storeRes.getOrDefault(freshCodes.size)
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                generatedRecoveryCodes = freshCodes,
                remainingRecoveryCodesCount = storedCount,
                statusMessage = "નવા $storedCount Cloud Recovery Codes સુરક્ષિત રીતે જનરેટ થઈ ગયા છે"
            )
            return@withLock Result.success(freshCodes)
        }

        if (local == null || !local.isEnabled || local.secret.isBlank()) {
            val err = "આ એકાઉન્ટ માટે TOTP 2FA સક્રિય નથી"
            _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err)
            return@withLock Result.failure(IllegalStateException(err))
        }
        val saveRes = vaultStore.save(local.copy(recoveryCodeSalt = freshSalt, recoveryCodeHashes = freshHashes))
        if (saveRes.isFailure) {
            val err = "Keystore Error: નવા Recovery Codes સેવ ન થઈ શક્યા (Fail-Closed)"
            _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err)
            return@withLock Result.failure(saveRes.exceptionOrNull() ?: TotpKeystoreUnavailableException(err))
        }
        _uiState.value = _uiState.value.copy(
            isLoading = false,
            generatedRecoveryCodes = freshCodes,
            remainingRecoveryCodesCount = freshHashes.size,
            statusMessage = "નવા ${freshHashes.size} Local Recovery Codes જનરેટ થઈ ગયા છે"
        )
        return@withLock Result.success(freshCodes)
    }

    /**
     * Server-side sensitive API authorization gate (`authorize_sensitive_api_action` RPC).
     * Enforces explicit allowlists, Super Admin vs Admin role checks, MFA factor ownership,
     * and Merchant Owner sensitive action AAL2 rules.
     */
    suspend fun authorizeSensitiveAction(
        accessToken: String,
        action: String,
        merchantId: String = "",
        factorId: String = ""
    ): Result<Boolean> {
        if (!cloudService.isConfigured() || accessToken.isBlank()) {
            return Result.failure(SecurityException("Server session required for sensitive action authorization"))
        }
        return cloudService.authorizeSensitiveAction(
            accessToken = accessToken,
            action = action,
            merchantId = merchantId,
            factorId = factorId
        ).mapCatching { res ->
            if (!res.authorized) {
                throw SecurityException("Server denied sensitive action '${res.action.ifBlank { action }}' (aal=${res.aal})")
            }
            true
        }
    }

    /**
     * Immediately clears all in-memory 2FA / AAL2 / pending enrollment / recovery display state.
     * MUST be called on Logout and Session Expiry so zero 2FA session state leaks across logins.
     */
    fun resetSessionState() {
        _uiState.value = TotpUiState()
    }

    fun cancelEnrollment() {
        _uiState.value = _uiState.value.copy(
            pendingEnrollment = null,
            errorMessage = null
        )
    }

    fun dismissRecoveryCodes() {
        _uiState.value = _uiState.value.copy(generatedRecoveryCodes = emptyList())
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(statusMessage = null, errorMessage = null)
    }
}
