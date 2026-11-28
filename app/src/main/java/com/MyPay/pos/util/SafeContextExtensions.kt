package com.MyPay.pos.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * Safely launches an external Activity/Chooser Intent without throwing
 * ActivityNotFoundException, SecurityException, or AndroidRuntimeException.
 *
 * - Automatically attaches FLAG_ACTIVITY_NEW_TASK when invoked from a non-Activity Context.
 * - Wraps [intent] in Intent.createChooser when [fallbackChooserTitle] is non-blank.
 * - On failure, runs [onUnavailable] if supplied, or shows a polite Toast fallback.
 */
fun Context.safeStartActivity(
    intent: Intent,
    fallbackChooserTitle: String? = null,
    onUnavailable: (() -> Unit)? = null
): Boolean {
    return try {
        val launchIntent = if (!fallbackChooserTitle.isNullOrBlank()) {
            Intent.createChooser(intent, fallbackChooserTitle)
        } else {
            intent
        }
        if (this !is Activity) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(launchIntent)
        true
    } catch (_: Exception) {
        if (onUnavailable != null) {
            runCatching { onUnavailable() }
        } else {
            runCatching {
                Toast.makeText(
                    this,
                    "No compatible app installed on this device",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        false
    }
}
