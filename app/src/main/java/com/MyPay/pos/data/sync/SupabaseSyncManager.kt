package com.MyPay.pos.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import com.MyPay.pos.BuildConfig
import com.MyPay.pos.data.model.AdminMerchantAudit
import com.MyPay.pos.data.model.AuditLogEntry
import com.MyPay.pos.data.model.BillItemTaxLine
import com.MyPay.pos.data.model.CustomerEntity
import com.MyPay.pos.data.model.DEFAULT_SCOPE_KEY
import com.MyPay.pos.data.model.LicenseOrPaymentRecord
import com.MyPay.pos.data.model.MerchantMembership
import com.MyPay.pos.data.model.GlobalShopItemCategory
import com.MyPay.pos.data.model.MerchantProfile
import com.MyPay.pos.data.model.MerchantStaffMember
import com.MyPay.pos.data.model.OfflineSyncQueueItem
import com.MyPay.pos.data.model.PlatformAdminStatus
import com.MyPay.pos.data.model.PlatformSbiSettings
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.ProductTaxMeta
import com.MyPay.pos.data.model.ReferralScheme
import com.MyPay.pos.data.model.ShopCatalogItem
import com.MyPay.pos.data.model.ShopCategoryCatalog
import com.MyPay.pos.data.model.ShopCategoryOption
import com.MyPay.pos.data.model.ShopMasterCatalog
import com.MyPay.pos.data.model.StockMovementEntity
import com.MyPay.pos.data.model.StoreTaxConfig
import com.MyPay.pos.data.model.SubscriptionPlan
import com.MyPay.pos.data.model.SupplierEntity
import com.MyPay.pos.data.model.TransactionRecord
import com.MyPay.pos.data.model.TransactionTaxRecord
import com.MyPay.pos.data.model.UtrPaymentReviewItem
import com.MyPay.pos.data.repository.PosRepository
import com.MyPay.pos.data.repository.ScopeSyncStatus
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.security.PlatformAdminRole
import com.MyPay.pos.security.RbacPolicy
import com.MyPay.pos.security.SecurityUtils
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

sealed class SyncState {
    object IDLE : SyncState()
    object SYNCING : SyncState()
    data class SYNCED(val message: String, val timestamp: Long) : SyncState()
    data class OFFLINE(val message: String) : SyncState()
    data class PERMISSION_DENIED(val message: String) : SyncState()
    data class SESSION_EXPIRED(val message: String) : SyncState()
    data class ERROR(val error: String) : SyncState()
}

data class EndpointCallResult(
    val success: Boolean,
    val httpCode: Int,
    val body: String = "",
    val errorMessage: String = ""
) {
    val ok: Boolean get() = success
    val message: String get() = errorMessage
}

data class ReservedInvoiceNumber(
    val merchantId: String,
    val invoicePrefix: String,
    val allocatedNumber: Int,
    val nextInvoiceNumber: Int,
    val invoiceNumber: String
)

class SupabaseSyncManager(
    private val context: Context,
    private val repository: PosRepository,
    private val scope: CoroutineScope,
    private val okHttpClient: OkHttpClient = defaultOkHttpClient(),
    private val supabaseUrlProvider: () -> String = { BuildConfig.SUPABASE_URL },
    private val supabaseAnonKeyProvider: () -> String = { BuildConfig.SUPABASE_ANON_KEY },
    private val accessTokenProvider: () -> String = { "" },
    private val authUidProvider: () -> String = { "" },
    private val refreshTokenAction: suspend () -> String? = { null },
    private val activeShopCategoryProvider: () -> String = { "" },
    private val activeMerchantIdProvider: () -> String = { "" },
    private val activeMembershipsProvider: () -> List<MerchantMembership> = { emptyList() },
    private val isPlatformAdminActiveProvider: () -> Boolean = { false },
    private val onPlansPulled: (List<SubscriptionPlan>) -> Unit = {},
    private val onReferralsPulled: (List<ReferralScheme>) -> Unit = {},
    private val onPlatformSettingsPulled: (PlatformSbiSettings) -> Unit = {},
    private val onAdminMerchantsPulled: (List<AdminMerchantAudit>) -> Unit = {},
    private val onShopCategoriesPulled: (List<ShopCategoryOption>) -> Unit = {},
    private val onGlobalShopItemCategoriesPulled: (List<GlobalShopItemCategory>) -> Unit = {},
    private val onAuditLogsPulled: (List<AuditLogEntry>) -> Unit = {},
    private val onRevenueSummaryPulled: (Double, Int) -> Unit = { _, _ -> },
    private val onUtrPaymentsPulled: (List<UtrPaymentReviewItem>) -> Unit = {},
    private val onCustomCatalogItemsPulled: (List<ShopCatalogItem>) -> Unit = {},
    private val onGlobalShopCatalogItemsPulled: (List<ShopCatalogItem>) -> Unit = {},
    private val onStoreTaxConfigPulled: (StoreTaxConfig) -> Unit = {},
    private val onProductTaxMetaPulled: (Map<String, ProductTaxMeta>) -> Unit = {},
    private val onTransactionTaxRecordsPulled: (Map<String, TransactionTaxRecord>) -> Unit = {},
    private val localCustomCatalogProvider: () -> List<ShopCatalogItem> = { emptyList() },
    private val localStoreTaxConfigProvider: () -> StoreTaxConfig? = { null },
    private val localProductTaxMetaProvider: () -> Map<String, ProductTaxMeta> = { emptyMap() },
    private val localTxTaxRecordsProvider: () -> Map<String, TransactionTaxRecord> = { emptyMap() },
    private val onSessionExpired: (String) -> Unit = {},
    private val onPermissionDenied: (String) -> Unit = {},
    private val callbackDispatcher: CoroutineDispatcher = Dispatchers.Main
) {
    private val tag = "SupabaseSyncManager"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val _syncState = MutableStateFlow<SyncState>(SyncState.IDLE)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val _lastSyncedTime = MutableStateFlow(System.currentTimeMillis())
    val lastSyncedTime: StateFlow<Long> = _lastSyncedTime.asStateFlow()

    private val _pendingSyncStatus = MutableStateFlow(ScopeSyncStatus())
    val pendingSyncStatus: StateFlow<ScopeSyncStatus> = _pendingSyncStatus.asStateFlow()

    suspend fun refreshScopeSyncStatus(scopeKey: String = repository.currentScopeKey()): ScopeSyncStatus {
        val status = repository.getScopeSyncStatus(scopeKey)
        _pendingSyncStatus.value = status
        return status
    }

    fun resetSyncStatusOnLogout() {
        _pendingSyncStatus.value = ScopeSyncStatus()
        _syncState.value = SyncState.IDLE
        lastPlatformSettingsUpdatedAtMs.set(0L)
        lastPlatformSettingsMutationRealtimeMs.set(0L)
    }

    private var syncPollingJob: Job? = null
    private var reconnectSyncJob: Job? = null
    private var activeSyncMerchantId: String = ""
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val lastPlatformSettingsUpdatedAtMs = java.util.concurrent.atomic.AtomicLong(0L)
    private val lastPlatformSettingsMutationRealtimeMs = java.util.concurrent.atomic.AtomicLong(0L)

    companion object {
        private fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun isConfigured(): Boolean {
        val url = supabaseUrlProvider().trim().trimEnd('/')
        val key = supabaseAnonKeyProvider().trim()
        if (url.isBlank() || key.isBlank()) return false
        if (url.contains("your-project-id", ignoreCase = true)) return false
        if (key.contains("your-supabase-anon-key", ignoreCase = true)) return false
        return url.startsWith("https://") || url.startsWith("http://")
    }

    private fun baseUrl(): String = supabaseUrlProvider().trim().trimEnd('/')
    private fun restBaseUrl(): String = "${baseUrl()}/rest/v1"
    private fun functionsBaseUrl(): String = "${baseUrl()}/functions/v1"

    private fun encodeParam(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())

    private fun buildAuthorizedRequest(
        url: String,
        tokenOverride: String? = null
    ): Request.Builder? {
        val anonKey = supabaseAnonKeyProvider().trim()
        val jwt = (tokenOverride ?: accessTokenProvider()).trim()
        if (anonKey.isBlank() || jwt.isBlank()) {
            return null
        }
        return Request.Builder()
            .url(url)
            .addHeader("apikey", anonKey)
            .addHeader("Authorization", "Bearer $jwt")
            .addHeader("Accept", "application/json")
    }

    private suspend fun executeWithAuthRetry(
        requestFactory: (String) -> Request?
    ): EndpointCallResult {
        val initialToken = accessTokenProvider().trim()
        if (!isConfigured()) {
            return EndpointCallResult(false, 0, errorMessage = "Offline mode - Supabase not configured")
        }
        if (initialToken.isBlank()) {
            _syncState.value = SyncState.SESSION_EXPIRED("Sign in required")
            withContext(callbackDispatcher) { onSessionExpired("Sign in required") }
            return EndpointCallResult(false, 401, errorMessage = "Authentication required")
        }

        return try {
            val initialRequest = requestFactory(initialToken)
                ?: return EndpointCallResult(false, 401, errorMessage = "Missing auth session or API key")
            val firstResp = okHttpClient.newCall(initialRequest).execute()
            val firstBody = firstResp.use { it.body?.string().orEmpty() }
            val firstCode = firstResp.code

            if (firstCode == 401) {
                val refreshedToken = refreshTokenAction()?.trim().orEmpty()
                if (refreshedToken.isBlank()) {
                    _syncState.value = SyncState.SESSION_EXPIRED("Session expired. Please login again.")
                    withContext(callbackDispatcher) { onSessionExpired("Session expired. Please login again.") }
                    return EndpointCallResult(false, 401, firstBody, "Session expired")
                }
                val retryRequest = requestFactory(refreshedToken)
                    ?: return EndpointCallResult(false, 401, firstBody, "Missing auth session or API key")
                val retryResp = okHttpClient.newCall(retryRequest).execute()
                val retryBody = retryResp.use { it.body?.string().orEmpty() }
                val retryCode = retryResp.code
                if (retryCode == 401) {
                    _syncState.value = SyncState.SESSION_EXPIRED("Session expired. Please login again.")
                    withContext(callbackDispatcher) { onSessionExpired("Session expired. Please login again.") }
                    return EndpointCallResult(false, 401, retryBody, "Session expired")
                }
                if (retryCode == 403) {
                    val msg = parseServerError(retryBody, "Permission denied (403)")
                    _syncState.value = SyncState.PERMISSION_DENIED(msg)
                    withContext(callbackDispatcher) { onPermissionDenied(msg) }
                    return EndpointCallResult(false, 403, retryBody, msg)
                }
                val ok = retryCode in 200..299
                return EndpointCallResult(
                    success = ok,
                    httpCode = retryCode,
                    body = retryBody,
                    errorMessage = if (ok) "" else parseServerError(retryBody, "HTTP $retryCode")
                )
            }

            if (firstCode == 403) {
                val msg = parseServerError(firstBody, "Permission denied (403)")
                _syncState.value = SyncState.PERMISSION_DENIED(msg)
                withContext(callbackDispatcher) { onPermissionDenied(msg) }
                return EndpointCallResult(false, 403, firstBody, msg)
            }

            val ok = firstCode in 200..299
            EndpointCallResult(
                success = ok,
                httpCode = firstCode,
                body = firstBody,
                errorMessage = if (ok) "" else parseServerError(firstBody, "HTTP $firstCode")
            )
        } catch (e: Exception) {
            val safe = SecurityUtils.redactForLog(e.message.orEmpty())
            Log.w(tag, "HTTP call failed: $safe")
            EndpointCallResult(false, 0, errorMessage = safe)
        }
    }

    /**
     * Calls Edge Function /functions/v1/<functionName> first.
     * Falls back ONLY on HTTP 404 (not yet deployed) to /rest/v1/rpc/<functionName>.
     * Never falls back on 401, 403, 400, 409, or 422.
     */
    suspend fun callServerEndpoint(
        functionName: String,
        payload: JSONObject
    ): EndpointCallResult = withContext(Dispatchers.IO) {
        val edgeUrl = "${functionsBaseUrl()}/$functionName"
        val edgeResult = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(edgeUrl, jwt)
                ?.addHeader("Content-Type", "application/json")
                ?.post(payload.toString().toRequestBody(jsonMediaType))
                ?.build()
        }
        if (edgeResult.httpCode != 404) {
            return@withContext edgeResult
        }

        val rpcUrl = "${restBaseUrl()}/rpc/$functionName"
        return@withContext executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(rpcUrl, jwt)
                ?.addHeader("Content-Type", "application/json")
                ?.post(payload.toString().toRequestBody(jsonMediaType))
                ?.build()
        }
    }

    private fun parseServerError(raw: String, fallback: String): String {
        return try {
            val obj = JSONObject(raw)
            obj.optString("error").ifBlank {
                obj.optString("message").ifBlank {
                    obj.optString("hint").ifBlank { fallback }
                }
            }
        } catch (_: Exception) {
            fallback
        }
    }

    fun startRealtimeSync(merchantId: String) {
        stopRealtimeSync()
        val cleanMerchantId = merchantId.trim()
        if (cleanMerchantId.isBlank()) return
        activeSyncMerchantId = cleanMerchantId
        registerNetworkReconnectObserver(cleanMerchantId)

        if (!isConfigured() || accessTokenProvider().isBlank()) {
            _syncState.value = SyncState.OFFLINE("Offline local mode active")
            return
        }

        _syncState.value = SyncState.SYNCING

        syncPollingJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                pullFromSupabase(cleanMerchantId)
                delay(30_000L)
            }
        }
    }

    fun stopRealtimeSync() {
        syncPollingJob?.cancel()
        syncPollingJob = null
        reconnectSyncJob?.cancel()
        reconnectSyncJob = null
        unregisterNetworkReconnectObserver()
        activeSyncMerchantId = ""
    }

    private fun registerNetworkReconnectObserver(merchantId: String) {
        unregisterNetworkReconnectObserver()
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    onNetworkAvailable(merchantId)
                }
            }
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        }
    }

    private fun unregisterNetworkReconnectObserver() {
        val cb = networkCallback ?: return
        networkCallback = null
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.unregisterNetworkCallback(cb)
        }
    }

    /**
     * Automatically triggered when ConnectivityManager reports internet connectivity has returned
     * (and callable directly in tests). Resets backoff timers and flushes all pending offline
     * transactions + catalog + GST tax records, then pulls latest multi-device cloud updates.
     */
    fun onNetworkAvailable(merchantIdOverride: String = "") {
        val targetMerchantId = merchantIdOverride.trim()
            .ifBlank { activeSyncMerchantId }
            .ifBlank { activeMerchantIdProvider().trim() }
        if (targetMerchantId.isBlank() || !isConfigured() || accessTokenProvider().isBlank()) return
        if (reconnectSyncJob?.isActive == true) return
        reconnectSyncJob = scope.launch(Dispatchers.IO) {
            val scopeKey = repository.currentScopeKey()
            if (scopeKey != DEFAULT_SCOPE_KEY && scopeKey.contains("::")) {
                repository.resetOfflineRetries(scopeKey)
            }
            pullFromSupabase(targetMerchantId)
        }
    }

    /**
     * Atomic Server-Side Invoice Number Allocation via Supabase RPC `reserve_next_invoice_number`.
     * Prevents duplicate invoice numbers across multiple concurrent devices.
     */
    suspend fun reserveNextInvoiceNumber(
        merchantId: String,
        prefix: String? = null
    ): Result<ReservedInvoiceNumber> = withContext(Dispatchers.IO) {
        val cleanId = merchantId.trim()
        if (cleanId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Merchant ID is required"))
        }
        if (!isConfigured() || accessTokenProvider().isBlank()) {
            return@withContext Result.failure(IllegalStateException("Offline mode"))
        }
        val memberships = activeMembershipsProvider()
        val membership = memberships.firstOrNull { it.merchantId == cleanId && it.isActive }
        if (membership != null &&
            !RbacPolicy.hasPermission(membership.role.name, membership.permissions, RbacPolicy.PERM_TRANSACTIONS_CREATE)
        ) {
            val msg = "Forbidden: transactions_create permission required"
            _syncState.value = SyncState.PERMISSION_DENIED(msg)
            withContext(callbackDispatcher) { onPermissionDenied(msg) }
            return@withContext Result.failure(SecurityException(msg))
        }

        val payload = JSONObject().apply {
            put("p_merchant_id", cleanId)
            val cleanPrefix = prefix?.trim().orEmpty()
            if (cleanPrefix.isNotBlank()) {
                put("p_prefix", cleanPrefix)
            } else {
                put("p_prefix", JSONObject.NULL)
            }
        }
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest("${restBaseUrl()}/rpc/reserve_next_invoice_number", jwt)
                ?.addHeader("Content-Type", "application/json")
                ?.post(payload.toString().toRequestBody(jsonMediaType))
                ?.build()
        }
        if (!res.success) {
            return@withContext Result.failure(
                IllegalStateException(res.errorMessage.ifBlank { "HTTP ${res.httpCode}" })
            )
        }
        try {
            val raw = res.body.trim()
            val obj = if (raw.startsWith("[")) {
                JSONArray(raw).optJSONObject(0) ?: JSONObject()
            } else {
                JSONObject(raw.ifBlank { "{}" })
            }
            val resolvedPrefix = obj.optString("invoice_prefix", prefix?.trim().orEmpty().ifBlank { "INV" })
                .ifBlank { "INV" }
            val allocated = obj.optInt("allocated_number", 0)
            val nextNum = obj.optInt("next_invoice_number", (allocated + 1).coerceAtLeast(1))
            val invNo = obj.optString("invoice_number", "").ifBlank {
                if (allocated > 0) "$resolvedPrefix-$allocated" else ""
            }
            if (invNo.isBlank() || allocated <= 0) {
                return@withContext Result.failure(IllegalStateException("Invalid invoice reservation response"))
            }
            Result.success(
                ReservedInvoiceNumber(
                    merchantId = obj.optString("merchant_id", cleanId),
                    invoicePrefix = resolvedPrefix,
                    allocatedNumber = allocated,
                    nextInvoiceNumber = nextNum.coerceAtLeast(allocated + 1),
                    invoiceNumber = invNo
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private data class DirectMerchantUserRow(
        val merchantId: String,
        val authUserId: String,
        val role: MerchantRole,
        val permissions: Map<String, Boolean>,
        val isActive: Boolean,
        val fullName: String
    )

    private data class DirectMerchantShopRow(
        val merchantId: String,
        val ownerAuthUserId: String,
        val storeName: String,
        val ownerName: String,
        val mobileNumber: String,
        val email: String,
        val upiVpa: String,
        val category: String,
        val shopAddress: String,
        val gstNumber: String,
        val activePlan: String,
        val daysRemaining: Int,
        val isTrialActive: Boolean,
        val status: String,
        val activeLanguage: String,
        val soundboxLanguage: String,
        val soundboxEnabled: Boolean,
        val referralCode: String,
        val referralCount: Int
    )

    private fun parsePermissionsMap(permObj: JSONObject?): Map<String, Boolean> {
        if (permObj == null) return emptyMap()
        val permMap = mutableMapOf<String, Boolean>()
        val keys = permObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            permMap[k] = permObj.optBoolean(k, false)
        }
        return permMap
    }

    private fun parseMembershipJsonObject(obj: JSONObject): MerchantMembership {
        val permMap = parsePermissionsMap(obj.optJSONObject("permissions"))
        return MerchantMembership(
            merchantId = obj.optString("merchant_id", "").trim(),
            role = MerchantRole.fromRaw(obj.optString("role", "STAFF")),
            permissions = permMap,
            isActive = obj.optBoolean("is_active", true),
            displayName = obj.optString("full_name", "").ifBlank { obj.optString("display_name", "") },
            storeName = obj.optString("store_name", ""),
            ownerName = obj.optString("owner_name", ""),
            mobileNumber = obj.optString("mobile_number", ""),
            email = obj.optString("email", ""),
            upiVpa = obj.optString("upi_vpa", ""),
            category = obj.optString("category", ""),
            shopAddress = obj.optString("shop_address", ""),
            gstNumber = obj.optString("gst_number", ""),
            activePlan = obj.optString("active_plan", "7-Day Free Trial"),
            daysRemaining = obj.optInt("days_remaining", 7),
            isTrialActive = obj.optBoolean("is_trial_active", true),
            status = obj.optString("status", "ACTIVE"),
            activeLanguage = obj.optString("active_language", "ગુજરાતી"),
            soundboxLanguage = obj.optString("soundbox_language", "ગુજરાતી"),
            soundboxEnabled = obj.optBoolean("soundbox_enabled", true),
            referralCode = obj.optString("referral_code", ""),
            referralCount = obj.optInt("referral_count", 0),
            ownerAuthUserId = obj.optString("owner_auth_user_id", "").trim()
        )
    }

    suspend fun registerMerchantWorkspace(
        storeName: String,
        ownerName: String,
        mobileNumber: String,
        upiVpa: String,
        category: String,
        shopAddress: String,
        gstNumber: String,
        pinHash: String,
        hasCustomPin: Boolean,
        activeLanguage: String,
        idempotencyKey: String = ""
    ): Result<MerchantMembership> = withContext(Dispatchers.IO) {
        // Prevent duplicate workspace creation if this authenticated user already owns/has an active workspace
        val existingList = resolveMyMemberships(authUidProvider()).getOrNull().orEmpty()
        if (existingList.isNotEmpty()) {
            val matchedExisting = existingList.firstOrNull {
                it.storeName.equals(storeName.trim(), ignoreCase = true) &&
                    it.upiVpa.equals(upiVpa.trim(), ignoreCase = true)
            } ?: existingList.firstOrNull { it.role == MerchantRole.OWNER }
                ?: existingList.first()
            return@withContext Result.success(matchedExisting)
        }

        val payload = JSONObject().apply {
            put("p_store_name", storeName.trim())
            put("p_owner_name", ownerName.trim())
            put("p_mobile_number", mobileNumber.trim())
            put("p_upi_vpa", upiVpa.trim())
            put("p_category", category.trim())
            put("p_shop_address", shopAddress.trim())
            put("p_gst_number", gstNumber.trim().uppercase())
            put("p_security_pin_hash", pinHash)
            put("p_has_custom_pin", hasCustomPin)
            put("p_active_language", activeLanguage)
            if (idempotencyKey.isNotBlank()) {
                put("p_idempotency_key", idempotencyKey.trim())
            }
        }
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest("${restBaseUrl()}/rpc/register_merchant_workspace", jwt)
                ?.addHeader("Content-Type", "application/json")
                ?.post(payload.toString().toRequestBody(jsonMediaType))
                ?.build()
        }
        if (!res.success) {
            return@withContext Result.failure(IllegalStateException(res.errorMessage.ifBlank { "Workspace registration failed" }))
        }
        val memberships = resolveMyMemberships(authUidProvider()).getOrNull().orEmpty()
        val parsedObj = try {
            JSONObject(res.body.ifBlank { "{}" })
        } catch (_: Exception) {
            null
        }
        val createdMerchantId = parsedObj?.optString("merchant_id", "").orEmpty().trim()
        val created = memberships.firstOrNull { createdMerchantId.isNotBlank() && it.merchantId == createdMerchantId }
            ?: memberships.firstOrNull()
            ?: if (createdMerchantId.isNotBlank()) {
                MerchantMembership(
                    merchantId = createdMerchantId,
                    role = MerchantRole.fromRaw(parsedObj?.optString("role", "OWNER").orEmpty()),
                    permissions = mapOf("all" to true),
                    isActive = true,
                    displayName = ownerName.trim(),
                    storeName = parsedObj?.optString("store_name", "").orEmpty().ifBlank { storeName.trim() },
                    ownerName = ownerName.trim(),
                    mobileNumber = mobileNumber.trim(),
                    upiVpa = parsedObj?.optString("upi_vpa", "").orEmpty().ifBlank { upiVpa.trim() },
                    category = category.trim(),
                    shopAddress = shopAddress.trim(),
                    gstNumber = gstNumber.trim().uppercase(),
                    activeLanguage = activeLanguage,
                    ownerAuthUserId = authUidProvider().trim()
                )
            } else {
                null
            }
        if (created == null) {
            return@withContext Result.failure(IllegalStateException("Workspace registered but membership lookup failed"))
        }
        Result.success(created)
    }

    suspend fun resolveMyMemberships(expectedAuthUid: String = authUidProvider()): Result<List<MerchantMembership>> = withContext(Dispatchers.IO) {
        val currentToken = accessTokenProvider().trim()
        val tokenSub = SecurityUtils.decodeJwtClaims(currentToken)?.sub.orEmpty().trim()
        val uid = expectedAuthUid.trim().ifBlank { tokenSub }

        val deactivatedMerchantIds = mutableSetOf<String>()
        val activeUserRows = mutableMapOf<String, DirectMerchantUserRow>()
        var merchantUsersEndpointOk = false
        var lastErrorMsg = ""

        if (uid.isNotBlank()) {
            val muUrl = "${restBaseUrl()}/merchant_users?auth_user_id=eq.${encodeParam(uid)}&select=merchant_id,auth_user_id,role,permissions,full_name,is_active"
            val muRes = executeWithAuthRetry { jwt ->
                buildAuthorizedRequest(muUrl, jwt)
                    ?.get()
                    ?.build()
            }
            if (muRes.success) {
                merchantUsersEndpointOk = true
                try {
                    val muArr = JSONArray(muRes.body.ifBlank { "[]" })
                    for (i in 0 until muArr.length()) {
                        val obj = muArr.optJSONObject(i) ?: continue
                        val mid = obj.optString("merchant_id", "").trim()
                        if (mid.isBlank()) continue
                        val rowAuthUid = obj.optString("auth_user_id", "").trim()
                        if (rowAuthUid.isNotBlank() && !rowAuthUid.equals(uid, ignoreCase = true)) {
                            continue
                        }
                        val isActive = obj.optBoolean("is_active", true)
                        if (!isActive) {
                            deactivatedMerchantIds.add(mid)
                            activeUserRows.remove(mid)
                            continue
                        }
                        if (mid !in deactivatedMerchantIds) {
                            activeUserRows[mid] = DirectMerchantUserRow(
                                merchantId = mid,
                                authUserId = rowAuthUid.ifBlank { uid },
                                role = MerchantRole.fromRaw(obj.optString("role", "STAFF")),
                                permissions = parsePermissionsMap(obj.optJSONObject("permissions")),
                                isActive = true,
                                fullName = obj.optString("full_name", "")
                            )
                        }
                    }
                } catch (e: Exception) {
                    merchantUsersEndpointOk = false
                    lastErrorMsg = e.message.orEmpty()
                }
            } else {
                lastErrorMsg = muRes.errorMessage
                if (muRes.httpCode == 401 || muRes.httpCode == 403) {
                    return@withContext Result.failure(IllegalStateException(muRes.errorMessage.ifBlank { "Unauthorized" }))
                }
            }
        }

        // If merchant_users returned active merchant_id rows, fetch full shop details from merchants & verify owner_auth_user_id + membership
        if (activeUserRows.isNotEmpty()) {
            val inFilter = activeUserRows.keys.joinToString(",") { encodeParam(it) }
            val shopsUrl = "${restBaseUrl()}/merchants?merchant_id=in.($inFilter)&select=*"
            val shopsRes = executeWithAuthRetry { jwt ->
                buildAuthorizedRequest(shopsUrl, jwt)
                    ?.get()
                    ?.build()
            }
            if (!shopsRes.success) {
                return@withContext Result.failure(
                    IllegalStateException(shopsRes.errorMessage.ifBlank { "Failed to load shop details from merchants" })
                )
            }
            val shopsByMid = mutableMapOf<String, DirectMerchantShopRow>()
            try {
                val shopArr = JSONArray(shopsRes.body.ifBlank { "[]" })
                for (i in 0 until shopArr.length()) {
                    val obj = shopArr.optJSONObject(i) ?: continue
                    val mid = obj.optString("merchant_id", "").trim()
                    if (mid.isBlank()) continue
                    shopsByMid[mid] = DirectMerchantShopRow(
                        merchantId = mid,
                        ownerAuthUserId = obj.optString("owner_auth_user_id", "").trim(),
                        storeName = obj.optString("store_name", ""),
                        ownerName = obj.optString("owner_name", ""),
                        mobileNumber = obj.optString("mobile_number", ""),
                        email = obj.optString("email", ""),
                        upiVpa = obj.optString("upi_vpa", ""),
                        category = obj.optString("category", ""),
                        shopAddress = obj.optString("shop_address", ""),
                        gstNumber = obj.optString("gst_number", ""),
                        activePlan = obj.optString("active_plan", "7-Day Free Trial"),
                        daysRemaining = obj.optInt("days_remaining", 7),
                        isTrialActive = obj.optBoolean("is_trial_active", true),
                        status = obj.optString("status", "ACTIVE"),
                        activeLanguage = obj.optString("active_language", "ગુજરાતી"),
                        soundboxLanguage = obj.optString("soundbox_language", "ગુજરાતી"),
                        soundboxEnabled = obj.optBoolean("soundbox_enabled", true),
                        referralCode = obj.optString("referral_code", ""),
                        referralCount = obj.optInt("referral_count", 0)
                    )
                }
            } catch (e: Exception) {
                return@withContext Result.failure(e)
            }

            val verified = activeUserRows.values.mapNotNull { mu ->
                val shop = shopsByMid[mu.merchantId] ?: return@mapNotNull null
                if (!mu.isActive || mu.merchantId in deactivatedMerchantIds) return@mapNotNull null
                // Verify owner_auth_user_id matches currentUser.id when role is OWNER and owner_auth_user_id is populated
                if (mu.role == MerchantRole.OWNER && shop.ownerAuthUserId.isNotBlank() &&
                    uid.isNotBlank() && !shop.ownerAuthUserId.equals(uid, ignoreCase = true)
                ) {
                    return@mapNotNull null
                }
                MerchantMembership(
                    merchantId = mu.merchantId,
                    role = mu.role,
                    permissions = mu.permissions,
                    isActive = true,
                    displayName = mu.fullName.ifBlank { shop.ownerName },
                    storeName = shop.storeName,
                    ownerName = shop.ownerName,
                    mobileNumber = shop.mobileNumber,
                    email = shop.email,
                    upiVpa = shop.upiVpa,
                    category = shop.category,
                    shopAddress = shop.shopAddress,
                    gstNumber = shop.gstNumber,
                    activePlan = shop.activePlan,
                    daysRemaining = shop.daysRemaining,
                    isTrialActive = shop.isTrialActive,
                    status = shop.status,
                    activeLanguage = shop.activeLanguage,
                    soundboxLanguage = shop.soundboxLanguage,
                    soundboxEnabled = shop.soundboxEnabled,
                    referralCode = shop.referralCode,
                    referralCount = shop.referralCount,
                    ownerAuthUserId = shop.ownerAuthUserId
                )
            }
            return@withContext Result.success(verified)
        }

        // If user ONLY had deactivated merchant_users rows (is_active = false), strictly return empty active list
        if (merchantUsersEndpointOk && deactivatedMerchantIds.isNotEmpty()) {
            return@withContext Result.success(emptyList())
        }

        // RPC fallback (handles strict RPC-only setups and existing RPC test mocks when direct REST returned [])
        val rpcRes = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest("${restBaseUrl()}/rpc/resolve_my_memberships", jwt)
                ?.addHeader("Content-Type", "application/json")
                ?.post("{}".toRequestBody(jsonMediaType))
                ?.build()
        }
        if (!rpcRes.success) {
            val combinedErr = rpcRes.errorMessage.ifBlank { lastErrorMsg }.ifBlank { "Failed to resolve memberships" }
            return@withContext Result.failure(IllegalStateException(combinedErr))
        }
        try {
            val arr = JSONArray(rpcRes.body.ifBlank { "[]" })
            val result = mutableListOf<MerchantMembership>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val membership = parseMembershipJsonObject(obj)
                if (membership.merchantId.isBlank() || !membership.isActive) continue
                if (membership.merchantId in deactivatedMerchantIds) continue
                if (membership.role == MerchantRole.OWNER && membership.ownerAuthUserId.isNotBlank() &&
                    uid.isNotBlank() && !membership.ownerAuthUserId.equals(uid, ignoreCase = true)
                ) {
                    continue
                }
                result.add(membership)
            }
            Result.success(result)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun resolveMyPlatformAdmin(): Result<PlatformAdminStatus> = withContext(Dispatchers.IO) {
        val token = accessTokenProvider().trim()
        val claims = SecurityUtils.decodeJwtClaims(token)
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest("${restBaseUrl()}/rpc/resolve_my_platform_admin", jwt)
                ?.addHeader("Content-Type", "application/json")
                ?.post("{}".toRequestBody(jsonMediaType))
                ?.build()
        }
        if (!res.success) {
            return@withContext Result.failure(IllegalStateException(res.errorMessage.ifBlank { "Admin verification failed" }))
        }
        try {
            val obj = JSONObject(res.body.ifBlank { "{}" })
            val isAdmin = obj.optBoolean("is_platform_admin", false)
            val role = PlatformAdminRole.fromRaw(obj.optString("role", "NONE"))
            val aal = obj.optString("aal", claims?.aal ?: "aal1")
            Result.success(
                PlatformAdminStatus(
                    isPlatformAdmin = isAdmin && role != PlatformAdminRole.NONE,
                    role = role,
                    aal = aal,
                    isAal2 = obj.optBoolean("is_aal2", aal.equals("aal2", ignoreCase = true)),
                    email = claims?.email.orEmpty()
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pullFromSupabase(merchantId: String): Boolean = withContext(Dispatchers.IO) {
        val activeScope = repository.currentScopeKey()
        if (!isConfigured() || accessTokenProvider().isBlank()) {
            refreshScopeSyncStatus(activeScope)
            _syncState.value = SyncState.OFFLINE("Offline local mode active")
            return@withContext false
        }

        val cleanId = merchantId.trim()
        if (cleanId.isBlank()) return@withContext false
        // Reject cross-merchant sync if activeScope belongs to a different merchant
        if (activeScope.contains("::") && activeScope != DEFAULT_SCOPE_KEY && activeScope.substringAfter("::", "") != cleanId) {
            return@withContext false
        }
        val encodedId = encodeParam(cleanId)
        val activeShopCategory = activeShopCategoryProvider().trim()

        var anySuccess = false
        try {
            // 0. Flush valid pending offline queue items for active scope first, then push any remaining unsynced local transactions
            flushOfflineQueue(authUidProvider(), activeMembershipsProvider(), targetScopeKey = activeScope)
            val remainingUnsynced = repository.getUnsyncedTransactions(activeScope)
            for (unsynced in remainingUnsynced) {
                val resolvedCloudId = unsynced.cloudId.ifBlank { "${cleanId}_${unsynced.id}" }
                if (upsertTransactions(cleanId, listOf(unsynced.copy(cloudId = resolvedCloudId)))) {
                    repository.markTransactionSynced(
                        localId = unsynced.id,
                        cloudId = resolvedCloudId,
                        scopeKey = activeScope
                    )
                    repository.removeOfflineItemsForRecord(activeScope, "transactions", unsynced.id)
                }
            }

            // Abort before pulling if workspace scope changed or logged out while pushing
            if (repository.currentScopeKey() != activeScope) {
                return@withContext false
            }

            // 1. Pull products for this merchant
            val prodRes = executeWithAuthRetry { jwt ->
                buildAuthorizedRequest("${restBaseUrl()}/products?merchant_id=eq.$encodedId&select=*", jwt)
                    ?.get()
                    ?.build()
            }
            if (prodRes.success) {
                anySuccess = true
                if (prodRes.body.isNotBlank() && repository.currentScopeKey() == activeScope) {
                    val arr = JSONArray(prodRes.body)
                    val incoming = mutableListOf<ProductItem>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val localId = obj.optLong("local_id", 0L)
                        val cat = obj.optString("category", "")
                        if (activeShopCategory.isNotBlank() &&
                            !ShopCategoryCatalog.belongsToRegisteredShop(cat, activeShopCategory)
                        ) {
                            continue
                        }
                        incoming.add(
                            ProductItem(
                                id = localId.coerceAtLeast(0L),
                                nameGu = obj.optString("name_gu", ""),
                                nameEn = obj.optString("name_en", ""),
                                category = cat,
                                sellPrice = obj.optDouble("sell_price", 0.0),
                                costPrice = obj.optDouble("cost_price", 0.0),
                                stock = obj.optDouble("stock", 0.0),
                                unit = obj.optString("unit", "kg"),
                                minStockAlert = obj.optDouble("min_stock_alert", 5.0),
                                merchantScopeKey = activeScope,
                                catalogItemId = obj.optString("catalog_item_id", "").trim().ifBlank { null },
                                itemCode = obj.optString("item_code", "").trim(),
                                barcode = obj.optString("barcode", "").trim(),
                                secondaryUnit = obj.optString("secondary_unit", "").trim(),
                                openingStock = obj.optDouble("opening_stock", obj.optDouble("stock", 0.0)).coerceAtLeast(0.0),
                                gstPercent = obj.optDouble("gst_percent", 0.0).coerceIn(0.0, 100.0),
                                hsnCode = obj.optString("hsn_code", "").trim(),
                                description = obj.optString("description", "").trim()
                            )
                        )
                    }
                    if (incoming.isNotEmpty() && repository.currentScopeKey() == activeScope) {
                        repository.mergePulledProducts(incoming, activeScope)
                    }
                }
            }

            // 2. Pull customers & suppliers BEFORE transactions so transaction partyId re-linking resolves against latest directory
            if (repository.currentScopeKey() == activeScope) {
                if (pullCustomersInternal(encodedId)) anySuccess = true
                if (pullSuppliersInternal(encodedId)) anySuccess = true
            }

            // 3. Pull transactions for this merchant (smart merge preserves unsynced, prevents PK collisions & re-links partyId)
            val txRes = executeWithAuthRetry { jwt ->
                buildAuthorizedRequest("${restBaseUrl()}/transactions?merchant_id=eq.$encodedId&select=*&order=timestamp.desc&limit=200", jwt)
                    ?.get()
                    ?.build()
            }
            if (txRes.success) {
                anySuccess = true
                if (txRes.body.isNotBlank() && repository.currentScopeKey() == activeScope) {
                    val arr = JSONArray(txRes.body)
                    val incomingTxs = mutableListOf<TransactionRecord>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val localId = obj.optLong("local_id", 0L)
                        val cloudId = obj.optString("id", "").trim()
                        if (localId <= 0L && cloudId.isBlank()) continue
                        val type = obj.optString("type", "SELL")
                        val defaultTitle = if (type == "SELL") "વેચાણ આવક" else "માલ ખરીદી"
                        val rawPartyId = obj.optLong("party_id", 0L).takeIf { !obj.isNull("party_id") && it > 0L }
                        val rawDraftUuid = obj.optString("source_draft_uuid", "").trim().takeIf { !obj.isNull("source_draft_uuid") && it.isNotBlank() }
                        incomingTxs.add(
                            TransactionRecord(
                                id = localId.coerceAtLeast(0L),
                                customerName = obj.optString("customer_name", ""),
                                upiRef = obj.optString("upi_ref", ""),
                                amount = obj.optDouble("amount", 0.0),
                                type = type,
                                paymentMode = obj.optString("payment_mode", "UPI"),
                                timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                                itemsSummary = obj.optString("items_summary", ""),
                                entryTitle = obj.optString("entry_title", "").ifBlank { defaultTitle },
                                merchantScopeKey = activeScope,
                                isSynced = true,
                                cloudId = cloudId,
                                discountAmount = obj.optDouble("discount_amount", 0.0).coerceAtLeast(0.0),
                                sourceDraftUuid = rawDraftUuid,
                                partyId = rawPartyId,
                                partyType = obj.optString("party_type", "").trim(),
                                partyPhone = obj.optString("party_phone", "").trim()
                            )
                        )
                    }
                    if (incomingTxs.isNotEmpty() && repository.currentScopeKey() == activeScope) {
                        repository.upsertPulledTransactions(incomingTxs, activeScope)
                    }
                }
            }

            // 4. Pull stock movements, custom catalog & GST tax data (only if still in same active scope)
            if (repository.currentScopeKey() == activeScope) {
                if (pullStockMovementsInternal(encodedId)) anySuccess = true
                if (pullCustomCatalogItemsInternal(encodedId, activeShopCategory)) anySuccess = true
                if (pullGlobalShopCatalogItemsInternal(activeShopCategory)) anySuccess = true
                if (pullStoreTaxConfigInternal(encodedId)) anySuccess = true
                if (pullProductTaxMetaInternal(encodedId)) anySuccess = true
                if (pullTransactionTaxRecordsInternal(encodedId)) anySuccess = true
            }
            if (pullShopCategoriesInternal()) anySuccess = true
            if (pullGlobalShopItemCategoriesInternal()) anySuccess = true

            // 5. Pull plans, referrals & SBI settlement (via secure RPC/Edge endpoint)
            if (pullSubscriptionPlansInternal()) anySuccess = true
            if (pullReferralSchemesInternal()) anySuccess = true
            if (pullPlatformSettingsViaEndpoint()) anySuccess = true

            // 6. If verified Platform Admin active, pull merchants & audit logs
            if (isPlatformAdminActiveProvider()) {
                pullAdminMerchantsInternal()
                pullAuditLogsInternal(cleanId, true)
            }

            val statusAfter = if (repository.currentScopeKey() == activeScope) {
                refreshScopeSyncStatus(activeScope)
            } else {
                _pendingSyncStatus.value
            }

            if (_syncState.value !is SyncState.PERMISSION_DENIED && _syncState.value !is SyncState.SESSION_EXPIRED) {
                if (anySuccess && statusAfter.allSynced) {
                    val now = System.currentTimeMillis()
                    _lastSyncedTime.value = now
                    _syncState.value = SyncState.SYNCED("Supabase Cloud Live", now)
                } else if (anySuccess && !statusAfter.allSynced) {
                    _syncState.value = SyncState.OFFLINE("Pending sync: ${statusAfter.distinctPendingCount} item(s)")
                } else {
                    _syncState.value = SyncState.OFFLINE("Offline local mode active")
                }
            }
        } catch (e: Exception) {
            refreshScopeSyncStatus(activeScope)
            Log.w(tag, "Supabase pull error: ${SecurityUtils.redactForLog(e.message.orEmpty())}")
            _syncState.value = SyncState.OFFLINE("Offline local mode active")
        }
        return@withContext anySuccess
    }

    /**
     * Pulls all global Super Admin datasets directly from Supabase without requiring
     * a merchantId (dedicated Super Admins do not belong to a merchant workspace).
     */
    suspend fun pullSuperAdminGlobalData(): Boolean = withContext(Dispatchers.IO) {
        if (!isConfigured() || accessTokenProvider().isBlank()) {
            _syncState.value = SyncState.OFFLINE("Offline local mode active")
            return@withContext false
        }
        var anySuccess = false
        try {
            if (pullAdminMerchantsInternal()) anySuccess = true
            if (pullSubscriptionPlansInternal()) anySuccess = true
            if (pullReferralSchemesInternal()) anySuccess = true
            if (pullPlatformSettingsViaEndpoint()) anySuccess = true
            if (pullShopCategoriesInternal()) anySuccess = true
            if (pullGlobalShopItemCategoriesInternal()) anySuccess = true
            if (pullGlobalShopCatalogItemsInternal("")) anySuccess = true
            if (pullAuditLogsInternal("", true)) anySuccess = true
            if (pullSuperAdminRevenueSummaryInternal()) anySuccess = true
            if (pullUtrPaymentsInternal()) anySuccess = true

            if (_syncState.value !is SyncState.PERMISSION_DENIED && _syncState.value !is SyncState.SESSION_EXPIRED) {
                if (anySuccess) {
                    val now = System.currentTimeMillis()
                    _lastSyncedTime.value = now
                    _syncState.value = SyncState.SYNCED("Super Admin Cloud Live", now)
                } else {
                    _syncState.value = SyncState.OFFLINE("Offline local mode active")
                }
            }
        } catch (e: Exception) {
            Log.w(tag, "Super Admin global pull error: ${SecurityUtils.redactForLog(e.message.orEmpty())}")
            _syncState.value = SyncState.OFFLINE("Offline local mode active")
        }
        return@withContext anySuccess
    }

    suspend fun pullShopCategories(): Boolean = withContext(Dispatchers.IO) {
        if (!isConfigured() || accessTokenProvider().isBlank()) return@withContext false
        pullShopCategoriesInternal()
    }

    private suspend fun pullShopCategoriesInternal(): Boolean {
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest("${restBaseUrl()}/shop_categories?is_active=eq.true&select=*&order=sort_order.asc", jwt)
                ?.get()
                ?.build()
        }
        if (!res.success || res.body.isBlank()) return res.success
        return try {
            val arr = JSONArray(res.body)
            val list = mutableListOf<ShopCategoryOption>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val rowId = obj.optString("id", "").trim()
                val rawDisplay = obj.optString("display_name", "").trim()
                var gu = obj.optString("category_name_gu", "")
                    .ifBlank { obj.optString("name_gu", "") }
                    .ifBlank { obj.optString("label_gu", "") }
                    .ifBlank { obj.optString("category_name", "") }
                    .trim()
                var en = obj.optString("category_name_en", "")
                    .ifBlank { obj.optString("name_en", "") }
                    .ifBlank { obj.optString("label_en", "") }
                    .ifBlank { obj.optString("category_name", "") }
                    .trim()
                if (gu.isBlank() && en.isBlank() && rawDisplay.isNotBlank()) {
                    val openIdx = rawDisplay.indexOf('(')
                    val closeIdx = rawDisplay.lastIndexOf(')')
                    if (openIdx > 0 && closeIdx > openIdx) {
                        gu = rawDisplay.substring(0, openIdx).trim()
                        en = rawDisplay.substring(openIdx + 1, closeIdx).trim()
                    } else {
                        gu = rawDisplay
                        en = rawDisplay
                    }
                }
                if (gu.isNotBlank() || en.isNotBlank()) {
                    val resolvedGu = gu.ifBlank { en }
                    val resolvedEn = en.ifBlank { gu }
                    val option = ShopCategoryOption(
                        labelGu = resolvedGu,
                        labelEn = resolvedEn,
                        id = rowId.ifBlank { buildGlobalShopTypeId(resolvedGu, resolvedEn) },
                        isCustom = !ShopCategoryCatalog.isBuiltInShopType(
                            if (resolvedGu.equals(resolvedEn, ignoreCase = true)) resolvedGu else "$resolvedGu ($resolvedEn)"
                        ),
                        sortOrder = obj.optInt("sort_order", i),
                        updatedAt = obj.optLong("updated_at", 0L)
                    )
                    list.add(option)
                }
            }
            withContext(callbackDispatcher) { onShopCategoriesPulled(list) }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun buildGlobalShopTypeId(labelGu: String, labelEn: String): String {
        val base = labelEn.trim().ifBlank { labelGu.trim() }
        val slug = base.lowercase(Locale.ENGLISH)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "custom_${base.hashCode().toString().replace("-", "n")}" }
        return "shop_type_$slug"
    }

    suspend fun upsertGlobalShopType(option: ShopCategoryOption): EndpointCallResult =
        withContext(Dispatchers.IO) {
            val cleanGu = option.labelGu.trim()
            val cleanEn = option.labelEn.trim()
            if (cleanGu.isBlank() && cleanEn.isBlank()) {
                return@withContext EndpointCallResult(false, 400, errorMessage = "Shop Type name is required")
            }
            if (!isConfigured() || accessTokenProvider().isBlank()) {
                return@withContext EndpointCallResult(false, 0, errorMessage = "Offline — Super Admin cloud session required")
            }
            val now = if (option.updatedAt > 0L) option.updatedAt else System.currentTimeMillis()
            val rowId = option.id.trim().ifBlank { buildGlobalShopTypeId(cleanGu, cleanEn) }
            val resolvedGu = cleanGu.ifBlank { cleanEn }
            val resolvedEn = cleanEn.ifBlank { cleanGu }
            val displayName = option.displayName.trim()
            val arr = JSONArray().apply {
                put(
                    JSONObject().apply {
                        put("id", rowId)
                        put("display_name", displayName)
                        put("category_name_gu", resolvedGu)
                        put("category_name_en", resolvedEn)
                        put("is_active", true)
                        put("sort_order", option.sortOrder)
                        put("updated_at", now)
                    }
                )
            }
            postUpsertDetailed("${restBaseUrl()}/shop_categories?on_conflict=id", arr)
        }

    suspend fun deleteGlobalShopType(id: String): EndpointCallResult =
        withContext(Dispatchers.IO) {
            val cleanId = id.trim()
            if (cleanId.isBlank()) {
                return@withContext EndpointCallResult(false, 400, errorMessage = "Missing Shop Type ID")
            }
            if (!isConfigured() || accessTokenProvider().isBlank()) {
                return@withContext EndpointCallResult(false, 0, errorMessage = "Offline — Super Admin cloud session required")
            }
            executeWithAuthRetry { jwt ->
                buildAuthorizedRequest(
                    "${restBaseUrl()}/shop_categories?id=eq.${encodeParam(cleanId)}",
                    jwt
                )?.delete()?.build()
            }
        }

    suspend fun pullGlobalShopItemCategories(): Boolean = withContext(Dispatchers.IO) {
        if (!isConfigured() || accessTokenProvider().isBlank()) return@withContext false
        pullGlobalShopItemCategoriesInternal()
    }

    private suspend fun pullGlobalShopItemCategoriesInternal(): Boolean {
        val url = "${restBaseUrl()}/global_shop_item_categories?is_active=eq.true&select=*&order=sort_order.asc,updated_at.asc"
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(url, jwt)?.get()?.build()
        }
        if (!res.success || res.body.isBlank()) return res.success
        return try {
            val arr = JSONArray(res.body)
            val list = mutableListOf<GlobalShopItemCategory>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val shopType = obj.optString("shop_type", "").trim()
                val categoryName = obj.optString("category_name", "").trim()
                if (shopType.isBlank() || categoryName.isBlank()) continue
                if (ShopCategoryCatalog.isShopTypeLabel(categoryName) ||
                    ShopCategoryCatalog.matchesShopTypeIdentifier(categoryName, shopType)
                ) {
                    continue
                }
                val id = obj.optString("id", "").trim()
                    .ifBlank { buildGlobalItemCategoryRowId(shopType, categoryName) }
                list.add(
                    GlobalShopItemCategory(
                        id = id,
                        shopType = shopType,
                        categoryName = categoryName,
                        isActive = obj.optBoolean("is_active", true),
                        sortOrder = obj.optInt("sort_order", i),
                        updatedAt = obj.optLong("updated_at", 0L)
                    )
                )
            }
            withContext(callbackDispatcher) { onGlobalShopItemCategoriesPulled(list) }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun buildGlobalItemCategoryRowId(shopType: String, categoryName: String): String {
        val shopSlug = shopType.trim().lowercase(Locale.ENGLISH)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "shop_${shopType.trim().hashCode().toString().replace("-", "n")}" }
        val catHash = categoryName.trim().lowercase(Locale.ROOT).hashCode().toString().replace("-", "n")
        val catSlug = categoryName.trim().lowercase(Locale.ENGLISH)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "cat" }
        return "gcat_${shopSlug}_${catSlug}_$catHash"
    }

    suspend fun upsertGlobalShopItemCategory(
        shopType: String,
        categoryName: String,
        sortOrder: Int = 0
    ): EndpointCallResult = withContext(Dispatchers.IO) {
        val cleanShopType = shopType.trim()
        val cleanCat = categoryName.trim()
        if (cleanShopType.isBlank() || cleanCat.isBlank()) {
            return@withContext EndpointCallResult(false, 400, errorMessage = "Shop Type and Item Category are required")
        }
        if (ShopCategoryCatalog.isShopTypeLabel(cleanCat) ||
            ShopCategoryCatalog.matchesShopTypeIdentifier(cleanCat, cleanShopType)
        ) {
            return@withContext EndpointCallResult(false, 400, errorMessage = "Item Category cannot be a Shop Type name")
        }
        if (!isConfigured() || accessTokenProvider().isBlank()) {
            return@withContext EndpointCallResult(false, 0, errorMessage = "Offline — Super Admin cloud session required")
        }
        val now = System.currentTimeMillis()
        val rowId = buildGlobalItemCategoryRowId(cleanShopType, cleanCat)
        val arr = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("id", rowId)
                    put("shop_type", cleanShopType)
                    put("category_name", cleanCat)
                    put("is_active", true)
                    put("sort_order", sortOrder)
                    put("updated_at", now)
                }
            )
        }
        postUpsertDetailed("${restBaseUrl()}/global_shop_item_categories?on_conflict=id", arr)
    }

    suspend fun deleteGlobalShopItemCategory(id: String): EndpointCallResult =
        withContext(Dispatchers.IO) {
            val cleanId = id.trim()
            if (cleanId.isBlank()) {
                return@withContext EndpointCallResult(false, 400, errorMessage = "Missing Global Item Category ID")
            }
            if (!isConfigured() || accessTokenProvider().isBlank()) {
                return@withContext EndpointCallResult(false, 0, errorMessage = "Offline — Super Admin cloud session required")
            }
            executeWithAuthRetry { jwt ->
                buildAuthorizedRequest(
                    "${restBaseUrl()}/global_shop_item_categories?id=eq.${encodeParam(cleanId)}",
                    jwt
                )?.delete()?.build()
            }
        }

    private suspend fun pullCustomersInternal(encodedMerchantId: String): Boolean {
        val activeScope = repository.currentScopeKey()
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest("${restBaseUrl()}/customers?merchant_id=eq.$encodedMerchantId&select=*", jwt)
                ?.get()
                ?.build()
        }
        if (!res.success || res.body.isBlank()) return res.success
        return try {
            val arr = JSONArray(res.body)
            val incoming = mutableListOf<CustomerEntity>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val localId = obj.optLong("local_id", 0L).coerceAtLeast(0L)
                val name = obj.optString("name", "").trim()
                if (name.isBlank()) continue
                incoming.add(
                    CustomerEntity(
                        id = localId,
                        merchantScopeKey = activeScope,
                        name = name,
                        phone = obj.optString("phone", ""),
                        email = obj.optString("email", ""),
                        address = obj.optString("address", ""),
                        gstNumber = obj.optString("gst_number", ""),
                        udharBalance = obj.optDouble("udhar_balance", 0.0),
                        notes = obj.optString("notes", ""),
                        isActive = obj.optBoolean("is_active", true),
                        updatedAt = obj.optLong("updated_at", System.currentTimeMillis())
                    )
                )
            }
            if (incoming.isNotEmpty() && repository.currentScopeKey() == activeScope) {
                repository.mergePulledCustomers(incoming, activeScope)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun pullSuppliersInternal(encodedMerchantId: String): Boolean {
        val activeScope = repository.currentScopeKey()
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest("${restBaseUrl()}/suppliers?merchant_id=eq.$encodedMerchantId&select=*", jwt)
                ?.get()
                ?.build()
        }
        if (!res.success || res.body.isBlank()) return res.success
        return try {
            val arr = JSONArray(res.body)
            val incoming = mutableListOf<SupplierEntity>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val localId = obj.optLong("local_id", 0L).coerceAtLeast(0L)
                val name = obj.optString("name", "").trim()
                if (name.isBlank()) continue
                incoming.add(
                    SupplierEntity(
                        id = localId,
                        merchantScopeKey = activeScope,
                        name = name,
                        phone = obj.optString("phone", ""),
                        email = obj.optString("email", ""),
                        address = obj.optString("address", ""),
                        gstNumber = obj.optString("gst_number", ""),
                        balanceDue = obj.optDouble("balance_due", 0.0),
                        notes = obj.optString("notes", ""),
                        isActive = obj.optBoolean("is_active", true),
                        updatedAt = obj.optLong("updated_at", System.currentTimeMillis())
                    )
                )
            }
            if (incoming.isNotEmpty() && repository.currentScopeKey() == activeScope) {
                repository.mergePulledSuppliers(incoming, activeScope)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun pullStockMovementsInternal(encodedMerchantId: String): Boolean {
        val activeScope = repository.currentScopeKey()
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest("${restBaseUrl()}/stock_movements?merchant_id=eq.$encodedMerchantId&select=*&order=created_at.desc&limit=200", jwt)
                ?.get()
                ?.build()
        }
        if (!res.success || res.body.isBlank()) return res.success
        return try {
            val arr = JSONArray(res.body)
            val incoming = mutableListOf<StockMovementEntity>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val localId = obj.optLong("local_id", 0L).coerceAtLeast(0L)
                incoming.add(
                    StockMovementEntity(
                        id = localId,
                        merchantScopeKey = activeScope,
                        productId = obj.optLong("local_product_id", obj.optLong("product_local_id", 0L)),
                        movementType = obj.optString("movement_type", "SALE"),
                        quantity = obj.optDouble("quantity", 0.0),
                        unitCost = obj.optDouble("unit_cost", 0.0),
                        referenceId = obj.optString("reference_id", ""),
                        notes = obj.optString("notes", ""),
                        createdAt = obj.optLong("created_at", System.currentTimeMillis())
                    )
                )
            }
            if (incoming.isNotEmpty() && repository.currentScopeKey() == activeScope) {
                repository.upsertPulledStockMovements(incoming, activeScope)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun pullSubscriptionPlansInternal(): Boolean {
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest("${restBaseUrl()}/subscription_plans?is_active=eq.true&select=*&order=price.asc", jwt)
                ?.get()
                ?.build()
        }
        if (!res.success || res.body.isBlank()) return res.success
        return try {
            val arr = JSONArray(res.body)
            val pulled = mutableListOf<SubscriptionPlan>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").ifBlank { continue }
                val featArr = obj.optJSONArray("features")
                val features = if (featArr != null) {
                    (0 until featArr.length()).mapNotNull { idx -> featArr.optString(idx).takeIf { it.isNotBlank() } }
                } else emptyList()
                pulled.add(
                    SubscriptionPlan(
                        id = id,
                        name = obj.optString("name", ""),
                        price = obj.optDouble("price", 0.0),
                        durationDays = obj.optInt("duration_days", 30),
                        badge = obj.optString("badge", "POPULAR"),
                        description = obj.optString("description", ""),
                        features = features
                    )
                )
            }
            if (pulled.isNotEmpty()) {
                withContext(callbackDispatcher) { onPlansPulled(pulled) }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun pullReferralSchemesInternal(): Boolean {
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest("${restBaseUrl()}/referral_schemes?is_active=eq.true&select=*&order=target_referrals.asc", jwt)
                ?.get()
                ?.build()
        }
        if (!res.success || res.body.isBlank()) return res.success
        return try {
            val arr = JSONArray(res.body)
            val pulled = mutableListOf<ReferralScheme>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").ifBlank { continue }
                pulled.add(
                    ReferralScheme(
                        id = id,
                        title = obj.optString("title", ""),
                        targetReferrals = obj.optInt("target_referrals", 3),
                        rewardDays = obj.optInt("reward_days", 30),
                        rewardDescription = obj.optString("reward_description", ""),
                        isActive = obj.optBoolean("is_active", true)
                    )
                )
            }
            if (pulled.isNotEmpty()) {
                withContext(callbackDispatcher) { onReferralsPulled(pulled) }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun parsePostgresErrorMessage(raw: String, fallback: String): String {
        if (raw.isBlank()) return fallback
        return try {
            val obj = JSONObject(raw)
            val msg = obj.optString("message", "").trim()
            val hint = obj.optString("hint", "").trim()
            val err = obj.optString("error", "").trim()
            val details = obj.optString("details", "").trim()
            when {
                msg.isNotBlank() && hint.isNotBlank() -> "$msg ($hint)"
                msg.isNotBlank() -> msg
                hint.isNotBlank() -> hint
                err.isNotBlank() -> err
                details.isNotBlank() -> details
                else -> fallback
            }
        } catch (_: Exception) {
            fallback
        }
    }

    private fun extractPlatformSettingsJson(rawBody: String): JSONObject? {
        val trimmed = rawBody.trim()
        if (trimmed.isBlank()) return null
        return try {
            if (trimmed.startsWith("[")) {
                JSONArray(trimmed).optJSONObject(0)
            } else {
                val root = JSONObject(trimmed)
                root.optJSONObject("data") ?: root
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseTimestampToEpochMillis(raw: Any?): Long {
        if (raw == null || raw === JSONObject.NULL) return 0L
        if (raw is Number) {
            val v = raw.toLong()
            if (v <= 0L) return 0L
            return if (v < 10_000_000_000L) v * 1000L else v
        }
        val str = raw.toString().trim()
        if (str.isBlank()) return 0L
        str.toLongOrNull()?.let { num ->
            return if (num <= 0L) 0L else if (num < 10_000_000_000L) num * 1000L else num
        }
        return try {
            java.time.Instant.parse(str).toEpochMilli()
        } catch (_: Exception) {
            try {
                java.time.OffsetDateTime.parse(str).toInstant().toEpochMilli()
            } catch (_: Exception) {
                try {
                    val normalized = str.replace(" ", "T").let { s ->
                        if (s.endsWith("Z") || Regex("[+-]\\d{2}:?\\d{2}$").containsMatchIn(s)) s else "${s}Z"
                    }
                    java.time.OffsetDateTime.parse(normalized).toInstant().toEpochMilli()
                } catch (_: Exception) {
                    0L
                }
            }
        }
    }

    suspend fun pullPlatformSettingsViaEndpoint(): Boolean = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply { put("p_action", "GET") }
        val rpcUrl = "${restBaseUrl()}/rpc/manage_platform_settings"
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(rpcUrl, jwt)
                ?.addHeader("Content-Type", "application/json")
                ?.post(payload.toString().toRequestBody(jsonMediaType))
                ?.build()
        }
        if (!res.success || res.body.isBlank()) return@withContext res.success
        return@withContext try {
            val data = extractPlatformSettingsJson(res.body) ?: return@withContext true
            val account = data.optString("sbi_account", "").trim()
            if (account.isNotBlank()) {
                val pulledUpdatedAt = parseTimestampToEpochMillis(data.opt("updated_at"))
                val knownUpdatedAt = lastPlatformSettingsUpdatedAtMs.get()
                val lastLocalMutationAt = lastPlatformSettingsMutationRealtimeMs.get()

                // Timestamp / recent-mutation guard: never let an older background pull overwrite newer SBI settings
                val isStaleByTimestamp = pulledUpdatedAt > 0L && knownUpdatedAt > 0L && pulledUpdatedAt < knownUpdatedAt
                val isUnversionedDuringRecentWrite = pulledUpdatedAt == 0L && lastLocalMutationAt > 0L &&
                    (System.currentTimeMillis() - lastLocalMutationAt) < 10_000L
                if (!isStaleByTimestamp && !isUnversionedDuringRecentWrite) {
                    if (pulledUpdatedAt > 0L) {
                        lastPlatformSettingsUpdatedAtMs.updateAndGet { prev -> maxOf(prev, pulledUpdatedAt) }
                    }
                    val sbi = PlatformSbiSettings(
                        settingKey = data.optString("setting_key", "sbi_settlement").ifBlank { "sbi_settlement" },
                        sbiAccount = account,
                        sbiIfsc = data.optString("sbi_ifsc", "").trim().uppercase(Locale.ENGLISH),
                        sbiBranch = data.optString("sbi_branch", "").trim(),
                        updatedAt = pulledUpdatedAt
                    )
                    withContext(callbackDispatcher) { onPlatformSettingsPulled(sbi) }
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun updatePlatformSettingsViaEndpoint(settings: PlatformSbiSettings): EndpointCallResult = withContext(Dispatchers.IO) {
        val cleanAcc = settings.sbiAccount.trim()
        val cleanIfsc = settings.sbiIfsc.trim().uppercase(Locale.ENGLISH)
        val cleanBranch = settings.sbiBranch.trim()
        val payload = JSONObject().apply {
            put("p_action", "UPDATE")
            put("p_sbi_account", cleanAcc)
            put("p_sbi_ifsc", cleanIfsc)
            put("p_sbi_branch", cleanBranch)
        }
        val rpcUrl = "${restBaseUrl()}/rpc/manage_platform_settings"
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(rpcUrl, jwt)
                ?.addHeader("Content-Type", "application/json")
                ?.post(payload.toString().toRequestBody(jsonMediaType))
                ?.build()
        }
        if (!res.success) {
            val errorMsg = parsePostgresErrorMessage(
                res.body,
                res.errorMessage.ifBlank { "HTTP ${res.httpCode}" }
            )
            return@withContext EndpointCallResult(
                success = false,
                httpCode = res.httpCode,
                body = res.body,
                errorMessage = errorMsg
            )
        }

        val data = extractPlatformSettingsJson(res.body)
        val confirmedAcc = data?.optString("sbi_account", "")?.trim().orEmpty().ifBlank { cleanAcc }
        val confirmedIfsc = data?.optString("sbi_ifsc", "")?.trim()?.uppercase(Locale.ENGLISH).orEmpty().ifBlank { cleanIfsc }
        val confirmedBranch = data?.optString("sbi_branch", "")?.trim().orEmpty().ifBlank { cleanBranch }
        val parsedUpdatedAt = parseTimestampToEpochMillis(data?.opt("updated_at"))
        val effectiveUpdatedAt = if (parsedUpdatedAt > 0L) parsedUpdatedAt else System.currentTimeMillis()
        val updatedEntity = PlatformSbiSettings(
            settingKey = data?.optString("setting_key", "sbi_settlement")?.ifBlank { "sbi_settlement" } ?: "sbi_settlement",
            sbiAccount = confirmedAcc,
            sbiIfsc = confirmedIfsc,
            sbiBranch = confirmedBranch,
            updatedAt = effectiveUpdatedAt
        )
        lastPlatformSettingsUpdatedAtMs.updateAndGet { prev -> maxOf(prev, effectiveUpdatedAt) }
        lastPlatformSettingsMutationRealtimeMs.set(System.currentTimeMillis())
        withContext(callbackDispatcher) { onPlatformSettingsPulled(updatedEntity) }

        return@withContext EndpointCallResult(
            success = true,
            httpCode = res.httpCode,
            body = res.body,
            errorMessage = "SBI settings saved"
        )
    }

    suspend fun pullSuperAdminRevenueSummary(): Pair<Double, Int> = withContext(Dispatchers.IO) {
        if (!isConfigured() || accessTokenProvider().isBlank()) return@withContext 0.0 to 0

        // Primary path: dedicated Super Admin RPC get_super_admin_revenue_summary
        val rpcUrl = "${restBaseUrl()}/rpc/get_super_admin_revenue_summary"
        val rpcRes = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(rpcUrl, jwt)
                ?.addHeader("Content-Type", "application/json")
                ?.post("{}".toRequestBody(jsonMediaType))
                ?.build()
        }
        if (rpcRes.success && rpcRes.body.isNotBlank()) {
            val parsed = parseRevenueSummaryResponse(rpcRes.body)
            if (parsed != null) {
                withContext(callbackDispatcher) { onRevenueSummaryPulled(parsed.first, parsed.second) }
                return@withContext parsed
            }
        }

        // Fallback path: aggregate confirmed/paid rows from license_payments_and_keys
        val fallbackRes = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest("${restBaseUrl()}/license_payments_and_keys?select=amount,status,record_type", jwt)
                ?.get()
                ?.build()
        }
        if (fallbackRes.success && fallbackRes.body.isNotBlank()) {
            val aggregated = aggregateConfirmedSubscriptionRows(fallbackRes.body)
            withContext(callbackDispatcher) { onRevenueSummaryPulled(aggregated.first, aggregated.second) }
            return@withContext aggregated
        }
        return@withContext 0.0 to 0
    }

    private suspend fun pullSuperAdminRevenueSummaryInternal(): Boolean {
        val rpcUrl = "${restBaseUrl()}/rpc/get_super_admin_revenue_summary"
        val rpcRes = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(rpcUrl, jwt)
                ?.addHeader("Content-Type", "application/json")
                ?.post("{}".toRequestBody(jsonMediaType))
                ?.build()
        }
        if (rpcRes.success && rpcRes.body.isNotBlank()) {
            val parsed = parseRevenueSummaryResponse(rpcRes.body)
            if (parsed != null) {
                withContext(callbackDispatcher) { onRevenueSummaryPulled(parsed.first, parsed.second) }
                return true
            }
        }

        val fallbackRes = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest("${restBaseUrl()}/license_payments_and_keys?select=amount,status,record_type", jwt)
                ?.get()
                ?.build()
        }
        if (fallbackRes.success && fallbackRes.body.isNotBlank()) {
            val aggregated = aggregateConfirmedSubscriptionRows(fallbackRes.body)
            withContext(callbackDispatcher) { onRevenueSummaryPulled(aggregated.first, aggregated.second) }
            return true
        }
        return false
    }

    private fun parseRevenueSummaryResponse(rawBody: String): Pair<Double, Int>? {
        return try {
            val trimmed = rawBody.trim()
            val obj = when {
                trimmed.startsWith("[") -> JSONArray(trimmed).optJSONObject(0)
                trimmed.startsWith("{") -> JSONObject(trimmed)
                else -> null
            } ?: return null
            val data = obj.optJSONObject("data") ?: obj
            val hasRevenueField = data.has("confirmed_amount") ||
                data.has("total_confirmed_amount") ||
                data.has("total_amount") ||
                data.has("confirmed_revenue") ||
                data.has("amount")
            val hasCountField = data.has("confirmed_count") ||
                data.has("confirmed_plans_count") ||
                data.has("total_count") ||
                data.has("plan_count") ||
                data.has("count")
            if (!hasRevenueField && !hasCountField) return null
            val amount = when {
                data.has("confirmed_amount") -> data.optDouble("confirmed_amount", 0.0)
                data.has("total_confirmed_amount") -> data.optDouble("total_confirmed_amount", 0.0)
                data.has("confirmed_revenue") -> data.optDouble("confirmed_revenue", 0.0)
                data.has("total_amount") -> data.optDouble("total_amount", 0.0)
                else -> data.optDouble("amount", 0.0)
            }.takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
            val count = when {
                data.has("confirmed_count") -> data.optInt("confirmed_count", 0)
                data.has("confirmed_plans_count") -> data.optInt("confirmed_plans_count", 0)
                data.has("plan_count") -> data.optInt("plan_count", 0)
                data.has("total_count") -> data.optInt("total_count", 0)
                else -> data.optInt("count", 0)
            }.coerceAtLeast(0)
            amount to count
        } catch (_: Exception) {
            null
        }
    }

    private fun aggregateConfirmedSubscriptionRows(rawBody: String): Pair<Double, Int> {
        return try {
            val arr = JSONArray(rawBody)
            val confirmedStatuses = setOf("CONFIRMED", "VERIFIED", "PAID", "APPROVED", "COMPLETED", "REDEEMED")
            var total = 0.0
            var count = 0
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val status = obj.optString("status", "").trim().uppercase()
                if (status !in confirmedStatuses) continue
                val amount = obj.optDouble("amount", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
                if (amount > 0.0 || status != "REDEEMED") {
                    total += amount
                    count += 1
                }
            }
            total to count
        } catch (_: Exception) {
            0.0 to 0
        }
    }

    suspend fun pullAdminMerchantsInternal(): Boolean {
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest("${restBaseUrl()}/merchants?select=*&order=updated_at.desc", jwt)
                ?.get()
                ?.build()
        }
        if (!res.success || res.body.isBlank()) return res.success
        return try {
            val arr = JSONArray(res.body)
            val pulled = mutableListOf<AdminMerchantAudit>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("merchant_id", "").ifBlank { continue }
                pulled.add(
                    AdminMerchantAudit(
                        id = id,
                        storeName = obj.optString("store_name", ""),
                        ownerName = obj.optString("owner_name", ""),
                        mobileNumber = obj.optString("mobile_number", ""),
                        email = obj.optString("email", ""),
                        upiId = obj.optString("upi_vpa", ""),
                        category = obj.optString("category", ""),
                        plan = obj.optString("active_plan", "7-Day Free Trial"),
                        isTrial = obj.optBoolean("is_trial_active", true),
                        expiry = obj.optString("expiry", "7-Day Free Trial"),
                        daysRemaining = obj.optInt("days_remaining", 7),
                        referrals = obj.optInt("referral_count", 0),
                        status = obj.optString("status", "ACTIVE")
                    )
                )
            }
            withContext(callbackDispatcher) { onAdminMerchantsPulled(pulled) }
            true
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun pullAuditLogsInternal(merchantId: String, isPlatformAdmin: Boolean): Boolean {
        val url = if (isPlatformAdmin) {
            "${restBaseUrl()}/audit_logs?select=*&order=created_at.desc&limit=50"
        } else {
            "${restBaseUrl()}/audit_logs?merchant_id=eq.${encodeParam(merchantId)}&select=*&order=created_at.desc&limit=50"
        }
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(url, jwt)
                ?.get()
                ?.build()
        }
        if (!res.success || res.body.isBlank()) return res.success
        return try {
            val arr = JSONArray(res.body)
            val list = mutableListOf<AuditLogEntry>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(
                    AuditLogEntry(
                        id = obj.optString("id", ""),
                        actorAuthUid = obj.optString("actor_uid", "").ifBlank { obj.optString("actor_auth_uid", "") },
                        actorRole = obj.optString("actor_role", ""),
                        action = obj.optString("action", ""),
                        targetTable = obj.optString("target_table", ""),
                        targetId = obj.optString("target_id", ""),
                        merchantId = obj.optString("merchant_id", ""),
                        status = obj.optString("status", "SUCCESS"),
                        createdAt = parseAuditTimestampMillis(obj.opt("created_at"))
                    )
                )
            }
            withContext(callbackDispatcher) { onAuditLogsPulled(list) }
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Item 17: Client profile patch excludes system-controlled subscription fields
     * (`active_plan`, `days_remaining`, `is_trial_active`, `status`, `expiry`, `referral_count`, `is_registered`).
     */
    fun pushMerchantProfileSafeToCloud(merchantId: String, profile: MerchantProfile) {
        if (!isConfigured() || accessTokenProvider().isBlank()) return
        val cleanId = merchantId.trim()
        if (cleanId.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val customCatsArr = JSONArray().apply {
                profile.customInventoryCategories.forEach { put(it) }
            }
            val patchObj = JSONObject().apply {
                put("upi_vpa", profile.upiVpa)
                put("category", profile.category)
                put("shop_address", profile.shopAddress)
                put("gst_number", profile.gstNumber)
                put("active_language", profile.activeLanguage)
                put("soundbox_language", profile.soundboxLanguage)
                put("soundbox_enabled", profile.soundboxEnabled)
                put("security_pin_hash", profile.securityPinHash)
                put("has_custom_security_pin", profile.hasCustomSecurityPin)
                put("last_upi_updated_at", profile.lastUpiUpdatedAt)
                put("custom_categories", customCatsArr)
                put("updated_at", System.currentTimeMillis())
            }
            val res = executeWithAuthRetry { jwt ->
                buildAuthorizedRequest("${restBaseUrl()}/merchants?merchant_id=eq.${encodeParam(cleanId)}", jwt)
                    ?.addHeader("Content-Type", "application/json")
                    ?.addHeader("Prefer", "return=minimal")
                    ?.patch(patchObj.toString().toRequestBody(jsonMediaType))
                    ?.build()
            }
            if (!res.success) {
                Log.w(tag, "Profile patch failed: ${SecurityUtils.redactForLog(res.errorMessage)}")
            }
        }
    }

    suspend fun manageMerchantSubscription(
        merchantId: String,
        action: String, // ACTIVATE_PRO, EXTEND_DAYS, SET_STATUS, DELETE_MERCHANT
        planName: String? = null,
        addDays: Int? = null,
        status: String? = null
    ): EndpointCallResult {
        val payload = JSONObject().apply {
            put("p_action", action)
            put("p_merchant_id", merchantId.trim())
            if (planName != null) put("p_plan_name", planName)
            if (addDays != null) put("p_add_days", addDays)
            if (status != null) put("p_status", status)
        }
        return callServerEndpoint("manage_merchant_subscription", payload)
    }

    suspend fun manageMerchantUser(
        merchantId: String,
        action: String, // LIST, INVITE_OR_UPSERT, DEACTIVATE
        targetEmail: String = "",
        targetUserId: String? = null,
        role: MerchantRole = MerchantRole.CASHIER,
        permissions: Map<String, Boolean> = emptyMap(),
        displayName: String = "",
        isActive: Boolean = true
    ): EndpointCallResult {
        val permObj = JSONObject().apply {
            permissions.forEach { (k, v) -> put(k, v) }
        }
        val payload = JSONObject().apply {
            put("p_action", action)
            put("p_merchant_id", merchantId.trim())
            if (targetEmail.isNotBlank()) put("p_target_email", targetEmail.trim().lowercase())
            if (!targetUserId.isNullOrBlank()) put("p_target_auth_uid", targetUserId.trim())
            put("p_role", role.name)
            put("p_permissions", permObj)
            if (displayName.isNotBlank()) put("p_full_name", displayName.trim())
            put("p_is_active", if (action.equals("REMOVE", true) || action.equals("DEACTIVATE", true)) false else isActive)
        }
        return callServerEndpoint("manage_merchant_user", payload)
    }

    private fun parseAuditTimestampMillis(raw: Any?): Long {
        return when (raw) {
            is Number -> raw.toLong()
            is String -> {
                val trimmed = raw.trim()
                trimmed.toLongOrNull() ?: try {
                    val normalized = trimmed
                        .replace("Z", "+0000")
                        .replace(Regex("\\.\\d+"), "")
                        .replace(Regex("([+-]\\d{2}):(\\d{2})$"), "$1$2")
                    val formats = listOf(
                        "yyyy-MM-dd'T'HH:mm:ssZ",
                        "yyyy-MM-dd'T'HH:mm:ss"
                    )
                    var parsed = 0L
                    for (pattern in formats) {
                        try {
                            val sdf = java.text.SimpleDateFormat(pattern, java.util.Locale.US).apply {
                                timeZone = java.util.TimeZone.getTimeZone("UTC")
                            }
                            val date = sdf.parse(normalized)
                            if (date != null) {
                                parsed = date.time
                                break
                            }
                        } catch (_: Exception) {
                        }
                    }
                    parsed
                } catch (_: Exception) {
                    0L
                }
            }
            else -> 0L
        }
    }

    suspend fun fetchMerchantStaffList(merchantId: String): Result<List<MerchantStaffMember>> {
        val res = manageMerchantUser(merchantId = merchantId, action = "LIST")
        if (!res.success) {
            return Result.failure(IllegalStateException(res.errorMessage.ifBlank { "Failed to load staff" }))
        }
        return try {
            val arr = JSONArray(res.body.ifBlank { "[]" })
            val staff = mutableListOf<MerchantStaffMember>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val permObj = obj.optJSONObject("permissions") ?: JSONObject()
                val permMap = mutableMapOf<String, Boolean>()
                val keys = permObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    permMap[k] = permObj.optBoolean(k, false)
                }
                staff.add(
                    MerchantStaffMember(
                        id = obj.optString("id", ""),
                        merchantId = obj.optString("merchant_id", merchantId),
                        authUid = obj.optString("auth_user_id", "").ifBlank { obj.optString("auth_uid", "") },
                        email = obj.optString("email", ""),
                        displayName = obj.optString("full_name", "").ifBlank { obj.optString("display_name", "") },
                        role = MerchantRole.fromRaw(obj.optString("role", "STAFF")),
                        permissions = permMap,
                        isActive = obj.optBoolean("is_active", true),
                        createdAt = obj.optLong("created_at", 0L)
                    )
                )
            }
            Result.success(staff)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun managePlatformAdmin(
        action: String, // LIST, UPSERT, DEACTIVATE
        targetAuthUid: String? = null,
        targetEmail: String? = null,
        role: PlatformAdminRole = PlatformAdminRole.ADMIN
    ): EndpointCallResult {
        val payload = JSONObject().apply {
            put("p_action", action)
            if (!targetAuthUid.isNullOrBlank()) put("p_target_auth_uid", targetAuthUid)
            if (!targetEmail.isNullOrBlank()) put("p_target_email", targetEmail)
            put("p_role", role.name)
        }
        return callServerEndpoint("manage_platform_admin", payload)
    }

    // ==================== LICENSE & UTR VIA SERVER ENDPOINT (ZERO DIRECT POSTGREST) ====================
    suspend fun submitUtrViaEndpoint(record: LicenseOrPaymentRecord): EndpointCallResult {
        val payload = JSONObject().apply {
            put("p_action", "SUBMIT_UTR")
            put("p_merchant_id", record.merchantId.trim())
            put("p_plan_id", record.planId)
            put("p_plan_name", record.planName)
            put("p_amount", record.amount)
            put("p_duration_days", record.durationDays)
            put("p_utr_number", record.utrNumber.trim())
        }
        return callServerEndpoint("manage_license_payment", payload)
    }

    suspend fun generateLicenseKeyViaEndpoint(
        planId: String,
        planName: String,
        durationDays: Int,
        amount: Double = 0.0,
        targetMerchantId: String? = null,
        licenseKey: String? = null
    ): Result<String> {
        val payload = JSONObject().apply {
            put("p_action", "GENERATE_KEY")
            put("p_plan_id", planId)
            put("p_plan_name", planName)
            put("p_duration_days", durationDays)
            put("p_amount", amount)
            if (!targetMerchantId.isNullOrBlank()) put("p_merchant_id", targetMerchantId.trim())
            if (!licenseKey.isNullOrBlank()) put("p_license_key", licenseKey.trim().uppercase())
        }
        val res = callServerEndpoint("manage_license_payment", payload)
        if (!res.success) {
            return Result.failure(IllegalStateException(res.errorMessage.ifBlank { "License key generation denied" }))
        }
        return try {
            val obj = JSONObject(res.body)
            val key = obj.optString("license_key", "")
            if (key.isBlank()) Result.failure(IllegalStateException("Missing license key in response"))
            else Result.success(key)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun redeemLicenseKeyViaEndpoint(merchantId: String, licenseKey: String): EndpointCallResult {
        val payload = JSONObject().apply {
            put("p_action", "REDEEM_KEY")
            put("p_merchant_id", merchantId.trim())
            put("p_license_key", licenseKey.trim().uppercase())
        }
        return callServerEndpoint("manage_license_payment", payload)
    }

    suspend fun pullUtrPaymentsList(): List<UtrPaymentReviewItem> = withContext(Dispatchers.IO) {
        if (!isConfigured() || accessTokenProvider().isBlank()) return@withContext emptyList()
        val payload = JSONObject().apply { put("p_action", "LIST_UTR") }
        val rpcUrl = "${restBaseUrl()}/rpc/manage_license_payment"
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(rpcUrl, jwt)
                ?.addHeader("Content-Type", "application/json")
                ?.post(payload.toString().toRequestBody(jsonMediaType))
                ?.build()
        }
        if (res.success && res.body.isNotBlank()) {
            val parsed = parseUtrPaymentsResponse(res.body)
            withContext(callbackDispatcher) { onUtrPaymentsPulled(parsed) }
            return@withContext parsed
        }
        // Fallback when LIST_UTR action is not yet migrated: read UTR_PAYMENT rows directly
        val fallbackRes = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(
                "${restBaseUrl()}/license_payments_and_keys?record_type=eq.UTR_PAYMENT&select=*&order=created_at.desc",
                jwt
            )
                ?.get()
                ?.build()
        }
        if (fallbackRes.success && fallbackRes.body.isNotBlank()) {
            val parsed = parseUtrPaymentsResponse(fallbackRes.body)
            withContext(callbackDispatcher) { onUtrPaymentsPulled(parsed) }
            return@withContext parsed
        }
        emptyList()
    }

    private suspend fun pullUtrPaymentsInternal(): Boolean {
        val payload = JSONObject().apply { put("p_action", "LIST_UTR") }
        val rpcUrl = "${restBaseUrl()}/rpc/manage_license_payment"
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(rpcUrl, jwt)
                ?.addHeader("Content-Type", "application/json")
                ?.post(payload.toString().toRequestBody(jsonMediaType))
                ?.build()
        }
        if (res.success && res.body.isNotBlank()) {
            val parsed = parseUtrPaymentsResponse(res.body)
            withContext(callbackDispatcher) { onUtrPaymentsPulled(parsed) }
            return true
        }
        val fallbackRes = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(
                "${restBaseUrl()}/license_payments_and_keys?record_type=eq.UTR_PAYMENT&select=*&order=created_at.desc",
                jwt
            )
                ?.get()
                ?.build()
        }
        if (fallbackRes.success && fallbackRes.body.isNotBlank()) {
            val parsed = parseUtrPaymentsResponse(fallbackRes.body)
            withContext(callbackDispatcher) { onUtrPaymentsPulled(parsed) }
            return true
        }
        return false
    }

    private fun parseUtrPaymentsResponse(rawBody: String): List<UtrPaymentReviewItem> {
        return try {
            val trimmed = rawBody.trim()
            val arr = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    obj.optJSONArray("items")
                        ?: obj.optJSONArray("data")
                        ?: obj.optJSONArray("payments")
                        ?: JSONArray()
                }
                else -> JSONArray()
            }
            val list = mutableListOf<UtrPaymentReviewItem>()
            for (i in 0 until arr.length()) {
                val row = arr.optJSONObject(i) ?: continue
                val id = row.optString("id", "").trim()
                if (id.isBlank()) continue
                list.add(
                    UtrPaymentReviewItem(
                        id = id,
                        merchantId = row.optString("merchant_id", "").trim(),
                        storeName = row.optString("store_name", "").trim(),
                        ownerName = row.optString("owner_name", "").trim(),
                        mobileNumber = row.optString("mobile_number", "").trim(),
                        planId = row.optString("plan_id", "").trim(),
                        planName = row.optString("plan_name", "").ifBlank { "Pro Plan" },
                        amount = row.optDouble("amount", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0,
                        durationDays = row.optInt("duration_days", 30).coerceAtLeast(1),
                        utrNumber = row.optString("utr_number", "").trim(),
                        status = row.optString("status", "SUBMITTED").trim().uppercase(),
                        createdAt = parseAuditTimestampMillis(row.opt("created_at"))
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun reviewUtrPaymentViaEndpoint(
        recordId: String,
        merchantId: String,
        approve: Boolean,
        reason: String = ""
    ): EndpointCallResult = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("p_action", if (approve) "APPROVE_UTR" else "REJECT_UTR")
            put("p_license_key", recordId.trim())
            put("p_merchant_id", merchantId.trim())
            put("p_utr_number", reason.trim())
        }
        val rpcUrl = "${restBaseUrl()}/rpc/manage_license_payment"
        return@withContext executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(rpcUrl, jwt)
                ?.addHeader("Content-Type", "application/json")
                ?.post(payload.toString().toRequestBody(jsonMediaType))
                ?.build()
        }
    }

    // ==================== PRODUCTS, TRANSACTIONS, CUSTOMERS, SUPPLIERS, STOCK MOVEMENTS ====================
    fun pushProductToCloud(merchantId: String, product: ProductItem) {
        if (product.id <= 0L) return
        val cleanId = merchantId.trim()
        if (cleanId.isBlank()) return
        val scopeAtCall = product.merchantScopeKey.takeIf { it != DEFAULT_SCOPE_KEY && it.contains("::") }
            ?: repository.currentScopeKey()
        scope.launch(Dispatchers.IO) {
            val ok = if (isConfigured() && accessTokenProvider().isNotBlank()) {
                upsertProducts(cleanId, listOf(product))
            } else false
            if (!ok) {
                enqueueItem("UPSERT", "products", product.id, cleanId, productToJson(cleanId, product), scopeAtCall)
            }
        }
    }

    fun deleteProductFromCloud(
        merchantId: String,
        product: ProductItem,
        cleanupCustomCatalogRow: Boolean = false
    ) {
        if (product.id <= 0L) return
        val cleanId = merchantId.trim()
        if (cleanId.isBlank()) return
        val scopeAtCall = product.merchantScopeKey.takeIf { it != DEFAULT_SCOPE_KEY && it.contains("::") }
            ?: repository.currentScopeKey()
        val cleanCatalogId = product.catalogItemId?.trim().orEmpty()
        scope.launch(Dispatchers.IO) {
            deleteProductFromCloudImmediate(
                merchantId = cleanId,
                productId = product.id,
                catalogItemId = cleanCatalogId,
                scopeKeyOverride = scopeAtCall
            )
        }
        if (cleanupCustomCatalogRow && cleanCatalogId.isNotBlank()) {
            deleteCustomCatalogItemFromCloud(cleanId, cleanCatalogId)
        }
    }

    fun deleteProductFromCloud(merchantId: String, productId: Long) {
        if (productId <= 0L) return
        val cleanId = merchantId.trim()
        if (cleanId.isBlank()) return
        val scopeAtCall = repository.currentScopeKey()
        scope.launch(Dispatchers.IO) {
            deleteProductFromCloudImmediate(
                merchantId = cleanId,
                productId = productId,
                catalogItemId = "",
                scopeKeyOverride = scopeAtCall
            )
        }
    }

    suspend fun deleteProductFromCloudImmediate(
        merchantId: String,
        productId: Long,
        catalogItemId: String = "",
        scopeKeyOverride: String = repository.currentScopeKey()
    ): Boolean = withContext(Dispatchers.IO) {
        if (productId <= 0L) return@withContext false
        val cleanId = merchantId.trim()
        if (cleanId.isBlank()) return@withContext false
        val targetScope = scopeKeyOverride.trim()
            .takeIf { it != DEFAULT_SCOPE_KEY && it.contains("::") }
            ?: repository.currentScopeKey()
        val cloudRowId = "${cleanId}_$productId"

        // Clear any stale pending UPSERT for this deleted product before attempting/enqueueing DELETE
        if (targetScope != DEFAULT_SCOPE_KEY && targetScope.contains("::")) {
            repository.removeOfflineItemsForRecord(targetScope, "products", productId)
        }

        val res = if (isConfigured() && accessTokenProvider().isNotBlank()) {
            val url = "${restBaseUrl()}/products?merchant_id=eq.${encodeParam(cleanId)}&local_id=eq.$productId"
            executeWithAuthRetry { jwt ->
                buildAuthorizedRequest(url, jwt)?.delete()?.build()
            }
        } else {
            EndpointCallResult(false, 0, errorMessage = "Offline")
        }

        if (!res.success && res.httpCode != 403 && res.httpCode != 401) {
            enqueueItem(
                operationType = "DELETE",
                tableName = "products",
                localId = productId,
                merchantId = cleanId,
                payload = JSONObject().apply {
                    put("id", cloudRowId)
                    put("merchant_id", cleanId)
                    put("local_id", productId)
                    if (catalogItemId.isNotBlank()) {
                        put("catalog_item_id", catalogItemId)
                    }
                },
                scopeKeyOverride = targetScope
            )
        }
        if (repository.currentScopeKey() == targetScope) {
            refreshScopeSyncStatus(targetScope)
        }
        res.success
    }

    fun pushTransactionToCloud(merchantId: String, record: TransactionRecord) {
        if (record.id <= 0L) return
        val cleanId = merchantId.trim()
        if (cleanId.isBlank()) return
        val scopeAtCall = record.merchantScopeKey.takeIf { it != DEFAULT_SCOPE_KEY && it.contains("::") }
            ?: repository.currentScopeKey()
        scope.launch(Dispatchers.IO) {
            pushTransactionImmediate(cleanId, record, scopeAtCall)
        }
    }

    suspend fun pushTransactionImmediate(
        merchantId: String,
        record: TransactionRecord,
        scopeKeyOverride: String = record.merchantScopeKey
    ): Boolean = withContext(Dispatchers.IO) {
        if (record.id <= 0L) return@withContext false
        val cleanId = merchantId.trim()
        if (cleanId.isBlank()) return@withContext false
        val targetScope = scopeKeyOverride.trim()
            .takeIf { it != DEFAULT_SCOPE_KEY && it.contains("::") }
            ?: repository.currentScopeKey()
        val resolvedCloudId = record.cloudId.ifBlank { "${cleanId}_${record.id}" }
        val ok = if (isConfigured() && accessTokenProvider().isNotBlank()) {
            upsertTransactions(cleanId, listOf(record.copy(cloudId = resolvedCloudId)))
        } else false
        if (ok) {
            repository.markTransactionSynced(record.id, resolvedCloudId, targetScope)
            repository.removeOfflineItemsForRecord(targetScope, "transactions", record.id)
        } else {
            enqueueItem(
                operationType = "UPSERT",
                tableName = "transactions",
                localId = record.id,
                merchantId = cleanId,
                payload = transactionToJson(cleanId, record.copy(cloudId = resolvedCloudId)),
                scopeKeyOverride = targetScope
            )
        }
        if (repository.currentScopeKey() == targetScope) {
            refreshScopeSyncStatus(targetScope)
        }
        ok
    }

    fun deleteTransactionFromCloud(
        merchantId: String,
        transactionId: Long,
        cloudId: String = ""
    ) {
        if (transactionId <= 0L) return
        val cleanId = merchantId.trim()
        if (cleanId.isBlank()) return
        val scopeAtCall = repository.currentScopeKey()
        scope.launch(Dispatchers.IO) {
            val res = if (isConfigured() && accessTokenProvider().isNotBlank()) {
                val url = if (cloudId.isNotBlank()) {
                    "${restBaseUrl()}/transactions?merchant_id=eq.${encodeParam(cleanId)}&id=eq.${encodeParam(cloudId)}"
                } else {
                    "${restBaseUrl()}/transactions?merchant_id=eq.${encodeParam(cleanId)}&local_id=eq.$transactionId"
                }
                executeWithAuthRetry { jwt ->
                    buildAuthorizedRequest(url, jwt)?.delete()?.build()
                }
            } else {
                EndpointCallResult(false, 0, errorMessage = "Offline")
            }
            if (!res.success && res.httpCode != 401 && res.httpCode != 403) {
                enqueueItem(
                    "DELETE",
                    "transactions",
                    transactionId,
                    cleanId,
                    JSONObject().apply {
                        put("merchant_id", cleanId)
                        put("local_id", transactionId)
                        if (cloudId.isNotBlank()) put("id", cloudId)
                    },
                    scopeAtCall
                )
            }
            if (repository.currentScopeKey() == scopeAtCall) {
                refreshScopeSyncStatus(scopeAtCall)
            }
        }
    }

    fun pushCustomerToCloud(merchantId: String, customer: CustomerEntity) {
        if (customer.id <= 0L) return
        val cleanId = merchantId.trim()
        if (cleanId.isBlank()) return
        val scopeAtCall = customer.merchantScopeKey.takeIf { it != DEFAULT_SCOPE_KEY && it.contains("::") }
            ?: repository.currentScopeKey()
        scope.launch(Dispatchers.IO) {
            val payload = customerToJson(cleanId, customer)
            val ok = if (isConfigured() && accessTokenProvider().isNotBlank()) {
                postUpsert("${restBaseUrl()}/customers?on_conflict=id", JSONArray().apply { put(payload) })
            } else false
            if (!ok) {
                enqueueItem("UPSERT", "customers", customer.id, cleanId, payload, scopeAtCall)
            }
        }
    }

    fun deleteCustomerFromCloud(merchantId: String, customerId: Long) {
        if (customerId <= 0L) return
        val cleanId = merchantId.trim()
        if (cleanId.isBlank()) return
        val scopeAtCall = repository.currentScopeKey()
        scope.launch(Dispatchers.IO) {
            val res = if (isConfigured() && accessTokenProvider().isNotBlank()) {
                executeWithAuthRetry { jwt ->
                    buildAuthorizedRequest("${restBaseUrl()}/customers?merchant_id=eq.${encodeParam(cleanId)}&local_id=eq.$customerId", jwt)
                        ?.delete()
                        ?.build()
                }
            } else {
                EndpointCallResult(false, 0, errorMessage = "Offline")
            }
            if (!res.success && res.httpCode != 401 && res.httpCode != 403) {
                enqueueItem(
                    "DELETE",
                    "customers",
                    customerId,
                    cleanId,
                    JSONObject().apply {
                        put("merchant_id", cleanId)
                        put("local_id", customerId)
                    },
                    scopeAtCall
                )
            }
        }
    }

    fun pushSupplierToCloud(merchantId: String, supplier: SupplierEntity) {
        if (supplier.id <= 0L) return
        val cleanId = merchantId.trim()
        if (cleanId.isBlank()) return
        val scopeAtCall = supplier.merchantScopeKey.takeIf { it != DEFAULT_SCOPE_KEY && it.contains("::") }
            ?: repository.currentScopeKey()
        scope.launch(Dispatchers.IO) {
            val payload = supplierToJson(cleanId, supplier)
            val ok = if (isConfigured() && accessTokenProvider().isNotBlank()) {
                postUpsert("${restBaseUrl()}/suppliers?on_conflict=id", JSONArray().apply { put(payload) })
            } else false
            if (!ok) {
                enqueueItem("UPSERT", "suppliers", supplier.id, cleanId, payload, scopeAtCall)
            }
        }
    }

    fun deleteSupplierFromCloud(merchantId: String, supplierId: Long) {
        if (supplierId <= 0L) return
        val cleanId = merchantId.trim()
        if (cleanId.isBlank()) return
        val scopeAtCall = repository.currentScopeKey()
        scope.launch(Dispatchers.IO) {
            val res = if (isConfigured() && accessTokenProvider().isNotBlank()) {
                executeWithAuthRetry { jwt ->
                    buildAuthorizedRequest("${restBaseUrl()}/suppliers?merchant_id=eq.${encodeParam(cleanId)}&local_id=eq.$supplierId", jwt)
                        ?.delete()
                        ?.build()
                }
            } else {
                EndpointCallResult(false, 0, errorMessage = "Offline")
            }
            if (!res.success && res.httpCode != 401 && res.httpCode != 403) {
                enqueueItem(
                    "DELETE",
                    "suppliers",
                    supplierId,
                    cleanId,
                    JSONObject().apply {
                        put("merchant_id", cleanId)
                        put("local_id", supplierId)
                    },
                    scopeAtCall
                )
            }
        }
    }

    fun pushStockMovementToCloud(merchantId: String, movement: StockMovementEntity) {
        if (movement.id <= 0L) return
        val cleanId = merchantId.trim()
        if (cleanId.isBlank()) return
        val scopeAtCall = movement.merchantScopeKey.takeIf { it != DEFAULT_SCOPE_KEY && it.contains("::") }
            ?: repository.currentScopeKey()
        scope.launch(Dispatchers.IO) {
            val payload = stockMovementToJson(cleanId, movement)
            val ok = if (isConfigured() && accessTokenProvider().isNotBlank()) {
                postUpsert("${restBaseUrl()}/stock_movements?on_conflict=id", JSONArray().apply { put(payload) })
            } else false
            if (!ok) {
                enqueueItem("UPSERT", "stock_movements", movement.id, cleanId, payload, scopeAtCall)
            }
        }
    }

    // Subscription Plans & Referrals (Admin + AAL2 enforced server-side)
    fun pushSubscriptionPlan(plan: SubscriptionPlan) {
        if (!isConfigured() || accessTokenProvider().isBlank()) return
        scope.launch(Dispatchers.IO) { upsertSubscriptionPlans(listOf(plan)) }
    }

    fun deleteSubscriptionPlan(planId: String) {
        if (!isConfigured() || accessTokenProvider().isBlank() || planId.isBlank()) return
        scope.launch(Dispatchers.IO) {
            executeWithAuthRetry { jwt ->
                buildAuthorizedRequest("${restBaseUrl()}/subscription_plans?id=eq.${encodeParam(planId)}", jwt)?.delete()?.build()
            }
        }
    }

    private suspend fun upsertSubscriptionPlans(plans: List<SubscriptionPlan>): Boolean {
        if (plans.isEmpty()) return true
        val arr = JSONArray()
        val now = System.currentTimeMillis()
        for (p in plans) {
            val featArr = JSONArray().apply { p.features.forEach { put(it) } }
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("price", p.price)
                    put("duration_days", p.durationDays)
                    put("badge", p.badge)
                    put("description", p.description)
                    put("features", featArr)
                    put("is_active", true)
                    put("updated_at", now)
                }
            )
        }
        return postUpsert("${restBaseUrl()}/subscription_plans?on_conflict=id", arr)
    }

    fun pushReferralScheme(scheme: ReferralScheme) {
        if (!isConfigured() || accessTokenProvider().isBlank()) return
        scope.launch(Dispatchers.IO) { upsertReferralSchemes(listOf(scheme)) }
    }

    fun deleteReferralScheme(schemeId: String) {
        if (!isConfigured() || accessTokenProvider().isBlank() || schemeId.isBlank()) return
        scope.launch(Dispatchers.IO) {
            executeWithAuthRetry { jwt ->
                buildAuthorizedRequest("${restBaseUrl()}/referral_schemes?id=eq.${encodeParam(schemeId)}", jwt)?.delete()?.build()
            }
        }
    }

    private suspend fun upsertReferralSchemes(schemes: List<ReferralScheme>): Boolean {
        if (schemes.isEmpty()) return true
        val arr = JSONArray()
        val now = System.currentTimeMillis()
        for (s in schemes) {
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("target_referrals", s.targetReferrals)
                    put("reward_days", s.rewardDays)
                    put("reward_description", s.rewardDescription)
                    put("is_active", s.isActive)
                    put("updated_at", now)
                }
            )
        }
        return postUpsert("${restBaseUrl()}/referral_schemes?on_conflict=id", arr)
    }

    // ==================== OFFLINE QUEUE WITH RE-AUTH & RBAC CHECK (ITEM 36) ====================
    private suspend fun enqueueItem(
        operationType: String,
        tableName: String,
        localId: Long,
        merchantId: String,
        payload: JSONObject,
        scopeKeyOverride: String = repository.currentScopeKey()
    ) {
        val cleanMerchant = merchantId.trim()
        val scopeKey = scopeKeyOverride.trim()
            .takeIf { it.isNotBlank() && it != DEFAULT_SCOPE_KEY && it.contains("::") }
            ?: repository.currentScopeKey()
        if (scopeKey == DEFAULT_SCOPE_KEY || !scopeKey.contains("::")) return
        if (scopeKey.substringAfter("::", "") != cleanMerchant) return
        val uid = authUidProvider().trim().ifBlank { scopeKey.substringBefore("::", "").trim() }
        if (uid.isBlank()) return
        repository.enqueueOfflineSync(
            OfflineSyncQueueItem(
                authUid = uid,
                merchantId = cleanMerchant,
                scopeKey = scopeKey,
                operationType = operationType,
                tableName = tableName,
                localRecordId = localId,
                payloadJson = payload.toString()
            )
        )
        if (repository.currentScopeKey() == scopeKey) {
            refreshScopeSyncStatus(scopeKey)
        }
    }

    private fun queueTablePriority(tableName: String): Int = when (tableName) {
        "merchant_tax_configs" -> 0
        "bulk_import_catalog" -> 1
        "merchant_custom_catalog_items" -> 2
        "products" -> 3
        "product_tax_meta" -> 4
        "customers" -> 5
        "suppliers" -> 6
        "stock_movements" -> 7
        "transactions" -> 8
        "transaction_tax_records" -> 9
        else -> 10
    }

    private fun conflictColumnForTable(tableName: String): String = when (tableName) {
        "merchant_tax_configs" -> "merchant_id"
        else -> "id"
    }

    suspend fun retryAllBlockedAndPending(merchantId: String): Int = withContext(Dispatchers.IO) {
        val scopeKey = repository.currentScopeKey()
        if (scopeKey == DEFAULT_SCOPE_KEY || !scopeKey.contains("::")) return@withContext 0
        repository.resetOfflineRetries(scopeKey)
        val flushed = flushOfflineQueue(authUidProvider(), activeMembershipsProvider(), targetScopeKey = scopeKey)
        if (merchantId.isNotBlank()) {
            pullFromSupabase(merchantId)
        }
        flushed
    }

    suspend fun flushOfflineQueue(
        currentAuthUid: String,
        activeMemberships: List<MerchantMembership>,
        targetScopeKey: String = repository.currentScopeKey()
    ): Int = withContext(Dispatchers.IO) {
        val scope = targetScopeKey.trim()
        if (!isConfigured() || accessTokenProvider().isBlank() || currentAuthUid.isBlank()) return@withContext 0
        if (scope == DEFAULT_SCOPE_KEY || !scope.contains("::")) return@withContext 0
        val expectedMerchantId = scope.substringAfter("::", "").trim()
        val now = System.currentTimeMillis()
        val pending = repository.getDueOfflineQueue(scope, now)
            .sortedWith(compareBy<OfflineSyncQueueItem>({ queueTablePriority(it.tableName) }, { it.createdAt }))
        var flushedCount = 0
        for (item in pending) {
            // Strict tenant isolation: never flush items from another scope or merchant
            if (item.scopeKey != scope || (expectedMerchantId.isNotBlank() && item.merchantId != expectedMerchantId)) {
                continue
            }
            // Re-validate auth user & merchant membership + RBAC permission before replaying
            if (item.authUid != currentAuthUid) {
                repository.markOfflineItemBlocked(item.id, "Auth user changed", item.scopeKey)
                continue
            }
            val membership = activeMemberships.firstOrNull { it.merchantId == item.merchantId && it.isActive }
            if (membership == null) {
                repository.markOfflineItemBlocked(item.id, "Membership revoked or missing", item.scopeKey)
                continue
            }
            val requiredPerm = RbacPolicy.requiredPermissionForSync(item.tableName, item.operationType)
            if (requiredPerm != null && !RbacPolicy.hasPermission(membership.role.name, membership.permissions, requiredPerm)) {
                repository.markOfflineItemBlocked(item.id, "Permission denied ($requiredPerm)", item.scopeKey)
                continue
            }

            val payloadObj = try { JSONObject(item.payloadJson) } catch (_: Exception) {
                repository.markOfflineItemBlocked(item.id, "Corrupt queued payload", item.scopeKey)
                continue
            }
            val conflictCol = conflictColumnForTable(item.tableName)
            val url = "${restBaseUrl()}/${item.tableName}?on_conflict=$conflictCol"
            val res = if (item.tableName == "bulk_import_catalog") {
                val rpcPayload = JSONObject().apply {
                    put("p_merchant_id", item.merchantId)
                    put("p_idempotency_key", payloadObj.optString("idempotency_key", "bulk_${item.id}"))
                    put("p_file_name", payloadObj.optString("file_name", "bulk_import.xlsx"))
                    put("p_source_type", payloadObj.optString("source_type", "XLSX"))
                    put("p_total_rows", payloadObj.optInt("total_rows", 0))
                    put("p_valid_rows", payloadObj.optInt("valid_rows", 0))
                    put("p_skipped_count", payloadObj.optInt("skipped_count", 0))
                    put("p_failed_count", payloadObj.optInt("failed_count", 0))
                    put("p_new_categories_count", payloadObj.optInt("new_categories_count", 0))
                    put("p_items", payloadObj.optJSONArray("items") ?: JSONArray())
                }
                executeWithAuthRetry { jwt ->
                    buildAuthorizedRequest("${restBaseUrl()}/rpc/bulk_import_catalog_items", jwt)
                        ?.addHeader("Content-Type", "application/json")
                        ?.post(rpcPayload.toString().toRequestBody(jsonMediaType))
                        ?.build()
                }
            } else if (item.operationType.equals("DELETE", ignoreCase = true)) {
                val deleteUrl = when (item.tableName) {
                    "merchant_custom_catalog_items" -> {
                        val itemId = payloadObj.optString("item_id", "").trim()
                        if (itemId.isNotBlank()) {
                            "${restBaseUrl()}/${item.tableName}?merchant_id=eq.${encodeParam(item.merchantId)}&item_id=eq.${encodeParam(itemId)}"
                        } else {
                            "${restBaseUrl()}/${item.tableName}?merchant_id=eq.${encodeParam(item.merchantId)}&id=eq.${encodeParam(payloadObj.optString("id", ""))}"
                        }
                    }
                    "product_tax_meta" -> {
                        val itemKey = payloadObj.optString("item_key", "").trim()
                        "${restBaseUrl()}/${item.tableName}?merchant_id=eq.${encodeParam(item.merchantId)}&item_key=eq.${encodeParam(itemKey)}"
                    }
                    else -> {
                        "${restBaseUrl()}/${item.tableName}?merchant_id=eq.${encodeParam(item.merchantId)}&local_id=eq.${item.localRecordId}"
                    }
                }
                executeWithAuthRetry { jwt ->
                    buildAuthorizedRequest(deleteUrl, jwt)?.delete()?.build()
                }
            } else {
                executeWithAuthRetry { jwt ->
                    buildAuthorizedRequest(url, jwt)
                        ?.addHeader("Content-Type", "application/json")
                        ?.addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
                        ?.post(JSONArray().apply { put(payloadObj) }.toString().toRequestBody(jsonMediaType))
                        ?.build()
                }
            }

            if (res.success) {
                if (item.tableName == "transactions" && item.localRecordId > 0L && !item.operationType.equals("DELETE", ignoreCase = true)) {
                    repository.markTransactionSynced(
                        localId = item.localRecordId,
                        cloudId = payloadObj.optString("id", ""),
                        scopeKey = item.scopeKey
                    )
                } else if (item.tableName == "bulk_import_catalog") {
                    val idemKey = payloadObj.optString("idempotency_key", "").trim()
                    if (idemKey.isNotBlank()) {
                        repository.updateBulkImportHistorySyncStatus(
                            scopeKey = item.scopeKey,
                            idempotencyKey = idemKey,
                            syncStatus = "SYNCED",
                            errorSummary = ""
                        )
                    }
                }
                repository.removeOfflineItem(item.id, item.scopeKey)
                flushedCount++
            } else if (res.httpCode == 401) {
                break
            } else if (res.httpCode == 403 || res.httpCode == 400 || res.httpCode == 422) {
                val errMsg = res.errorMessage.ifBlank { "HTTP ${res.httpCode}" }
                if (item.tableName == "bulk_import_catalog") {
                    val idemKey = payloadObj.optString("idempotency_key", "").trim()
                    if (idemKey.isNotBlank()) {
                        repository.updateBulkImportHistorySyncStatus(
                            scopeKey = item.scopeKey,
                            idempotencyKey = idemKey,
                            syncStatus = "FAILED",
                            errorSummary = errMsg
                        )
                    }
                }
                repository.markOfflineItemBlocked(item.id, errMsg, item.scopeKey)
            } else {
                val nextRetry = item.retryCount + 1
                val errText = res.errorMessage.ifBlank {
                    if (res.httpCode > 0) "HTTP ${res.httpCode}" else "Network unreachable"
                }
                if (item.tableName == "bulk_import_catalog") {
                    val idemKey = payloadObj.optString("idempotency_key", "").trim()
                    if (idemKey.isNotBlank()) {
                        repository.updateBulkImportHistorySyncStatus(
                            scopeKey = item.scopeKey,
                            idempotencyKey = idemKey,
                            syncStatus = if (nextRetry >= 10) "FAILED" else "PENDING_SYNC",
                            errorSummary = errText
                        )
                    }
                }
                if (nextRetry >= 10) {
                    repository.markOfflineItemBlocked(item.id, "Max retries exceeded ($errText)", item.scopeKey)
                } else {
                    val delayMs = minOf(300_000L, 2_000L * (1L shl item.retryCount.coerceAtMost(8)))
                    repository.scheduleOfflineRetry(
                        id = item.id,
                        scopeKey = item.scopeKey,
                        retryCount = nextRetry,
                        nextRetryAt = System.currentTimeMillis() + delayMs,
                        error = errText
                    )
                }
            }
        }
        refreshScopeSyncStatus(scope)
        flushedCount
    }

    fun syncAllLocalToCloud(
        merchantId: String,
        profile: MerchantProfile? = null,
        onComplete: (Boolean, String) -> Unit
    ) {
        scope.launch(Dispatchers.IO) {
            val scopeKey = repository.currentScopeKey()
            _syncState.value = SyncState.SYNCING
            if (!isConfigured() || accessTokenProvider().isBlank()) {
                refreshScopeSyncStatus(scopeKey)
                withContext(callbackDispatcher) {
                    _syncState.value = SyncState.OFFLINE("Offline mode - local Room storage active")
                    onComplete(false, "Offline mode")
                }
                return@launch
            }

            try {
                val cleanId = merchantId.trim()
                if (cleanId.isBlank()) {
                    withContext(callbackDispatcher) { onComplete(false, "Select a business workspace first") }
                    return@launch
                }
                if (scopeKey.contains("::") && scopeKey != DEFAULT_SCOPE_KEY && scopeKey.substringAfter("::", "") != cleanId) {
                    withContext(callbackDispatcher) { onComplete(false, "Workspace scope mismatch") }
                    return@launch
                }

                repository.resetOfflineRetries(scopeKey)
                flushOfflineQueue(authUidProvider(), activeMembershipsProvider(), targetScopeKey = scopeKey)

                val localProducts = repository.getProductList()
                val localTxs = repository.getTransactionList()
                val localCustomers = repository.getCustomerList()
                val localSuppliers = repository.getSupplierList()
                val localMovements = repository.getStockMovementList()

                if (profile != null) {
                    pushMerchantProfileSafeToCloud(cleanId, profile)
                }
                val productsOk = upsertProducts(cleanId, localProducts)
                val txsOk = upsertTransactions(cleanId, localTxs.take(200))
                if (txsOk) {
                    localTxs.take(200).filter { !it.isSynced }.forEach { tx ->
                        repository.markTransactionSynced(tx.id, tx.cloudId.ifBlank { "${cleanId}_${tx.id}" }, scopeKey)
                        repository.removeOfflineItemsForRecord(scopeKey, "transactions", tx.id)
                    }
                }
                val custOk = if (localCustomers.isEmpty()) true else {
                    val arr = JSONArray().apply { localCustomers.forEach { put(customerToJson(cleanId, it)) } }
                    postUpsert("${restBaseUrl()}/customers?on_conflict=id", arr)
                }
                val supOk = if (localSuppliers.isEmpty()) true else {
                    val arr = JSONArray().apply { localSuppliers.forEach { put(supplierToJson(cleanId, it)) } }
                    postUpsert("${restBaseUrl()}/suppliers?on_conflict=id", arr)
                }
                val movOk = if (localMovements.isEmpty()) true else {
                    val arr = JSONArray().apply { localMovements.take(150).forEach { put(stockMovementToJson(cleanId, it)) } }
                    postUpsert("${restBaseUrl()}/stock_movements?on_conflict=id", arr)
                }
                val customCatalogOk = upsertCustomCatalogItems(cleanId, localCustomCatalogProvider())
                val taxCfg = localStoreTaxConfigProvider()
                val taxCfgOk = if (taxCfg == null) true else {
                    val cfgRes = postUpsertDetailed(
                        "${restBaseUrl()}/merchant_tax_configs?on_conflict=merchant_id",
                        JSONArray().apply { put(storeTaxConfigToJson(cleanId, taxCfg)) }
                    )
                    // Non-owners (Manager/Staff) receive 403 on store-wide tax config; do not fail their overall sync
                    cfgRes.success || cfgRes.httpCode == 403
                }
                val productTaxOk = upsertProductTaxMetaMap(cleanId, localProductTaxMetaProvider())
                val txTaxOk = upsertTransactionTaxRecordsMap(cleanId, localTxTaxRecordsProvider())

                val statusAfter = refreshScopeSyncStatus(scopeKey)
                val ok = productsOk && txsOk && custOk && supOk && movOk &&
                    customCatalogOk && taxCfgOk && productTaxOk && txTaxOk && statusAfter.allSynced
                withContext(callbackDispatcher) {
                    if (ok) {
                        val now = System.currentTimeMillis()
                        _lastSyncedTime.value = now
                        _syncState.value = SyncState.SYNCED(
                            "Synced ${localProducts.size} items & ${localTxs.size} records",
                            now
                        )
                        onComplete(true, "Synced with Supabase Cloud!")
                    } else if (_syncState.value is SyncState.PERMISSION_DENIED) {
                        val msg = (_syncState.value as SyncState.PERMISSION_DENIED).message
                        onComplete(false, msg)
                    } else {
                        _syncState.value = SyncState.OFFLINE(
                            if (!statusAfter.allSynced) {
                                "Pending sync: ${statusAfter.distinctPendingCount} item(s)"
                            } else {
                                "Local cache saved (Supabase unreachable)"
                            }
                        )
                        onComplete(false, "Local cache saved")
                    }
                }
            } catch (e: Exception) {
                refreshScopeSyncStatus(scopeKey)
                Log.w(tag, "syncAllLocalToCloud error: ${SecurityUtils.redactForLog(e.message.orEmpty())}")
                withContext(callbackDispatcher) {
                    _syncState.value = SyncState.OFFLINE("Offline mode - data saved locally")
                    onComplete(false, "Offline mode")
                }
            }
        }
    }

    private fun productToJson(cleanMerchantId: String, p: ProductItem): JSONObject =
        JSONObject().apply {
            put("id", "${cleanMerchantId}_${p.id}")
            put("merchant_id", cleanMerchantId)
            put("local_id", p.id)
            put("name_gu", p.nameGu)
            put("name_en", p.nameEn)
            put("category", p.category)
            put("sell_price", p.sellPrice.coerceAtLeast(0.0))
            put("cost_price", p.costPrice.coerceAtLeast(0.0))
            put("stock", p.stock.coerceAtLeast(0.0))
            put("unit", p.unit)
            put("min_stock_alert", p.minStockAlert.coerceAtLeast(0.0))
            put("catalog_item_id", p.catalogItemId?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            put("item_code", p.itemCode)
            put("barcode", p.barcode)
            put("secondary_unit", p.secondaryUnit)
            put("opening_stock", p.openingStock.coerceAtLeast(0.0))
            put("gst_percent", p.gstPercent.coerceIn(0.0, 100.0))
            put("hsn_code", p.hsnCode)
            put("description", p.description)
            put("updated_at", System.currentTimeMillis())
        }

    private fun transactionToJson(cleanMerchantId: String, t: TransactionRecord): JSONObject =
        JSONObject().apply {
            put("id", t.cloudId.ifBlank { "${cleanMerchantId}_${t.id}" })
            put("merchant_id", cleanMerchantId)
            put("local_id", t.id)
            put("customer_name", t.customerName)
            put("upi_ref", t.upiRef)
            put("amount", t.amount.coerceAtLeast(0.0))
            put("type", if (t.type == "BUY") "BUY" else "SELL")
            put("payment_mode", t.paymentMode)
            put("timestamp", t.timestamp)
            put("items_summary", t.itemsSummary)
            put("entry_title", t.entryTitle)
            put("discount_amount", t.discountAmount.coerceAtLeast(0.0))
            put("party_id", t.partyId ?: JSONObject.NULL)
            put("party_type", t.partyType)
            put("party_phone", t.partyPhone)
            put("source_draft_uuid", t.sourceDraftUuid ?: JSONObject.NULL)
            put("updated_at", System.currentTimeMillis())
        }

    private fun customerToJson(cleanMerchantId: String, c: CustomerEntity): JSONObject =
        JSONObject().apply {
            put("id", "${cleanMerchantId}_C_${c.id}")
            put("merchant_id", cleanMerchantId)
            put("local_id", c.id)
            put("name", c.name)
            put("phone", c.phone)
            put("email", c.email)
            put("address", c.address)
            put("gst_number", c.gstNumber)
            put("udhar_balance", c.udharBalance)
            put("notes", c.notes)
            put("is_active", c.isActive)
            put("updated_at", c.updatedAt)
        }

    private fun supplierToJson(cleanMerchantId: String, s: SupplierEntity): JSONObject =
        JSONObject().apply {
            put("id", "${cleanMerchantId}_S_${s.id}")
            put("merchant_id", cleanMerchantId)
            put("local_id", s.id)
            put("name", s.name)
            put("phone", s.phone)
            put("email", s.email)
            put("address", s.address)
            put("gst_number", s.gstNumber)
            put("balance_due", s.balanceDue)
            put("notes", s.notes)
            put("is_active", s.isActive)
            put("updated_at", s.updatedAt)
        }

    private fun stockMovementToJson(cleanMerchantId: String, m: StockMovementEntity): JSONObject =
        JSONObject().apply {
            put("id", "${cleanMerchantId}_M_${m.id}")
            put("merchant_id", cleanMerchantId)
            put("local_id", m.id)
            put("product_id", "${cleanMerchantId}_${m.productId}")
            put("local_product_id", m.productId)
            put("movement_type", m.movementType)
            put("quantity", kotlin.math.abs(m.quantity).coerceAtLeast(0.0001))
            put("unit_cost", m.unitCost)
            put("reference_id", m.referenceId)
            put("notes", m.notes)
            put("created_at", m.createdAt)
        }

    private suspend fun upsertProducts(cleanMerchantId: String, products: List<ProductItem>): Boolean {
        if (products.isEmpty()) return true
        val arr = JSONArray()
        for (p in products) {
            if (p.id <= 0L) continue
            arr.put(productToJson(cleanMerchantId, p))
        }
        if (arr.length() == 0) return true
        return postUpsert("${restBaseUrl()}/products?on_conflict=id", arr)
    }

    private suspend fun upsertTransactions(cleanMerchantId: String, transactions: List<TransactionRecord>): Boolean {
        if (transactions.isEmpty()) return true
        val arr = JSONArray()
        for (t in transactions) {
            if (t.id <= 0L) continue
            arr.put(transactionToJson(cleanMerchantId, t))
        }
        if (arr.length() == 0) return true
        return postUpsert("${restBaseUrl()}/transactions?on_conflict=id", arr)
    }

    // ==================== CUSTOM CATALOG & GST TAX CLOUD SYNC ====================

    fun pushCustomCatalogItemToCloud(
        merchantId: String,
        item: ShopCatalogItem,
        isUpdate: Boolean = false
    ) {
        val cleanId = merchantId.trim()
        if (cleanId.isBlank() || item.nameGu.isBlank()) return
        val scopeAtCall = repository.currentScopeKey()
        val opType = if (isUpdate) "UPDATE" else "INSERT"
        scope.launch(Dispatchers.IO) {
            val payload = customCatalogItemToJson(cleanId, item)
            val res = if (isConfigured() && accessTokenProvider().isNotBlank()) {
                postUpsertDetailed(
                    "${restBaseUrl()}/merchant_custom_catalog_items?on_conflict=id",
                    JSONArray().apply { put(payload) }
                )
            } else {
                EndpointCallResult(false, 0, errorMessage = "Offline")
            }
            if (!res.success && res.httpCode != 401 && res.httpCode != 403) {
                enqueueItem(
                    opType,
                    "merchant_custom_catalog_items",
                    item.id.hashCode().toLong(),
                    cleanId,
                    payload,
                    scopeAtCall
                )
            }
        }
    }

    fun deleteCustomCatalogItemFromCloud(merchantId: String, itemId: String) {
        val cleanId = merchantId.trim()
        val cleanItemId = itemId.trim()
        if (cleanId.isBlank() || cleanItemId.isBlank()) return
        val scopeAtCall = repository.currentScopeKey()
        scope.launch(Dispatchers.IO) {
            val res = if (isConfigured() && accessTokenProvider().isNotBlank()) {
                executeWithAuthRetry { jwt ->
                    buildAuthorizedRequest(
                        "${restBaseUrl()}/merchant_custom_catalog_items?merchant_id=eq.${encodeParam(cleanId)}&item_id=eq.${encodeParam(cleanItemId)}",
                        jwt
                    )?.delete()?.build()
                }
            } else {
                EndpointCallResult(false, 0, errorMessage = "Offline")
            }
            if (!res.success && res.httpCode != 401 && res.httpCode != 403) {
                enqueueItem(
                    "DELETE",
                    "merchant_custom_catalog_items",
                    cleanItemId.hashCode().toLong(),
                    cleanId,
                    JSONObject().apply {
                        put("id", "${cleanId}_${cleanItemId}")
                        put("merchant_id", cleanId)
                        put("item_id", cleanItemId)
                    },
                    scopeAtCall
                )
            }
        }
    }

    private suspend fun upsertCustomCatalogItems(cleanMerchantId: String, items: List<ShopCatalogItem>): Boolean {
        if (items.isEmpty()) return true
        val arr = JSONArray()
        for (item in items) {
            if (item.nameGu.isBlank()) continue
            arr.put(customCatalogItemToJson(cleanMerchantId, item))
        }
        if (arr.length() == 0) return true
        val res = postUpsertDetailed("${restBaseUrl()}/merchant_custom_catalog_items?on_conflict=id", arr)
        return res.success || res.httpCode == 403
    }

    private suspend fun pullCustomCatalogItemsInternal(
        encodedMerchantId: String,
        activeShopCategory: String
    ): Boolean {
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(
                "${restBaseUrl()}/merchant_custom_catalog_items?merchant_id=eq.$encodedMerchantId&select=*&order=updated_at.asc",
                jwt
            )?.get()?.build()
        }
        if (!res.success || res.body.isBlank()) return res.success
        return try {
            val arr = JSONArray(res.body)
            val items = mutableListOf<ShopCatalogItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val nameGu = obj.optString("name_gu", "").trim()
                if (nameGu.isBlank()) continue
                val cat = obj.optString("category", "").trim()
                val rowShopType = obj.optString("shop_type", "").trim()
                if (activeShopCategory.isNotBlank()) {
                    if (rowShopType.isNotBlank()) {
                        if (!ShopMasterCatalog.matchesRegisteredShopType(rowShopType, activeShopCategory)) {
                            continue
                        }
                    } else if (cat.isNotBlank()) {
                        val regMatchedDefaults = ShopCategoryCatalog.defaultCategoryNames.filter {
                            ShopCategoryCatalog.matchesCategory(activeShopCategory, it) ||
                                it.equals(activeShopCategory, ignoreCase = true)
                        }
                        val otherDefaults = ShopCategoryCatalog.defaultCategoryNames.filterNot { it in regMatchedDefaults }
                        if (otherDefaults.any { ShopCategoryCatalog.matchesCategory(cat, it) }) {
                            continue
                        }
                    }
                }
                items.add(
                    ShopCatalogItem(
                        id = obj.optString("item_id", "").ifBlank { obj.optString("id", "custom_$i") },
                        nameGu = nameGu,
                        nameEn = obj.optString("name_en", nameGu),
                        category = cat,
                        sellPrice = obj.optDouble("sell_price", 0.0).coerceAtLeast(0.0),
                        costPrice = obj.optDouble("cost_price", 0.0).coerceAtLeast(0.0),
                        unit = obj.optString("unit", "નંગ (Pcs)").ifBlank { "નંગ (Pcs)" },
                        defaultStock = obj.optDouble("default_stock", 10.0).coerceAtLeast(0.0),
                        minStockAlert = obj.optDouble("min_stock_alert", 5.0).coerceAtLeast(0.0),
                        isCustom = true,
                        gstPercent = obj.optDouble("gst_percent", 0.0).coerceIn(0.0, 100.0),
                        taxIncluded = obj.optBoolean("tax_included", true),
                        hsnCode = obj.optString("hsn_code", "").trim(),
                        secondaryUnit = obj.optString("secondary_unit", "").trim(),
                        conversionRate = obj.optDouble("conversion_rate", 1.0).coerceAtLeast(0.0001),
                        openingStockDateMillis = obj.optLong("opening_stock_date_millis", 0L),
                        photoUri = obj.optString("photo_uri", "").trim(),
                        itemCode = obj.optString("item_code", "").trim(),
                        barcode = obj.optString("barcode", "").trim(),
                        description = obj.optString("description", "").trim(),
                        updatedAt = obj.optLong("updated_at", 0L),
                        shopType = rowShopType
                    )
                )
            }
            withContext(callbackDispatcher) { onCustomCatalogItemsPulled(items) }
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun pullGlobalShopCatalogItems(activeShopCategory: String = ""): Boolean =
        withContext(Dispatchers.IO) {
            if (!isConfigured() || accessTokenProvider().isBlank()) return@withContext false
            pullGlobalShopCatalogItemsInternal(activeShopCategory.trim())
        }

    private suspend fun pullGlobalShopCatalogItemsInternal(activeShopCategory: String): Boolean {
        val cleanShopType = activeShopCategory.trim()
        val url = "${restBaseUrl()}/global_shop_catalog_items?is_active=eq.true&select=*&order=updated_at.asc"
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(url, jwt)?.get()?.build()
        }
        if (!res.success || res.body.isBlank()) return res.success
        return try {
            val arr = JSONArray(res.body)
            val items = mutableListOf<ShopCatalogItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val nameGu = obj.optString("name_gu", "").trim()
                val rowShopType = obj.optString("shop_type", "").trim()
                if (nameGu.isBlank() || rowShopType.isBlank()) continue
                if (cleanShopType.isNotBlank() &&
                    !ShopMasterCatalog.matchesRegisteredShopType(rowShopType, cleanShopType)
                ) {
                    continue
                }
                val itemId = obj.optString("item_id", "").trim()
                    .ifBlank { obj.optString("id", "global_$i").trim() }
                val cat = obj.optString("category", "").trim().ifBlank { rowShopType }
                items.add(
                    ShopCatalogItem(
                        id = itemId,
                        nameGu = nameGu,
                        nameEn = obj.optString("name_en", nameGu).ifBlank { nameGu },
                        category = cat,
                        sellPrice = obj.optDouble("sell_price", 0.0).coerceAtLeast(0.0),
                        costPrice = obj.optDouble("cost_price", 0.0).coerceAtLeast(0.0),
                        unit = obj.optString("unit", "નંગ (Pcs)").ifBlank { "નંગ (Pcs)" },
                        defaultStock = obj.optDouble("default_stock", 10.0).coerceAtLeast(0.0),
                        minStockAlert = obj.optDouble("min_stock_alert", 5.0).coerceAtLeast(0.0),
                        isCustom = false,
                        gstPercent = obj.optDouble("gst_percent", 0.0).coerceIn(0.0, 100.0),
                        taxIncluded = obj.optBoolean("tax_included", true),
                        hsnCode = obj.optString("hsn_code", "").trim(),
                        secondaryUnit = obj.optString("secondary_unit", "").trim(),
                        conversionRate = obj.optDouble("conversion_rate", 1.0).coerceAtLeast(0.0001),
                        itemCode = obj.optString("item_code", "").trim(),
                        barcode = obj.optString("barcode", "").trim(),
                        description = obj.optString("description", "").trim(),
                        updatedAt = obj.optLong("updated_at", 0L),
                        shopType = rowShopType
                    )
                )
            }
            withContext(callbackDispatcher) { onGlobalShopCatalogItemsPulled(items) }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun buildGlobalCatalogRowId(shopType: String, itemId: String): String {
        val slug = shopType.trim().lowercase(java.util.Locale.ENGLISH)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "shop" }
        val cleanItemId = itemId.trim().ifBlank { "item_${System.currentTimeMillis()}" }
        return "${slug}_${cleanItemId}"
    }

    suspend fun upsertGlobalShopCatalogItems(
        shopType: String,
        items: List<ShopCatalogItem>
    ): EndpointCallResult = withContext(Dispatchers.IO) {
        val cleanShopType = shopType.trim()
        if (cleanShopType.isBlank()) {
            return@withContext EndpointCallResult(false, 400, errorMessage = "Shop Type is required")
        }
        val arr = JSONArray()
        val now = System.currentTimeMillis()
        for (item in items) {
            if (item.nameGu.isBlank()) continue
            val cleanItemId = item.id.trim().ifBlank { "global_${now}_${item.nameGu.hashCode()}" }
            arr.put(
                JSONObject().apply {
                    put("id", buildGlobalCatalogRowId(cleanShopType, cleanItemId))
                    put("shop_type", cleanShopType)
                    put("item_id", cleanItemId)
                    put("name_gu", item.nameGu.trim())
                    put("name_en", item.nameEn.trim().ifBlank { item.nameGu.trim() })
                    put("category", item.category.trim().ifBlank { cleanShopType })
                    put("item_code", item.itemCode.trim())
                    put("barcode", item.barcode.trim())
                    put("hsn_code", item.hsnCode.trim().uppercase(java.util.Locale.ENGLISH))
                    put("gst_percent", item.gstPercent.coerceIn(0.0, 100.0))
                    put("tax_included", item.taxIncluded)
                    put("unit", item.unit.trim().ifBlank { "નંગ (Pcs)" })
                    put("secondary_unit", item.secondaryUnit.trim())
                    put("conversion_rate", item.conversionRate.coerceAtLeast(0.0001))
                    put("cost_price", item.costPrice.coerceAtLeast(0.0))
                    put("sell_price", item.sellPrice.coerceAtLeast(0.0))
                    put("default_stock", item.defaultStock.coerceAtLeast(0.0))
                    put("min_stock_alert", item.minStockAlert.coerceAtLeast(0.0))
                    put("description", item.description.trim())
                    put("is_active", true)
                    put("updated_at", if (item.updatedAt > 0L) item.updatedAt else now)
                }
            )
        }
        if (arr.length() == 0) {
            return@withContext EndpointCallResult(false, 400, errorMessage = "No valid items to upload")
        }
        if (!isConfigured() || accessTokenProvider().isBlank()) {
            return@withContext EndpointCallResult(false, 0, errorMessage = "Offline — Super Admin cloud session required")
        }
        postUpsertDetailed("${restBaseUrl()}/global_shop_catalog_items?on_conflict=id", arr)
    }

    suspend fun deleteGlobalShopCatalogItem(shopType: String, itemId: String): EndpointCallResult =
        withContext(Dispatchers.IO) {
            val cleanShopType = shopType.trim()
            val cleanItemId = itemId.trim()
            if (cleanShopType.isBlank() || cleanItemId.isBlank()) {
                return@withContext EndpointCallResult(false, 400, errorMessage = "Missing shopType or itemId")
            }
            if (!isConfigured() || accessTokenProvider().isBlank()) {
                return@withContext EndpointCallResult(false, 0, errorMessage = "Offline — Super Admin cloud session required")
            }
            val rowId = buildGlobalCatalogRowId(cleanShopType, cleanItemId)
            executeWithAuthRetry { jwt ->
                buildAuthorizedRequest(
                    "${restBaseUrl()}/global_shop_catalog_items?id=eq.${encodeParam(rowId)}",
                    jwt
                )?.delete()?.build()
            }
        }

    fun pushStoreTaxConfigToCloud(merchantId: String, config: StoreTaxConfig) {
        val cleanId = merchantId.trim()
        if (cleanId.isBlank()) return
        val scopeAtCall = repository.currentScopeKey()
        scope.launch(Dispatchers.IO) {
            val payload = storeTaxConfigToJson(cleanId, config)
            val res = if (isConfigured() && accessTokenProvider().isNotBlank()) {
                postUpsertDetailed(
                    "${restBaseUrl()}/merchant_tax_configs?on_conflict=merchant_id",
                    JSONArray().apply { put(payload) }
                )
            } else {
                EndpointCallResult(false, 0, errorMessage = "Offline")
            }
            if (!res.success && res.httpCode != 401 && res.httpCode != 403) {
                enqueueItem("UPSERT", "merchant_tax_configs", 1L, cleanId, payload, scopeAtCall)
            }
        }
    }

    private suspend fun pullStoreTaxConfigInternal(encodedMerchantId: String): Boolean {
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(
                "${restBaseUrl()}/merchant_tax_configs?merchant_id=eq.$encodedMerchantId&select=*&limit=1",
                jwt
            )?.get()?.build()
        }
        if (!res.success || res.body.isBlank()) return res.success
        return try {
            val arr = JSONArray(res.body)
            val obj = arr.optJSONObject(0) ?: return true
            val cfg = StoreTaxConfig(
                isGstEnabled = obj.optBoolean("is_gst_enabled", true),
                defaultGstPercent = obj.optDouble("default_gst_percent", 0.0).coerceIn(0.0, 100.0),
                defaultTaxIncluded = obj.optBoolean("default_tax_included", true),
                supplyType = obj.optString("supply_type", "INTRA_STATE").ifBlank { "INTRA_STATE" },
                applyDefaultGstToAllItems = obj.optBoolean("apply_default_gst_to_all_items", false),
                invoicePrefix = obj.optString("invoice_prefix", "INV").ifBlank { "INV" },
                nextInvoiceNumber = obj.optInt("next_invoice_number", 1).coerceAtLeast(1),
                defaultInvoiceTemplate = obj.optString("default_invoice_template", "PREMIUM").ifBlank { "PREMIUM" },
                invoiceThemeColorHex = obj.optLong("invoice_theme_color_hex", 0xFF1D4ED8L)
            )
            withContext(callbackDispatcher) { onStoreTaxConfigPulled(cfg) }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun pushProductTaxMetaToCloud(merchantId: String, meta: ProductTaxMeta) {
        val cleanId = merchantId.trim()
        val key = meta.itemKey.ifBlank { if (meta.productId > 0L) "id::${meta.productId}" else "" }
        if (cleanId.isBlank() || key.isBlank()) return
        val scopeAtCall = repository.currentScopeKey()
        scope.launch(Dispatchers.IO) {
            val payload = productTaxMetaToJson(cleanId, key, meta)
            val res = if (isConfigured() && accessTokenProvider().isNotBlank()) {
                postUpsertDetailed(
                    "${restBaseUrl()}/product_tax_meta?on_conflict=id",
                    JSONArray().apply { put(payload) }
                )
            } else {
                EndpointCallResult(false, 0, errorMessage = "Offline")
            }
            if (!res.success && res.httpCode != 401 && res.httpCode != 403) {
                enqueueItem(
                    "UPSERT",
                    "product_tax_meta",
                    meta.productId.takeIf { it > 0L } ?: key.hashCode().toLong(),
                    cleanId,
                    payload,
                    scopeAtCall
                )
            }
        }
    }

    fun deleteProductTaxMetaFromCloud(
        merchantId: String,
        itemKey: String,
        productId: Long = 0L
    ) {
        val cleanId = merchantId.trim()
        val cleanKey = itemKey.trim()
        if (cleanId.isBlank() || cleanKey.isBlank()) return
        val scopeAtCall = repository.currentScopeKey()
        scope.launch(Dispatchers.IO) {
            val res = if (isConfigured() && accessTokenProvider().isNotBlank()) {
                executeWithAuthRetry { jwt ->
                    buildAuthorizedRequest(
                        "${restBaseUrl()}/product_tax_meta?merchant_id=eq.${encodeParam(cleanId)}&item_key=eq.${encodeParam(cleanKey)}",
                        jwt
                    )?.delete()?.build()
                }
            } else {
                EndpointCallResult(false, 0, errorMessage = "Offline")
            }
            if (!res.success && res.httpCode != 401 && res.httpCode != 403) {
                enqueueItem(
                    "DELETE",
                    "product_tax_meta",
                    productId.takeIf { it > 0L } ?: cleanKey.hashCode().toLong(),
                    cleanId,
                    JSONObject().apply {
                        put("id", "${cleanId}_${cleanKey.hashCode()}")
                        put("merchant_id", cleanId)
                        put("item_key", cleanKey)
                        if (productId > 0L) put("local_product_id", productId)
                    },
                    scopeAtCall
                )
            }
        }
    }

    private suspend fun upsertProductTaxMetaMap(
        cleanMerchantId: String,
        map: Map<String, ProductTaxMeta>
    ): Boolean {
        if (map.isEmpty()) return true
        val dedupByItemKey = linkedMapOf<String, ProductTaxMeta>()
        for ((k, meta) in map) {
            val canonical = meta.itemKey.ifBlank { k }.trim()
            if (canonical.isBlank()) continue
            val existing = dedupByItemKey[canonical]
            if (existing == null || meta.productId > existing.productId) {
                dedupByItemKey[canonical] = meta.copy(itemKey = canonical)
            }
        }
        val arr = JSONArray()
        for ((key, meta) in dedupByItemKey) {
            arr.put(productTaxMetaToJson(cleanMerchantId, key, meta))
        }
        if (arr.length() == 0) return true
        val res = postUpsertDetailed("${restBaseUrl()}/product_tax_meta?on_conflict=id", arr)
        return res.success || res.httpCode == 403
    }

    private suspend fun pullProductTaxMetaInternal(encodedMerchantId: String): Boolean {
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(
                "${restBaseUrl()}/product_tax_meta?merchant_id=eq.$encodedMerchantId&select=*",
                jwt
            )?.get()?.build()
        }
        if (!res.success || res.body.isBlank()) return res.success
        return try {
            val arr = JSONArray(res.body)
            val result = linkedMapOf<String, ProductTaxMeta>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val itemKey = obj.optString("item_key", "").trim()
                val localProdId = obj.optLong("local_product_id", 0L).coerceAtLeast(0L)
                if (itemKey.isBlank() && localProdId <= 0L) continue
                val meta = ProductTaxMeta(
                    itemKey = itemKey,
                    productId = localProdId,
                    gstPercent = obj.optDouble("gst_percent", 0.0).coerceIn(0.0, 100.0),
                    taxIncluded = obj.optBoolean("tax_included", true),
                    hsnCode = obj.optString("hsn_code", "").trim(),
                    primaryUnit = obj.optString("primary_unit", "નંગ (Pcs)").ifBlank { "નંગ (Pcs)" },
                    secondaryUnit = obj.optString("secondary_unit", "").trim(),
                    conversionRate = obj.optDouble("conversion_rate", 1.0).coerceAtLeast(0.0001),
                    openingStockDateMillis = obj.optLong("opening_stock_date_millis", 0L),
                    photoUri = obj.optString("photo_uri", "").trim()
                )
                if (itemKey.isNotBlank()) {
                    result[itemKey] = meta
                }
                if (localProdId > 0L) {
                    result["id::$localProdId"] = meta
                }
            }
            if (result.isNotEmpty()) {
                withContext(callbackDispatcher) { onProductTaxMetaPulled(result) }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun pushTransactionTaxRecordToCloud(
        merchantId: String,
        txKey: String,
        localTxId: Long,
        record: TransactionTaxRecord
    ) {
        val cleanId = merchantId.trim()
        val resolvedKey = txKey.trim().ifBlank { record.txKey.trim() }.ifBlank { if (localTxId > 0L) "id::$localTxId" else "" }
        if (cleanId.isBlank() || resolvedKey.isBlank()) return
        val scopeAtCall = repository.currentScopeKey()
        scope.launch(Dispatchers.IO) {
            val payload = transactionTaxRecordToJson(cleanId, resolvedKey, localTxId, record)
            val res = if (isConfigured() && accessTokenProvider().isNotBlank()) {
                postUpsertDetailed(
                    "${restBaseUrl()}/transaction_tax_records?on_conflict=id",
                    JSONArray().apply { put(payload) }
                )
            } else {
                EndpointCallResult(false, 0, errorMessage = "Offline")
            }
            if (!res.success && res.httpCode != 401 && res.httpCode != 403) {
                enqueueItem(
                    "UPSERT",
                    "transaction_tax_records",
                    localTxId.takeIf { it > 0L } ?: resolvedKey.hashCode().toLong(),
                    cleanId,
                    payload,
                    scopeAtCall
                )
            }
        }
    }

    private suspend fun upsertTransactionTaxRecordsMap(
        cleanMerchantId: String,
        map: Map<String, TransactionTaxRecord>
    ): Boolean {
        if (map.isEmpty()) return true
        val dedup = linkedMapOf<String, Pair<Long, TransactionTaxRecord>>()
        for ((k, rec) in map) {
            val canonical = rec.txKey.ifBlank { k }.trim()
            if (canonical.isBlank()) continue
            val localId = if (k.startsWith("id::")) k.removePrefix("id::").toLongOrNull() ?: 0L else 0L
            val existing = dedup[canonical]
            if (existing == null || localId > existing.first) {
                dedup[canonical] = localId to rec.copy(txKey = canonical)
            }
        }
        val arr = JSONArray()
        for ((txKey, pair) in dedup) {
            arr.put(transactionTaxRecordToJson(cleanMerchantId, txKey, pair.first, pair.second))
        }
        if (arr.length() == 0) return true
        val res = postUpsertDetailed("${restBaseUrl()}/transaction_tax_records?on_conflict=id", arr)
        return res.success || res.httpCode == 403
    }

    private suspend fun pullTransactionTaxRecordsInternal(encodedMerchantId: String): Boolean {
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(
                "${restBaseUrl()}/transaction_tax_records?merchant_id=eq.$encodedMerchantId&select=*&order=updated_at.desc&limit=200",
                jwt
            )?.get()?.build()
        }
        if (!res.success || res.body.isBlank()) return res.success
        return try {
            val arr = JSONArray(res.body)
            val result = linkedMapOf<String, TransactionTaxRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val txKey = obj.optString("tx_key", "").trim()
                val localTxId = obj.optLong("local_tx_id", 0L).coerceAtLeast(0L)
                if (txKey.isBlank() && localTxId <= 0L) continue
                val linesArr = obj.optJSONArray("item_lines") ?: JSONArray()
                val lines = mutableListOf<BillItemTaxLine>()
                for (j in 0 until linesArr.length()) {
                    val lObj = linesArr.optJSONObject(j) ?: continue
                    lines.add(
                        BillItemTaxLine(
                            productId = lObj.optLong("productId", lObj.optLong("product_id", 0L)),
                            name = lObj.optString("name", ""),
                            hsnCode = lObj.optString("hsnCode", lObj.optString("hsn_code", "")),
                            unit = lObj.optString("unit", ""),
                            quantity = lObj.optDouble("quantity", 1.0),
                            unitRate = lObj.optDouble("unitRate", lObj.optDouble("unit_rate", 0.0)),
                            gstPercent = lObj.optDouble("gstPercent", lObj.optDouble("gst_percent", 0.0)),
                            taxIncluded = lObj.optBoolean("taxIncluded", lObj.optBoolean("tax_included", true)),
                            taxableAmount = lObj.optDouble("taxableAmount", lObj.optDouble("taxable_amount", 0.0)),
                            cgstAmount = lObj.optDouble("cgstAmount", lObj.optDouble("cgst_amount", 0.0)),
                            sgstAmount = lObj.optDouble("sgstAmount", lObj.optDouble("sgst_amount", 0.0)),
                            igstAmount = lObj.optDouble("igstAmount", lObj.optDouble("igst_amount", 0.0)),
                            gstAmount = lObj.optDouble("gstAmount", lObj.optDouble("gst_amount", 0.0)),
                            lineTotalWithTax = lObj.optDouble("lineTotalWithTax", lObj.optDouble("line_total_with_tax", 0.0))
                        )
                    )
                }
                val rec = TransactionTaxRecord(
                    txKey = txKey,
                    invoiceNumber = obj.optString("invoice_number", ""),
                    customerGstin = obj.optString("customer_gstin", ""),
                    taxableAmount = obj.optDouble("taxable_amount", 0.0),
                    cgstAmount = obj.optDouble("cgst_amount", 0.0),
                    sgstAmount = obj.optDouble("sgst_amount", 0.0),
                    igstAmount = obj.optDouble("igst_amount", 0.0),
                    totalGstAmount = obj.optDouble("total_gst_amount", 0.0),
                    gstRateSummary = obj.optString("gst_rate_summary", ""),
                    isInterState = obj.optBoolean("is_inter_state", false),
                    itemLines = lines
                )
                if (txKey.isNotBlank()) {
                    result[txKey] = rec
                }
                if (localTxId > 0L) {
                    result["id::$localTxId"] = rec
                }
            }
            if (result.isNotEmpty()) {
                withContext(callbackDispatcher) { onTransactionTaxRecordsPulled(result) }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun customCatalogItemToJson(cleanMerchantId: String, item: ShopCatalogItem): JSONObject =
        JSONObject().apply {
            put("id", "${cleanMerchantId}_${item.id}")
            put("merchant_id", cleanMerchantId)
            put("item_id", item.id)
            put("name_gu", item.nameGu)
            put("name_en", item.nameEn)
            put("category", item.category)
            put("shop_type", item.shopType)
            put("sell_price", item.sellPrice.coerceAtLeast(0.0))
            put("cost_price", item.costPrice.coerceAtLeast(0.0))
            put("unit", item.unit)
            put("default_stock", item.defaultStock.coerceAtLeast(0.0))
            put("min_stock_alert", item.minStockAlert.coerceAtLeast(0.0))
            put("is_custom", item.isCustom)
            put("gst_percent", item.gstPercent.coerceIn(0.0, 100.0))
            put("tax_included", item.taxIncluded)
            put("hsn_code", item.hsnCode)
            put("secondary_unit", item.secondaryUnit)
            put("conversion_rate", item.conversionRate.coerceAtLeast(0.0001))
            put("opening_stock_date_millis", item.openingStockDateMillis)
            put("photo_uri", item.photoUri)
            put("item_code", item.itemCode)
            put("barcode", item.barcode)
            put("description", item.description)
            put("updated_at", if (item.updatedAt > 0L) item.updatedAt else System.currentTimeMillis())
        }

    private fun storeTaxConfigToJson(cleanMerchantId: String, cfg: StoreTaxConfig): JSONObject =
        JSONObject().apply {
            put("merchant_id", cleanMerchantId)
            put("is_gst_enabled", cfg.isGstEnabled)
            put("default_gst_percent", cfg.defaultGstPercent.coerceIn(0.0, 100.0))
            put("default_tax_included", cfg.defaultTaxIncluded)
            put("supply_type", cfg.supplyType.ifBlank { "INTRA_STATE" })
            put("apply_default_gst_to_all_items", cfg.applyDefaultGstToAllItems)
            put("invoice_prefix", cfg.invoicePrefix.ifBlank { "INV" })
            put("next_invoice_number", cfg.nextInvoiceNumber.coerceAtLeast(1))
            put("default_invoice_template", cfg.defaultInvoiceTemplate.ifBlank { "PREMIUM" })
            put("invoice_theme_color_hex", cfg.invoiceThemeColorHex)
            put("updated_at", System.currentTimeMillis())
        }

    private fun productTaxMetaToJson(
        cleanMerchantId: String,
        canonicalKey: String,
        meta: ProductTaxMeta
    ): JSONObject =
        JSONObject().apply {
            put("id", "${cleanMerchantId}_${canonicalKey}")
            put("merchant_id", cleanMerchantId)
            put("item_key", canonicalKey)
            put("local_product_id", meta.productId.coerceAtLeast(0L))
            put("gst_percent", meta.gstPercent.coerceIn(0.0, 100.0))
            put("tax_included", meta.taxIncluded)
            put("hsn_code", meta.hsnCode)
            put("primary_unit", meta.primaryUnit)
            put("secondary_unit", meta.secondaryUnit)
            put("conversion_rate", meta.conversionRate.coerceAtLeast(0.0001))
            put("opening_stock_date_millis", meta.openingStockDateMillis)
            put("photo_uri", meta.photoUri)
            put("updated_at", System.currentTimeMillis())
        }

    private fun transactionTaxRecordToJson(
        cleanMerchantId: String,
        txKey: String,
        localTxId: Long,
        rec: TransactionTaxRecord
    ): JSONObject {
        val linesArr = JSONArray()
        for (line in rec.itemLines) {
            linesArr.put(
                JSONObject().apply {
                    put("productId", line.productId)
                    put("name", line.name)
                    put("hsnCode", line.hsnCode)
                    put("unit", line.unit)
                    put("quantity", line.quantity)
                    put("unitRate", line.unitRate)
                    put("gstPercent", line.gstPercent)
                    put("taxIncluded", line.taxIncluded)
                    put("taxableAmount", line.taxableAmount)
                    put("cgstAmount", line.cgstAmount)
                    put("sgstAmount", line.sgstAmount)
                    put("igstAmount", line.igstAmount)
                    put("gstAmount", line.gstAmount)
                    put("lineTotalWithTax", line.lineTotalWithTax)
                }
            )
        }
        return JSONObject().apply {
            put("id", "${cleanMerchantId}_${txKey}")
            put("merchant_id", cleanMerchantId)
            put("tx_key", txKey)
            put("local_tx_id", localTxId.coerceAtLeast(0L))
            put("invoice_number", rec.invoiceNumber)
            put("customer_gstin", rec.customerGstin)
            put("taxable_amount", rec.taxableAmount)
            put("cgst_amount", rec.cgstAmount)
            put("sgst_amount", rec.sgstAmount)
            put("igst_amount", rec.igstAmount)
            put("total_gst_amount", rec.totalGstAmount)
            put("gst_rate_summary", rec.gstRateSummary)
            put("is_inter_state", rec.isInterState)
            put("item_lines", linesArr)
            put("updated_at", System.currentTimeMillis())
        }
    }

    private suspend fun postUpsertDetailed(url: String, payload: JSONArray): EndpointCallResult {
        val res = executeWithAuthRetry { jwt ->
            buildAuthorizedRequest(url, jwt)
                ?.addHeader("Content-Type", "application/json")
                ?.addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
                ?.post(payload.toString().toRequestBody(jsonMediaType))
                ?.build()
        }
        if (!res.success) {
            Log.w(tag, "Supabase upsert failed HTTP ${res.httpCode}: ${SecurityUtils.redactForLog(res.errorMessage)}")
        }
        return res
    }

    private suspend fun postUpsert(url: String, payload: JSONArray): Boolean {
        return postUpsertDetailed(url, payload).success
    }
}
