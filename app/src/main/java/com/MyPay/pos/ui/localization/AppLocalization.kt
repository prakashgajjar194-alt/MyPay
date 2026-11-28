package com.MyPay.pos.ui.localization

import com.MyPay.pos.ui.components.INDIAN_22_LANGUAGES

object AppLocalization {
    fun resolveCode(languageOrCode: String?): String {
        val raw = languageOrCode?.trim().orEmpty()
        if (raw.isEmpty()) return "gu"

        val matched = INDIAN_22_LANGUAGES.firstOrNull {
            it.code.equals(raw, ignoreCase = true) ||
                it.nativeName.equals(raw, ignoreCase = true) ||
                it.englishName.equals(raw, ignoreCase = true)
        }
        return matched?.code ?: when {
            raw.contains("english", ignoreCase = true) -> "en"
            raw.contains("hindi", ignoreCase = true) || raw.contains("हिन्द") -> "hi"
            raw.contains("gujarat", ignoreCase = true) || raw.contains("ગુજરાત") -> "gu"
            else -> "gu"
        }
    }

    fun forLanguage(languageOrCode: String?): AppStrings {
        return when (resolveCode(languageOrCode)) {
            "en" -> StringsEn
            "gu" -> StringsGu
            "hi" -> StringsHi
            "mr" -> StringsMr
            "ta" -> StringsTa
            "te" -> StringsTe
            "bn" -> StringsBn
            "pa" -> StringsPa
            "kn" -> StringsKn
            "ml" -> StringsMl
            "or" -> StringsOr
            "as" -> StringsAs
            "ur" -> StringsUr
            "sa" -> StringsSa
            "sd" -> StringsSd
            "ne" -> StringsNe
            "kok" -> StringsKok
            "mai" -> StringsMai
            "doi" -> StringsDoi
            "mni" -> StringsMni
            "brx" -> StringsBrx
            "sat" -> StringsSat
            else -> StringsGu
        }
    }
}
