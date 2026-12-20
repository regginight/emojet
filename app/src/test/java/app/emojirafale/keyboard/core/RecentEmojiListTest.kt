package app.emojirafale.keyboard.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentEmojiListTest {

    @Test
    fun `le plus recent passe en tete sans doublon`() {
        val l = RecentEmojiList()
        l.use("😀"); l.use("😂"); l.use("😀")
        assertEquals(listOf("😀", "😂"), l.asList())
    }

    @Test
    fun `capacite respectee`() {
        val l = RecentEmojiList(capacity = 3)
        listOf("a", "b", "c", "d").forEach { l.use(it) }
        assertEquals(listOf("d", "c", "b"), l.asList())
    }

    @Test
    fun `reutiliser le premier ne change rien`() {
        val l = RecentEmojiList(listOf("😀", "😂"))
        assertFalse(l.use("😀"))
        assertTrue(l.use("😂"))
    }

    @Test
    fun `serialisation aller-retour avec emojis composes`() {
        val l = RecentEmojiList()
        listOf("🇫🇷", "👨‍👩‍👧", "👍🏽", "❤️").forEach { l.use(it) }
        val copy = RecentEmojiList.deserialize(l.serialize())
        assertEquals(l.asList(), copy.asList())
    }

    @Test
    fun `deserialisation robuste`() {
        assertEquals(0, RecentEmojiList.deserialize(null).size)
        assertEquals(0, RecentEmojiList.deserialize("").size)
    }
}
