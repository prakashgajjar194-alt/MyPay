package com.MyPay.pos.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.theme.AccentGreenSell
import com.MyPay.pos.ui.theme.BrandTealContainer
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealLight
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary

data class IndianLanguage(
    val code: String,
    val nativeName: String,
    val englishName: String
)

val INDIAN_22_LANGUAGES = listOf(
    IndianLanguage("gu", "ગુજરાતી", "Gujarati"),
    IndianLanguage("hi", "हिन्दी", "Hindi"),
    IndianLanguage("en", "English", "English"),
    IndianLanguage("mr", "मराठी", "Marathi"),
    IndianLanguage("ta", "தமிழ்", "Tamil"),
    IndianLanguage("te", "తెలుగు", "Telugu"),
    IndianLanguage("bn", "বাংলা", "Bengali"),
    IndianLanguage("pa", "ਪੰਜਾਬੀ", "Punjabi"),
    IndianLanguage("kn", "ಕನ್ನಡ", "Kannada"),
    IndianLanguage("ml", "മലയാളം", "Malayalam"),
    IndianLanguage("or", "ଓଡ଼ିଆ", "Odia"),
    IndianLanguage("as", "অসমীয়া", "Assamese"),
    IndianLanguage("ur", "اردو", "Urdu"),
    IndianLanguage("sa", "संस्कृतम्", "Sanskrit"),
    IndianLanguage("sd", "سنڌي", "Sindhi"),
    IndianLanguage("ne", "नेपाली", "Nepali"),
    IndianLanguage("kok", "कोंकणी", "Konkani"),
    IndianLanguage("mai", "मैथिली", "Maithili"),
    IndianLanguage("doi", "डोगरी", "Dogri"),
    IndianLanguage("mni", "মৈতৈલોન્", "Manipuri"),
    IndianLanguage("brx", "बड़ो", "Bodo"),
    IndianLanguage("sat", "संथाली", "Santhali")
)

@Composable
fun LanguageModal(
    isOpen: Boolean,
    currentLanguage: String,
    onLanguageSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (!isOpen) return
    val strings = LocalAppStrings.current

    SafeModalCardDialog(
        onDismissRequest = onDismiss,
        maxWidth = 520.dp
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("language_selection_modal")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(BrandTealPrimary.copy(alpha = 0.12f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Language,
                                contentDescription = null,
                                tint = BrandTealPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = strings.selectLanguageTitle,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = BrandTealDark
                            )
                            Text(
                                text = strings.selectLanguageSub,
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = strings.soundboxVoicePreviewNote,
                    fontSize = 12.sp,
                    color = TextPrimary
                )

                Spacer(modifier = Modifier.height(10.dp))

                // 22 Languages Grid
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                ) {
                    items(INDIAN_22_LANGUAGES) { item ->
                        val isSelected = currentLanguage.equals(item.nativeName, ignoreCase = true) ||
                            currentLanguage.equals(item.englishName, ignoreCase = true) ||
                            currentLanguage.equals(item.code, ignoreCase = true)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) BrandTealLight else Color(0xFFF8FAFC))
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) BrandTealPrimary else Color(0xFFE2E8F0),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { onLanguageSelect(item.nativeName) }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("lang_option_${item.code}")
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.nativeName,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 13.sp,
                                    color = if (isSelected) BrandTealDark else Color(0xFF1E293B)
                                )
                                Text(
                                    text = item.englishName,
                                    fontSize = 10.sp,
                                    color = TextSecondary
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = strings.activeBadge,
                                    tint = BrandTealPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
