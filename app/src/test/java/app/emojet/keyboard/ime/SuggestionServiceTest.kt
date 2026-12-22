package app.emojet.keyboard.ime

import android.text.InputType
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.emojet.keyboard.keyboard.Key
import app.emojet.keyboard.keyboard.KeyType
import app.emojet.keyboard.keyboard.KeyboardView
import app.emojet.keyboard.settings.KeyboardSettings
import app.emojet.keyboard.suggest.PersonalWords
import app.emojet.keyboard.suggest.SuggestionBarView
import app.emojet.keyboard.suggest.WordDictionaries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** Suggestions dans le vrai service : frappe, choix, espaces, champs exclus. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-rFR")
class SuggestionServiceTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var service: EditorService
    private lateinit var root: View

    @Before fun start() {
        WordDictionaries.load(context, "fr")
        start { }
    }

    private fun start(configure: EditorService.() -> Unit) {
        service = Robolectric.setupService(EditorService::class.java)
        service.configure()
        root = service.onCreateInputView()
        idle()
    }

    private fun pref(edit: android.content.SharedPreferences.Editor.() -> Unit) =
        PreferenceManager.getDefaultSharedPreferences(context).edit().apply(edit).commit()
    private fun idle() = ShadowLooper.idleMainLooper()
    private val bar get() = root.find(SuggestionBarView::class.java)!!
    private val cells get() = (0 until bar.childCount).map(bar::getChildAt).filterIsInstance<TextView>()
    private val words get() = cells.map { it.text.toString() }.filter { it.isNotEmpty() }
    private fun key(type: KeyType) { root.find(KeyboardView::class.java)!!.listener!!.onKey(Key(type), null); idle() }
    private fun type(text: String) {
        val listener = root.find(KeyboardView::class.java)!!.listener!!
        text.forEach { if (it == ' ') listener.onKey(Key(KeyType.SPACE), null) else listener.onKey(Key.char("$it"), "$it") }
        idle()
    }
    private fun pick(word: String) {
        assertTrue("$word dans $words", cells.first { it.text.toString() == word }.performClick())
        idle()
    }

    @Test fun `taper, choisir, ponctuer`() {
        type("Bonj")
        assertEquals("la meilleure au centre", "Bonjour", cells[1].text.toString())
        pick("Bonjour")
        assertEquals("Bonjour ", service.text)
        type(",")
        assertEquals("Bonjour,", service.text)
        type(" je su")
        pick("suis")
        assertEquals("Bonjour, je suis ", service.text)
        type(" ")
        assertEquals("pas d'espace en double", "Bonjour, je suis ", service.text)
        assertTrue("mot suivant propose", words.isNotEmpty())
        type("!")
        assertEquals("Bonjour, je suis !", service.text)
    }

    @Test fun `effacer apres un choix`() {
        type("bonj")
        pick("bonjour")
        key(KeyType.DELETE)
        assertEquals("bonjour", service.text)
        type(" ")
        assertEquals("bonjour ", service.text)
    }

    @Test fun `ajouter un mot, a la demande seulement`() {
        type("Zoéline")
        assertTrue("rien n'est retenu tout seul", PersonalWords(context).all.isEmpty())
        pick("＋ Zoéline")
        assertEquals("Zoéline ", service.text)
        assertEquals(listOf("Zoéline"), PersonalWords(context).all)
        type("zoé")
        assertTrue("$words", "Zoéline" in words)
    }

    @Test fun `navigation privee - pas d'ajout`() {
        start { info.imeOptions = EditorInfoCompat.IME_FLAG_NO_PERSONALIZED_LEARNING }
        type("Zoéline")
        assertFalse("$words", words.any { it.startsWith("＋") })
    }

    @Test fun `champs sans suggestions`() {
        val text = InputType.TYPE_CLASS_TEXT
        for (type in listOf(
            text or InputType.TYPE_TEXT_VARIATION_PASSWORD, text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            text or InputType.TYPE_TEXT_VARIATION_URI, text or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
            InputType.TYPE_CLASS_NUMBER,
        )) {
            start { info.inputType = type }
            assertFalse("type $type", bar.isVisible)
            type("bonj")
            assertTrue(words.isEmpty())
        }
    }

    @Test fun `desactivable, et langue au choix`() {
        pref { putBoolean(KeyboardSettings.KEY_SUGGESTIONS, false) }
        start { }
        assertFalse(bar.isVisible)
        pref { putBoolean(KeyboardSettings.KEY_SUGGESTIONS, true); putString(KeyboardSettings.KEY_SUGGESTION_LANGUAGE, "en") }
        WordDictionaries.load(context, "en")
        start { }
        type("tomor")
        assertTrue("$words", "tomorrow" in words)
    }

    @Test fun `avec un style d'ecriture`() {
        pref { putString(KeyboardSettings.KEY_TEXT_STYLE, "BOLD") }
        start { }
        type("bonj")
        pick("bonjour")
        assertEquals("𝗯𝗼𝗻𝗷𝗼𝘂𝗿 ", service.text)
    }

    @Test fun `le panneau emoji garde la meme hauteur`() {
        fun height(): Int {
            root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(5000, View.MeasureSpec.AT_MOST))
            return root.measuredHeight
        }
        val before = height()
        key(KeyType.EMOJI)
        assertFalse(bar.isVisible)
        assertEquals(before, height())
    }

    @Test fun `espace corrige, effacer annule`() {
        type("bonjuor")
        assertEquals("annoncee au centre", "bonjour", cells[1].text.toString())
        type(" ")
        assertEquals("bonjour ", service.text)
        key(KeyType.DELETE)
        assertEquals("bonjuor ", service.text)
        key(KeyType.DELETE)
        assertEquals("bonjuor", service.text)
        type(" ")
        assertEquals("un mot retabli n'est plus corrige", "bonjuor ", service.text)
        type("cest, ")
        assertEquals("bonjuor c'est, ", service.text)
        key(KeyType.DELETE)
        assertEquals("annulation seulement juste apres", "bonjuor c'est,", service.text)
    }

    @Test fun `pas de correction quand elle est desactivee ou hors sujet`() {
        pref { putBoolean(KeyboardSettings.KEY_AUTO_CORRECT, false) }
        type("bonjuor ")
        assertEquals("bonjuor ", service.text)
        pref { putBoolean(KeyboardSettings.KEY_AUTO_CORRECT, true) }
        start { info.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        type("bonjuor ")
        assertEquals("bonjuor ", service.text)
    }

    @Test fun `correction avec un style d'ecriture`() {
        pref { putString(KeyboardSettings.KEY_TEXT_STYLE, "BOLD") }
        start { }
        type("bonjuor ")
        assertEquals("𝗯𝗼𝗻𝗷𝗼𝘂𝗿 ", service.text)
        key(KeyType.DELETE)
        assertEquals("𝗯𝗼𝗻𝗷𝘂𝗼𝗿 ", service.text)
    }
}
