package app.emojet.keyboard.core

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

    @Test
    fun `turbo - une rafale de 1000 emojis dure moins de 30 secondes`() {
        val c = RepeatConfig(minIntervalMs = 50, turboIntervalMs = RepeatConfig.DEFAULT_TURBO_INTERVAL_MS)
        assertEquals(50L, c.delayAfter(100))
        assertEquals(16L, c.delayAfter(RepeatConfig.TURBO_FULL))
        assertEquals(16L, c.delayAfter(1_000_000))
        (1 until 1000).forEach { assertTrue(c.delayAfter(it + 1) <= c.delayAfter(it)) }
        assertTrue((1 until 1000).sumOf { c.delayAfter(it) } < 30_000)
    }

    @Test
    fun `sans acceleration, pas de turbo`() =
        assertEquals(150L, RepeatConfig(accelerate = false, turboIntervalMs = 16L).delayAfter(5000))

    @Test
    fun `limite par defaut bien au-dela de 100`() = assertTrue(RepeatConfig().maxRepeats >= 1000)
}
