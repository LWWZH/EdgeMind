package com.lwwzh.edgemind.ui.settings

/**
 * In-app language choice (issue #7). [SYSTEM] is the empty application-locales
 * list; the platform store (AppCompat autoStore on API 26-32, framework
 * LocaleManager on 33+) is the single source of truth — there is deliberately
 * no DataStore key for this.
 */
enum class AppLanguage(val languageTag: String?) {
    SYSTEM(null),
    ENGLISH("en"),
    SIMPLIFIED_CHINESE("zh-CN");

    companion object {
        /**
         * Maps a BCP 47 tag to a supported choice by language (and, for
         * Chinese, script/region), so system-picked tags (e.g. `en-US`,
         * `zh-Hans-CN`) still match. Traditional-Chinese tags (`zh-Hant`,
         * `zh-TW`, `zh-HK`, `zh-MO`) are unsupported and map to [SYSTEM]
         * rather than being mislabelled as Simplified Chinese.
         */
        fun fromTag(tag: String?): AppLanguage {
            if (tag.isNullOrBlank()) return SYSTEM
            val subtags = tag.lowercase().replace('_', '-').split('-')
            return when (subtags.first()) {
                "en" -> ENGLISH
                "zh" -> if (subtags.any { it in TRADITIONAL_CHINESE_SUBTAGS }) {
                    SYSTEM
                } else {
                    SIMPLIFIED_CHINESE
                }
                else -> SYSTEM
            }
        }

        private val TRADITIONAL_CHINESE_SUBTAGS = setOf("hant", "tw", "hk", "mo")
    }
}
