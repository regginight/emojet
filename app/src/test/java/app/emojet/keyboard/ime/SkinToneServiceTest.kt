package app.emojet.keyboard.ime

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.emojet.keyboard.emoji.EmojiCategory
import app.emojet.keyboard.emoji.EmojiPanelView
import app.emojet.keyboard.emoji.EmojiSearchBarView
import app.emojet.keyboard.emoji.SkinTone
import app.emojet.keyboard.keyboard.Key
import app.emojet.keyboard.keyboard.KeyType
import app.emojet.keyboard.keyboard.KeyboardView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric

/** Teinte de peau dans le vrai service : bouton ✋ → choix → panneau, barre rapide, recherche. */
@RunWith(AndroidJUnit4::class)
class SkinToneServiceTest {

    private fun <T : View> find(v: View, type: Class<T>): T? {
        if (type.isInstance(v)) return type.cast(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), type)?.let { return it }
        return null
    }

    private fun texts(v: View, out: MutableList<String> = ArrayList()): List<String> {
        if (v is TextView && v.visibility == View.VISIBLE) out += v.text.toString()
        if (v is ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), out)
        return out
    }

    @Test
    fun `choisir une teinte dans le panneau`() {
        val service = Robolectric.setupService(EmojetInputMethodService::class.java)
        val root = service.onCreateInputView()
        val keyboard = find(root, KeyboardView::class.java)!!
        val panel = find(root, EmojiPanelView::class.java)!!
        keyboard.listener!!.onKey(Key(KeyType.EMOJI), null)

        assertEquals(SkinTone.DEFAULT, service.repository.skinTone)
        assertTrue("👍" in service.repository.emojis(EmojiCategory.PEOPLE))

        panel.showTonePicker(true)
        assertTrue(panel.isTonePickerOpen)
        panel.selectSkinTone(SkinTone.MEDIUM_DARK)
        assertFalse(panel.isTonePickerOpen)

        // Mémorisée dans les réglages (même clé que l'écran Paramètres)
        val prefs = PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext())
        assertEquals("MEDIUM_DARK", prefs.getString("skin_tone", null))

        // Panneau : mains et personnes teintées, le reste intact
        val people = service.repository.emojis(EmojiCategory.PEOPLE)
        assertTrue("👍🏾" in people && "👋🏾" in people && "🧑🏾" in people)
        assertFalse("👍" in people)
        assertTrue("😂" in service.repository.emojis(EmojiCategory.SMILEYS))

        // Barre rapide (favoris 🙏 👍 👏…)
        assertTrue("🙏🏾" in texts(root))

        // Écrire + rafale : c'est la forme teintée qui est envoyée et mémorisée
        service.commitEmoji("👍🏾", 1)
        service.onEmojiGestureEnd("👍🏾", 1)
        assertEquals("👍🏾", service.repository.recentEmojis().first())

        // Recherche : « pouce » → 👍🏾
        service.openSearch()
        val bar = find(root, EmojiSearchBarView::class.java)!!
        "pouce".forEach { keyboard.listener!!.onKey(Key.char(it.toString()), it.toString()) }
        assertEquals(bar.results.take(5).toString(), "👍🏾", bar.results.first())
    }

    @Test
    fun `reglage modifie dans les Parametres pris en compte sans redemarrer`() {
        val service = Robolectric.setupService(EmojetInputMethodService::class.java)
        service.onCreateInputView()
        PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext<android.content.Context>())
            .edit().putString("skin_tone", "LIGHT").commit()
        assertTrue("👋🏻" in service.repository.emojis(EmojiCategory.PEOPLE))
        PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext<android.content.Context>())
            .edit().putString("skin_tone", "DEFAULT").commit()
        assertTrue("👋" in service.repository.emojis(EmojiCategory.PEOPLE))
    }
}
