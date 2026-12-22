package app.emojet.keyboard.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.emojet.keyboard.R
import app.emojet.keyboard.custom.Brows
import app.emojet.keyboard.custom.CustomEmojiStore
import app.emojet.keyboard.custom.EmojiRecipe
import app.emojet.keyboard.custom.Extra
import app.emojet.keyboard.custom.Eyes
import app.emojet.keyboard.custom.FaceShape
import app.emojet.keyboard.custom.Mouth
import app.emojet.keyboard.settings.KeyboardSettings
import com.google.android.material.tabs.TabLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** Écrans de l'application : ouverture, rotation, et captures dans app/build/screenshots. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
class ScreensTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun capture(activity: Activity, name: String) {
        ShadowLooper.idleMainLooper()
        val root = activity.window.decorView
        val w = activity.resources.displayMetrics.widthPixels
        val h = activity.resources.displayMetrics.heightPixels
        repeat(2) {
            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, w, h)
        }
        val bmp = createBitmap(w, h)
        root.draw(Canvas(bmp))
        File("build/screenshots").mkdirs()
        File("build/screenshots/$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun editor() = Robolectric.buildActivity(EmojiEditorActivity::class.java).setup()

    private fun model(activity: EmojiEditorActivity) = ViewModelProvider(activity)[EmojiEditorModel::class.java]

    @Test fun editorTabs() {
        val activity = editor().get()
        model(activity).change(EmojiRecipe(eyes = Eyes.HEARTS, mouth = Mouth.LAUGH, extras = setOf(Extra.CROWN, Extra.BLUSH)))
        val tabs = activity.findViewById<TabLayout>(R.id.tabs)
        activity.findViewById<EmojiCanvasView>(R.id.canvas).recipe = model(activity).recipe
        for (i in 0 until tabs.tabCount) {
            tabs.getTabAt(i)!!.select()
            capture(activity, "fr_editor_$i")
        }
        assertEquals(9, tabs.tabCount)
    }

    @Test fun `dessiner, annuler, tourner l'ecran`() {
        val controller = editor()
        val activity = controller.get()
        activity.findViewById<TabLayout>(R.id.tabs).getTabAt(6)!!.select()
        capture(activity, "fr_editor_draw")
        val canvas = activity.findViewById<EmojiCanvasView>(R.id.canvas)
        fun touch(action: Int, x: Float, y: Float) = MotionEvent.obtain(0, 0, action, x, y, 0).let { canvas.dispatchTouchEvent(it); it.recycle() }
        touch(MotionEvent.ACTION_DOWN, 300f, 300f)
        touch(MotionEvent.ACTION_MOVE, 500f, 500f)
        touch(MotionEvent.ACTION_UP, 500f, 500f)
        assertEquals(1, model(activity).recipe.strokes.size)
        controller.recreate()
        assertEquals("le dessin survit a la rotation", 1, model(controller.get()).recipe.strokes.size)
        controller.get().findViewById<View>(R.id.undo).performClick()
        assertTrue(model(controller.get()).recipe.strokes.isEmpty())
    }

    @Test @Config(qualifiers = "fr-rFR-w891dp-h411dp-land-xxhdpi")
    fun editorLandscape() = capture(editor().get(), "fr_editor_landscape")

    @Test fun modifierUnEmojiExistant() {
        val recipe = EmojiRecipe(shape = FaceShape.BUNNY, color = 0xFFFF8AC4.toInt(), eyes = Eyes.BIG)
        val id = CustomEmojiStore(context).save(recipe, null)!!
        val activity = Robolectric.buildActivity(EmojiEditorActivity::class.java, EmojiEditorActivity.edit(context, id)).setup().get()
        assertEquals(recipe, model(activity).recipe)
    }

    @Test fun gallery() {
        val store = CustomEmojiStore(context)
        SAMPLES.forEach { store.save(it, null) }
        capture(Robolectric.buildActivity(MyEmojisActivity::class.java).setup().get(), "fr_my_emojis")
    }

    @Test fun appearance() {
        KeyboardSettings(context).prefs.edit {
            putString("wallpaper", "gradient:GALAXY"); putInt("key_opacity", 60); putString("key_font", "FREDOKA")
            putInt("key_corner", 16); putString("theme", "NEON"); putString("space_label", "Emojet 💜")
        }
        capture(Robolectric.buildActivity(AppearanceActivity::class.java).setup().get(), "fr_appearance")
    }

    @Test fun settings() = capture(Robolectric.buildActivity(SettingsActivity::class.java).setup().get(), "fr_settings")

    companion object {
        val SAMPLES = listOf(
            EmojiRecipe(eyes = Eyes.HEARTS, mouth = Mouth.LAUGH, extras = setOf(Extra.CROWN, Extra.BLUSH)),
            EmojiRecipe(shape = FaceShape.CAT, color = 0xFFFF9F43.toInt(), eyes = Eyes.KITTY, mouth = Mouth.CAT, extras = setOf(Extra.BOW)),
            EmojiRecipe(shape = FaceShape.GHOST, color = 0xFFFFFFFF.toInt(), eyes = Eyes.WINK, mouth = Mouth.TONGUE, extras = setOf(Extra.PARTY_HAT)),
            EmojiRecipe(shape = FaceShape.ALIEN, color = 0xFF8BD450.toInt(), eyes = Eyes.CYCLOPS, mouth = Mouth.TEETH, extras = setOf(Extra.HEADPHONES)),
            EmojiRecipe(shape = FaceShape.BUNNY, color = 0xFFFF8AC4.toInt(), eyes = Eyes.TEARY, brows = Brows.SAD, mouth = Mouth.OPEN, extras = setOf(Extra.FLOWER)),
            EmojiRecipe(shape = FaceShape.HEART, color = 0xFFFF6B6B.toInt(), mouth = Mouth.KISS, extras = setOf(Extra.SUNGLASSES)),
            EmojiRecipe(shape = FaceShape.STAR, eyes = Eyes.HAPPY, mouth = Mouth.GRIN),
            EmojiRecipe(shape = FaceShape.SQUIRCLE, color = 0xFFBDC3C7.toInt(), eyes = Eyes.ROBOT, mouth = Mouth.FLAT, text = "BIP BIP"),
            EmojiRecipe(shape = FaceShape.CLOUD, color = 0xFF54A0FF.toInt(), eyes = Eyes.SLEEPY, mouth = Mouth.SAD, extras = setOf(Extra.TEARS)),
            EmojiRecipe(shape = FaceShape.BEAR, color = 0xFFC68642.toInt(), eyes = Eyes.STARS, mouth = Mouth.VAMPIRE, extras = setOf(Extra.TOP_HAT, Extra.GLASSES)),
            EmojiRecipe(shape = FaceShape.DROP, color = 0xFF48DBFB.toInt(), eyes = Eyes.DIZZY, mouth = Mouth.WAVY),
            EmojiRecipe(shape = FaceShape.FLOWER, color = 0xFFB388FF.toInt(), eyes = Eyes.MONEY, mouth = Mouth.SMIRK, brows = Brows.ONE_UP),
            EmojiRecipe(brows = Brows.ANGRY, mouth = Mouth.SMILE, extras = setOf(Extra.HORNS, Extra.BEARD), color = 0xFFFF6B6B.toInt()),
            EmojiRecipe(eyes = Eyes.BIG, brows = Brows.RAISED, mouth = Mouth.SMILE, extras = setOf(Extra.SANTA_HAT, Extra.MUSTACHE), color = 0xFFFFDBAC.toInt()),
            EmojiRecipe(eyes = Eyes.HAPPY, mouth = Mouth.SMILE, extras = setOf(Extra.HALO, Extra.FRECKLES)),
            EmojiRecipe(eyes = Eyes.CROSSES, mouth = Mouth.TONGUE, extras = setOf(Extra.SWEAT), text = "MDR"),
        )
    }
}
