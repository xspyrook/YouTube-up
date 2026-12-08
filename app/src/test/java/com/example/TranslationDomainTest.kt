package com.example

import com.example.domain.model.SupportedLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationDomainTest {

    @Test
    fun `supported language resolves regional codes`() {
        assertEquals(SupportedLanguage.ENGLISH, SupportedLanguage.fromCode("en-US"))
        assertEquals(SupportedLanguage.ARABIC, SupportedLanguage.fromCode("ar-EG"))
        assertEquals(SupportedLanguage.RUSSIAN, SupportedLanguage.fromCode("RU"))
        assertEquals(SupportedLanguage.JAPANESE, SupportedLanguage.fromCode("ja"))
        assertEquals(SupportedLanguage.AUTO, SupportedLanguage.fromCode("unknown"))
    }

    @Test
    fun `arabic and persian are marked rtl`() {
        assertTrue(SupportedLanguage.ARABIC.isRtl)
        assertTrue(SupportedLanguage.PERSIAN.isRtl)
    }
}
