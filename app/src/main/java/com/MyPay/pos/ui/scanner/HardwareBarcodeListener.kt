package com.MyPay.pos.ui.scanner

import android.content.Context
import android.content.res.Configuration
import android.hardware.input.InputManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.ui.components.SafeModalCardDialog
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Pure, deterministic state machine for intercepting plug-and-play external hardware
 * barcode scanners (USB OTG, 2.4GHz wireless dongle, Bluetooth HID) without disrupting
 * normal human keyboard input.
 *
 * Supports:
 * - Rapid keystroke burst detection (inter-keystroke interval < [maxInterKeyMs], default 65ms)
 * - Universal suffix auto-submit: Enter, NumPadEnter, Tab, or '\n' / '\r'
 * - No-suffix scanner auto-submit: [noSuffixDebounceMs] (130ms) debounce when >= 6 rapid chars arrive
 * - Indic & full-width digit normalization to ASCII 0-9 + whitespace/control trimming
 */
class HardwareBarcodeScanBuffer(
    private val maxInterKeyMs: Long = DEFAULT_MAX_INTER_KEY_MS,
    private val noSuffixDebounceMs: Long = DEFAULT_NO_SUFFIX_DEBOUNCE_MS,
    private val minSuffixLength: Int = DEFAULT_MIN_SUFFIX_LENGTH,
    private val minNoSuffixLength: Int = DEFAULT_MIN_NO_SUFFIX_LENGTH,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val scheduleDebounce: ((Long, () -> Unit) -> (() -> Unit))? = null,
    private val onBarcodeScanned: (String) -> Unit
) {
    private val buffer = StringBuilder()
    private var lastCharTimeMs: Long = 0L
    private var rapidIntervalCount: Int = 0
    private var cancelPendingDebounce: (() -> Unit)? = null
    private var suppressNextSuffixKeyUpCode: Int? = null
    private var lastProcessedEventSignature: Long = Long.MIN_VALUE

    /**
     * Handles an Android [AndroidKeyEvent] from either Compose `onPreviewKeyEvent`
     * or `Activity.dispatchKeyEvent`. Deduplicates identical native events.
     */
    fun onNativeKeyEvent(nativeEvent: AndroidKeyEvent, nowMs: Long = clockMs()): Boolean {
        val signature = computeEventSignature(nativeEvent)
        if (signature == lastProcessedEventSignature) {
            return false
        }
        lastProcessedEventSignature = signature

        if (!isExternalHardwareKeyEvent(nativeEvent)) {
            return false
        }

        val keyCode = nativeEvent.keyCode
        val action = nativeEvent.action

        // Swallow matching KeyUp for a suffix key that just submitted a barcode
        if (action == AndroidKeyEvent.ACTION_UP) {
            if (suppressNextSuffixKeyUpCode == keyCode) {
                suppressNextSuffixKeyUpCode = null
                return true
            }
            return false
        }

        if (action != AndroidKeyEvent.ACTION_DOWN) {
            return false
        }

        // Ignore pure modifier keys (Shift, Ctrl, Alt, CapsLock) without breaking rapid burst
        if (isModifierOnlyKey(keyCode)) {
            return false
        }

        // 1. Check universal suffix keys: Enter, NumPadEnter, Tab, or newline char
        val unicodeChar = nativeEvent.unicodeChar
        val isSuffixKey = keyCode == AndroidKeyEvent.KEYCODE_ENTER ||
            keyCode == AndroidKeyEvent.KEYCODE_NUMPAD_ENTER ||
            keyCode == AndroidKeyEvent.KEYCODE_TAB ||
            unicodeChar == '\n'.code ||
            unicodeChar == '\r'.code

        if (isSuffixKey) {
            val elapsed = if (lastCharTimeMs > 0L) nowMs - lastCharTimeMs else Long.MAX_VALUE
            val normalized = normalizeBarcodeInput(buffer.toString())
            val isValidBurst = normalized.length >= minSuffixLength &&
                elapsed <= SUFFIX_GRACE_MS &&
                (rapidIntervalCount >= 1 || normalized.length >= minNoSuffixLength)
            reset()
            return if (isValidBurst) {
                suppressNextSuffixKeyUpCode = keyCode
                onBarcodeScanned(normalized)
                true
            } else {
                false
            }
        }

        // 2. Extract printable character (digits, letters, '-', '_', '.', '/', '+', etc.)
        val ch = resolvePrintableChar(nativeEvent) ?: return false

        val elapsedSinceLast = if (lastCharTimeMs > 0L) nowMs - lastCharTimeMs else Long.MAX_VALUE
        if (buffer.isNotEmpty() && elapsedSinceLast > maxInterKeyMs) {
            // Too slow to be part of the previous burst -> start fresh without blocking human typing
            cancelDebounce()
            buffer.setLength(0)
            rapidIntervalCount = 0
        }

        if (buffer.isNotEmpty() && elapsedSinceLast <= maxInterKeyMs) {
            rapidIntervalCount += 1
        }

        buffer.append(normalizeBarcodeChar(ch))
        lastCharTimeMs = nowMs

        // 3. Schedule 130ms auto-submit debounce for no-suffix scanners once >= 6 rapid chars arrive
        cancelDebounce()
        if (buffer.length >= minNoSuffixLength && rapidIntervalCount >= (minNoSuffixLength - 2)) {
            val expectedLength = buffer.length
            val expectedLastTime = lastCharTimeMs
            scheduleDebounce?.let { scheduler ->
                cancelPendingDebounce = scheduler(noSuffixDebounceMs) {
                    if (buffer.length == expectedLength && lastCharTimeMs == expectedLastTime) {
                        val normalized = normalizeBarcodeInput(buffer.toString())
                        reset()
                        if (normalized.length >= minNoSuffixLength) {
                            onBarcodeScanned(normalized)
                        }
                    }
                }
            }
        }

        // Consume subsequent rapid burst keys so they never pollute unrelated UI controls.
        // The first keystroke (rapidIntervalCount == 0) is left unconsumed so normal human typing
        // in focused text fields works naturally without dropped characters.
        return rapidIntervalCount >= 1
    }

    /**
     * Triggers pending no-suffix submission manually (useful in deterministic non-delayed unit tests).
     */
    fun flushIfNoSuffixReady(nowMs: Long = clockMs()): Boolean {
        if (buffer.length < minNoSuffixLength || rapidIntervalCount < (minNoSuffixLength - 2)) {
            return false
        }
        if (nowMs - lastCharTimeMs < noSuffixDebounceMs) {
            return false
        }
        val normalized = normalizeBarcodeInput(buffer.toString())
        reset()
        if (normalized.length >= minNoSuffixLength) {
            onBarcodeScanned(normalized)
            return true
        }
        return false
    }

    fun reset() {
        cancelDebounce()
        buffer.setLength(0)
        lastCharTimeMs = 0L
        rapidIntervalCount = 0
    }

    private fun cancelDebounce() {
        cancelPendingDebounce?.invoke()
        cancelPendingDebounce = null
    }

    private fun computeEventSignature(event: AndroidKeyEvent): Long {
        // Combine eventTime, keyCode, action, repeatCount & deviceId for exact deduplication
        return (event.eventTime shl 20) xor
            (event.keyCode.toLong() shl 8) xor
            (event.action.toLong() shl 4) xor
            (event.deviceId.toLong() and 0xF)
    }

    companion object {
        const val DEFAULT_MAX_INTER_KEY_MS = 65L
        const val DEFAULT_NO_SUFFIX_DEBOUNCE_MS = 130L
        const val DEFAULT_MIN_SUFFIX_LENGTH = 3
        const val DEFAULT_MIN_NO_SUFFIX_LENGTH = 6
        private const val SUFFIX_GRACE_MS = 260L

        /**
         * Returns true when [nativeEvent] originates from a physical/external HID device
         * (USB OTG, 2.4GHz wireless dongle, or Bluetooth HID barcode scanner) rather than
         * the on-screen virtual software keyboard.
         */
        fun isExternalHardwareKeyEvent(nativeEvent: AndroidKeyEvent): Boolean {
            val deviceId = nativeEvent.deviceId
            if (deviceId <= 0 || deviceId == KeyCharacterMap.VIRTUAL_KEYBOARD) {
                return false
            }
            val device = runCatching { InputDevice.getDevice(deviceId) }.getOrNull()
            return device == null || !device.isVirtual
        }

        private fun isModifierOnlyKey(keyCode: Int): Boolean {
            return keyCode == AndroidKeyEvent.KEYCODE_SHIFT_LEFT ||
                keyCode == AndroidKeyEvent.KEYCODE_SHIFT_RIGHT ||
                keyCode == AndroidKeyEvent.KEYCODE_CTRL_LEFT ||
                keyCode == AndroidKeyEvent.KEYCODE_CTRL_RIGHT ||
                keyCode == AndroidKeyEvent.KEYCODE_ALT_LEFT ||
                keyCode == AndroidKeyEvent.KEYCODE_ALT_RIGHT ||
                keyCode == AndroidKeyEvent.KEYCODE_CAPS_LOCK ||
                keyCode == AndroidKeyEvent.KEYCODE_META_LEFT ||
                keyCode == AndroidKeyEvent.KEYCODE_META_RIGHT ||
                keyCode == AndroidKeyEvent.KEYCODE_NUM_LOCK ||
                keyCode == AndroidKeyEvent.KEYCODE_FUNCTION
        }

        private fun resolvePrintableChar(event: AndroidKeyEvent): Char? {
            val uni = event.unicodeChar
            if (uni != 0 && !Character.isISOControl(uni)) {
                return uni.toChar()
            }
            // Fallback for key events where unicodeChar isn't populated (e.g. synthetic numpad/digit keycodes)
            val keyCode = event.keyCode
            return when {
                keyCode in AndroidKeyEvent.KEYCODE_0..AndroidKeyEvent.KEYCODE_9 ->
                    ('0'.code + (keyCode - AndroidKeyEvent.KEYCODE_0)).toChar()
                keyCode in AndroidKeyEvent.KEYCODE_NUMPAD_0..AndroidKeyEvent.KEYCODE_NUMPAD_9 ->
                    ('0'.code + (keyCode - AndroidKeyEvent.KEYCODE_NUMPAD_0)).toChar()
                keyCode in AndroidKeyEvent.KEYCODE_A..AndroidKeyEvent.KEYCODE_Z -> {
                    val base = if (event.isShiftPressed) 'A'.code else 'a'.code
                    (base + (keyCode - AndroidKeyEvent.KEYCODE_A)).toChar()
                }
                keyCode == AndroidKeyEvent.KEYCODE_MINUS || keyCode == AndroidKeyEvent.KEYCODE_NUMPAD_SUBTRACT -> '-'
                keyCode == AndroidKeyEvent.KEYCODE_PERIOD || keyCode == AndroidKeyEvent.KEYCODE_NUMPAD_DOT -> '.'
                keyCode == AndroidKeyEvent.KEYCODE_SLASH || keyCode == AndroidKeyEvent.KEYCODE_NUMPAD_DIVIDE -> '/'
                keyCode == AndroidKeyEvent.KEYCODE_PLUS || keyCode == AndroidKeyEvent.KEYCODE_NUMPAD_ADD -> '+'
                else -> null
            }
        }

        private fun normalizeBarcodeChar(ch: Char): Char {
            return when (ch) {
                in '\u0AE6'..'\u0AEF' -> ('0'.code + (ch.code - '\u0AE6'.code)).toChar() // Gujarati
                in '\u0966'..'\u096F' -> ('0'.code + (ch.code - '\u0966'.code)).toChar() // Devanagari
                in '\u0660'..'\u0669' -> ('0'.code + (ch.code - '\u0660'.code)).toChar() // Arabic-Indic
                in '\uFF10'..'\uFF19' -> ('0'.code + (ch.code - '\uFF10'.code)).toChar() // Full-width
                else -> ch
            }
        }

        /**
         * Normalizes any Indic / full-width digits to ASCII `0-9`, strips control/invisible chars,
         * and trims surrounding whitespace.
         */
        fun normalizeBarcodeInput(raw: String): String {
            if (raw.isEmpty()) return ""
            val sb = StringBuilder(raw.length)
            for (ch in raw.toEnglishDigits()) {
                val mapped = normalizeBarcodeChar(ch)
                if (mapped.code in 0x20..0x7E) {
                    sb.append(mapped)
                }
            }
            return sb.toString().trim()
        }

        /**
         * Matches a scanned code against a list of [ProductItem]s by normalized `barcode` first,
         * then by normalized `itemCode` (SKU).
         */
        fun findMatchingProduct(products: List<ProductItem>, rawCode: String): ProductItem? {
            val clean = normalizeBarcodeInput(rawCode)
            if (clean.isBlank()) return null
            return products.firstOrNull { p ->
                val b = normalizeBarcodeInput(p.barcode)
                b.isNotBlank() && b.equals(clean, ignoreCase = true)
            } ?: products.firstOrNull { p ->
                val sku = normalizeBarcodeInput(p.itemCode)
                sku.isNotBlank() && sku.equals(clean, ignoreCase = true)
            }
        }
    }
}

/**
 * Activity-level dispatch fallback so hardware barcode scans work even when NO Compose
 * control inside the active screen or modal currently holds input focus.
 */
object HardwareBarcodeDispatchBus {
    private val listeners = CopyOnWriteArrayList<(AndroidKeyEvent) -> Boolean>()

    fun register(listener: (AndroidKeyEvent) -> Boolean) {
        listeners.remove(listener)
        listeners.add(listener)
    }

    fun unregister(listener: (AndroidKeyEvent) -> Boolean) {
        listeners.remove(listener)
    }

    /**
     * Dispatches to the topmost active listener (LIFO order so open modals/dialogs intercept first).
     */
    fun dispatch(event: AndroidKeyEvent): Boolean {
        if (!HardwareBarcodeScanBuffer.isExternalHardwareKeyEvent(event)) return false
        val snapshot = listeners.toList()
        for (i in snapshot.indices.reversed()) {
            if (snapshot[i].invoke(event)) {
                return true
            }
        }
        return false
    }
}

/**
 * Reusable Jetpack Compose modifier that captures plug-and-play external hardware barcode scans
 * (USB OTG, 2.4GHz wireless dongle, Bluetooth HID) at the screen/modal root level via
 * `onPreviewKeyEvent` AND Activity fallback dispatch — working even when the search field
 * does NOT have focus.
 */
fun Modifier.captureHardwareBarcodeScans(
    enabled: Boolean = true,
    maxInterKeyMs: Long = HardwareBarcodeScanBuffer.DEFAULT_MAX_INTER_KEY_MS,
    noSuffixDebounceMs: Long = HardwareBarcodeScanBuffer.DEFAULT_NO_SUFFIX_DEBOUNCE_MS,
    onBarcodeScanned: (String) -> Unit
): Modifier = composed {
    val coroutineScope = rememberCoroutineScope()
    val currentEnabled by rememberUpdatedState(enabled)
    val currentCallback by rememberUpdatedState(onBarcodeScanned)

    val buffer = remember(maxInterKeyMs, noSuffixDebounceMs, coroutineScope) {
        HardwareBarcodeScanBuffer(
            maxInterKeyMs = maxInterKeyMs,
            noSuffixDebounceMs = noSuffixDebounceMs,
            scheduleDebounce = { delayMs, action ->
                val job: Job = coroutineScope.launch {
                    delay(delayMs)
                    action()
                }
                val cancelDebounce: () -> Unit = { job.cancel() }
                cancelDebounce
            },
            onBarcodeScanned = { code ->
                if (currentEnabled) {
                    currentCallback(code)
                }
            }
        )
    }

    DisposableEffect(buffer, enabled) {
        val busListener: (AndroidKeyEvent) -> Boolean = { nativeEvent ->
            if (currentEnabled) {
                buffer.onNativeKeyEvent(nativeEvent)
            } else {
                false
            }
        }
        if (enabled) {
            HardwareBarcodeDispatchBus.register(busListener)
        }
        onDispose {
            HardwareBarcodeDispatchBus.unregister(busListener)
            buffer.reset()
        }
    }

    this.onPreviewKeyEvent { composeKeyEvent ->
        if (!currentEnabled) {
            false
        } else {
            buffer.onNativeKeyEvent(composeKeyEvent.nativeKeyEvent)
        }
    }
}

/**
 * Detects whether an external hardware keyboard / barcode scanner (USB OTG, 2.4GHz dongle,
 * or Bluetooth HID) is currently connected, updating live via [InputManager.InputDeviceListener].
 */
@Composable
fun rememberHardwareScannerConnected(overrideValue: Boolean? = null): Boolean {
    if (overrideValue != null) return overrideValue
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val configHasHardwareKeyboard = configuration.keyboard != Configuration.KEYBOARD_NOKEYS

    var inputManagerHasScanner by remember {
        mutableStateOf(hasConnectedExternalHidKeyboard(context))
    }

    DisposableEffect(context) {
        val inputManager = runCatching {
            context.getSystemService(Context.INPUT_SERVICE) as? InputManager
        }.getOrNull()

        val refresh: () -> Unit = {
            inputManagerHasScanner = hasConnectedExternalHidKeyboard(context)
        }
        refresh()

        val listener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) = refresh()
            override fun onInputDeviceRemoved(deviceId: Int) = refresh()
            override fun onInputDeviceChanged(deviceId: Int) = refresh()
        }

        if (inputManager != null) {
            runCatching {
                inputManager.registerInputDeviceListener(listener, Handler(Looper.getMainLooper()))
            }
        }

        onDispose {
            if (inputManager != null) {
                runCatching { inputManager.unregisterInputDeviceListener(listener) }
            }
        }
    }

    return configHasHardwareKeyboard || inputManagerHasScanner
}

fun hasConnectedExternalHidKeyboard(context: Context): Boolean {
    val inputManager = runCatching {
        context.getSystemService(Context.INPUT_SERVICE) as? InputManager
    }.getOrNull() ?: return false
    val ids = runCatching { inputManager.inputDeviceIds }.getOrNull() ?: return false
    return ids.any { id ->
        val device = runCatching { inputManager.getInputDevice(id) }.getOrNull() ?: return@any false
        !device.isVirtual &&
            device.id > 0 &&
            (device.sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD &&
            device.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC
    }
}

/**
 * Plays a short, non-blocking confirmation or alert beep for barcode scans.
 * Safe in headless/Robolectric environments.
 */
fun playBarcodeScanBeep(success: Boolean = true) {
    CoroutineScope(Dispatchers.Default).launch {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_MUSIC, if (success) 80 else 70)
            try {
                tone.startTone(
                    if (success) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_NACK,
                    if (success) 110 else 180
                )
                delay(220)
            } finally {
                tone.release()
            }
        }
    }
}

/**
 * Compact green status badge displayed when an external hardware scanner is connected.
 */
@Composable
fun HardwareScannerReadyBadge(
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0xFFDCFCE7),
        border = BorderStroke(1.dp, Color(0xFF86EFAC)),
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                }
            )
            .testTag("hardware_scanner_ready_badge")
    ) {
        Text(
            text = "🔌 Scanner Ready",
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            color = AccentGreenDark,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/**
 * Lightweight "Test Scanner" check dialog where a merchant can scan any packet with their
 * USB OTG / 2.4GHz wireless / Bluetooth HID scanner and immediately confirm detected code.
 */
@Composable
fun HardwareScannerTestDialog(
    isHardwareScannerConnected: Boolean,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    var lastDetectedCode by remember { mutableStateOf("") }
    var lastScanTimeText by remember { mutableStateOf("") }
    var scanCount by remember { mutableIntStateOf(0) }
    val timeFormatter = remember { SimpleDateFormat("hh:mm:ss a", Locale.ENGLISH) }

    SafeModalCardDialog(
        onDismissRequest = onDismiss,
        maxWidth = 460.dp
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.8.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .captureHardwareBarcodeScans(
                    enabled = true,
                    onBarcodeScanned = { scanned ->
                        lastDetectedCode = scanned
                        lastScanTimeText = timeFormatter.format(Date())
                        scanCount += 1
                        playBarcodeScanBeep(success = true)
                    }
                )
                .testTag("hardware_scanner_test_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(BrandTealPrimary.copy(alpha = 0.14f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = null,
                            tint = BrandTealDark,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Test Hardware Scanner",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = BrandTealDark
                        )
                        Text(
                            text = "USB OTG • 2.4GHz Wireless • Bluetooth HID",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.close,
                            tint = TextSecondary
                        )
                    }
                }

                // Connection status strip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isHardwareScannerConnected) Color(0xFFDCFCE7) else Color(0xFFF1F5F9),
                    border = BorderStroke(
                        1.dp,
                        if (isHardwareScannerConnected) Color(0xFF86EFAC) else Color(0xFFCBD5E1)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isHardwareScannerConnected) Icons.Default.CheckCircle else Icons.Default.Usb,
                            contentDescription = null,
                            tint = if (isHardwareScannerConnected) AccentGreenDark else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isHardwareScannerConnected) {
                                "🔌 Scanner Ready — Scan any packet barcode now"
                            } else {
                                "Plug in USB / Bluetooth HID scanner & scan any packet to test"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isHardwareScannerConnected) AccentGreenDark else TextPrimary
                        )
                    }
                }

                // Live detected code box
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(
                        1.5.dp,
                        if (lastDetectedCode.isNotBlank()) BrandTealPrimary else Color(0xFFE2E8F0)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (lastDetectedCode.isNotBlank()) "DETECTED BARCODE" else "WAITING FOR SCAN...",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                            color = if (lastDetectedCode.isNotBlank()) BrandTealDark else TextSecondary
                        )
                        Text(
                            text = lastDetectedCode.ifBlank { "— — — — — —" },
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            color = if (lastDetectedCode.isNotBlank()) TextPrimary else Color(0xFF94A3B8),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("scanner_test_detected_code")
                        )
                        if (lastDetectedCode.isNotBlank()) {
                            Text(
                                text = "Scans: $scanCount • Length: ${lastDetectedCode.length} • $lastScanTimeText".toEnglishDigits(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentGreenDark
                            )
                        } else {
                            Text(
                                text = "Supports Enter, Tab & No-Suffix scanners automatically",
                                fontSize = 11.sp,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (lastDetectedCode.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                lastDetectedCode = ""
                                lastScanTimeText = ""
                                scanCount = 0
                            },
                            colors = appOutlinedButtonColors(contentColor = TextPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("scanner_test_clear_button")
                        ) {
                            Text("Clear", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                    Button(
                        onClick = onDismiss,
                        colors = appFilledButtonColors(containerColor = BrandTealPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 48.dp)
                            .testTag("scanner_test_close_button")
                    ) {
                        Text(strings.close, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color.White)
                    }
                }
            }
        }
    }
}
