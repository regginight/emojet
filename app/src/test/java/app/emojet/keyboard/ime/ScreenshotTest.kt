package app.emojet.keyboard.ime

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.emojet.keyboard.settings.KeyboardSettings
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Crée le vrai service de saisie, construit son interface et la rend en PNG
 * (dossier app/build/screenshots). Sert de test « fumée » du service complet
 * et de source pour les captures de la fiche Play Store.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {

    private fun render(dark: Boolean, emoji: Boolean, name: String, counter: Int = 0, search: String? = null,
        tone: app.emojet.keyboard.emoji.SkinTone? = null, picker: Boolean = false,
        tonePopup: String? = null,
    ) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        PreferenceManager.getDefaultSharedPreferences(ctx).edit()
            .putString(KeyboardSettings.KEY_THEME, if (dark) "DARK" else "LIGHT")
            .commit()
        val service = Robolectric.setupService(EmojetInputMethodService::class.java)
        val view = service.onCreateInputView()
        if (emoji) {
            val kb = findKeyboard(view)!!
            kb.listener!!.onKey(app.emojet.keyboard.keyboard.Key(app.emojet.keyboard.keyboard.KeyType.EMOJI), null)
        }
        if (tone != null || picker || tonePopup != null) {
            val panel = findPanel(view)!!
            if (tone != null) panel.selectSkinTone(tone)
            panel.showCategory(app.emojet.keyboard.emoji.EmojiCategory.PEOPLE)
            if (picker) panel.showTonePicker(true)
        }
        if (search != null) {
            val kb = findKeyboard(view)!!
            service.openSearch()
            search.forEach { kb.listener!!.onKey(app.emojet.keyboard.keyboard.Key.char(it.toString()), it.toString()) }
        }
        if (counter > 0) service.showCounter("😂", counter, limit = false)
        val width = ctx.resources.displayMetrics.widthPixels
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()   // ajustement de la grille (post)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        if (tonePopup != null) {
            // Équivalent d'un glissement vers le haut sur cet emoji de la grille
            val cell = findCell(findPanel(view)!!, tonePopup)!!
            service.showEmojiTones(cell, cell.tag as String)
            view.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        }
        val bmp = Bitmap.createBitmap(view.measuredWidth, view.measuredHeight, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(view.measuredHeight > 0)
    }

    private fun findCell(v: View, base: String): View? {
        if (v is android.widget.TextView && (v.tag as? String)?.let(app.emojet.keyboard.emoji.SkinTone::baseOf) == base) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findCell(v.getChildAt(i), base)?.let { return it }
        return null
    }

    private fun findPanel(v: View): app.emojet.keyboard.emoji.EmojiPanelView? {
        if (v is app.emojet.keyboard.emoji.EmojiPanelView) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findPanel(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun findKeyboard(v: View): app.emojet.keyboard.keyboard.KeyboardView? {
        if (v is app.emojet.keyboard.keyboard.KeyboardView) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findKeyboard(v.getChildAt(i))?.let { return it }
        return null
    }

    // --- Versions françaises (AZERTY), utilisées pour la fiche Play Store ---
    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frLettersLight() = render(dark = false, emoji = false, name = "fr_keyboard_light")

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frLettersDark() = render(dark = true, emoji = false, name = "fr_keyboard_dark")

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frEmojiBurst() = render(dark = false, emoji = true, name = "fr_emoji_burst_light", counter = 27)

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frEmojiBurstDark() = render(dark = true, emoji = true, name = "fr_emoji_burst_dark", counter = 42)

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frSearch() = render(dark = false, emoji = false, name = "fr_search_light", search = "chat")

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frSearchDark() = render(dark = true, emoji = false, name = "fr_search_dark", search = "coeur")

    @Test fun searchLight() = render(dark = false, emoji = false, name = "search_light", search = "cat")

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frSkinTonePicker() = render(dark = false, emoji = true, name = "fr_skin_tone_picker", tone = app.emojet.keyboard.emoji.SkinTone.MEDIUM, picker = true)

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frSkinToneDark() = render(dark = true, emoji = true, name = "fr_skin_tone_dark", tone = app.emojet.keyboard.emoji.SkinTone.MEDIUM_DARK)

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frSkinTonePerEmoji() = render(dark = false, emoji = true, name = "fr_skin_tone_per_emoji", tonePopup = "👍")

    @Test fun skinTonePerEmoji() = render(dark = false, emoji = true, name = "skin_tone_per_emoji", tonePopup = "👍")

    @Test fun skinToneLight() = render(dark = false, emoji = true, name = "skin_tone_light", tone = app.emojet.keyboard.emoji.SkinTone.MEDIUM_LIGHT)

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frSetupScreen() {
        val activity = Robolectric.buildActivity(app.emojet.keyboard.ui.MainActivity::class.java).setup().get()
        val root = activity.window.decorView
        val w = activity.resources.displayMetrics.widthPixels
        val h = activity.resources.displayMetrics.heightPixels
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        File("build/screenshots").mkdirs()
        File("build/screenshots/fr_setup.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun lettersLight() = render(dark = false, emoji = false, name = "keyboard_light")
    @Test fun lettersDark() = render(dark = true, emoji = false, name = "keyboard_dark")
    @Test fun emojiLight() = render(dark = false, emoji = true, name = "emoji_light")
    @Test fun emojiBurst() = render(dark = false, emoji = true, name = "emoji_burst_light", counter = 27)
    @Test fun emojiBurstDark() = render(dark = true, emoji = true, name = "emoji_burst_dark", counter = 27)
    @Test fun emojiDark() = render(dark = true, emoji = true, name = "emoji_dark")
}
