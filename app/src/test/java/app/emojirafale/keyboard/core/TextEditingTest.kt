package app.emojirafale.keyboard.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextEditingTest {

    private fun last(s: String) = TextEditing.lastGraphemeLength(s)

    @Test fun `texte vide`() = assertEquals(0, last(""))
    @Test fun `lettre simple`() = assertEquals(1, last("abc"))
    @Test fun `lettre accentuee precomposee`() = assertEquals(1, last("café"))
    @Test fun `lettre accentuee decomposee`() = assertEquals(2, last("cafe\u0301"))
    @Test fun `emoji simple`() = assertEquals(2, last("salut 😀"))
    @Test fun `emoji repete`() = assertEquals(2, last("😂😂😂"))
    @Test fun `emoji avec teinte`() = assertEquals(4, last("ok 👍🏽"))
    @Test fun `drapeau`() = assertEquals(4, last("vive la 🇫🇷"))
    @Test fun `famille zwj`() = assertEquals("👨‍👩‍👧".length, last("👨‍👩‍👧"))
    @Test fun `coeur avec selecteur de variante`() = assertEquals(2, last("❤️"))
    @Test fun `touche numerotee`() = assertEquals(3, last("1️⃣"))

    @Test
    fun `double espace apres un mot`() {
        assertTrue(TextEditing.endsWithWordAndSpace("ok "))
        assertTrue(TextEditing.endsWithWordAndSpace("é "))
        assertFalse(TextEditing.endsWithWordAndSpace("ok"))
        assertFalse(TextEditing.endsWithWordAndSpace(". "))
        assertFalse(TextEditing.endsWithWordAndSpace("  "))
        assertFalse(TextEditing.endsWithWordAndSpace(null))
        assertFalse(TextEditing.endsWithWordAndSpace("😀 "))
    }
}
