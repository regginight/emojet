package app.emojet.keyboard.emoji

import app.emojet.keyboard.core.TextEditing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkinToneTest {

    @Test
    fun `emoji simple`() {
        assertEquals("👍🏾", SkinTone.MEDIUM_DARK.apply("👍"))
        assertEquals("👋🏻", SkinTone.LIGHT.apply("👋"))
        assertEquals("👍", SkinTone.DEFAULT.apply("👍"))
    }

    @Test
    fun `le selecteur de variante FE0F disparait devant la teinte`() {
        assertEquals("☝\uD83C\uDFFB", SkinTone.LIGHT.apply("☝️"))
        assertEquals("✌\uD83C\uDFFF", SkinTone.DARK.apply("✌️"))
    }

    @Test
    fun `sequences ZWJ et plusieurs personnes`() {
        assertEquals("👨🏽‍🦰", SkinTone.MEDIUM.apply("👨‍🦰"))
        assertEquals("🏋🏼", SkinTone.MEDIUM_LIGHT.apply("🏋️"))
        assertEquals("💑🏿", SkinTone.DARK.apply("💑"))
        assertEquals("👭🏻", SkinTone.LIGHT.apply("👭"))
    }

    @Test
    fun `emojis sans teinte inchanges`() {
        listOf("😂", "🐱", "❤️", "🇫🇷", "👪", "🧟", "👀", "🤺").forEach { e ->
            assertFalse(e, SkinTone.supports(e))
            SkinTone.entries.forEach { assertEquals(e, it.apply(e)) }
        }
    }

    @Test
    fun `aller-retour base et teinte pour tous les emojis teintables`() {
        val toneable = EmojiData.ALL.filter(SkinTone::supports)
        assertTrue("seulement ${toneable.size}", toneable.size >= 120)
        toneable.forEach { base ->
            SkinTone.entries.forEach { tone ->
                val t = tone.apply(base)
                assertEquals("$tone $base", base, SkinTone.baseOf(t))
                // Changer de teinte depuis une forme déjà teintée fonctionne aussi
                assertEquals(SkinTone.DARK.apply(base), SkinTone.DARK.apply(t))
                // Un emoji teinté reste UN graphème : « Effacer » le supprime d'un coup
                assertEquals("$tone $base", t.length, TextEditing.lastGraphemeLength("abc$t"))
                if (tone != SkinTone.DEFAULT) assertTrue(t.contains(tone.modifier))
            }
        }
    }

    @Test
    fun `toutes les personnes et les mains concernees`() {
        listOf("👋", "👍", "🙏", "💪", "👶", "🧑", "👮", "🎅", "🏃", "🏊", "🛀", "🤝", "💅").forEach {
            assertTrue(it, SkinTone.supports(it))
        }
    }

    @Test
    fun `lecture du reglage`() {
        assertEquals(SkinTone.DARK, SkinTone.fromName("DARK"))
        assertEquals(SkinTone.DEFAULT, SkinTone.fromName(null))
        assertEquals(SkinTone.DEFAULT, SkinTone.fromName("n'importe quoi"))
        assertEquals("✋🏽", SkinTone.MEDIUM.sample)
    }
}
