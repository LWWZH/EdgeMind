package com.lwwzh.edgemind

import com.lwwzh.edgemind.ui.settings.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {

    @Test
    fun fromTag_nullBlankOrUnsupported_isSystem() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(""))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("  "))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("fr"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("ja-JP"))
        // Traditional Chinese is unsupported — must not be mislabelled Simplified.
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("zh-Hant"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("zh-Hant-TW"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("zh-TW"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("zh-HK"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("zh-MO"))
    }

    @Test
    fun fromTag_englishVariants_areEnglish() {
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en-US"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("EN"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en_GB"))
    }

    @Test
    fun fromTag_chineseVariants_areSimplifiedChinese() {
        assertEquals(AppLanguage.SIMPLIFIED_CHINESE, AppLanguage.fromTag("zh"))
        assertEquals(AppLanguage.SIMPLIFIED_CHINESE, AppLanguage.fromTag("zh-CN"))
        assertEquals(AppLanguage.SIMPLIFIED_CHINESE, AppLanguage.fromTag("zh-Hans-CN"))
        assertEquals(AppLanguage.SIMPLIFIED_CHINESE, AppLanguage.fromTag("zh-Hans-SG"))
        assertEquals(AppLanguage.SIMPLIFIED_CHINESE, AppLanguage.fromTag("zh-SG"))
        assertEquals(AppLanguage.SIMPLIFIED_CHINESE, AppLanguage.fromTag("zh_rCN"))
    }

    @Test
    fun languageTags_matchPlatformStorage() {
        assertEquals(null, AppLanguage.SYSTEM.languageTag)
        assertEquals("en", AppLanguage.ENGLISH.languageTag)
        assertEquals("zh-CN", AppLanguage.SIMPLIFIED_CHINESE.languageTag)
    }
}
