package com.MyPay.pos.totp

import com.MyPay.pos.data.model.PlatformAdminStatus
import com.MyPay.pos.data.sync.AuthSession
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.security.PlatformAdminRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SuperAdminAuthStage {
    LOGIN,
    ACCESS_DENIED,
    EMAIL_OTP_VERIFY,
    PASSWORD_RESET,
    PASSWORD_RESET_SET_NEW_PASSWORD,
    VERIFIED_UNLOCKED
}

data class SuperAdminAuthUiState(
    val stage: SuperAdminAuthStage = SuperAdminAuthStage.LOGIN,
    val isLoading: Boolean = false,
    val adminEmail: String = "",
    val adminRole: String = "NONE",
    val isEmailOtpVerified: Boolean = false,
    val otpSentTo: String = "",
    val passwordResetSentTo: String = "",
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val canAccessDashboard: Boolean
        get() = stage == SuperAdminAuthStage.VERIFIED_UNLOCKED &&
            isEmailOtpVerified &&
            adminRole == "SUPER_ADMIN"
}

/**
 * Dedicated controller for the streamlined 2-Step Super Admin Login:
 *  - Step 1: Email + Password (`signInWithPassword`) + strict active `SUPER_ADMIN` check
 *    in `public.platform_admins` (Merchant / ADMIN / SUPPORT accounts are strictly blocked).
 *  - Step 2: Automatic 6-Digit Email OTP (`POST /auth/v1/otp` with `create_user = false`,
 *    valid for 10 minutes) verified via `POST /auth/v1/verify` (`type = "email"`), which
 *    immediately unlocks the Super Admin Dashboard (`isAdminLoggedIn = true`).
 *  - Dedicated Super Admin Password Reset (`com.mypay.pos://auth/super-admin-reset`).
 *
 * Completely free of TOTP Authenticator / QR code enrollment and AAL2 factor locks.
 */
class SuperAdminAuthController(
    private val authManagerProvider: () -> SupabaseAuthManager,
    private val totpControllerProvider: () -> TotpModuleController,
    private val fallbackPlatformAdminResolver: suspend () -> Result<PlatformAdminStatus>,
    private val onSessionUpdated: (AuthSession, PlatformAdminStatus, Boolean) -> Unit,
    private val onNonSuperAdminRejected: () -> Unit = {}
) {
    private val _uiState = MutableStateFlow(SuperAdminAuthUiState())
    val uiState: StateFlow<SuperAdminAuthUiState> = _uiState.asStateFlow()

    @Volatile
    private var pendingRecoverySession: AuthSession? = null

    @Volatile
    private var verifiedSuperAdminUid: String = ""

    /**
     * Evaluates an existing authenticated session (if any) when opening the Super Admin Portal:
     * - Unauthenticated or Merchant/non-SUPER_ADMIN session -> shows dedicated Super Admin LOGIN.
     * - Already Email-OTP-verified SUPER_ADMIN in this session -> stays VERIFIED_UNLOCKED.
     * - Password-only SUPER_ADMIN session -> sends 6-digit Email OTP and routes to EMAIL_OTP_VERIFY.
     */
    suspend fun evaluateCurrentSession(currentSession: AuthSession?) {
        if (currentSession == null || !currentSession.isAuthenticated) {
            _uiState.value = SuperAdminAuthUiState(stage = SuperAdminAuthStage.LOGIN)
            return
        }
        if (_uiState.value.canAccessDashboard &&
            verifiedSuperAdminUid.isNotBlank() &&
            verifiedSuperAdminUid == currentSession.authUid
        ) {
            return
        }

        _uiState.value = _uiState.value.copy(
            isLoading = true,
            errorMessage = null,
            statusMessage = null
        )

        val serverStatus = resolveAuthoritativeAdminStatus(currentSession)
        val isStrictSuperAdmin = serverStatus.isPlatformAdmin &&
            serverStatus.isSuperAdmin &&
            serverStatus.role == "SUPER_ADMIN"

        if (!isStrictSuperAdmin) {
            _uiState.value = SuperAdminAuthUiState(
                stage = SuperAdminAuthStage.LOGIN,
                isLoading = false,
                statusMessage = "Dedicated Super Admin Login જરૂરી છે — માત્ર અધિકૃત SUPER_ADMIN એકાઉન્ટથી જ Login કરો."
            )
            return
        }

        sendOtpAndTransitionToVerify(
            session = currentSession,
            targetEmail = serverStatus.email.ifBlank { currentSession.email },
            customPrefix = null
        )
    }

    /**
     * Step 1: Super Admin Email + Password Login + strict `public.platform_admins` SUPER_ADMIN check,
     * followed immediately by sending the 6-digit Email OTP (`POST /auth/v1/otp` with `create_user = false`).
     */
    suspend fun loginSuperAdmin(email: String, password: String): Result<SuperAdminAuthStage> {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            val err = "માન્ય Super Admin Email ID દાખલ કરો"
            _uiState.value = _uiState.value.copy(errorMessage = err, statusMessage = null)
            return Result.failure(IllegalArgumentException(err))
        }
        if (password.length < 6) {
            val err = "ઓછામાં ઓછા 6 અક્ષરોનો Password દાખલ કરો"
            _uiState.value = _uiState.value.copy(errorMessage = err, statusMessage = null)
            return Result.failure(IllegalArgumentException(err))
        }

        val authManager = authManagerProvider()
        if (!authManager.isConfigured()) {
            val err = "Supabase Cloud auth configure થયેલું નથી. Super Admin login માટે cloud connection જરૂરી છે."
            _uiState.value = _uiState.value.copy(errorMessage = err, statusMessage = null)
            return Result.failure(IllegalStateException(err))
        }

        _uiState.value = _uiState.value.copy(
            isLoading = true,
            adminEmail = cleanEmail,
            isEmailOtpVerified = false,
            otpSentTo = "",
            errorMessage = null,
            statusMessage = null
        )

        val signInRes = authManager.signInWithPassword(cleanEmail, password)
        if (signInRes.isFailure) {
            val err = signInRes.exceptionOrNull()?.message ?: "Super Admin Login નિષ્ફળ થયું"
            _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err)
            return Result.failure(signInRes.exceptionOrNull() ?: IllegalStateException(err))
        }

        val session = signInRes.getOrThrow()
        val serverStatus = resolveAuthoritativeAdminStatus(session)
        val isStrictSuperAdmin = serverStatus.isPlatformAdmin &&
            serverStatus.isSuperAdmin &&
            serverStatus.role == "SUPER_ADMIN"

        if (!isStrictSuperAdmin) {
            // Strictly revoke & block any non-SUPER_ADMIN (Merchant / ADMIN / SUPPORT) account
            runCatching { authManager.signOut(session.accessToken) }
            verifiedSuperAdminUid = ""
            onNonSuperAdminRejected()
            val msg = when (serverStatus.role) {
                "ADMIN" -> "ADMIN રોલને આ Super Admin Security Portal ની પરવાનગી નથી. માત્ર અધિકૃત SUPER_ADMIN જ અહીં પ્રવેશ કરી શકે છે."
                "SUPPORT" -> "SUPPORT રોલને Super Admin Console અથવા સંવેદનશીલ ફેરફારોની પરવાનગી નથી."
                else -> "આ Email (${session.email}) Merchant / બિન-Super-Admin એકાઉન્ટ છે — Super Admin Portal માં Login ની પરવાનગી નથી. માત્ર અધિકૃત SUPER_ADMIN એકાઉન્ટથી જ Login કરો."
            }
            _uiState.value = SuperAdminAuthUiState(
                stage = SuperAdminAuthStage.ACCESS_DENIED,
                isLoading = false,
                adminEmail = session.email,
                adminRole = serverStatus.role,
                isEmailOtpVerified = false,
                errorMessage = msg
            )
            return Result.success(SuperAdminAuthStage.ACCESS_DENIED)
        }

        val targetEmail = serverStatus.email.ifBlank { session.email }.trim().lowercase()
        sendOtpAndTransitionToVerify(
            session = session,
            targetEmail = targetEmail,
            customPrefix = null
        )
        return Result.success(SuperAdminAuthStage.EMAIL_OTP_VERIFY)
    }

    private suspend fun sendOtpAndTransitionToVerify(
        session: AuthSession,
        targetEmail: String,
        customPrefix: String?
    ) {
        val pendingPlatformStatus = PlatformAdminStatus(
            isPlatformAdmin = true,
            role = PlatformAdminRole.SUPER_ADMIN,
            aal = session.aal.ifBlank { "aal1" },
            isAal2 = session.isAal2,
            email = targetEmail
        )
        // Session is authenticated as SUPER_ADMIN, but Dashboard remains locked until Step 2 Email OTP succeeds
        onSessionUpdated(session, pendingPlatformStatus, false)

        val otpRes = authManagerProvider().sendSuperAdminEmailOtp(targetEmail)
        if (otpRes.isSuccess) {
            val baseMsg = "6-અંકનો Email OTP $targetEmail પર મોકલી દેવામાં આવ્યો છે (10 મિનિટ સુધી માન્ય)."
            val fullMsg = if (customPrefix.isNullOrBlank()) baseMsg else "$customPrefix $baseMsg"
            _uiState.value = _uiState.value.copy(
                stage = SuperAdminAuthStage.EMAIL_OTP_VERIFY,
                isLoading = false,
                adminEmail = targetEmail,
                adminRole = "SUPER_ADMIN",
                isEmailOtpVerified = false,
                otpSentTo = targetEmail,
                errorMessage = null,
                statusMessage = fullMsg
            )
        } else {
            val err = otpRes.exceptionOrNull()?.message ?: "Email OTP મોકલવામાં નિષ્ફળ. કૃપા કરીને OTP ફરી મોકલો."
            _uiState.value = _uiState.value.copy(
                stage = SuperAdminAuthStage.EMAIL_OTP_VERIFY,
                isLoading = false,
                adminEmail = targetEmail,
                adminRole = "SUPER_ADMIN",
                isEmailOtpVerified = false,
                otpSentTo = "",
                statusMessage = customPrefix,
                errorMessage = err
            )
        }
    }

    /**
     * Step 2: Verifies the 6-digit Email OTP (`POST /auth/v1/verify` with `type = "email"`)
     * and immediately unlocks the Super Admin Dashboard (`isAdminLoggedIn = true`).
     */
    suspend fun verifyEmailOtp(otpCode: String): Result<AuthSession> {
        val cleanCode = TotpCryptoEngine.normalizeDigits(otpCode)
        if (cleanCode.length != 6) {
            val err = "6 અંકનો માન્ય Email OTP દાખલ કરો"
            _uiState.value = _uiState.value.copy(errorMessage = err)
            return Result.failure(IllegalArgumentException(err))
        }

        val targetEmail = _uiState.value.otpSentTo.ifBlank { _uiState.value.adminEmail }.trim().lowercase()
        if (targetEmail.isBlank() || !targetEmail.contains("@")) {
            val err = "પહેલા Super Admin Email + Password થી Login કરો"
            _uiState.value = _uiState.value.copy(stage = SuperAdminAuthStage.LOGIN, errorMessage = err)
            return Result.failure(IllegalStateException(err))
        }
        if (_uiState.value.adminRole != "SUPER_ADMIN") {
            val err = "માત્ર અધિકૃત SUPER_ADMIN માટે જ આ પ્રવેશ ઉપલબ્ધ છે"
            _uiState.value = _uiState.value.copy(stage = SuperAdminAuthStage.ACCESS_DENIED, errorMessage = err)
            return Result.failure(SecurityException(err))
        }

        _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null, statusMessage = null)

        val verifyRes = authManagerProvider().verifySuperAdminEmailOtp(targetEmail, cleanCode)
        if (verifyRes.isFailure) {
            val err = verifyRes.exceptionOrNull()?.message ?: "Email OTP અમાન્ય અથવા સમાપ્ત થયો છે. ફરીથી પ્રયાસ કરો."
            _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err)
            return verifyRes
        }

        val verifiedSession = verifyRes.getOrThrow()

        // Re-confirm active SUPER_ADMIN role in public.platform_admins with the verified session
        val serverStatus = resolveAuthoritativeAdminStatus(verifiedSession)
        val isStrictSuperAdmin = serverStatus.isPlatformAdmin &&
            serverStatus.isSuperAdmin &&
            serverStatus.role == "SUPER_ADMIN"

        if (!isStrictSuperAdmin) {
            runCatching { authManagerProvider().signOut(verifiedSession.accessToken) }
            verifiedSuperAdminUid = ""
            onNonSuperAdminRejected()
            val err = "આ એકાઉન્ટ ($targetEmail) હવે અધિકૃત SUPER_ADMIN નથી."
            _uiState.value = SuperAdminAuthUiState(
                stage = SuperAdminAuthStage.ACCESS_DENIED,
                isLoading = false,
                adminEmail = targetEmail,
                adminRole = serverStatus.role,
                errorMessage = err
            )
            return Result.failure(SecurityException(err))
        }

        val resolvedEmail = serverStatus.email.ifBlank { verifiedSession.email.ifBlank { targetEmail } }
        val verifiedPlatformStatus = PlatformAdminStatus(
            isPlatformAdmin = true,
            role = PlatformAdminRole.SUPER_ADMIN,
            aal = verifiedSession.aal.ifBlank { "aal1" },
            isAal2 = verifiedSession.isAal2 || serverStatus.isAal2,
            email = resolvedEmail
        )
        verifiedSuperAdminUid = verifiedSession.authUid
        onSessionUpdated(verifiedSession, verifiedPlatformStatus, true)

        _uiState.value = _uiState.value.copy(
            stage = SuperAdminAuthStage.VERIFIED_UNLOCKED,
            isLoading = false,
            adminEmail = resolvedEmail,
            adminRole = "SUPER_ADMIN",
            isEmailOtpVerified = true,
            otpSentTo = resolvedEmail,
            errorMessage = null,
            statusMessage = "SUPER_ADMIN • Email OTP ચકાસાયેલ! Dashboard ખુલી રહ્યું છે."
        )
        return Result.success(verifiedSession)
    }

    /**
     * Resends a fresh 6-digit Email OTP (`POST /auth/v1/otp` with `create_user = false`).
     */
    suspend fun resendEmailOtp(): Result<Unit> {
        val targetEmail = _uiState.value.otpSentTo.ifBlank { _uiState.value.adminEmail }.trim().lowercase()
        if (targetEmail.isBlank() || !targetEmail.contains("@")) {
            val err = "પહેલા Super Admin Email + Password થી Login કરો"
            _uiState.value = _uiState.value.copy(stage = SuperAdminAuthStage.LOGIN, errorMessage = err)
            return Result.failure(IllegalStateException(err))
        }
        if (_uiState.value.adminRole != "SUPER_ADMIN") {
            val err = "માત્ર અધિકૃત SUPER_ADMIN માટે જ Email OTP ઉપલબ્ધ છે"
            _uiState.value = _uiState.value.copy(errorMessage = err)
            return Result.failure(SecurityException(err))
        }
        _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null, statusMessage = null)
        val res = authManagerProvider().sendSuperAdminEmailOtp(targetEmail)
        if (res.isFailure) {
            val err = res.exceptionOrNull()?.message ?: "નવો Email OTP મોકલવામાં નિષ્ફળ"
            _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err)
            return res
        }
        _uiState.value = _uiState.value.copy(
            isLoading = false,
            otpSentTo = targetEmail,
            errorMessage = null,
            statusMessage = "નવો 6-અંકનો Email OTP $targetEmail પર મોકલી દેવામાં આવ્યો છે (10 મિનિટ સુધી માન્ય)."
        )
        return Result.success(Unit)
    }

    private suspend fun resolveAuthoritativeAdminStatus(session: AuthSession): SuperAdminAuthStatus {
        val cloudService = totpControllerProvider().cloudService
        val rpcRes = cloudService.getSuperAdminAuthStatus(session.accessToken)
        if (rpcRes.isSuccess) {
            return rpcRes.getOrThrow()
        }
        val fallbackAdmin = fallbackPlatformAdminResolver().getOrNull() ?: PlatformAdminStatus()
        val roleStr = fallbackAdmin.role.name
        val isSuperAdmin = fallbackAdmin.isPlatformAdmin && roleStr == "SUPER_ADMIN"
        val isLimitedAdmin = fallbackAdmin.isPlatformAdmin && (roleStr == "SUPER_ADMIN" || roleStr == "ADMIN")
        return SuperAdminAuthStatus(
            isPlatformAdmin = fallbackAdmin.isPlatformAdmin,
            role = roleStr,
            isSuperAdmin = isSuperAdmin,
            aal = session.aal.ifBlank { "aal1" },
            isAal2 = fallbackAdmin.isAal2 && session.isAal2,
            hasVerifiedTotp = false,
            needsMfaEnrollment = false,
            needsAal2Verify = false,
            canAccessSuperAdminPortal = isSuperAdmin,
            canAccessDashboard = isSuperAdmin,
            canAccessLimitedAdminConsole = isLimitedAdmin,
            remainingRecoveryCodes = 0,
            email = fallbackAdmin.email.ifBlank { session.email }
        )
    }

    /**
     * Dedicated Super Admin Password Reset via Supabase Auth (`POST /auth/v1/recover`)
     * with dedicated redirect URL `com.mypay.pos://auth/super-admin-reset`.
     */
    fun openPasswordResetStage(prefillEmail: String = "") {
        pendingRecoverySession = null
        _uiState.value = _uiState.value.copy(
            stage = SuperAdminAuthStage.PASSWORD_RESET,
            adminEmail = prefillEmail.trim().ifBlank { _uiState.value.adminEmail },
            passwordResetSentTo = "",
            errorMessage = null,
            statusMessage = null
        )
    }

    fun showPasswordResetError(message: String) {
        pendingRecoverySession = null
        _uiState.value = _uiState.value.copy(
            stage = SuperAdminAuthStage.PASSWORD_RESET,
            isLoading = false,
            errorMessage = message,
            statusMessage = null
        )
    }

    fun returnToLoginStage() {
        pendingRecoverySession = null
        _uiState.value = _uiState.value.copy(
            stage = SuperAdminAuthStage.LOGIN,
            isEmailOtpVerified = false,
            otpSentTo = "",
            errorMessage = null,
            statusMessage = null
        )
    }

    suspend fun requestPasswordReset(email: String): Result<Unit> {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            val err = "માન્ય Super Admin Email ID દાખલ કરો"
            _uiState.value = _uiState.value.copy(errorMessage = err)
            return Result.failure(IllegalArgumentException(err))
        }
        _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null, statusMessage = null)
        val res = authManagerProvider().sendSuperAdminPasswordResetEmail(cleanEmail)
        if (res.isFailure) {
            val err = res.exceptionOrNull()?.message ?: "Password Reset લિંક મોકલવામાં નિષ્ફળ"
            _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err)
            return res
        }
        _uiState.value = _uiState.value.copy(
            isLoading = false,
            adminEmail = cleanEmail,
            passwordResetSentTo = cleanEmail,
            errorMessage = null,
            statusMessage = "Dedicated Super Admin Password Reset લિંક $cleanEmail પર મોકલી દેવામાં આવી છે. લિંક સીધી Super Admin Portal માં જ ખુલશે (Merchant Login પર નહીં)."
        )
        return Result.success(Unit)
    }

    /**
     * Handles incoming `com.mypay.pos://auth/super-admin-reset` recovery session.
     * Strictly verifies `SUPER_ADMIN` role before allowing password update (blocks merchants).
     */
    suspend fun handleSuperAdminRecoverySession(recoverySession: AuthSession): SuperAdminAuthStage {
        _uiState.value = _uiState.value.copy(
            isLoading = true,
            adminEmail = recoverySession.email,
            errorMessage = null,
            statusMessage = null
        )
        val serverStatus = resolveAuthoritativeAdminStatus(recoverySession)
        val isStrictSuperAdmin = serverStatus.isPlatformAdmin &&
            serverStatus.isSuperAdmin &&
            serverStatus.role == "SUPER_ADMIN"

        if (!isStrictSuperAdmin) {
            pendingRecoverySession = null
            verifiedSuperAdminUid = ""
            runCatching { authManagerProvider().signOut(recoverySession.accessToken) }
            onNonSuperAdminRejected()
            _uiState.value = SuperAdminAuthUiState(
                stage = SuperAdminAuthStage.ACCESS_DENIED,
                isLoading = false,
                adminEmail = recoverySession.email,
                adminRole = serverStatus.role,
                errorMessage = "આ એકાઉન્ટ (${recoverySession.email}) અધિકૃત SUPER_ADMIN નથી. Merchant એકાઉન્ટ માટે અલગ Merchant Password Reset Flow નો ઉપયોગ કરો."
            )
            return SuperAdminAuthStage.ACCESS_DENIED
        }

        pendingRecoverySession = recoverySession
        val targetEmail = serverStatus.email.ifBlank { recoverySession.email }
        _uiState.value = _uiState.value.copy(
            stage = SuperAdminAuthStage.PASSWORD_RESET_SET_NEW_PASSWORD,
            isLoading = false,
            adminEmail = targetEmail,
            adminRole = "SUPER_ADMIN",
            isEmailOtpVerified = false,
            errorMessage = null,
            statusMessage = "Super Admin Recovery લિંક ચકાસાયેલ ($targetEmail). હવે નવો મજબૂત Password સેટ કરો."
        )
        return SuperAdminAuthStage.PASSWORD_RESET_SET_NEW_PASSWORD
    }

    /**
     * Updates Super Admin password and automatically sends a 6-digit Email OTP so the Super Admin
     * completes Step 2 verification to unlock the Dashboard.
     */
    suspend fun completeSuperAdminPasswordReset(
        newPassword: String,
        confirmPassword: String
    ): Result<SuperAdminAuthStage> {
        val recSession = pendingRecoverySession
            ?: return Result.failure(IllegalStateException("Super Admin recovery session સમાપ્ત થઈ ગયું છે. ફરીથી Reset લિંક મોકલો."))

        if (newPassword.length < 8) {
            val err = "Super Admin માટે ઓછામાં ઓછા 8 અક્ષરોનો મજબૂત Password દાખલ કરો"
            _uiState.value = _uiState.value.copy(errorMessage = err)
            return Result.failure(IllegalArgumentException(err))
        }
        if (newPassword != confirmPassword) {
            val err = "નવો Password અને Confirm Password મેળ ખાતા નથી"
            _uiState.value = _uiState.value.copy(errorMessage = err)
            return Result.failure(IllegalArgumentException(err))
        }

        _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null, statusMessage = null)
        val updateRes = authManagerProvider().updatePassword(recSession.accessToken, newPassword)
        if (updateRes.isFailure) {
            val err = updateRes.exceptionOrNull()?.message ?: "Super Admin Password અપડેટ કરવામાં નિષ્ફળ"
            _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = err)
            return Result.failure(updateRes.exceptionOrNull() ?: IllegalStateException(err))
        }

        pendingRecoverySession = null
        val targetEmail = _uiState.value.adminEmail.ifBlank { recSession.email }.trim().lowercase()
        sendOtpAndTransitionToVerify(
            session = recSession,
            targetEmail = targetEmail,
            customPrefix = "Super Admin Password સફળતાપૂર્વક બદલાઈ ગયો!"
        )
        return Result.success(SuperAdminAuthStage.EMAIL_OTP_VERIFY)
    }

    fun reset() {
        pendingRecoverySession = null
        verifiedSuperAdminUid = ""
        _uiState.value = SuperAdminAuthUiState()
    }
}
