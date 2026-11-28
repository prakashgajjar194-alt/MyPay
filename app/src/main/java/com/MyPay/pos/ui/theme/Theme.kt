package com.MyPay.pos.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MenuItemColors
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AppColorScheme = lightColorScheme(
    primary = BrandTealPrimary,
    onPrimary = Color.White,
    primaryContainer = BrandTealLight,
    onPrimaryContainer = BrandTealDark,
    secondary = BusinessSkyBlue,
    onSecondary = Color.White,
    secondaryContainer = BusinessSkyBlueContainer,
    onSecondaryContainer = Color(0xFF0369A1),
    tertiary = AccentGreenSell,
    onTertiary = Color.White,
    tertiaryContainer = AccentGreenBg,
    onTertiaryContainer = AccentGreenDark,
    background = SlateCanvas,
    onBackground = TextPrimary,
    surface = CardSurface,
    onSurface = TextPrimary,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color.White,
    outline = BorderMedium,
    outlineVariant = BorderLight,
    error = AlertRed,
    errorContainer = AlertRedBg,
    onError = Color.White,
    onErrorContainer = AlertRedDark
)

@Composable
fun appOutlinedTextFieldColors(
    accentColor: Color = BrandTealPrimary,
    borderColor: Color = BorderMedium,
    labelAccentColor: Color = BrandTealDark,
    containerColor: Color = Color.White
): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    disabledTextColor = TextSecondary,
    errorTextColor = AlertRedDark,
    focusedContainerColor = containerColor,
    unfocusedContainerColor = containerColor,
    disabledContainerColor = Color(0xFFF1F5F9),
    errorContainerColor = containerColor,
    focusedBorderColor = accentColor,
    unfocusedBorderColor = borderColor,
    disabledBorderColor = BorderLight,
    errorBorderColor = AlertRed,
    focusedLabelColor = labelAccentColor,
    unfocusedLabelColor = TextSecondary,
    disabledLabelColor = TextSecondary,
    errorLabelColor = AlertRedDark,
    focusedPlaceholderColor = TextSecondary,
    unfocusedPlaceholderColor = TextSecondary,
    disabledPlaceholderColor = TextSecondary,
    focusedLeadingIconColor = accentColor,
    unfocusedLeadingIconColor = TextSecondary,
    disabledLeadingIconColor = TextSecondary,
    focusedTrailingIconColor = labelAccentColor,
    unfocusedTrailingIconColor = TextSecondary,
    disabledTrailingIconColor = TextSecondary,
    cursorColor = accentColor
)

@Composable
fun appLockedTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color(0xFF1E293B),
    unfocusedTextColor = Color(0xFF1E293B),
    disabledTextColor = Color(0xFF1E293B),
    focusedContainerColor = Color(0xFFF1F5F9),
    unfocusedContainerColor = Color(0xFFF1F5F9),
    disabledContainerColor = Color(0xFFF1F5F9),
    focusedBorderColor = BorderMedium,
    unfocusedBorderColor = BorderMedium,
    disabledBorderColor = BorderMedium,
    focusedLabelColor = TextSecondary,
    unfocusedLabelColor = TextSecondary,
    disabledLabelColor = TextSecondary,
    focusedLeadingIconColor = BrandTealDark,
    unfocusedLeadingIconColor = BrandTealDark,
    disabledLeadingIconColor = BrandTealDark,
    focusedTrailingIconColor = TextSecondary,
    unfocusedTrailingIconColor = TextSecondary,
    disabledTrailingIconColor = TextSecondary,
    focusedPlaceholderColor = TextSecondary,
    unfocusedPlaceholderColor = TextSecondary,
    disabledPlaceholderColor = TextSecondary
)

@Composable
fun appDarkConsoleTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    disabledTextColor = Color(0xFFCBD5E1),
    focusedContainerColor = Color(0xFF0F172A),
    unfocusedContainerColor = Color(0xFF0F172A),
    disabledContainerColor = Color(0xFF0F172A),
    focusedBorderColor = Color(0xFF38BDF8),
    unfocusedBorderColor = Color(0xFF475569),
    disabledBorderColor = Color(0xFF334155),
    focusedLabelColor = Color(0xFF38BDF8),
    unfocusedLabelColor = Color(0xFF94A3B8),
    disabledLabelColor = Color(0xFF94A3B8),
    focusedPlaceholderColor = Color(0xFF94A3B8),
    unfocusedPlaceholderColor = Color(0xFF94A3B8),
    focusedLeadingIconColor = Color(0xFF38BDF8),
    unfocusedLeadingIconColor = Color(0xFF94A3B8),
    focusedTrailingIconColor = Color(0xFF38BDF8),
    unfocusedTrailingIconColor = Color(0xFF94A3B8),
    cursorColor = Color(0xFF38BDF8)
)

@Composable
fun appFilledButtonColors(
    containerColor: Color = BrandTealPrimary,
    contentColor: Color = Color.White,
    disabledContainerColor: Color = Color(0xFFE2E8F0),
    disabledContentColor: Color = Color(0xFF475569)
): ButtonColors = ButtonDefaults.buttonColors(
    containerColor = containerColor,
    contentColor = contentColor,
    disabledContainerColor = disabledContainerColor,
    disabledContentColor = disabledContentColor
)

@Composable
fun appOutlinedButtonColors(
    contentColor: Color = BrandTealDark,
    containerColor: Color = Color.White,
    disabledContentColor: Color = TextSecondary
): ButtonColors = ButtonDefaults.outlinedButtonColors(
    containerColor = containerColor,
    contentColor = contentColor,
    disabledContainerColor = containerColor,
    disabledContentColor = disabledContentColor
)

@Composable
fun appDropdownMenuItemColors(
    textColor: Color = TextPrimary,
    iconColor: Color = BrandTealDark
): MenuItemColors = MenuDefaults.itemColors(
    textColor = textColor,
    leadingIconColor = iconColor,
    trailingIconColor = iconColor
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    // Keep surfaces, text, menus, dialogs, and buttons consistently high-contrast regardless of OS Dark Mode
    MaterialTheme(
        colorScheme = AppColorScheme,
        typography = Typography,
        content = content
    )
}

