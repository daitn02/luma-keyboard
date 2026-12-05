package dev.luma.keyboard

import dev.luma.keyboard.engine.*
import dev.luma.keyboard.ui.*
import org.junit.Assert.*
import org.junit.Test

class LanguageCatalogTest {
    @Test fun cycleUsesOnlyEnabledModesAndCannotHaveEmptyConfiguration() {
        val enabled=listOf(InputLanguage.TELEX,InputLanguage.RUSSIAN)
        assertEquals(InputLanguage.RUSSIAN,EnabledLanguages.next(InputLanguage.TELEX,enabled))
        assertEquals(InputLanguage.TELEX,EnabledLanguages.next(InputLanguage.RUSSIAN,enabled))
        assertEquals(InputLanguage.TELEX,EnabledLanguages.active(InputLanguage.ENGLISH,enabled))
        assertTrue(EnabledLanguages.normalize(emptyList()).isNotEmpty())
    }
    @Test fun russianFrenchAndGermanLayoutsAreRealCharacterLayouts() {
        val r=KeyboardLayout.rows(LayoutMode.LETTERS,EditorPolicy(1),InputLanguage.RUSSIAN).flatten().map { it.value }
        assertTrue("й" in r && "я" in r && "ж" in r);assertFalse("q" in r)
        val fr=KeyboardLayout.rows(LayoutMode.LETTERS,EditorPolicy(1),InputLanguage.FRENCH)
        assertEquals("azertyuiop",fr[0].joinToString("") { it.value })
        val de=KeyboardLayout.rows(LayoutMode.LETTERS,EditorPolicy(1),InputLanguage.GERMAN)
        assertTrue(de.flatten().any { it.value=="ü" })
    }
    @Test fun passwordAndEmailKeepAsciiLayoutWhenUsingNonLatinLanguage() {
        for(policy in listOf(EditorPolicy(0x81),EditorPolicy(0x21))) {
            assertEquals("qwertyuiop",KeyboardLayout.rows(LayoutMode.LETTERS,policy,InputLanguage.RUSSIAN)[0].joinToString("") { it.value })
        }
    }
    @Test fun nonVietnameseModesNeverUseVniToneNumbers() {
        assertEquals("привет123",VietnameseComposer.render("привет123",InputLanguage.RUSSIAN))
    }
}
