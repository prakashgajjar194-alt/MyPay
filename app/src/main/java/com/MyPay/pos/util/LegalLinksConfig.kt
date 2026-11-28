package com.MyPay.pos.util

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Centralized Google Play Store legal & compliance URLs for MyPay.
 * Update these HTTPS URLs in one place before production release.
 */
object LegalLinksConfig {
    const val PRIVACY_POLICY_URL: String =
        "https://theknowledgeinbox.blogspot.com/p/mypay-privacy-policy.html"

    const val ACCOUNT_DELETION_WEB_URL: String =
        "https://theknowledgeinbox.blogspot.com/p/mypay-delete-account.html"

    /**
     * Validates that [url] uses the HTTPS scheme and safely opens it in the user's
     * default external browser using [Context.safeStartActivity].
     */
    fun openExternalHttpsUrl(
        context: Context,
        url: String,
        onUnavailable: (() -> Unit)? = null
    ): Boolean {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            onUnavailable?.invoke()
            return false
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        return context.safeStartActivity(
            intent = intent,
            onUnavailable = onUnavailable
        )
    }
}
