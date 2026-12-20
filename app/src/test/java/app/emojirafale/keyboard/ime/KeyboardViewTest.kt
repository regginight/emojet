package app.emojirafale.keyboard.ime

import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.emojirafale.keyboard.keyboard.Key
import app.emojirafale.keyboard.keyboard.KeyType
import app.emojirafale.keyboard.keyboard.KeyboardLayouts
import app.emojirafale.keyboard.keyboard.KeyboardView
import app.emojirafale.keyboard.keyboard.ShiftState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.LooperMode
import java.time.Duration

@RunWith(AndroidJUnit4::class)
@LooperMode(LooperMode.Mode.PAUSED)
class KeyboardViewTest {

    private lateinit var view: KeyboardView
    private val typed = mutableListOf<String>()
    private val keys = mutableListOf<KeyType>()
    private var deletes = 0

    @Before
    fun setUp() {
        view = KeyboardView(ApplicationProvider.getApplicationContext())
        view.keyboardLayout = KeyboardLayouts.AZERTY
        view.keyHeightPx = 100
        view.listener = object : KeyboardView.Listener {
            override fun onKey(key: Key, text: String?) { keys += key.type; text?.let { typed += it } }
            override fun onAlternate(text: String) { typed += text }
            override fun onDelete() { deletes++ }
            override fun onSpaceLongPress() {}
            override fun onKeyDownFeedback(key: Key) {}
        }
        view.measure(
            View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        view.layout(0, 0, 1000, view.measuredHeight)
    }

    private fun tap(x: Float, y: Float, holdMs: Long = 50) {
        val down = SystemClock.uptimeMillis()
        view.dispatchTouchEvent(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(holdMs))
        view.dispatchTouchEvent(MotionEvent.obtain(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, x, y, 0))
    }

    @Test
    fun `hauteur = 4 rangees`() {
        assertEquals(400, view.measuredHeight)
    }

    @Test
    fun `taper la premiere touche ecrit a puis z`() {
        tap(50f, 50f)     // 1re touche de la 1re rangée (100 px de large)
        tap(150f, 50f)
        assertEquals(listOf("a", "z"), typed)
    }

    @Test
    fun `majuscule appliquee`() {
        view.shiftState = ShiftState.ON
        tap(50f, 50f)
        assertEquals(listOf("A"), typed)
    }

    @Test
    fun `appui long sur e propose e accent aigu`() {
        tap(250f, 50f, holdMs = 400)   // « e » est la 3e touche
        assertEquals(listOf("é"), typed)
    }

    @Test
    fun `maintenir effacer repete la suppression`() {
        tap(950f, 250f, holdMs = 1000) // effacer : à droite de la 3e rangée
        assertTrue("au moins 5 suppressions, obtenu $deletes", deletes >= 5)
    }

    @Test
    fun `touche emoji`() {
        tap(200f, 350f)                // 2e touche de la rangée du bas
        assertEquals(listOf(KeyType.EMOJI), keys)
    }
}
