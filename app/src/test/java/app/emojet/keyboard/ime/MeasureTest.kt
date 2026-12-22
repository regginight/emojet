package app.emojet.keyboard.ime

import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric

@RunWith(AndroidJUnit4::class)
class MeasureTest {
    /** Ouvrir la liste des styles ne doit pas faire « sauter » l'application au-dessus du clavier. */
    @Test fun `la liste des styles garde la hauteur du clavier`() {
        val service = Robolectric.setupService(EmojetInputMethodService::class.java)
        val root = service.onCreateInputView()
        fun height(): Int {
            root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(5000, View.MeasureSpec.AT_MOST))
            return root.measuredHeight
        }
        val before = height()
        service.openTextStyles()
        assertEquals(before, height())
    }
}
