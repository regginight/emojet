package app.emojet.keyboard.ime

import android.view.View
import android.view.ViewGroup
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.emojet.keyboard.emoji.EmojiSearchBarView
import app.emojet.keyboard.keyboard.EnterAction
import app.emojet.keyboard.keyboard.Key
import app.emojet.keyboard.keyboard.KeyType
import app.emojet.keyboard.keyboard.KeyboardView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric

/** Parcours complet dans le vrai service : 🔍 → taper « chat » → résultats → effacer → retour. */
@RunWith(AndroidJUnit4::class)
class EmojiSearchServiceTest {

    private fun <T : View> find(v: View, type: Class<T>): T? {
        if (type.isInstance(v)) return type.cast(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), type)?.let { return it }
        return null
    }

    @Test
    fun `rechercher chat puis revenir`() {
        val service = Robolectric.setupService(EmojetInputMethodService::class.java)
        val root = service.onCreateInputView()
        val keyboard = find(root, KeyboardView::class.java)!!
        val bar = find(root, EmojiSearchBarView::class.java)!!

        service.openSearch()
        assertEquals(View.VISIBLE, bar.visibility)
        assertEquals(View.VISIBLE, keyboard.visibility)
        assertEquals(EnterAction.SEARCH, keyboard.enterAction)

        "chat".forEach { keyboard.listener!!.onKey(Key.char(it.toString()), it.toString()) }
        assertEquals("chat", bar.query)
        assertTrue("résultats : ${bar.results.take(5)}", "🐱" in bar.results.take(5))

        keyboard.listener!!.onDelete()
        assertEquals("cha", bar.query)
        keyboard.listener!!.onKey(Key(KeyType.SPACE), null)
        assertEquals("cha ", bar.query)

        // Entrée = terminer la recherche → retour au panneau emoji
        keyboard.listener!!.onKey(Key(KeyType.ENTER), null)
        assertEquals(View.GONE, bar.visibility)
        assertEquals(View.INVISIBLE, keyboard.visibility)
    }
}
