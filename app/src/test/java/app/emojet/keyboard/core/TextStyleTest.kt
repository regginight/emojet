package app.emojet.keyboard.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextStyleTest {

    @Test fun `normal ne change rien`() = assertEquals("Été 12 😂", TextStyle.NORMAL.apply("Été 12 😂"))

    @Test fun `lettres et chiffres`() {
        assertEquals("𝗔𝘇𝟬𝟵", TextStyle.BOLD.apply("Az09"))
        assertEquals("𝓢𝓪", TextStyle.SCRIPT.apply("Sa"))
        assertEquals("Ⓐⓩ⓪①⑨", TextStyle.BUBBLE.apply("Az019"))
        assertEquals("ＡＺ９", TextStyle.WIDE.apply("AZ9"))
        assertEquals("ᴇx", TextStyle.SMALL_CAPS.apply("ex"))
    }

    @Test fun `lettres deja presentes ailleurs dans Unicode`() = assertEquals("ℂℍℕℙℚℝℤ𝔸", TextStyle.OUTLINE.apply("CHNPQRZA"))

    @Test fun `accents conserves`() {
        assertEquals("𝗲\u0301", TextStyle.BOLD.apply("é"))
        assertEquals("𝗰\u0327", TextStyle.BOLD.apply("ç"))
        assertEquals("œ", TextStyle.BOLD.apply("œ"))
    }

    @Test fun `emojis et ponctuation intacts`() = TextStyle.entries.filter { it != TextStyle.UNDERLINE && it != TextStyle.STRIKE }.forEach {
        assertEquals(it.name, "😂 !?", it.apply("😂 !?"))
    }

    @Test fun `barre et souligne n'atteignent pas les emojis`() = assertEquals("a\u0336 😂", TextStyle.STRIKE.apply("a 😂"))

    @Test fun `chaque style transforme toutes les lettres en caracteres valides`() {
        TextStyle.entries.filter { it != TextStyle.NORMAL }.forEach { style ->
            for (c in ('a'..'z') + ('A'..'Z') + ('0'..'9')) {
                val out = style.apply(c.toString())
                out.codePoints().forEach { assertTrue("$style $c", Character.isDefined(it)) }
            }
            assertTrue(style.name, style.apply("abc") != "abc")
        }
    }

    @Test fun `effacer enleve une lettre stylee entiere`() {
        val text = TextStyle.BOLD.apply("né")
        assertEquals("𝗻", text.dropLast(TextEditing.lastGraphemeLength(text)))
    }
}
