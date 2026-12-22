package app.emojet.keyboard.ime

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(AndroidJUnit4::class)
@Config(sdk = [30, 34, 35, 36])
class NavigationBarSpaceTest {

    private val bars = WindowInsetsCompat.Type.navigationBars()
    private fun insets(shown: Boolean) = WindowInsetsCompat.Builder()
        .setInsets(bars, if (shown) Insets.of(0, 0, 0, 144) else Insets.NONE)
        .setInsetsIgnoringVisibility(bars, Insets.of(0, 0, 0, 144))
        .setVisible(bars, shown).build()

    /** Marge basse obtenue pour une vue posée à [freeBelow] px du bas de la fenêtre. */
    private fun space(root: WindowInsetsCompat, dispatched: WindowInsetsCompat, freeBelow: Int = 0): Int {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val view = View(activity)
        var bottom = -1
        NavigationBarSpace(view, { root }) { _, _, b -> bottom = b; view.setPadding(0, 0, 0, b) }.install()
        val decor = activity.window.decorView as FrameLayout
        decor.addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 300, Gravity.BOTTOM).apply { bottomMargin = freeBelow })
        ShadowLooper.idleMainLooper()
        ViewCompat.dispatchApplyWindowInsets(view, dispatched)
        view.viewTreeObserver.dispatchOnPreDraw()
        return bottom
    }

    @Test fun `barre visible`() = assertEquals(144, space(insets(true), insets(true)))

    @Test fun `barre declaree masquee par une application en plein ecran`() = assertEquals(144, space(insets(false), insets(false)))

    @Test fun `pas de double marge si la fenetre s'arrete deja au-dessus de la barre`() =
        assertEquals(0, space(insets(true), WindowInsetsCompat.CONSUMED, freeBelow = 144))

    @Test fun `aucune barre`() = assertEquals(0, space(WindowInsetsCompat.CONSUMED, WindowInsetsCompat.CONSUMED))
}
