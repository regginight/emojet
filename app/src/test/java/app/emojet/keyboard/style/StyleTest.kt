package app.emojet.keyboard.style

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.emojet.keyboard.core.RepeatConfig
import app.emojet.keyboard.settings.KeyboardSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StyleTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val settings = KeyboardSettings(context)

    @Test fun `tous les themes sont lisibles`() {
        KeyboardSettings.ThemeChoice.entries.mapNotNull { t -> t.palette?.let { t to it } }.forEach { (name, p) ->
            fun check(what: String, text: Int, on: Int, min: Double) {
                val contrast = ColorUtils.calculateContrast(ColorUtils.compositeColors(text, on), on)
                assertTrue("$name $what : $contrast", contrast >= min)
            }
            check("lettres", p.keyText, p.key, 4.5)
            check("modificateurs", p.keyText, p.modifierKey, 4.5)
            check("accent", p.onAccent, p.accent, 4.5)
            check("titres", p.onBackground, p.background, 4.5)
            check("indices", p.keyHint, p.key, 3.0)
        }
    }

    @Test fun `texte lisible sur tous les fonds, meme sans touches`() {
        val all = GradientPreset.entries.map { "gradient:${it.name}" } + PatternPreset.entries.map { "emoji:${it.name}" } +
            listOf("color:FF000000", "color:FFFFFFFF")
        for (raw in all) for (look in KeyLook.entries) {
            settings.prefs.edit { putString("wallpaper", raw); putString("key_look", look.name) }
            val style = settings.style()
            assertEquals(raw, style.wallpaper.key)
            val behind = ColorTools.blend(style.wallpaperColor, style.palette.background, style.wallpaperDim)
            val on = ColorUtils.compositeColors(style.theme.key, behind)
            val contrast = ColorUtils.calculateContrast(style.theme.keyText, on)
            assertTrue("$raw $look : $contrast", contrast >= 4.0)
        }
    }

    @Test fun `fond enregistre et relu`() {
        listOf(Wallpaper.None, Wallpaper.Photo, Wallpaper.Solid(0xFF123456.toInt()), Wallpaper.Gradient(GradientPreset.FIRE),
            Wallpaper.EmojiPattern(PatternPreset.PARTY)).forEach { assertEquals(it, Wallpaper.parse(it.key)) }
        listOf(null, "", "color:zz", "gradient:INCONNU", "n'importe quoi").forEach { assertEquals(Wallpaper.None, Wallpaper.parse(it)) }
    }

    @Test fun `photo importee, reduite, puis effacee`() {
        val source = File(context.cacheDir, "source.png")
        createBitmap(3000, 1500).apply { eraseColor(Color.RED) }
            .let { b -> source.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        settings.prefs.edit { putString("wallpaper", "photo") }
        assertEquals("sans fichier (sauvegarde restauree) : aucun fond", Wallpaper.None, settings.wallpaper)
        assertTrue(WallpaperPhoto.import(context, Uri.fromFile(source)))
        assertEquals(Wallpaper.Photo, settings.wallpaper)
        val photo = WallpaperPhoto.load(context)!!
        assertEquals(1440, photo.width)
        val first = settings.style()
        assertTrue(WallpaperPhoto.import(context, Uri.fromFile(source)))
        assertNotEquals("nouvelle photo : le clavier doit se redessiner", first, settings.style())
        settings.resetAppearance()
        assertEquals(KeyboardStyle(palette = settings.style().palette, wallpaperDim = 0.2f), settings.style())
        assertFalse(WallpaperPhoto.import(context, Uri.fromFile(File(context.cacheDir, "absent.png"))))
    }

    @Test fun `toutes les polices se chargent`() {
        KeyboardFont.entries.filter { it.ordinal >= KeyboardFont.FREDOKA.ordinal }.forEach {
            assertNotEquals(it.name, Typeface.DEFAULT, it.typeface(context))
        }
    }

    @Test fun `limite de rafale`() {
        assertEquals(1000, settings.emojiRepeatConfig().maxRepeats)
        settings.prefs.edit { putInt("repeat_max", 100) }   // réglage hérité de la 1.x
        assertEquals(1000, settings.emojiRepeatConfig().maxRepeats)
        settings.prefs.edit { putString(KeyboardSettings.KEY_REPEAT_LIMIT, "10000") }
        assertEquals(10_000, settings.emojiRepeatConfig().maxRepeats)
        settings.prefs.edit { putString(KeyboardSettings.KEY_REPEAT_LIMIT, "0") }
        assertEquals(RepeatConfig.UNLIMITED, settings.emojiRepeatConfig().maxRepeats)
        settings.prefs.edit { putBoolean(KeyboardSettings.KEY_REPEAT_ENABLED, false) }
        assertEquals(1, settings.emojiRepeatConfig().maxRepeats)
    }
}
