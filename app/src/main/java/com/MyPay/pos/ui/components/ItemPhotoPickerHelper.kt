package com.MyPay.pos.ui.components

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.MyPay.pos.security.AppPermissionsManager
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private val PhotoAccentBlue = Color(0xFF0A4DA2)

@Stable
class ItemPhotoPickerController internal constructor(
    private val onLaunchCamera: () -> Unit,
    private val onLaunchGallery: () -> Unit
) {
    fun launchCamera() = onLaunchCamera()
    fun launchGallery() = onLaunchGallery()
}

/**
 * Reusable Play-Policy-compliant Camera + Gallery photo picker controller.
 * - Camera: checks & requests [Manifest.permission.CAMERA] at runtime, captures to FileProvider cache URI.
 * - Gallery: uses zero-permission Android Photo Picker ([ActivityResultContracts.PickVisualMedia]),
 *   falling back to zero-permission [ActivityResultContracts.GetContent] for image MIME types on devices without Photo Picker.
 */
@Composable
fun rememberItemPhotoPickerController(
    onPhotoSaved: (String) -> Unit
): ItemPhotoPickerController {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val latestOnPhotoSaved by rememberUpdatedState(onPhotoSaved)

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var showCameraDeniedDialog by remember { mutableStateOf(false) }

    fun handlePickedUri(pickedUri: Uri?, cleanupTempCamera: Boolean = false) {
        if (pickedUri == null) {
            if (cleanupTempCamera) {
                runCatching { pendingCameraFile?.delete() }
                pendingCameraFile = null
                pendingCameraUri = null
            }
            return
        }
        scope.launch {
            val savedPath = persistItemPhotoToInternalStorage(context, pickedUri)
            if (cleanupTempCamera) {
                runCatching { pendingCameraFile?.delete() }
                pendingCameraFile = null
                pendingCameraUri = null
            }
            if (savedPath != null) {
                latestOnPhotoSaved(savedPath)
            } else {
                Toast.makeText(
                    context,
                    when (strings.code) {
                        "gu" -> "ફોટો સેવ થઈ શક્યો નથી, ફરી પ્રયત્ન કરો"
                        "hi" -> "फोटो सेव नहीं हो सकी, पुनः प्रयास करें"
                        else -> "Could not save photo, please try again"
                    },
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val galleryChooserFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            handlePickedUri(result.data?.data)
        }
    }

    val getContentFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        handlePickedUri(uri)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        handlePickedUri(uri)
    }

    val cameraIntentFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        handlePickedUri(if (result.resultCode == Activity.RESULT_OK) pendingCameraUri else null, cleanupTempCamera = true)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        handlePickedUri(if (success) pendingCameraUri else null, cleanupTempCamera = true)
    }

    fun launchCameraCapture() {
        val uri = try {
            val dir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
            val tempFile = File(dir, "cam_${System.currentTimeMillis()}.jpg")
            val contentUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
            pendingCameraFile = tempFile
            pendingCameraUri = contentUri
            contentUri
        } catch (err: Throwable) {
            runCatching { pendingCameraFile?.delete() }
            pendingCameraFile = null
            pendingCameraUri = null
            Toast.makeText(
                context,
                when (strings.code) {
                    "gu" -> "કેમેરા ખોલી શકાયો નથી (${err.javaClass.simpleName})"
                    "hi" -> "कैमरा नहीं खुल सका (${err.javaClass.simpleName})"
                    else -> "Unable to open camera (${err.javaClass.simpleName})"
                },
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        try {
            takePictureLauncher.launch(uri)
        } catch (_: Throwable) {
            try {
                val captureIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                    putExtra(MediaStore.EXTRA_OUTPUT, uri)
                    addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                cameraIntentFallbackLauncher.launch(captureIntent)
            } catch (err: Throwable) {
                runCatching { pendingCameraFile?.delete() }
                pendingCameraFile = null
                pendingCameraUri = null
                Toast.makeText(
                    context,
                    when (strings.code) {
                        "gu" -> "કેમેરા ખોલી શકાયો નથી (${err.javaClass.simpleName})"
                        "hi" -> "कैमरा नहीं खुल सका (${err.javaClass.simpleName})"
                        else -> "Unable to open camera (${err.javaClass.simpleName})"
                    },
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun launchGalleryPicker() {
        launchUniversalGalleryPicker(
            launchPhotoPicker = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            launchGetContent = {
                getContentFallbackLauncher.launch("image/*")
            },
            launchChooser = { chooserIntent ->
                galleryChooserFallbackLauncher.launch(chooserIntent)
            },
            onAllFailed = { err ->
                Toast.makeText(
                    context,
                    when (strings.code) {
                        "gu" -> "ગેલેરી ખોલી શકાઈ નથી (${err.javaClass.simpleName})"
                        "hi" -> "गैलरी नहीं खुल सकी (${err.javaClass.simpleName})"
                        else -> "Unable to open gallery (${err.javaClass.simpleName})"
                    },
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted: Boolean ->
        if (granted) {
            launchCameraCapture()
        } else {
            showCameraDeniedDialog = true
        }
    }

    if (showCameraDeniedDialog) {
        SafeModalCardDialog(
            onDismissRequest = { showCameraDeniedDialog = false },
            maxWidth = 500.dp
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("camera_permission_denied_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = when (strings.code) {
                            "gu" -> "કેમેરા પરમિશન જરૂરી છે"
                            "hi" -> "कैमरा परमिशन जरूरी है"
                            else -> "Camera Permission Required"
                        },
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = PhotoAccentBlue
                    )
                    Text(
                        text = when (strings.code) {
                            "gu" -> "આઇટમનો સીધો ફોટો પાડવા માટે Settings માંથી Camera પરમિશન ચાલુ કરો, અથવા ગેલેરીમાંથી ફોટો પસંદ કરો."
                            "hi" -> "आइटम की सीधी फोटो खींचने के लिए Settings में Camera परमिशन चालू करें, या गैलरी से फोटो चुनें।"
                            else -> "Enable Camera permission in App Settings to capture item photos directly, or choose an image from Gallery."
                        },
                        fontSize = 13.sp,
                        color = TextSecondary,
                        lineHeight = 18.sp
                    )
                    Button(
                        onClick = {
                            showCameraDeniedDialog = false
                            AppPermissionsManager.openAppSettings(context)
                        },
                        colors = appFilledButtonColors(PhotoAccentBlue),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("camera_denied_open_settings_button")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when (strings.code) {
                                "gu" -> "App Settings ખોલો"
                                "hi" -> "App Settings खोलें"
                                else -> "Open App Settings"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            showCameraDeniedDialog = false
                            launchGalleryPicker()
                        },
                        colors = appOutlinedButtonColors(PhotoAccentBlue, Color.White),
                        border = BorderStroke(1.2.dp, PhotoAccentBlue),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("camera_denied_use_gallery_button")
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when (strings.code) {
                                "gu" -> "ગેલેરીમાંથી પસંદ કરો"
                                "hi" -> "गैलरी से चुनें"
                                else -> "Choose from Gallery"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(
                        onClick = { showCameraDeniedDialog = false },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(strings.close, color = TextSecondary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    return remember(context) {
        ItemPhotoPickerController(
            onLaunchCamera = {
                if (AppPermissionsManager.hasCameraPermission(context)) {
                    launchCameraCapture()
                } else {
                    try {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    } catch (err: Throwable) {
                        Toast.makeText(
                            context,
                            when (strings.code) {
                                "gu" -> "કેમેરા પરમિશન ખોલી શકાઈ નથી (${err.javaClass.simpleName})"
                                "hi" -> "कैमरा परमिशन नहीं खुल सकी (${err.javaClass.simpleName})"
                                else -> "Unable to request camera permission (${err.javaClass.simpleName})"
                            },
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            },
            onLaunchGallery = {
                launchGalleryPicker()
            }
        )
    }
}

internal fun launchUniversalGalleryPicker(
    launchPhotoPicker: () -> Unit,
    launchGetContent: () -> Unit,
    launchChooser: (Intent) -> Unit,
    onAllFailed: (Throwable) -> Unit
): Boolean {
    try {
        launchPhotoPicker()
        return true
    } catch (_: Throwable) {
        // Fallback to Layer 2: GetContent("image/*")
    }
    try {
        launchGetContent()
        return true
    } catch (_: Throwable) {
        // Fallback to Layer 3: Explicit Intent.createChooser
    }
    try {
        val getContentIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "image/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        launchChooser(Intent.createChooser(getContentIntent, "Select Photo"))
        return true
    } catch (err: Throwable) {
        onAllFailed(err)
        return false
    }
}

@Composable
fun ItemPhotoSourceDialog(
    hasExistingPhoto: Boolean,
    itemTitle: String = "",
    onTakePhoto: () -> Unit,
    onPickGallery: () -> Unit,
    onRemovePhoto: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val hasCameraPerm = AppPermissionsManager.hasCameraPermission(context)

    SafeModalCardDialog(
        onDismissRequest = onDismiss,
        maxWidth = 500.dp
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("item_photo_source_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = when (strings.code) {
                            "gu" -> if (hasExistingPhoto) "આઇટમ ફોટો બદલો" else "આઇટમ ફોટો ઉમેરો"
                            "hi" -> if (hasExistingPhoto) "आइटम फोटो बदलें" else "आइटम फोटो जोड़ें"
                            else -> if (hasExistingPhoto) "Update Item Photo" else "Add Item Photo"
                        },
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = PhotoAccentBlue
                    )
                    if (itemTitle.isNotBlank()) {
                        Text(
                            text = itemTitle,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                    }
                    Text(
                        text = when (strings.code) {
                            "gu" -> if (hasCameraPerm) {
                                "સીધો કેમેરાથી ફોટો પાડો અથવા ગેલેરીમાંથી પસંદ કરો"
                            } else {
                                "કેમેરાથી સીધો ફોટો પાડવા પરમિશન માંગશે; ગેલેરી સીધી ખુલશે"
                            }
                            "hi" -> if (hasCameraPerm) {
                                "सीधे कैमरे से फोटो लें या गैलरी से चुनें"
                            } else {
                                "कैमरे से फोटो लेने पर अनुमति माँगी जाएगी; गैलरी सीधे खुलेगी"
                            }
                            else -> if (hasCameraPerm) {
                                "Capture directly with Camera or choose from Gallery"
                            } else {
                                "Camera will ask permission once; Gallery opens directly"
                            }
                        },
                        fontSize = 11.5.sp,
                        color = TextSecondary,
                        lineHeight = 15.sp
                    )
                }

                Button(
                    onClick = {
                        onDismiss()
                        onTakePhoto()
                    },
                    colors = appFilledButtonColors(PhotoAccentBlue),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("photo_source_camera_button")
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when (strings.code) {
                            "gu" -> "કેમેરાથી ફોટો પાડો"
                            "hi" -> "कैमरे से फोटो लें"
                            else -> "Take Photo (Camera)"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onPickGallery()
                    },
                    colors = appOutlinedButtonColors(PhotoAccentBlue, Color.White),
                    border = BorderStroke(1.2.dp, PhotoAccentBlue),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("photo_source_gallery_button")
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when (strings.code) {
                            "gu" -> "ગેલેરીમાંથી પસંદ કરો"
                            "hi" -> "गैलरी से चुनें"
                            else -> "Choose from Gallery"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }

                if (hasExistingPhoto && onRemovePhoto != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onRemovePhoto()
                        },
                        colors = appOutlinedButtonColors(AlertRedDark, Color.White),
                        border = BorderStroke(1.dp, AlertRedDark.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("photo_source_remove_button")
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when (strings.code) {
                                "gu" -> "ફોટો દૂર કરો"
                                "hi" -> "फोटो हटाएं"
                                else -> "Remove Photo"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(strings.close, color = TextSecondary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * Displays a downsampled item photo thumbnail cleanly in Inventory or Catalog cards.
 * If [photoUri] is blank and [showAddPlaceholderWhenEmpty] is true, displays a crisp
 * 48dp camera placeholder so merchants can add/capture a photo directly.
 */
@Composable
fun ItemThumbnailAvatar(
    photoUri: String,
    contentDescription: String,
    size: Dp = 48.dp,
    showAddPlaceholderWhenEmpty: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = photoUri) {
        value = if (photoUri.isBlank()) null else withContext(Dispatchers.IO) {
            decodeSampledThumbnail(photoUri, reqSizePx = 180)
        }
    }

    if (bitmap == null && !showAddPlaceholderWhenEmpty) return

    val clickMod = if (onClick != null) {
        Modifier.clickable { onClick() }
    } else {
        Modifier
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(if (bitmap != null) Color(0xFFF1F5F9) else Color(0xFFF0FDFA))
            .border(
                width = 1.dp,
                color = if (bitmap != null) Color(0xFFCBD5E1) else BrandTealPrimary.copy(alpha = 0.35f),
                shape = RoundedCornerShape(10.dp)
            )
            .then(clickMod)
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (onClick != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(2.dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(PhotoAccentBlue.copy(alpha = 0.88f))
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
        } else {
            Icon(
                imageVector = Icons.Default.AddAPhoto,
                contentDescription = contentDescription,
                tint = BrandTealPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

internal fun computeInSampleSize(rawWidth: Int, rawHeight: Int, maxDim: Int): Int {
    var inSampleSize = 1
    val safeMax = maxDim.coerceAtLeast(1)
    if (rawHeight > safeMax || rawWidth > safeMax) {
        var halfHeight = rawHeight / 2
        var halfWidth = rawWidth / 2
        while (halfHeight / inSampleSize >= safeMax || halfWidth / inSampleSize >= safeMax) {
            inSampleSize *= 2
        }
    }
    return inSampleSize.coerceAtLeast(1)
}

internal fun decodeSampledThumbnail(filePath: String, reqSizePx: Int = 180): Bitmap? {
    if (filePath.isBlank()) return null
    val file = File(filePath)
    if (!file.exists()) return null
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, reqSizePx)
        }
        BitmapFactory.decodeFile(filePath, decodeOpts)
    } catch (_: Throwable) {
        null
    }
}

/**
 * Memory-safe item image persistence into app-private `filesDir/item_photos/`.
 * Decodes bounds first to prevent OOM on high-resolution camera captures (12MP–48MP+),
 * downscales to max 800px, and writes a compact JPEG.
 */
internal suspend fun persistItemPhotoToInternalStorage(
    context: Context,
    uri: Uri,
    maxDimensionPx: Int = 800
): String? = withContext(Dispatchers.IO) {
    var outFile: File? = null
    try {
        val dir = File(context.filesDir, "item_photos").apply { mkdirs() }
        val targetFile = File(dir, "item_${System.currentTimeMillis()}.jpg")
        outFile = targetFile

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, bounds)
        }

        val decodeOpts = BitmapFactory.Options().apply {
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
            }
        }

        val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOpts)
        } ?: return@withContext null

        val maxSide = maxOf(decoded.width, decoded.height).coerceAtLeast(1)
        val scale = minOf(1f, maxDimensionPx.toFloat() / maxSide.toFloat())
        val finalBmp = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            decoded
        }

        FileOutputStream(targetFile).use { fos ->
            finalBmp.compress(Bitmap.CompressFormat.JPEG, 84, fos)
        }
        if (finalBmp !== decoded) finalBmp.recycle()
        decoded.recycle()
        targetFile.absolutePath
    } catch (_: Throwable) {
        runCatching { outFile?.delete() }
        null
    }
}
