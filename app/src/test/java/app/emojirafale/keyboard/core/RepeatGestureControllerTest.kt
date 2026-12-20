package app.emojirafale.keyboard.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RepeatGestureControllerTest {

    private lateinit var scheduler: FakeScheduler
    private val fired = mutableListOf<Int>()
    private var started = 0
    private var limitAt = -1
    private var endTotal = -1
    private var endWasRepeating = false

    private val listener = object : RepeatGestureController.Listener {
        override fun onFire(count: Int) { fired += count }
        override fun onRepeatStart() { started++ }
        override fun onLimitReached(count: Int) { limitAt = count }
        override fun onGestureEnd(total: Int, wasRepeating: Boolean) {
            endTotal = total
            endWasRepeating = wasRepeating
        }
    }

    private val config = RepeatConfig(initialDelayMs = 350, intervalMs = 100, accelerate = false, maxRepeats = 100)

    private fun emojiController(cfg: RepeatConfig = config) =
        RepeatGestureController(scheduler, { cfg }, fireOnPress = false, listener = listener)

    @Before
    fun setUp() {
        scheduler = FakeScheduler()
    }

    @Test
    fun `appui court ecrit exactement un emoji au relachement`() {
        val c = emojiController()
        c.press()
        assertTrue("rien n'est ecrit au contact", fired.isEmpty())
        scheduler.advanceBy(200)
        c.release()
        assertEquals(listOf(1), fired)
        assertEquals(1, endTotal)
        assertFalse(endWasRepeating)
        assertEquals(0, started)
        assertEquals(0, scheduler.pending)
    }

    @Test
    fun `appui long lance la rafale et l'arrete au relachement`() {
        val c = emojiController()
        c.press()
        scheduler.advanceBy(349)
        assertTrue(fired.isEmpty())
        scheduler.advanceBy(1)            // t = 350 : debut de rafale
        assertEquals(listOf(1), fired)
        assertEquals(1, started)
        scheduler.advanceBy(1000)         // + 10 emojis a 100 ms
        assertEquals(11, fired.size)
        c.release()
        assertEquals(11, endTotal)
        assertTrue(endWasRepeating)
        scheduler.advanceBy(5000)
        assertEquals("plus rien apres relachement", 11, fired.size)
        assertEquals(0, scheduler.pending)
    }

    @Test
    fun `defilement avant la rafale n'ecrit rien`() {
        val c = emojiController()
        c.press()
        scheduler.advanceBy(100)
        c.moveBeyondSlop()
        scheduler.advanceBy(2000)
        c.release()
        assertTrue(fired.isEmpty())
        assertEquals(0, endTotal)
    }

    @Test
    fun `bouger pendant la rafale ne l'interrompt pas`() {
        val c = emojiController()
        c.press()
        scheduler.advanceBy(450)
        c.moveBeyondSlop()
        scheduler.advanceBy(300)
        assertEquals(5, fired.size)
        c.release()
        assertEquals(5, endTotal)
    }

    @Test
    fun `annulation pendant la rafale n'ajoute aucune frappe`() {
        val c = emojiController()
        c.press()
        scheduler.advanceBy(550)          // 3 frappes
        c.cancel()
        scheduler.advanceBy(1000)
        assertEquals(3, fired.size)
        assertEquals(3, endTotal)
    }

    @Test
    fun `la limite de securite stoppe la rafale`() {
        val c = emojiController(config.copy(maxRepeats = 5))
        c.press()
        scheduler.advanceBy(60_000)
        assertEquals(listOf(1, 2, 3, 4, 5), fired)
        assertEquals(5, limitAt)
        assertEquals(RepeatGestureController.State.REPEATING, c.state)
        c.release()
        assertEquals(5, endTotal)
    }

    @Test
    fun `mode effacer agit des le contact puis repete`() {
        val c = RepeatGestureController(scheduler, { config }, fireOnPress = true, listener = listener)
        c.press()
        assertEquals(listOf(1), fired)
        c.release()
        assertEquals("pas de double frappe au relachement", listOf(1), fired)

        fired.clear()
        c.press()
        scheduler.advanceBy(350 + 200)    // 1 (contact) + 1 (debut) + 2
        c.release()
        assertEquals(4, fired.size)
    }

    @Test
    fun `un nouvel appui annule proprement le precedent`() {
        val c = emojiController()
        c.press()
        scheduler.advanceBy(400)          // rafale en cours : 1 frappe
        c.press()                          // nouvel appui sans relachement (multi-touch)
        assertEquals(1, endTotal)
        assertEquals(1, fired.size)
        scheduler.advanceBy(100)
        c.release()
        assertEquals(listOf(1, 1), fired)
    }

    @Test
    fun `les reglages sont relus a chaque geste`() {
        var cfg = config
        val c = RepeatGestureController(scheduler, { cfg }, fireOnPress = false, listener = listener)
        cfg = config.copy(initialDelayMs = 1000)
        c.press()
        scheduler.advanceBy(999)
        assertTrue(fired.isEmpty())
        scheduler.advanceBy(1)
        assertEquals(1, fired.size)
        c.release()
    }
}
