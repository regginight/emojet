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
        tonePopup: String? = null, prefs: Map<String, Any> = emptyMap(), custom: Boolean = false, styles: Boolean = false,
        typed: String = "", after: EditorService.(View) -> Unit = {},
    ) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        PreferenceManager.getDefaultSharedPreferences(ctx).edit()
            .putString(KeyboardSettings.KEY_THEME, if (dark) "DARK" else "LIGHT")
            .apply { prefs.forEach { (k, v) -> when (v) { is String -> putString(k, v); is Int -> putInt(k, v); is Boolean -> putBoolean(k, v) } } }
            .commit()
        if (custom) app.emojet.keyboard.custom.CustomEmojiStore(ctx).let { store ->
            app.emojet.keyboard.ui.ScreensTest.SAMPLES.reversed().forEach { store.save(it, null) }
        }
        app.emojet.keyboard.suggest.WordDictionaries.load(ctx, name.substringBefore('_').takeIf { it in app.emojet.keyboard.suggest.WordDictionaries.LANGUAGES } ?: "en")
        val service = Robolectric.setupService(EditorService::class.java)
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
        if (custom) findPanel(view)!!.showCategory(app.emojet.keyboard.emoji.EmojiCategory.CUSTOM)
        if (styles) service.openTextStyles()
        if (search != null) {
            val kb = findKeyboard(view)!!
            service.openSearch()
            search.forEach { kb.listener!!.onKey(app.emojet.keyboard.keyboard.Key.char(it.toString()), it.toString()) }
        }
        if (typed.isNotEmpty()) service.currentInputConnection.commitText(typed, 1)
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
        service.after(view)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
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

    // --- Personnalisation (2.0) ---
    private fun look(name: String, vararg prefs: Pair<String, Any>, emoji: Boolean = false, counter: Int = 0) =
        render(dark = false, emoji = emoji, name = name, prefs = prefs.toMap(), counter = counter)

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frLookSunset() = look("fr_look_sunset", "wallpaper" to "gradient:SUNSET", "key_opacity" to 70, "key_font" to "FREDOKA", "key_corner" to 18, "space_label" to "Bisous 😘")

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frLookGalaxy() = look("fr_look_galaxy", "theme" to "NEON", "wallpaper" to "gradient:GALAXY", "key_look" to "OUTLINED", "key_font" to "ORBITRON", "key_corner" to 12, "number_row" to true)

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frLookHearts() = look("fr_look_hearts", "theme" to "CANDY", "wallpaper" to "emoji:HEARTS", "key_opacity" to 80, "key_font" to "PACIFICO", "key_corner" to 26)

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frLookFlat() = look("fr_look_flat", "theme" to "OCEAN", "key_look" to "FLAT", "key_font" to "BANGERS", "key_text_size" to 130)

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frLookEmojiPanel() = look("fr_look_panel", "wallpaper" to "gradient:SKY", "key_opacity" to 60, "emoji_size" to 130, emoji = true, counter = 1287)

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frMyEmojisPanel() = render(dark = false, emoji = true, name = "fr_my_emojis_panel", custom = true)

    @Test fun myEmojisPanel() = render(dark = false, emoji = true, name = "my_emojis_panel", custom = true)

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frTextStyles() = render(dark = false, emoji = false, name = "fr_text_styles", styles = true, prefs = mapOf("text_style" to "SCRIPT"))

    @Test fun lookSunset() = look("look_sunset", "wallpaper" to "gradient:SUNSET", "key_opacity" to 70, "key_font" to "FREDOKA", "key_corner" to 18, "space_label" to "XOXO 😘")
    @Test fun lookGalaxy() = look("look_galaxy", "theme" to "NEON", "wallpaper" to "gradient:GALAXY", "key_look" to "OUTLINED", "key_font" to "ORBITRON", "key_corner" to 12, "number_row" to true)
    @Test fun textStyles() = render(dark = false, emoji = false, name = "text_styles", styles = true, prefs = mapOf("text_style" to "SCRIPT"))

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frSuggestions() = render(dark = false, emoji = false, name = "fr_suggestions", typed = "Joyeux anniv")

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frSuggestionsAdd() = render(dark = true, emoji = false, name = "fr_suggestions_add", typed = "Coucou Zoéline")

    @Test fun suggestions() = render(dark = false, emoji = false, name = "suggestions", typed = "Happy birth")

    // --- 3.0 : glissement, outils, une main ---
    /** Doigt encore posé après avoir tracé [word] : la traînée est visible. */
    private fun drawGlide(view: View, word: String) {
        val keyboard = findKeyboard(view)!!
        GestureTest.glide(keyboard, word, release = false)
    }
    private fun EditorService.showTools(vararg clips: String) {
        val manager = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clips.forEach { manager.setPrimaryClip(android.content.ClipData.newPlainText("", it)) }
        openTools()
    }

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frGlide() = render(dark = false, emoji = false, name = "fr_glide", typed = "Joyeux ", after = { drawGlide(it, "anniversaire") })
    @Test fun glide() = render(dark = false, emoji = false, name = "glide", typed = "Happy ", after = { drawGlide(it, "birthday") })
    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frTools() = render(dark = false, emoji = false, name = "fr_tools", after = { showTools("Le code de la porte est 4821", "12 rue des Lilas, 75011 Paris", "J'arrive dans 10 minutes 🏃") })
    @Test fun tools() = render(dark = false, emoji = false, name = "tools", after = { showTools("The door code is 4821", "12 Lilac Street", "I'll be there in 10 minutes 🏃") })
    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frOneHand() = render(dark = false, emoji = false, name = "fr_one_hand", typed = "Pizza", prefs = mapOf("one_hand" to "RIGHT"))
    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frNumbers() = render(dark = false, emoji = false, name = "fr_numbers", after = {
        info.inputType = android.text.InputType.TYPE_CLASS_PHONE
        onStartInputView(info, false)
    })
    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frEmail() = render(dark = false, emoji = false, name = "fr_email", after = {
        info.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        onStartInputView(info, false)
    })

    // --- 3.1 : fresque ---
    private fun EditorService.paintFresco(view: View, brush: String) {
        openFresco()
        fun click(v: View): Boolean = if (v.tag == brush && v is android.widget.TextView && v.parent is android.widget.GridLayout) v.performClick()
            else v is android.view.ViewGroup && (0 until v.childCount).any { click(v.getChildAt(it)) }
        click(view.find(app.emojet.keyboard.fresco.FrescoPanelView::class.java)!!)
    }
    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frFresco() = render(dark = false, emoji = false, name = "fr_fresco", typed = "mdr", after = { paintFresco(it, "😂") })
    @Test fun fresco() = render(dark = false, emoji = false, name = "fresco", typed = "lol", after = { paintFresco(it, "😂") })
    @Test @Config(qualifiers = "fr-rFR-w360dp-h640dp-xhdpi")
    fun frFrescoShape() = app.emojet.keyboard.fresco.FrescoShape.entries.forEach { shape ->
        render(dark = shape.ordinal % 2 == 1, emoji = false, name = "fr_fresco_${shape.name.lowercase()}", after = { view ->
            openFresco()
            view.find(app.emojet.keyboard.fresco.FrescoPanelView::class.java)!!.canvas.fresco = shape.paint("🌸")
        })
    }

    // --- 3.2 : menu ✨ et message secret ---
    private fun EditorService.readSecret(view: View, message: String) {
        val key = listOf("🐱", "🍕", "🚀", "🌸")
        val coded = app.emojet.keyboard.secret.SecretCodec.encode(message, key)
        (getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
            .setPrimaryClip(android.content.ClipData.newPlainText("", coded))
        val panel = view.find(app.emojet.keyboard.secret.SecretPanelView::class.java)!!
        openSecret()
        fun click(v: View, text: String): Boolean = if (v is android.widget.TextView && v.text.toString() == text && v.hasOnClickListeners()) v.performClick()
            else v is android.view.ViewGroup && (0 until v.childCount).any { click(v.getChildAt(it), text) }
        fun shows(v: View): Boolean = (v is android.widget.TextView && v.text.toString() == message) ||
            v is android.view.ViewGroup && (0 until v.childCount).any { shows(v.getChildAt(it)) }
        key.forEach { click(panel, it) }
        click(panel, getString(app.emojet.keyboard.R.string.secret_read))
        repeat(1000) { if (!shows(panel)) { Thread.sleep(10); org.robolectric.shadows.ShadowLooper.idleMainLooper() } }
        assertTrue(shows(panel))
    }
    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frSecret() = render(dark = true, emoji = false, name = "fr_secret", after = { readSecret(it, "Surprise pour Léa samedi à 20 h, chut ! 🤫") })
    @Test fun secret() = render(dark = true, emoji = false, name = "secret", after = { readSecret(it, "Surprise for Leah on Saturday, shh! 🤫") })
    @Test @Config(qualifiers = "fr-rFR-w360dp-h640dp-xhdpi")
    fun frSecretWrite() = render(dark = false, emoji = false, name = "fr_secret_write", typed = "On se retrouve derrière le cinéma", after = { openSecret() })
    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frMagic() = render(dark = false, emoji = false, name = "fr_magic", after = { openMagic() })
    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
    fun frStrip() = render(dark = false, emoji = false, name = "fr_strip")

    // --- 3.3 : captures de la fiche Play Store dans les autres langues ---
    private fun store(tag: String, laugh: String, wish: String, party: String, kisses: String, secret: String) {
        val l = tag.substringBefore('-')
        fun shot(name: String, block: () -> Unit) {
            org.robolectric.RuntimeEnvironment.setQualifiers("$tag-w411dp-h891dp-xxhdpi")
            val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
            PreferenceManager.getDefaultSharedPreferences(ctx).edit().clear().commit()
            println("capture $l $name")
            block()
        }
        shot("burst") { render(dark = false, emoji = true, name = "${l}_emoji_burst_light", counter = 27) }
        shot("fresco") { render(dark = false, emoji = false, name = "${l}_fresco", typed = laugh, after = { paintFresco(it, "😂") }) }
        shot("secret") { render(dark = true, emoji = false, name = "${l}_secret", after = { readSecret(it, secret) }) }
        shot("glide") { render(dark = false, emoji = false, name = "${l}_glide", typed = "$wish ", after = { drawGlide(it, party) }) }
        shot("dark") { render(dark = true, emoji = false, name = "${l}_keyboard_dark") }
        shot("magic") { render(dark = false, emoji = false, name = "${l}_magic", after = { openMagic() }) }
        shot("sunset") { look("${l}_look_sunset", "wallpaper" to "gradient:SUNSET", "key_opacity" to 70, "key_font" to "FREDOKA", "key_corner" to 18, "space_label" to kisses) }
        shot("galaxy") { look("${l}_look_galaxy", "theme" to "NEON", "wallpaper" to "gradient:GALAXY", "key_look" to "OUTLINED", "key_font" to "ORBITRON", "key_corner" to 12, "number_row" to true) }
        shot("mine") { render(dark = false, emoji = true, name = "${l}_my_emojis_panel", custom = true) }
    }
    @Test fun storeGerman() = store("de-rDE", "lol", "Alles Gute zum", "geburtstag", "Küsschen 😘", "Überraschung für Lea am Samstag, psst! 🤫")
    @Test fun storeSpanish() = store("es-rES", "jaja", "Feliz", "cumpleaños", "Besos 😘", "Sorpresa para Lea el sábado, ¡shh! 🤫")
    @Test fun storeItalian() = store("it-rIT", "ahah", "Buon", "compleanno", "Baci 😘", "Sorpresa per Lea sabato, shh! 🤫")
    @Test fun storePortuguese() = store("pt-rBR", "kkk", "Feliz", "aniversario", "Beijos 😘", "Surpresa para a Lea no sábado, shh! 🤫")
    @Test fun storeDutch() = store("nl-rNL", "lol", "Fijne", "verjaardag", "Kusjes 😘", "Verrassing voor Lea op zaterdag, sst! 🤫")

    /** Icône adaptative sous les masques rond et arrondi des lanceurs, et icône à thème. */
    @Test fun launcherIcon() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val size = 432; val visible = 288f; val inset = 72f   // 108 dp dont 72 visibles
        val bmp = Bitmap.createBitmap(3 * 300, 300, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        fun draw(column: Int, radius: Float, vararg layers: Int) {
            val save = canvas.save()
            canvas.translate(column * 300f + 6, 6f)
            canvas.clipPath(android.graphics.Path().apply { addRoundRect(0f, 0f, visible, visible, radius, radius, android.graphics.Path.Direction.CW) })
            if (layers.size == 1) canvas.drawColor(0xFFD8E2FF.toInt())
            canvas.translate(-inset, -inset)
            layers.forEach { ctx.getDrawable(it)!!.apply { setBounds(0, 0, size, size) }.draw(canvas) }
            canvas.restoreToCount(save)
        }
        val background = app.emojet.keyboard.R.drawable.ic_launcher_background
        val foreground = app.emojet.keyboard.R.drawable.ic_launcher_foreground
        draw(0, 144f, background, foreground)
        draw(1, 70f, background, foreground)
        draw(2, 144f, app.emojet.keyboard.R.drawable.ic_launcher_monochrome)
        File("build/screenshots").mkdirs()
        File("build/screenshots/launcher_icon.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
