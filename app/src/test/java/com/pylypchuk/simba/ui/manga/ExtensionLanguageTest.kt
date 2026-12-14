package com.pylypchuk.simba.ui.manga

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtensionLanguageTest {
    private val language = ExtensionLanguage("uk", "Ukrainian")

    @Test fun searchByLocalAndNativeNames() {
        assertTrue(language.matches("krain"))
        assertTrue(language.matches("  УКРАЇН  "))
        assertFalse(language.matches("français"))
    }

    @Test fun searchByRegionalCode() {
        val portuguese = ExtensionLanguage("pt-BR", "Португальська (Бразилія)")
        assertTrue(portuguese.matches("pt_br"))
        assertTrue(portuguese.matches("PT-BR"))
    }

    @Test fun specialLanguageGroupsKeepTheirLabels() {
        assertTrue(ExtensionLanguage("all", "Кілька мов").matches("кілька"))
        assertTrue(ExtensionLanguage("", "Інше").matches("інше"))
        assertTrue(language.matches("  "))
    }
}
