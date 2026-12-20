package app.emojirafale.keyboard.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RepeatConfigTest {

    @Test
    fun `sans acceleration l'intervalle est constant`() {
        val c = RepeatConfig(intervalMs = 120, accelerate = false)
        (1..50).forEach { assertEquals(120L, c.delayAfter(it)) }
    }

    @Test
    fun `avec acceleration l'intervalle decroit jusqu'au plancher`() {
        val c = RepeatConfig(intervalMs = 150, minIntervalMs = 40, accelerationFactor = 0.9)
        assertEquals(150L, c.delayAfter(1))
        assertEquals(135L, c.delayAfter(2))
        var previous = Long.MAX_VALUE
        (1..100).forEach {
            val d = c.delayAfter(it)
            assertTrue("doit decroitre", d <= previous)
            assertTrue("jamais sous le plancher", d >= 40L)
            previous = d
        }
        assertEquals(40L, c.delayAfter(100))
    }

    @Test
    fun `un plancher superieur a l'intervalle n'allonge jamais l'intervalle`() {
        val c = RepeatConfig(intervalMs = 30, minIntervalMs = 40)
        assertEquals(30L, c.delayAfter(1))
        assertEquals(30L, c.delayAfter(10))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `maxRepeats nul refuse`() {
        RepeatConfig(maxRepeats = 0)
    }
}
