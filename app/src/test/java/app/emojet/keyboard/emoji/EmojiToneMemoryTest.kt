package app.emojet.keyboard.emoji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiToneMemoryTest {

    @Test
    fun `aller-retour`() {
        val tones = mapOf("👍" to SkinTone.DARK, "☝️" to SkinTone.LIGHT, "👭" to SkinTone.DEFAULT)
        assertEquals(tones, EmojiToneMemory.parse(EmojiToneMemory.serialize(tones)))
    }

    @Test
    fun `une forme teintee est ramenee a sa base`() {
        assertEquals(mapOf("👍" to SkinTone.MEDIUM), EmojiToneMemory.parse("👍🏾\tMEDIUM"))
    }

    @Test
    fun `donnees invalides ignorees`() {
        assertEquals(emptyMap<String, SkinTone>(), EmojiToneMemory.parse(null))
        assertEquals(emptyMap<String, SkinTone>(), EmojiToneMemory.parse(""))
        assertEquals(
            mapOf("👋" to SkinTone.DARK),
            EmojiToneMemory.parse("😂\tDARK\n👍\tVIOLET\nn'importe quoi\n👋\tDARK"),
        )
    }

    @Test
    fun `glissement vers le haut`() {
        assertTrue(RepeatTouchListener.isSwipeUp(0f, -30f))
        assertTrue(RepeatTouchListener.isSwipeUp(20f, -30f))      // un peu en biais
        assertFalse(RepeatTouchListener.isSwipeUp(40f, -30f))     // plutôt horizontal : défilement
        assertFalse(RepeatTouchListener.isSwipeUp(0f, 30f))       // vers le bas
        assertFalse(RepeatTouchListener.isSwipeUp(-30f, 0f))
    }
}
