package app.emojet.keyboard.custom

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputContentInfo
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.view.isVisible
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.emojet.keyboard.core.TextStyle
import app.emojet.keyboard.emoji.EmojiCategory
import app.emojet.keyboard.ime.EmojetInputMethodService
import app.emojet.keyboard.ime.ImageNoticeView
import app.emojet.keyboard.keyboard.Key
import app.emojet.keyboard.keyboard.KeyboardView
import app.emojet.keyboard.settings.KeyboardSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.GraphicsMode
import kotlin.random.Random

/** Emojis créés : recette, enregistrement, puis envoi par le vrai service de saisie. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CustomEmojiTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store = CustomEmojiStore(context)
    private val sample = EmojiRecipe(
        shape = FaceShape.CAT, color = Color.CYAN, eyes = Eyes.HEARTS, eyeScale = 1.2f, brows = Brows.SAD, mouth = Mouth.VAMPIRE,
        mouthScale = 0.8f, extras = setOf(Extra.CROWN, Extra.TEARS), text = "MDR", textColor = Color.RED,
        strokes = listOf(Stroke(Color.BLUE, 5f, false, listOf(1f, 2.5f, 30f, 40.1f)), Stroke(0, 3f, true, listOf(5f, 5f))),
    )

    /** FileProvider garde en statique le dossier du test précédent (Robolectric en change à chaque test). */
    @Before fun resetFileProvider() {
        val cache = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
        (cache.get(null) as MutableMap<*, *>).clear()
    }

    @Test fun `recette relue a l'identique`() = assertEquals(sample, EmojiRecipe.fromJson(sample.toJson()))

    @Test fun `recette d'une version future ou incomplete`() {
        assertEquals(EmojiRecipe(), EmojiRecipe.fromJson("{}"))
        assertEquals(EmojiRecipe(), EmojiRecipe.fromJson("""{"version":9,"shape":"CUBE","extras":["LASER"],"eyes":"LASER"}"""))
    }

    @Test fun `toutes les options se dessinent et different`() {
        val composer = EmojiComposer(context)
        fun pixels(r: EmojiRecipe) = composer.render(r, null, 64).let { b -> IntArray(64 * 64).also { b.getPixels(it, 0, 64, 0, 0, 64, 64) }.toList() }
        val base = EmojiRecipe()
        assertEquals(FaceShape.entries.size, FaceShape.entries.map { pixels(base.copy(shape = it)) }.distinct().size)
        assertEquals(Eyes.entries.size, Eyes.entries.map { pixels(base.copy(eyes = it)) }.distinct().size)
        assertEquals(Mouth.entries.size, Mouth.entries.map { pixels(base.copy(mouth = it)) }.distinct().size)
        assertEquals(Brows.entries.size, Brows.entries.map { pixels(base.copy(brows = it)) }.distinct().size)
        assertEquals(Extra.entries.size + 1, (Extra.entries.map { pixels(base.toggle(it)) } + listOf(pixels(base))).distinct().size)
        repeat(30) { composer.render(EmojiRecipe.random(Random(it)), null, 64) }
    }

    @Test fun `la gomme n'efface que le dessin`() {
        val line = Stroke(Color.BLACK, 20f, false, listOf(20f, 80f, 80f, 80f))
        val composer = EmojiComposer(context)
        fun at(r: EmojiRecipe) = composer.render(r, null, 100)[50, 80]
        val plain = EmojiRecipe(mouth = Mouth.NONE)
        assertEquals(Color.BLACK, at(plain.copy(strokes = listOf(line))))
        assertEquals(at(plain), at(plain.copy(strokes = listOf(line, line.copy(eraser = true, width = 30f)))))
    }

    @Test fun `enregistrer, modifier, dupliquer, supprimer`() {
        assertTrue(store.ids().isEmpty())
        val id = store.save(sample, null)!!
        assertEquals(sample, store.recipe(id))
        assertEquals(512, store.fullImage(id)!!.width)
        assertEquals("fond transparent", 0, Color.alpha(store.fullImage(id)!![511, 511]))
        assertEquals(id, store.save(sample.copy(text = "LOL"), null, id))
        assertEquals("LOL", store.recipe(id)!!.text)
        val photo = createBitmap(300, 200).apply { eraseColor(Color.GREEN); setHasAlpha(false) }
        val withPhoto = store.save(EmojiRecipe(hasPhoto = true, eyes = Eyes.NONE, mouth = Mouth.NONE), photo)!!
        assertEquals("plus recent en premier", listOf(withPhoto, id), store.ids())
        val center = store.fullImage(withPhoto)!![256, 256]
        assertTrue(Color.green(center) > 200 && Color.red(center) < 60)
        assertNotNull(store.photo(withPhoto))
        assertNotNull(store.duplicate(withPhoto))
        store.delete(withPhoto)
        assertFalse(store.exists(withPhoto))
        assertNull(store.photo(withPhoto))
        assertEquals(2, store.ids().size)
    }

    @Test fun `format choisi selon l'application`() {
        assertEquals(CustomEmojiSender.Format.STICKER, CustomEmojiSender.pickFormat(listOf("image/gif", "image/webp.wasticker")))
        assertEquals(CustomEmojiSender.Format.PNG, CustomEmojiSender.pickFormat(listOf("image/*")))
        assertEquals(CustomEmojiSender.Format.PNG, CustomEmojiSender.pickFormat(listOf("*/*")))
        assertNull(CustomEmojiSender.pickFormat(listOf("image/gif", "video/*")))
        assertNull(CustomEmojiSender.pickFormat(emptyList()))
    }

    @Test fun `image d'une rafale`() {
        assertEquals(3 to 1, CustomEmojiSender.grid(3, square = false))
        for (n in intArrayOf(1, 2, 5, 17, 100, 900)) for (square in listOf(true, false)) {
            val (c, r) = CustomEmojiSender.grid(n, square)
            assertTrue("$n", c * r >= n && c * (r - 1) < n)
            if (square) assertTrue("tient dans le carre", r <= c)
        }
        val emoji = store.fullImage(store.save(EmojiRecipe(), null)!!)!!
        val image = CustomEmojiSender.compose(emoji, 12, square = false)
        assertTrue(image.width in 500..1080 && image.height > 0)
        assertEquals(512, CustomEmojiSender.compose(emoji, 1_000_000, square = true).height)
    }

    private class Field(view: View, val acceptImages: Boolean) : BaseInputConnection(view, true) {
        val images = ArrayList<InputContentInfo>()
        override fun commitContent(info: InputContentInfo, flags: Int, opts: android.os.Bundle?): Boolean {
            if (acceptImages) images += info
            return acceptImages
        }
    }

    private class TestService : EmojetInputMethodService() {
        lateinit var field: InputConnection
        lateinit var info: EditorInfo
        override fun getCurrentInputConnection() = field
        override fun getCurrentInputEditorInfo() = info
    }

    private fun service(images: Boolean, type: Int = InputType.TYPE_CLASS_TEXT): Triple<TestService, Field, View> {
        val service = Robolectric.setupService(TestService::class.java)
        val field = Field(View(context), images)
        service.field = field
        service.info = EditorInfo().apply {
            packageName = "exemple.messagerie"
            inputType = type
            if (images) EditorInfoCompat.setContentMimeTypes(this, arrayOf("image/*"))
        }
        return Triple(service, field, service.onCreateInputView())
    }

    private fun <T : View> find(v: View, type: Class<T>): T? {
        if (type.isInstance(v)) return type.cast(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), type)?.let { return it }
        return null
    }

    @Test fun `rafale d'un emoji cree - une seule image, retrouvee dans les recents`() {
        val id = store.save(sample, null)!!
        val (service, field, root) = service(images = true)
        val token = service.repository.emojis(EmojiCategory.CUSTOM)[1]
        assertEquals(id, CustomEmojiStore.idOf(token))
        (1..7).forEach { service.commitEmoji(token, it) }
        assertTrue("rien n'est envoye avant la fin du geste", field.images.isEmpty())
        service.onEmojiGestureEnd(token, 7)
        val sent = field.images.single()
        assertEquals("image/png", sent.description.getMimeType(0))
        assertTrue(context.contentResolver.openInputStream(sent.contentUri)!!.use { it.readBytes().size } > 1000)
        assertEquals("aucun jeton dans le texte", "", field.editable.toString())
        assertEquals(token, service.repository.recentEmojis().first())
        assertFalse(find(root, ImageNoticeView::class.java)!!.isVisible)
        store.delete(id)
        assertFalse(token in service.repository.recentEmojis())
    }

    @Test fun `application sans images - message au lieu du silence`() {
        val token = store.save(sample, null)!!.let { "custom:$it" }
        val (service, field, root) = service(images = false)
        service.commitEmoji(token, 1)
        service.onEmojiGestureEnd(token, 1)
        assertTrue(find(root, ImageNoticeView::class.java)!!.isVisible)
        assertEquals("", field.editable.toString())
        assertTrue(CustomEmojiSender(context).copy(store.ids().first(), 1))
        assertNotNull(CustomEmojiSender(context).shareIntent(store.ids().first(), 3))
    }

    private fun typeWith(style: TextStyle, inputType: Int): String {
        PreferenceManager.getDefaultSharedPreferences(context).edit().putString(KeyboardSettings.KEY_TEXT_STYLE, style.name).commit()
        val (service, field, root) = service(images = false, type = inputType)
        val listener = find(root, KeyboardView::class.java)!!.listener!!
        "aé1".forEach { listener.onKey(Key.char(it.toString()), it.toString()) }
        service.onDestroy()
        return field.editable.toString()
    }

    @Test fun `style d'ecriture applique au texte, jamais aux mots de passe ni aux adresses`() {
        assertEquals("𝗮𝗲\u0301𝟭", typeWith(TextStyle.BOLD, InputType.TYPE_CLASS_TEXT))
        for (variation in intArrayOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_URI,
        )) assertEquals("aé1", typeWith(TextStyle.BOLD, InputType.TYPE_CLASS_TEXT or variation))
    }
}
