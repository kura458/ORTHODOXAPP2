package com.example.orthodoxapp

import com.example.orthodoxapp.util.Language
import org.junit.Assert.*
import org.junit.Test

class LocalizationUnitTest {

    @Test
    fun supportedLanguages_includeEnglishAndAmharic() {
        val codes = Language.values().map { it.code }
        assertTrue(codes.contains("en"))
        assertTrue(codes.contains("am"))
        assertEquals("አማርኛ", Language.AMHARIC.label)
    }
}
