package app.emojet.keyboard.emoji

import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiDataTest {

    @Test
    fun `chaque categorie statique est bien remplie`() {
        EmojiCategory.entries.filter { it != EmojiCategory.RECENT && it != EmojiCategory.CUSTOM }.forEach { cat ->
            assertTrue("$cat trop petite", EmojiData.emojis(cat).size >= 50)
        }
    }

    @Test
    fun `aucun emoji ne contient d'espace ni de caractere ascii`() {
        EmojiCategory.entries.flatMap { EmojiData.emojis(it) }.forEach { e ->
            assertTrue("emoji vide", e.isNotEmpty())
            assertTrue("espace dans '$e'", e.none { it.isWhitespace() })
            assertTrue("ascii seul dans '$e'", e.any { it.code > 0x7F })
        }
    }

    @Test
    fun `chaque emoji est un seul grapheme`() {
        val it = java.text.BreakIterator.getCharacterInstance()
        EmojiCategory.entries.flatMap { EmojiData.emojis(it) }.forEach { e ->
            it.setText(e)
            it.first()
            val end = it.next()
            assertTrue("'$e' n'est pas un seul grapheme", end == e.length)
        }
    }

    @Test
    fun `pas de doublon dans une categorie`() {
        EmojiCategory.entries.forEach { cat ->
            val list = EmojiData.emojis(cat)
            assertTrue("$cat contient des doublons", list.size == list.toSet().size)
        }
    }

    @Test
    fun `favoris par defaut presents`() {
        assertTrue(EmojiData.DEFAULT_FAVORITES.size >= 10)
    }
}
