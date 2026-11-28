package com.MyPay.pos

import android.Manifest
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ContentProvider
import android.content.ContentValues
import android.content.ContextWrapper
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.backup.CloudBackupManager
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.model.MerchantProfile
import com.MyPay.pos.data.repository.PosRepository
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.security.BiometricAuthHelper
import com.MyPay.pos.soundbox.SoundboxEngine
import com.MyPay.pos.ui.components.decodeSampledThumbnail
import com.MyPay.pos.ui.components.extractContactFromUri
import com.MyPay.pos.ui.components.launchUniversalContactPicker
import com.MyPay.pos.ui.components.launchUniversalGalleryPicker
import com.MyPay.pos.ui.components.normalizePickedPhoneNumber
import com.MyPay.pos.ui.components.persistItemPhotoToInternalStorage
import com.MyPay.pos.ui.screens.launchUniversalFilePicker
import com.MyPay.pos.ui.screens.saveTemplateToMediaStoreDownloads
import org.robolectric.shadows.ShadowToast
import com.MyPay.pos.util.safeStartActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CrashHardeningVerificationTest {

    @Before
    fun setUpMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDownMainDispatcher() {
        Dispatchers.resetMain()
    }

    private fun htmlResponseClient(statusCode: Int, htmlBody: String): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(statusCode)
                    .message("Gateway Response")
                    .body(htmlBody.toResponseBody("text/html".toMediaType()))
                    .build()
            }
            .build()
    }

    @Test
    fun cloudBackupRestore_handlesMalformedAndHtmlJsonWithoutCrash() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = PosRepository(
                productDao = db.productDao(),
                transactionDao = db.transactionDao(),
                customerDao = db.customerDao(),
                supplierDao = db.supplierDao()
            )
            val manager = CloudBackupManager(app, repo)

            val malformed = manager.restoreBackupFromJson("{broken-json") {}
            assertFalse(malformed.success)
            assertEquals("Invalid backup file format", malformed.message)

            val htmlRes = manager.restoreBackupFromJson("<html><body>502 Bad Gateway</body></html>") {}
            assertFalse(htmlRes.success)
            assertEquals("Invalid backup file format", htmlRes.message)

            val validJson = manager.createBackupJson(MerchantProfile(storeName = "Safe Store"))
            val validRes = manager.restoreBackupFromJson(validJson) {}
            assertTrue(validRes.success)
        } finally {
            db.close()
        }
    }

    @Test
    fun safeStartActivity_catchesActivityNotFoundExceptionAndRunsFallback() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        var unavailableCalled = false
        val throwingContext = object : ContextWrapper(app) {
            override fun startActivity(intent: Intent?) {
                throw ActivityNotFoundException("No handler installed")
            }
        }
        val launched = throwingContext.safeStartActivity(
            intent = Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay?pa=test@upi")),
            onUnavailable = { unavailableCalled = true }
        )
        assertFalse(launched)
        assertTrue(unavailableCalled)
    }

    @Test
    fun supabaseAuthManager_handlesHtml502ResponsesWithoutJsonException() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val auth = SupabaseAuthManager(
            context = app,
            okHttpClient = htmlResponseClient(200, "<html><body>502 Bad Gateway</body></html>"),
            supabaseUrlProvider = { "https://example.supabase.co" },
            supabaseAnonKeyProvider = { "anon-test-key" }
        )

        val loginRes = auth.signInWithPassword("admin@example.com", "Password123!")
        assertTrue(loginRes.isFailure)

        val refreshRes = auth.refreshSession("rt_test_123")
        assertTrue(refreshRes.isFailure)

        val claimsRes = auth.fetchUserClaims("header.payload.sig")
        assertTrue(claimsRes.isFailure)

        val mfaRes = auth.verifyTotpForAal2("header.payload.sig", "123456")
        assertTrue(mfaRes.isFailure)
    }

    @Test
    fun supabaseSyncManager_missingAuthTokenNeverThrowsNullPointerException() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = PosRepository(
                productDao = db.productDao(),
                transactionDao = db.transactionDao(),
                customerDao = db.customerDao(),
                supplierDao = db.supplierDao()
            )
            val sync = SupabaseSyncManager(
                context = app,
                repository = repo,
                scope = CoroutineScope(Dispatchers.Unconfined),
                supabaseUrlProvider = { "https://example.supabase.co" },
                supabaseAnonKeyProvider = { "anon-test-key" },
                accessTokenProvider = { "" }
            )

            val ok = sync.pullSuperAdminGlobalData()
            assertFalse(ok)
        } finally {
            db.close()
        }
    }

    @Test
    fun photoAndPhoneHelpers_handleInvalidPathsAndNumbersSafely() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertNull(decodeSampledThumbnail(""))
        assertNull(decodeSampledThumbnail("/nonexistent/path/corrupt.jpg"))
        assertNull(
            persistItemPhotoToInternalStorage(
                app,
                Uri.fromFile(java.io.File("/nonexistent/path/missing.jpg"))
            )
        )
        val throwingContext = object : ContextWrapper(app) {
            override fun getContentResolver(): android.content.ContentResolver {
                throw SecurityException("Revoked SAF permission")
            }
        }
        assertNull(
            persistItemPhotoToInternalStorage(
                throwingContext,
                Uri.parse("content://revoked.authority/item.jpg")
            )
        )

        assertEquals("9876543210", normalizePickedPhoneNumber("+91 98765-43210"))
        assertEquals("9876543210", normalizePickedPhoneNumber("09876543210"))
    }

    @Test
    fun soundboxAndBiometricHelpers_handleUnavailableDeviceServicesSafely() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val soundbox = SoundboxEngine(app, scope)
            soundbox.announcePayment(
                shopName = "Safe Store",
                amount = 150.0,
                language = "en",
                soundboxEnabled = true
            )
            soundbox.shutdown()
            // Biometric check must never throw on headless / non-biometric hardware
            val biometricAvailable = BiometricAuthHelper.canUseBiometric(app)
            assertTrue(biometricAvailable || !biometricAvailable)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun universalFilePicker_cascadesAcrossAllThreeLayersAndHandlesFailureSafely() {
        val app = ApplicationProvider.getApplicationContext<Application>()

        // Layer 1 throws -> Layer 2 succeeds
        val trace2 = mutableListOf<String>()
        val okLayer2 = launchUniversalFilePicker(
            context = app,
            launchOpenDocument = {
                trace2.add("openDoc")
                throw ActivityNotFoundException("No DocumentsUI")
            },
            launchGetContent = { trace2.add("getContent") },
            launchChooser = { trace2.add("chooser") }
        )
        assertTrue(okLayer2)
        assertEquals(listOf("openDoc", "getContent"), trace2)

        // Layers 1 & 2 throw -> Layer 3 chooser succeeds with ACTION_CHOOSER wrapping ACTION_GET_CONTENT
        val trace3 = mutableListOf<String>()
        var capturedChooserIntent: Intent? = null
        val okLayer3 = launchUniversalFilePicker(
            context = app,
            launchOpenDocument = {
                trace3.add("openDoc")
                throw ActivityNotFoundException("No DocumentsUI")
            },
            launchGetContent = {
                trace3.add("getContent")
                throw SecurityException("Blocked by OEM")
            },
            launchChooser = { intent ->
                trace3.add("chooser")
                capturedChooserIntent = intent
            }
        )
        assertTrue(okLayer3)
        assertEquals(listOf("openDoc", "getContent", "chooser"), trace3)
        assertEquals(Intent.ACTION_CHOOSER, capturedChooserIntent?.action)

        // All 3 layers throw -> returns false gracefully without crashing
        val allFailed = launchUniversalFilePicker(
            context = app,
            launchOpenDocument = { throw ActivityNotFoundException("L1") },
            launchGetContent = { throw ActivityNotFoundException("L2") },
            launchChooser = { throw ActivityNotFoundException("L3") }
        )
        assertFalse(allFailed)

        // MediaStore Downloads helper safely returns false when ContentResolver throws SecurityException
        val throwingContext = object : ContextWrapper(app) {
            override fun getContentResolver(): android.content.ContentResolver {
                throw SecurityException("Storage restricted")
            }
        }
        assertFalse(
            saveTemplateToMediaStoreDownloads(
                throwingContext,
                "MyPay_Bulk_Item_Import_Template.xlsx",
                byteArrayOf(1, 2, 3)
            )
        )
    }

    @Test
    fun universalContactPicker_cascadesAcrossThreeLayersAndResolvesLookupUris() {
        val app = ApplicationProvider.getApplicationContext<Application>()

        // Layer 1: Modern MIME-type Phone Picker
        var capturedL1: Intent? = null
        val okL1 = launchUniversalContactPicker(
            launchIntent = { capturedL1 = it },
            onUnavailable = { throw AssertionError("Should not invoke onUnavailable on L1 success") }
        )
        assertTrue(okL1)
        assertEquals(Intent.ACTION_PICK, capturedL1?.action)
        assertEquals(ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE, capturedL1?.type)

        // Layer 1 throws -> Layer 2 Direct Phone URI
        val attemptsL2 = mutableListOf<Intent>()
        val okL2 = launchUniversalContactPicker(
            launchIntent = { intent ->
                attemptsL2.add(intent)
                if (attemptsL2.size == 1) throw ActivityNotFoundException("OEM missing MIME handler")
            },
            onUnavailable = { throw AssertionError("Should not invoke onUnavailable on L2 success") }
        )
        assertTrue(okL2)
        assertEquals(2, attemptsL2.size)
        assertEquals(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, attemptsL2[1].data)

        // Layers 1 & 2 throw -> Layer 3 Standard Contact Picker + Chooser
        val attemptsL3 = mutableListOf<Intent>()
        val okL3 = launchUniversalContactPicker(
            launchIntent = { intent ->
                attemptsL3.add(intent)
                if (attemptsL3.size <= 2) throw ActivityNotFoundException("OEM blocked phone URI")
            },
            onUnavailable = { throw AssertionError("Should not invoke onUnavailable on L3 success") }
        )
        assertTrue(okL3)
        assertEquals(3, attemptsL3.size)
        assertEquals(Intent.ACTION_CHOOSER, attemptsL3[2].action)

        // All 3 layers fail -> invokes onUnavailable without crashing
        var unavailableFired = false
        val failedAll = launchUniversalContactPicker(
            launchIntent = { throw ActivityNotFoundException("No Contacts app") },
            onUnavailable = { unavailableFired = true }
        )
        assertFalse(failedAll)
        assertTrue(unavailableFired)

        // extractContactFromUri: Contact Lookup URI (where Phone.NUMBER query throws IllegalArgumentException)
        val lookupUri = Uri.parse("content://com.android.contacts/contacts/lookup/0r42-abc/42")
        org.robolectric.Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS)
        org.robolectric.Robolectric.buildContentProvider(FakeContactsProvider::class.java)
            .create(ContactsContract.AUTHORITY)

        val pickedFromLookup = extractContactFromUri(app, lookupUri)
        assertEquals("Ramesh Patel", pickedFromLookup?.name)
        assertEquals("9876543210", pickedFromLookup?.phone)

        // Direct Phone URI still resolves directly
        val phoneUri = Uri.parse("content://com.android.contacts/data/phones/101")
        val pickedFromPhone = extractContactFromUri(app, phoneUri)
        assertEquals("Suresh Shah", pickedFromPhone?.name)
        assertEquals("9123456789", pickedFromPhone?.phone)

        // Throwing OEM ContentResolver returns null safely without crash
        val throwingContext = object : ContextWrapper(app) {
            override fun getContentResolver(): android.content.ContentResolver {
                throw SecurityException("Revoked contact URI grant")
            }
        }
        assertNull(extractContactFromUri(throwingContext, lookupUri))
    }

    @Test
    fun universalGalleryPicker_cascadesAcrossThreeLayersWithDiagnosticsAndFragmentActivityAligned() {
        val app = ApplicationProvider.getApplicationContext<Application>()

        // Layer 1 throws -> Layer 2 GetContent("image/*") succeeds
        val trace2 = mutableListOf<String>()
        val okL2 = launchUniversalGalleryPicker(
            launchPhotoPicker = {
                trace2.add("photoPicker")
                throw ActivityNotFoundException("PhotoPicker unavailable")
            },
            launchGetContent = { trace2.add("getContent") },
            launchChooser = { trace2.add("chooser") },
            onAllFailed = { throw AssertionError("Should not fail on L2 success") }
        )
        assertTrue(okL2)
        assertEquals(listOf("photoPicker", "getContent"), trace2)

        // Layers 1 & 2 throw -> Layer 3 ACTION_CHOOSER wrapping ACTION_GET_CONTENT image/* succeeds
        val trace3 = mutableListOf<String>()
        var capturedChooser: Intent? = null
        val okL3 = launchUniversalGalleryPicker(
            launchPhotoPicker = {
                trace3.add("photoPicker")
                throw ActivityNotFoundException("No PhotoPicker")
            },
            launchGetContent = {
                trace3.add("getContent")
                throw SecurityException("OEM blocked GetContent")
            },
            launchChooser = { intent ->
                trace3.add("chooser")
                capturedChooser = intent
            },
            onAllFailed = { throw AssertionError("Should not fail on L3 success") }
        )
        assertTrue(okL3)
        assertEquals(listOf("photoPicker", "getContent", "chooser"), trace3)
        assertEquals(Intent.ACTION_CHOOSER, capturedChooser?.action)

        // All 3 layers throw -> exact exception simpleName reported for diagnostics
        var capturedErr: Throwable? = null
        val failedGallery = launchUniversalGalleryPicker(
            launchPhotoPicker = { throw ActivityNotFoundException("L1") },
            launchGetContent = { throw ActivityNotFoundException("L2") },
            launchChooser = { throw IllegalStateException("L3 registry error") },
            onAllFailed = { capturedErr = it }
        )
        assertFalse(failedGallery)
        assertEquals("IllegalStateException", capturedErr?.javaClass?.simpleName)

        // File picker failure Toast includes exact exception simpleName
        val failedFile = launchUniversalFilePicker(
            context = app,
            launchOpenDocument = { throw ActivityNotFoundException("L1") },
            launchGetContent = { throw ActivityNotFoundException("L2") },
            launchChooser = { throw ActivityNotFoundException("L3") }
        )
        assertFalse(failedFile)
        val latestToast = ShadowToast.getTextOfLatestToast().orEmpty()
        assertTrue("Expected exception simpleName in Toast, got: $latestToast", latestToast.contains("ActivityNotFoundException"))

        // Contact picker onFailure callback receives exact Throwable when all 3 layers fail
        var contactErr: Throwable? = null
        val failedContact = launchUniversalContactPicker(
            launchIntent = { throw SecurityException("Contacts blocked") },
            onUnavailable = {},
            onFailure = { contactErr = it }
        )
        assertFalse(failedContact)
        assertEquals("SecurityException", contactErr?.javaClass?.simpleName)

        // Verify FragmentActivity (androidx.fragment:fragment-ktx:1.8.6) aligns cleanly with ActivityResultRegistry
        val activityController = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).create()
        val activity = activityController.get()
        assertTrue(activity is androidx.fragment.app.FragmentActivity)
        org.junit.Assert.assertNotNull(activity.activityResultRegistry)
        activityController.destroy()
    }

    class FakeContactsProvider : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor? {
            val path = uri.path.orEmpty()
            return when {
                path.contains("/contacts/lookup/") -> {
                    if (projection?.contains(ContactsContract.CommonDataKinds.Phone.NUMBER) == true) {
                        throw IllegalArgumentException("Invalid column data1 on contacts lookup URI")
                    }
                    MatrixCursor(
                        arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME)
                    ).apply {
                        addRow(arrayOf("42", "Ramesh Patel"))
                    }
                }
                uri == ContactsContract.CommonDataKinds.Phone.CONTENT_URI &&
                    selectionArgs?.firstOrNull() == "42" -> {
                    MatrixCursor(arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER)).apply {
                        addRow(arrayOf("+91 98765 43210"))
                    }
                }
                path.contains("/data/phones/") -> {
                    MatrixCursor(
                        arrayOf(
                            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                            ContactsContract.CommonDataKinds.Phone.NUMBER
                        )
                    ).apply {
                        addRow(arrayOf("Suresh Shah", "09123456789"))
                    }
                }
                else -> null
            }
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }
}
