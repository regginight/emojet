package app.emojet.keyboard.emoji

import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.emojet.keyboard.core.RepeatConfig
import app.emojet.keyboard.keyboard.KeyboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.LooperMode
import java.time.Duration

/**
 * Test d'intégration de LA fonctionnalité : on simule un vrai doigt (MotionEvent)
 * posé sur un emoji de la barre rapide et on fait avancer l'horloge Android.
 */
@RunWith(AndroidJUnit4::class)
@LooperMode(LooperMode.Mode.PAUSED)
class EmojiRepeatIntegrationTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private class FakeHost(context: android.content.Context) : EmojiHost {
        val committed = mutableListOf<String>()
        val ended = mutableListOf<Pair<String, Int>>()
        override val repository = EmojiRepository(context)
        override val theme = KeyboardTheme.LIGHT
        override fun emojiRepeatConfig() = RepeatConfig(initialDelayMs = 350, intervalMs = 100, accelerate = false, maxRepeats = 50)
        override fun commitEmoji(emoji: String, count: Int) { committed += emoji }
        override fun onEmojiRepeatStart(emoji: String) {}
        override fun onEmojiLimitReached(emoji: String, count: Int) {}
        override fun onEmojiGestureEnd(emoji: String, total: Int) { ended += emoji to total }
        override fun deleteBackward() {}
        override fun keyFeedback() {}
        override fun backToLetters() {}
        var creatorOpened = 0
        override fun openSettings() {}
        override fun openEmojiCreator() { creatorOpened++ }
        override fun openTextStyles() {}
        override fun openSearch() {}
        override fun closeSearch() {}
        override fun onSkinToneChanged() {}
        override fun showEmojiTones(anchor: android.view.View, emoji: String) {}
    }

    private fun firstEmojiCell(strip: EmojiStripView): View {
        val scroller = (0 until strip.childCount).map(strip::getChildAt).filterIsInstance<android.widget.HorizontalScrollView>().single()
        val row = scroller.getChildAt(0) as android.widget.LinearLayout
        return row.getChildAt(0)
    }

    private fun touch(view: View, action: Int, downTime: Long) {
        val e = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, 10f, 10f, 0)
        view.dispatchTouchEvent(e)
        e.recycle()
    }

    @Test
    fun `maintenir un emoji pendant 1 seconde en ecrit plusieurs`() {
        val host = FakeHost(context)
        val strip = EmojiStripView(context, host)
        val cell = firstEmojiCell(strip)
        val emoji = cell.tag as String

        val down = SystemClock.uptimeMillis()
        touch(cell, MotionEvent.ACTION_DOWN, down)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1050))
        touch(cell, MotionEvent.ACTION_UP, down)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1000))

        // 350 ms d'attente puis 1 emoji toutes les 100 ms : 1 + 7 = 8 emojis
        assertEquals(8, host.committed.size)
        assertTrue(host.committed.all { it == emoji })
        assertEquals(listOf(emoji to 8), host.ended)
    }

    @Test
    fun `un appui bref ecrit un seul emoji`() {
        val host = FakeHost(context)
        val strip = EmojiStripView(context, host)
        val cell = firstEmojiCell(strip)

        val down = SystemClock.uptimeMillis()
        touch(cell, MotionEvent.ACTION_DOWN, down)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(120))
        touch(cell, MotionEvent.ACTION_UP, down)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1000))

        assertEquals(1, host.committed.size)
    }

    @Test
    fun `le panneau emoji affiche les smileys par defaut`() {
        val host = FakeHost(context)
        val panel = EmojiPanelView(context, host)
        panel.showDefaultCategory()
        assertEquals(EmojiCategory.SMILEYS, panel.currentCategory)
        host.repository.recordUse("🔥")
        panel.showDefaultCategory()
        assertEquals(EmojiCategory.RECENT, panel.currentCategory)
        host.repository.clearRecents()
    }
}
