package com.MyPay.pos.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.MyPay.pos.security.AppPermissionsManager

data class PickedPhoneContact(
    val name: String,
    val phone: String
)

internal fun normalizePickedPhoneNumber(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    return when {
        digits.length > 10 && digits.startsWith("91") -> digits.takeLast(10)
        digits.length == 11 && digits.startsWith("0") -> digits.drop(1)
        digits.length > 10 -> digits.takeLast(10)
        else -> digits
    }
}

internal fun launchUniversalContactPicker(
    launchIntent: (Intent) -> Unit,
    onUnavailable: () -> Unit,
    onFailure: ((Throwable) -> Unit)? = null
): Boolean {
    // Layer 1: Modern MIME-type Phone Picker
    try {
        val mimePhoneIntent = Intent(Intent.ACTION_PICK).apply {
            type = ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE
        }
        launchIntent(mimePhoneIntent)
        return true
    } catch (_: Throwable) {
        // Fallback to Layer 2
    }

    // Layer 2: Direct Phone URI
    try {
        val directPhoneUriIntent = Intent(
            Intent.ACTION_PICK,
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        )
        launchIntent(directPhoneUriIntent)
        return true
    } catch (_: Throwable) {
        // Fallback to Layer 3
    }

    // Layer 3: Standard Contact Picker wrapped in Chooser
    try {
        val contactIntent = Intent(Intent.ACTION_PICK, ContactsContract.Contacts.CONTENT_URI)
        launchIntent(Intent.createChooser(contactIntent, "Select Contact"))
        return true
    } catch (err: Throwable) {
        onFailure?.invoke(err)
        onUnavailable()
        return false
    }
}

internal fun extractContactFromUri(context: Context, uri: Uri): PickedPhoneContact? {
    var resolvedName = ""
    var resolvedPhone = ""

    // Step 1: Query directly for Phone.DISPLAY_NAME and Phone.NUMBER (works for Phone URIs)
    try {
        context.contentResolver.query(
            uri,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (nameIdx >= 0) {
                    resolvedName = cursor.getString(nameIdx).orEmpty().trim()
                }
                if (numIdx >= 0) {
                    resolvedPhone = normalizePickedPhoneNumber(cursor.getString(numIdx).orEmpty().trim())
                }
            }
        }
    } catch (_: Throwable) {
        // Some OEM Contacts apps return Contacts.CONTENT_URI / lookup URIs where Phone.NUMBER is not a valid column
    }

    if (resolvedPhone.isNotBlank()) {
        return PickedPhoneContact(name = resolvedName, phone = resolvedPhone)
    }

    // Step 2: Fallback for Contacts.CONTENT_URI / Contact Lookup URIs -> read _ID & DISPLAY_NAME
    var contactId = ""
    try {
        context.contentResolver.query(
            uri,
            arrayOf(
                ContactsContract.Contacts._ID,
                ContactsContract.Contacts.DISPLAY_NAME
            ),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idIdx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
                if (idIdx >= 0) {
                    contactId = cursor.getString(idIdx).orEmpty().trim()
                }
                if (nameIdx >= 0) {
                    val contactName = cursor.getString(nameIdx).orEmpty().trim()
                    if (contactName.isNotBlank()) {
                        resolvedName = contactName
                    }
                }
            }
        }
    } catch (_: Throwable) {
        // Final safe attempt to read display name only
        try {
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.Contacts.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
                    if (nameIdx >= 0) {
                        val contactName = cursor.getString(nameIdx).orEmpty().trim()
                        if (contactName.isNotBlank()) {
                            resolvedName = contactName
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            // Ignore provider errors
        }
    }

    // Step 3: If we have a contactId and READ_CONTACTS permission, query Phone.CONTENT_URI for primary phone
    if (contactId.isNotBlank() && AppPermissionsManager.hasContactsPermission(context)) {
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                arrayOf(contactId),
                null
            )?.use { phoneCursor ->
                val numIdx = phoneCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (numIdx >= 0) {
                    while (phoneCursor.moveToNext()) {
                        val candidate = normalizePickedPhoneNumber(phoneCursor.getString(numIdx).orEmpty().trim())
                        if (candidate.isNotBlank()) {
                            resolvedPhone = candidate
                            break
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            // Ignore OEM provider errors
        }
    }

    return if (resolvedName.isNotBlank() || resolvedPhone.isNotBlank()) {
        PickedPhoneContact(name = resolvedName, phone = resolvedPhone)
    } else {
        null
    }
}

@Composable
fun rememberPhoneBookPickerLauncher(
    onContactPicked: (PickedPhoneContact) -> Unit,
    onUnavailable: () -> Unit = {}
): () -> Unit {
    val context = LocalContext.current
    val currentOnPicked = rememberUpdatedState(onContactPicked)
    val currentOnUnavailable = rememberUpdatedState(onUnavailable)

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data ?: return@rememberLauncherForActivityResult
            val picked = extractContactFromUri(context, uri)
            if (picked != null && (picked.name.isNotBlank() || picked.phone.isNotBlank())) {
                currentOnPicked.value(picked)
            } else {
                currentOnUnavailable.value()
            }
        }
    }

    fun launchPickerIntent() {
        launchUniversalContactPicker(
            launchIntent = { intent -> launcher.launch(intent) },
            onUnavailable = { currentOnUnavailable.value() },
            onFailure = { err ->
                runCatching {
                    Toast.makeText(
                        context,
                        "Unable to open contacts (${err.javaClass.simpleName})",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Launch picker whether granted or denied (ACTION_PICK works as a safe fallback too)
        launchPickerIntent()
    }

    return {
        if (AppPermissionsManager.hasContactsPermission(context)) {
            launchPickerIntent()
        } else {
            try {
                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
            } catch (_: Throwable) {
                // Fallback directly to ACTION_PICK contact chooser even if permission launcher failed
                launchPickerIntent()
            }
        }
    }
}
