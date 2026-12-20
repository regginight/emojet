package app.emojet.keyboard.ime

import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.emojet.keyboard.emoji.EmojiCategory
import app.emojet.keyboard.emoji.EmojiPanelView
import app.emojet.keyboard.emoji.EmojiStripView
import app.emojet.keyboard.emoji.EmojiTonePopupView
import app.emojet.keyboard.emoji.SkinTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/**
 * Teinte emoji par emoji, avec de VRAIS gestes : glisser vers le haut sur 🙏 dans la barre
 * rapide → bulle des 6 teintes → toucher 🙏🏿 → écrit, retenu pour 🙏 seulement.
 */
@RunWith(AndroidJUnit4::class)
class SkinTonePerEmojiTest {

    private lateinit var service: EmojetInputMethodService
    private lateinit var root: View
    private lateinit var popup: EmojiTonePopupView

    private fun <T : View> find(v: View, type: Class<T>): T? {
        if (type.isInstance(v)) return type.cast(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), type)?.let { return it }
        return null
    }

    private fun stripCells(): List<TextView> {
        val strip = find(root, EmojiStripView::class.java)!!
        val out = ArrayList<TextView>()
        fun walk(v: View) {
            if (v is TextView && v.tag is String) out += v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(strip)
        return out
    }

    private fun stripCell(base: String) = stripCells().first { SkinTone.baseOf(it.tag as String) == base }

    private fun event(view: View, action: Int, down: Long, x: Float, y: Float) {
        val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)
        view.dispatchTouchEvent(e)
        e.recycle()
    }

    /** Doigt posé en (20, 40), déplacé de (dx, dy), puis levé. */
    private fun swipe(view: View, dx: Float, dy: Float) {
        val down = SystemClock.uptimeMillis()
        event(view, MotionEvent.ACTION_DOWN, down, 20f, 40f)
        event(view, MotionEvent.ACTION_MOVE, down, 20f + dx / 2, 40f + dy / 2)
        event(view, MotionEvent.ACTION_MOVE, down, 20f + dx, 40f + dy)
        event(view, MotionEvent.ACTION_UP, down, 20f + dx, 40f + dy)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
    }

    private fun tap(view: View) {
        val down = SystemClock.uptimeMillis()
        event(view, MotionEvent.ACTION_DOWN, down, 10f, 10f)
        event(view, MotionEvent.ACTION_UP, down, 10f, 10f)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
    }

    private fun popupCell(tone: SkinTone): View =
        (popup.getChildAt(0) as LinearLayout).getChildAt(SkinTone.entries.indexOf(tone))

    @Before
    fun setUp() {
        service = Robolectric.setupService(EmojetInputMethodService::class.java)
        root = service.onCreateInputView()
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)
        popup = find(root, EmojiTonePopupView::class.java)!!
    }

    @Test
    fun `glisser vers le haut puis choisir une teinte`() {
        swipe(stripCell("🙏"), dx = 3f, dy = -120f)

        assertTrue(popup.isShowing)
        assertEquals("🙏", popup.baseEmoji)
        assertEquals(listOf("🙏", "🙏🏻", "🙏🏼", "🙏🏽", "🙏🏾", "🙏🏿"), popup.variants)
        assertTrue("le glissement n'écrit rien", service.repository.recentEmojis().isEmpty())

        tap(popupCell(SkinTone.DARK))

        assertFalse(popup.isShowing)
        assertEquals("🙏🏿", service.repository.recentEmojis().first())   // écrit une fois
        assertEquals(SkinTone.DARK, service.repository.toneFor("🙏"))
        // Retenu pour 🙏 seulement : la barre rapide et le panneau suivent, 👍 ne change pas
        assertEquals("🙏🏿", stripCell("🙏").tag)
        val people = service.repository.emojis(EmojiCategory.PEOPLE)
        assertTrue("🙏🏿" in people && "👍" in people)
        // Rouvrir la bulle : la teinte retenue est mise en avant
        swipe(stripCell("🙏"), dx = 0f, dy = -120f)
        assertTrue(popupCell(SkinTone.DARK).isSelected)
    }

    @Test
    fun `maintenir une teinte dans la bulle = rafale`() {
        swipe(stripCell("🙏"), dx = 0f, dy = -120f)
        val cell = popupCell(SkinTone.MEDIUM)
        val down = SystemClock.uptimeMillis()
        event(cell, MotionEvent.ACTION_DOWN, down, 10f, 10f)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1500))
        event(cell, MotionEvent.ACTION_UP, down, 10f, 10f)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))

        assertFalse(popup.isShowing)
        assertEquals(SkinTone.MEDIUM, service.repository.toneFor("🙏"))
        assertEquals("🙏🏽", service.repository.recentEmojis().first())
    }

    @Test
    fun `toucher a cote referme sans rien ecrire`() {
        swipe(stripCell("🙏"), dx = 0f, dy = -120f)
        tap(popup)
        assertFalse(popup.isShowing)
        assertNull(popup.baseEmoji)
        assertTrue(service.repository.recentEmojis().isEmpty())
        assertEquals(SkinTone.DEFAULT, service.repository.toneFor("🙏"))
    }

    @Test
    fun `pas de bulle pour un glissement horizontal ou un emoji sans teinte`() {
        swipe(stripCell("🙏"), dx = 120f, dy = -10f)
        assertFalse(popup.isShowing)
        swipe(stripCell("😂"), dx = 0f, dy = -120f)
        assertFalse(popup.isShowing)
        assertTrue(service.repository.recentEmojis().isEmpty())
    }

    @Test
    fun `la teinte globale efface les choix emoji par emoji`() {
        service.repository.setEmojiTone("🙏", SkinTone.DARK)
        assertEquals(SkinTone.DARK, service.repository.toneFor("🙏"))
        val panel = find(root, EmojiPanelView::class.java)!!
        panel.selectSkinTone(SkinTone.LIGHT)
        assertTrue(service.repository.emojiTones().isEmpty())
        assertEquals(SkinTone.LIGHT, service.repository.toneFor("🙏"))
        assertTrue("🙏🏻" in service.repository.emojis(EmojiCategory.PEOPLE))
    }

    @Test
    fun `la grille defile horizontalement`() {
        val panel = find(root, EmojiPanelView::class.java)!!
        val grid = find(panel, RecyclerView::class.java)!!
        assertEquals(RecyclerView.HORIZONTAL, (grid.layoutManager as GridLayoutManager).orientation)
    }
}
