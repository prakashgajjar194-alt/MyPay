package com.MyPay.pos

import android.os.Looper
import android.view.KeyCharacterMap
import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.MyPay.pos.data.model.CartItem
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.ui.components.AppOverlayHostLayer
import com.MyPay.pos.ui.components.AppOverlayHostState
import com.MyPay.pos.ui.components.LocalAppOverlayHost
import com.MyPay.pos.ui.components.PosSellModal
import com.MyPay.pos.ui.localization.AppLocalization
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.scanner.HardwareBarcodeDispatchBus
import com.MyPay.pos.ui.scanner.HardwareBarcodeScanBuffer
import com.MyPay.pos.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class HardwareBarcodeScannerRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun keyCodeForChar(ch: Char): Int {
        return when (ch) {
            in '0'..'9' -> KeyEvent.KEYCODE_0 + (ch - '0')
            in 'A'..'Z' -> KeyEvent.KEYCODE_A + (ch - 'A')
            in 'a'..'z' -> KeyEvent.KEYCODE_A + (ch - 'a')
            '-' -> KeyEvent.KEYCODE_MINUS
            '.' -> KeyEvent.KEYCODE_PERIOD
            '/' -> KeyEvent.KEYCODE_SLASH
            '+' -> KeyEvent.KEYCODE_PLUS
            else -> KeyEvent.KEYCODE_UNKNOWN
        }
    }

    private fun buildHardwareKeyEvent(
        keyCode: Int,
        action: Int = KeyEvent.ACTION_DOWN,
        eventTime: Long,
        deviceId: Int = 7,
        metaState: Int = 0
    ): KeyEvent {
        return KeyEvent(
            eventTime,
            eventTime,
            action,
            keyCode,
            0,
            metaState,
            deviceId,
            0
        )
    }

    private fun dispatchBurstToBus(
        code: String,
        suffixKeyCode: Int? = KeyEvent.KEYCODE_ENTER,
        deviceId: Int = 7,
        startTimeMs: Long = System.currentTimeMillis()
    ) {
        var t = startTimeMs
        for (ch in code) {
            val kc = keyCodeForChar(ch)
            val meta = if (ch in 'A'..'Z') KeyEvent.META_SHIFT_ON else 0
            HardwareBarcodeDispatchBus.dispatch(
                buildHardwareKeyEvent(kc, KeyEvent.ACTION_DOWN, eventTime = t, deviceId = deviceId, metaState = meta)
            )
            HardwareBarcodeDispatchBus.dispatch(
                buildHardwareKeyEvent(kc, KeyEvent.ACTION_UP, eventTime = t + 2L, deviceId = deviceId, metaState = meta)
            )
            t += 12L
        }
        if (suffixKeyCode != null) {
            HardwareBarcodeDispatchBus.dispatch(
                buildHardwareKeyEvent(suffixKeyCode, KeyEvent.ACTION_DOWN, eventTime = t, deviceId = deviceId)
            )
            HardwareBarcodeDispatchBus.dispatch(
                buildHardwareKeyEvent(suffixKeyCode, KeyEvent.ACTION_UP, eventTime = t + 2L, deviceId = deviceId)
            )
        }
    }

    @Test
    fun `buffer handles Enter Tab NumPadEnter no-suffix timeout Indic digits and ignores slow human typing`() {
        var fakeClockMs = 1_000L
        val received = mutableListOf<String>()
        var pendingDebounceAction: (() -> Unit)? = null
        var lastScheduledDelayMs = 0L

        val buffer = HardwareBarcodeScanBuffer(
            clockMs = { fakeClockMs },
            scheduleDebounce = { delayMs, action ->
                lastScheduledDelayMs = delayMs
                pendingDebounceAction = action
                {
                    if (pendingDebounceAction === action) {
                        pendingDebounceAction = null
                    }
                }
            },
            onBarcodeScanned = { received.add(it) }
        )

        fun feedRapid(code: String, suffixKeyCode: Int?, stepMs: Long = 10L, deviceId: Int = 7) {
            for (ch in code) {
                val kc = keyCodeForChar(ch)
                val meta = if (ch in 'A'..'Z') KeyEvent.META_SHIFT_ON else 0
                buffer.onNativeKeyEvent(
                    buildHardwareKeyEvent(kc, KeyEvent.ACTION_DOWN, eventTime = fakeClockMs, deviceId = deviceId, metaState = meta),
                    nowMs = fakeClockMs
                )
                buffer.onNativeKeyEvent(
                    buildHardwareKeyEvent(kc, KeyEvent.ACTION_UP, eventTime = fakeClockMs + 2L, deviceId = deviceId, metaState = meta),
                    nowMs = fakeClockMs + 2L
                )
                fakeClockMs += stepMs
            }
            if (suffixKeyCode != null) {
                val consumed = buffer.onNativeKeyEvent(
                    buildHardwareKeyEvent(suffixKeyCode, KeyEvent.ACTION_DOWN, eventTime = fakeClockMs, deviceId = deviceId),
                    nowMs = fakeClockMs
                )
                assertTrue("Suffix key $suffixKeyCode should be consumed for valid rapid burst", consumed)
                buffer.onNativeKeyEvent(
                    buildHardwareKeyEvent(suffixKeyCode, KeyEvent.ACTION_UP, eventTime = fakeClockMs + 2L, deviceId = deviceId),
                    nowMs = fakeClockMs + 2L
                )
                fakeClockMs += 300L
            }
        }

        // 1. Enter suffix
        feedRapid("8901491101837", KeyEvent.KEYCODE_ENTER)
        assertEquals(listOf("8901491101837"), received)

        // 2. NumPadEnter suffix
        feedRapid("8901058851234", KeyEvent.KEYCODE_NUMPAD_ENTER)
        assertEquals(listOf("8901491101837", "8901058851234"), received)

        // 3. Tab suffix
        feedRapid("SKU-4509", KeyEvent.KEYCODE_TAB)
        assertEquals(listOf("8901491101837", "8901058851234", "SKU-4509"), received)

        // 4. No-suffix scanner (>= 6 rapid chars + 130ms debounce auto-submit)
        pendingDebounceAction = null
        feedRapid("8906009561001", suffixKeyCode = null)
        assertEquals("Debounce must be scheduled for 130ms", 130L, lastScheduledDelayMs)
        assertTrue("Debounce callback should be armed", pendingDebounceAction != null)
        fakeClockMs += 135L
        pendingDebounceAction?.invoke()
        assertEquals(
            listOf("8901491101837", "8901058851234", "SKU-4509", "8906009561001"),
            received
        )

        // 5. Indic digits & control chars normalization
        assertEquals("8901491101837", HardwareBarcodeScanBuffer.normalizeBarcodeInput("  ૮૯૦૧૪૯૧૧૦૧૮૩૭\r\n "))
        assertEquals("8901491101837", HardwareBarcodeScanBuffer.normalizeBarcodeInput("८९०१४९११०१८३७\t"))

        // 6. Virtual software keyboard events (deviceId = VIRTUAL_KEYBOARD = -1) must be ignored
        val countBeforeVirtual = received.size
        for (ch in "8901491101837") {
            val handled = buffer.onNativeKeyEvent(
                buildHardwareKeyEvent(
                    keyCodeForChar(ch),
                    KeyEvent.ACTION_DOWN,
                    eventTime = fakeClockMs,
                    deviceId = KeyCharacterMap.VIRTUAL_KEYBOARD
                ),
                nowMs = fakeClockMs
            )
            assertFalse("Virtual keyboard keystrokes must not be intercepted", handled)
            fakeClockMs += 8L
        }
        assertFalse(
            buffer.onNativeKeyEvent(
                buildHardwareKeyEvent(
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.ACTION_DOWN,
                    eventTime = fakeClockMs,
                    deviceId = KeyCharacterMap.VIRTUAL_KEYBOARD
                ),
                nowMs = fakeClockMs
            )
        )
        assertEquals("Virtual keyboard typing must never emit barcode scan", countBeforeVirtual, received.size)

        // 7. Normal slow human typing on an external keyboard (> 65ms inter-keystroke) must NOT be hijacked
        fakeClockMs += 500L
        val countBeforeHuman = received.size
        for (ch in "123456") {
            val consumed = buffer.onNativeKeyEvent(
                buildHardwareKeyEvent(keyCodeForChar(ch), KeyEvent.ACTION_DOWN, eventTime = fakeClockMs, deviceId = 7),
                nowMs = fakeClockMs
            )
            assertFalse("Slow human keystroke '$ch' must not be consumed", consumed)
            fakeClockMs += 120L
        }
        val enterConsumed = buffer.onNativeKeyEvent(
            buildHardwareKeyEvent(KeyEvent.KEYCODE_ENTER, KeyEvent.ACTION_DOWN, eventTime = fakeClockMs, deviceId = 7),
            nowMs = fakeClockMs
        )
        assertFalse("Enter after slow human typing must not be hijacked", enterConsumed)
        assertEquals("Slow human typing must not submit a barcode scan", countBeforeHuman, received.size)
    }

    @Test
    fun `PosSellModal captures unfocused hardware scans increments cart 1 to 2 handles out of stock and unknown barcode CTA`() {
        val sampleProduct = ProductItem(
            id = 42L,
            nameGu = "અમૂલ ગોલ્ડ દૂધ ૫૦૦ મિલી",
            nameEn = "Amul Gold Milk 500ml",
            category = "ડેરી",
            sellPrice = 33.0,
            costPrice = 30.0,
            stock = 2.0,
            unit = "નંગ (Pcs)",
            barcode = "8901262010023"
        )

        var cartState by mutableStateOf<Map<Long, CartItem>>(emptyMap())
        var requestedNewItemBarcode: String? = null
        val guStrings = AppLocalization.forLanguage("gu")

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                CompositionLocalProvider(
                    LocalAppStrings provides guStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PosSellModal(
                            isOpen = true,
                            products = listOf(sampleProduct),
                            cartItems = cartState,
                            hardwareScannerConnectedOverride = true,
                            onAddToCart = { product, delta ->
                                val existing = cartState[product.id]
                                val newQty = ((existing?.quantity ?: 0.0) + delta).coerceAtMost(product.stock)
                                cartState = cartState + (product.id to CartItem(product = product, quantity = newQty))
                            },
                            onRemoveFromCart = { id ->
                                cartState = cartState - id
                            },
                            onProceedUdhar = { _, _, _, _, _ -> },
                            onCompleteSaleDirectly = { _, _, _, _, _, _ -> },
                            onAddNewItemWithBarcode = { code ->
                                requestedNewItemBarcode = code
                            },
                            onDismiss = {}
                        )
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }

        composeRule.waitForIdle()

        // 1. Hardware scanner connected badge is visible
        composeRule.onNodeWithTag("hardware_scanner_ready_badge").assertIsDisplayed()

        // 2. Scan #1 via Enter suffix while search field is NOT focused -> cart goes 0 -> 1
        composeRule.runOnUiThread {
            dispatchBurstToBus("8901262010023", suffixKeyCode = KeyEvent.KEYCODE_ENTER, startTimeMs = 10_000L)
        }
        composeRule.waitForIdle()
        assertEquals(1.0, cartState[sampleProduct.id]?.quantity ?: 0.0, 0.001)
        composeRule.onNodeWithTag("hardware_scan_feedback_banner").assertIsDisplayed()
        composeRule.onNodeWithText("+1 ઉમેરાયું", substring = true).assertIsDisplayed()

        // 3. Scan #2 via Tab suffix -> multi-packet increment 1 -> 2
        composeRule.runOnUiThread {
            dispatchBurstToBus("8901262010023", suffixKeyCode = KeyEvent.KEYCODE_TAB, startTimeMs = 12_000L)
        }
        composeRule.waitForIdle()
        assertEquals(2.0, cartState[sampleProduct.id]?.quantity ?: 0.0, 0.001)

        // 4. Scan #3 via NO-SUFFIX scanner (130ms auto-submit debounce) -> stock capped at 2 & shows out-of-stock message
        composeRule.runOnUiThread {
            dispatchBurstToBus("8901262010023", suffixKeyCode = null, startTimeMs = 14_000L)
        }
        // Advance Compose clock + main looper past the 130ms debounce window
        composeRule.mainClock.advanceTimeBy(250L)
        Thread.sleep(180L)
        shadowOf(Looper.getMainLooper()).idle()
        composeRule.waitForIdle()

        assertEquals("Cart quantity must not exceed stock of 2.0", 2.0, cartState[sampleProduct.id]?.quantity ?: 0.0, 0.001)
        composeRule.onNodeWithTag("hardware_scan_feedback_banner").assertIsDisplayed()
        composeRule.onNodeWithText("સ્ટોક પૂરો થઈ ગયો છે", substring = true).assertIsDisplayed()

        // 5. Scan an unknown barcode -> shows not-found banner + quick CTA to add new item with barcode pre-filled
        composeRule.runOnUiThread {
            dispatchBurstToBus("8909998887771", suffixKeyCode = KeyEvent.KEYCODE_ENTER, startTimeMs = 16_000L)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hardware_scan_not_found_banner").assertIsDisplayed()
        composeRule.onNodeWithText("8909998887771", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("hardware_scan_add_new_item_button")
            .assertIsDisplayed()
            .assertTextContains("+ આ બારકોડથી નવી આઇટમ ઉમેરો", substring = true)
            .performClick()
        composeRule.waitForIdle()

        assertEquals("8909998887771", requestedNewItemBarcode)
    }

    @Test
    fun `Test Scanner dialog displays live hardware barcode scan without altering cart`() {
        val sampleProduct = ProductItem(
            id = 55L,
            nameGu = "પારલે જી બિસ્કિટ",
            nameEn = "Parle-G Biscuit",
            category = "નાસ્તો",
            sellPrice = 10.0,
            costPrice = 8.0,
            stock = 50.0,
            unit = "નંગ (Pcs)",
            barcode = "8901719110016"
        )
        var cartState by mutableStateOf<Map<Long, CartItem>>(emptyMap())
        val enStrings = AppLocalization.forLanguage("en")

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                CompositionLocalProvider(
                    LocalAppStrings provides enStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PosSellModal(
                            isOpen = true,
                            products = listOf(sampleProduct),
                            cartItems = cartState,
                            hardwareScannerConnectedOverride = true,
                            onAddToCart = { product, delta ->
                                val existing = cartState[product.id]
                                val newQty = (existing?.quantity ?: 0.0) + delta
                                cartState = cartState + (product.id to CartItem(product = product, quantity = newQty))
                            },
                            onRemoveFromCart = { id -> cartState = cartState - id },
                            onProceedUdhar = { _, _, _, _, _ -> },
                            onCompleteSaleDirectly = { _, _, _, _, _, _ -> },
                            onDismiss = {}
                        )
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }

        composeRule.waitForIdle()

        // Open Scanner Menu -> Test Scanner
        composeRule.onNodeWithTag("sell_modal_scanner_menu_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("open_test_scanner_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.waitUntil(3_000L) {
            composeRule.onAllNodesWithTag("hardware_scanner_test_dialog")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("hardware_scanner_test_dialog").assertIsDisplayed()

        // Dispatch a hardware scan while Test Scanner dialog is open
        composeRule.runOnUiThread {
            dispatchBurstToBus("8901719110016", suffixKeyCode = KeyEvent.KEYCODE_ENTER, startTimeMs = 25_000L)
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("scanner_test_detected_code")
            .assertIsDisplayed()
            .assertTextContains("8901719110016", substring = true)
        assertTrue(
            "Scanning inside Test Scanner dialog must NOT accidentally add items to the active cart",
            cartState.isEmpty()
        )
    }
}
