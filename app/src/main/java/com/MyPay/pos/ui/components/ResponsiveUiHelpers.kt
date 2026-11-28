package com.MyPay.pos.ui.components

import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat

/**
 * Shared DialogProperties retained for lightweight dialogs that still use Dialog().
 */
val ResponsiveDialogProperties = DialogProperties(
    usePlatformDefaultWidth = false,
    decorFitsSystemWindows = false
)

/**
 * Balanced content padding for primary/secondary buttons on compact 320dp–360dp screens
 * as well as larger displays and enlarged system font scales.
 */
val ResponsiveButtonContentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)

/**
 * Activity-scoped root overlay registry hosted inside MainActivity's own Window.
 *
 * Rendering modals inside MainActivity's own Window (instead of separate Compose Dialog windows)
 * guarantees that `WindowInsets.safeDrawing` ALWAYS receives exact Status Bar, Display Cutout,
 * 3-Button / Gesture Navigation Bar, and IME Keyboard insets on BOTH Android 15/16 Edge-to-Edge
 * devices AND Android 7–14 standard/simple navigation devices.
 */
@Stable
class AppOverlayHostState {
    internal data class OverlayEntry(
        val key: Any,
        val content: @Composable () -> Unit
    )

    internal val entries = mutableStateListOf<OverlayEntry>()

    fun upsert(key: Any, content: @Composable () -> Unit) {
        val index = entries.indexOfFirst { it.key === key }
        if (index >= 0) {
            entries[index] = OverlayEntry(key, content)
        } else {
            entries.add(OverlayEntry(key, content))
        }
    }

    fun remove(key: Any) {
        entries.removeAll { it.key === key }
    }
}

val LocalAppOverlayHost = staticCompositionLocalOf<AppOverlayHostState?> { null }

/**
 * Top-most overlay layer rendered inside MainActivity's root Box (above Scaffold, TopAppBar,
 * and BottomNavBar) within the Activity's own window.
 */
@Composable
fun AppOverlayHostLayer(
    state: AppOverlayHostState,
    modifier: Modifier = Modifier
) {
    if (state.entries.isEmpty()) return
    Box(modifier = modifier.fillMaxSize()) {
        state.entries.forEach { entry ->
            key(entry.key) {
                entry.content()
            }
        }
    }
}

/**
 * Explicitly configures an Android Dialog Window for edge-to-edge WindowInsets (used only by
 * legacy Dialog callers and standalone test fallback when LocalAppOverlayHost is absent).
 */
@Composable
fun ConfigureEdgeToEdgeDialogWindow() {
    val view = LocalView.current
    SideEffect {
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        runCatching {
            WindowCompat.setDecorFitsSystemWindows(dialogWindow, false)
            dialogWindow.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            @Suppress("DEPRECATION")
            dialogWindow.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
    }
}

/**
 * In-Activity modal overlay rendered inside MainActivity's own window via [LocalAppOverlayHost].
 *
 * - Never creates a separate Android Dialog Window in production (`LocalAppOverlayHost.current != null`),
 *   eliminating Android 15/16 edge-to-edge navigation-bar clipping and IME keyboard overlap.
 * - Uses `WindowInsets.safeDrawing` (status bar + cutout + 3-button/gesture nav bar + IME keyboard)
 *   so every header and pinned bottom action bar stays 100% visible across API 24–36.
 * - Handles hardware/gesture Back press via [BackHandler].
 * - Gracefully falls back to an edge-to-edge Dialog ONLY in isolated unit/Robolectric tests where
 *   no [LocalAppOverlayHost] is provided above a standalone composable.
 */
@Composable
fun SafeAppModalOverlay(
    onDismiss: () -> Unit,
    isFullScreen: Boolean = false,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = !isFullScreen,
    maxWidth: Dp = 600.dp,
    horizontalPadding: Dp = if (isFullScreen) 0.dp else 10.dp,
    verticalPadding: Dp = if (isFullScreen) 0.dp else 8.dp,
    scrimColor: Color = if (isFullScreen) Color.White else Color.Black.copy(alpha = 0.55f),
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit
) {
    val overlayHost = LocalAppOverlayHost.current
    val overlayKey = remember { Any() }

    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentIsFullScreen by rememberUpdatedState(isFullScreen)
    val currentDismissOnBackPress by rememberUpdatedState(dismissOnBackPress)
    val currentDismissOnClickOutside by rememberUpdatedState(dismissOnClickOutside)
    val currentMaxWidth by rememberUpdatedState(maxWidth)
    val currentHorizontalPadding by rememberUpdatedState(horizontalPadding)
    val currentVerticalPadding by rememberUpdatedState(verticalPadding)
    val currentScrimColor by rememberUpdatedState(scrimColor)
    val currentContentAlignment by rememberUpdatedState(contentAlignment)
    val currentContent by rememberUpdatedState(content)

    val overlayBody: @Composable () -> Unit = remember {
        {
            SafeAppModalOverlayBody(
                onDismiss = { currentOnDismiss() },
                isFullScreen = currentIsFullScreen,
                dismissOnBackPress = currentDismissOnBackPress,
                dismissOnClickOutside = currentDismissOnClickOutside,
                maxWidth = currentMaxWidth,
                horizontalPadding = currentHorizontalPadding,
                verticalPadding = currentVerticalPadding,
                scrimColor = currentScrimColor,
                contentAlignment = currentContentAlignment,
                content = { currentContent() }
            )
        }
    }

    if (overlayHost != null) {
        DisposableEffect(overlayHost, overlayKey) {
            overlayHost.upsert(overlayKey, overlayBody)
            onDispose {
                overlayHost.remove(overlayKey)
            }
        }
    } else {
        // Standalone test fallback when composable is rendered outside MainActivity / VyaparPosApp
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(
                dismissOnBackPress = dismissOnBackPress,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            ConfigureEdgeToEdgeDialogWindow()
            overlayBody()
        }
    }
}

@Composable
private fun SafeAppModalOverlayBody(
    onDismiss: () -> Unit,
    isFullScreen: Boolean,
    dismissOnBackPress: Boolean,
    dismissOnClickOutside: Boolean,
    maxWidth: Dp,
    horizontalPadding: Dp,
    verticalPadding: Dp,
    scrimColor: Color,
    contentAlignment: Alignment,
    content: @Composable BoxScope.() -> Unit
) {
    BackHandler(enabled = dismissOnBackPress) {
        onDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(500f)
            .background(scrimColor)
            .pointerInput(dismissOnClickOutside, onDismiss) {
                detectTapGestures(
                    onTap = {
                        if (dismissOnClickOutside) {
                            onDismiss()
                        }
                    }
                )
            }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        contentAlignment = contentAlignment
    ) {
        val innerModifier = if (isFullScreen) {
            Modifier
                .widthIn(max = maxWidth)
                .fillMaxSize()
        } else {
            Modifier
                .widthIn(max = maxWidth)
                .fillMaxWidth()
        }

        Box(
            modifier = innerModifier.pointerInput(Unit) {
                detectTapGestures { /* absorb taps inside modal content */ }
            },
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

/**
 * Full-screen in-Activity modal overlay (delegates to [SafeAppModalOverlay]).
 */
@Composable
fun SafeResponsiveDialog(
    onDismissRequest: () -> Unit,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = false,
    contentAlignment: Alignment = Alignment.Center,
    scrimColor: Color = Color.White,
    content: @Composable BoxScope.() -> Unit
) {
    SafeAppModalOverlay(
        onDismiss = onDismissRequest,
        isFullScreen = true,
        dismissOnBackPress = dismissOnBackPress,
        dismissOnClickOutside = dismissOnClickOutside,
        scrimColor = scrimColor,
        contentAlignment = contentAlignment,
        content = content
    )
}

/**
 * Sheet/card in-Activity modal overlay (delegates to [SafeAppModalOverlay]).
 */
@Composable
fun SafeModalCardDialog(
    onDismissRequest: () -> Unit,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    maxWidth: Dp = 600.dp,
    horizontalPadding: Dp = 10.dp,
    verticalPadding: Dp = 8.dp,
    content: @Composable BoxScope.() -> Unit
) {
    SafeAppModalOverlay(
        onDismiss = onDismissRequest,
        isFullScreen = false,
        dismissOnBackPress = dismissOnBackPress,
        dismissOnClickOutside = dismissOnClickOutside,
        maxWidth = maxWidth,
        horizontalPadding = horizontalPadding,
        verticalPadding = verticalPadding,
        scrimColor = Color.Black.copy(alpha = 0.55f),
        content = content
    )
}

/**
 * Legacy helper for any remaining Dialog(...) callers across screens:
 * applies edge-to-edge Window configuration and `WindowInsets.safeDrawing` padding.
 */
@Composable
fun ResponsiveDialogContainer(
    maxWidth: Dp = 600.dp,
    horizontalPadding: Dp = 10.dp,
    verticalPadding: Dp = 8.dp,
    content: @Composable BoxScope.() -> Unit
) {
    ConfigureEdgeToEdgeDialogWindow()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures { /* absorb taps on card bounds */ }
                },
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}
