package app.emojet.keyboard.ime

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import android.os.SystemClock
import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.emojet.keyboard.keyboard.KeyType
import app.emojet.keyboard.keyboard.KeyboardLayout
import app.emojet.keyboard.keyboard.KeyboardLayouts
import app.emojet.keyboard.keyboard.KeyboardView
import app.emojet.keyboard.settings.KeyboardSettings
import app.emojet.keyboard.suggest.SuggestionBarView
import app.emojet.keyboard.suggest.WordDictionaries
import app.emojet.keyboard.suggest.WordDictionary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Vrais gestes sur le vrai service : glissement, curseur, effacement par mots, outils. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)   // police emoji réelle
@Config(qualifiers = "fr-rFR-w411dp-h891dp-xxhdpi")
class GestureTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var service: EditorService
    private lateinit var root: View
    private val keyboard get() = root.find(KeyboardView::class.java)!!

    @Before fun setUp() {
        WordDictionaries.load(context, "fr")
        start(InputType.TYPE_CLASS_TEXT)
    }

    private fun start(type: Int) {
        service = Robolectric.setupService(EditorService::class.java)
        service.info.inputType = type
        root = service.onCreateInputView()
        service.onStartInputView(service.info, false)
        layout()
    }

    private fun layout() {
        ShadowLooper.idleMainLooper()
        root.measure(View.MeasureSpec.makeMeasureSpec(1233, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(5000, View.MeasureSpec.AT_MOST))
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)
    }

    private fun write(text: String) { service.currentInputConnection.commitText(text, 1); service.refreshSuggestions() }
    private fun texts(view: View): List<String> = when {
        !view.isVisible -> emptyList()
        view is TextView -> listOf(view.text.toString()).filter { it.isNotEmpty() }
        view is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        else -> emptyList()
    }
    private val suggestions get() = texts(root.find(SuggestionBarView::class.java)!!)
    private fun click(within: View, text: String) {
        fun search(v: View): View? = if (v is TextView && v.isVisible && v.text.toString() == text) v
            else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { search(g.getChildAt(it)) } }
        var target: View? = search(within)
        while (target != null && !target.hasOnClickListeners()) target = target.parent as? View
        assertTrue("$text dans ${texts(within)}", target != null)
        target!!.performClick()
        ShadowLooper.idleMainLooper()
    }

    companion object {
        /** Centre d'une touche, en pixels de la vue. */
        private fun center(view: KeyboardView, match: (app.emojet.keyboard.keyboard.Key) -> Boolean): Pair<Float, Float> {
            val unit = (view.width - view.paddingLeft - view.paddingRight) / KeyboardLayout.ROW_WEIGHT
            val rowHeight = (view.height - view.paddingTop - view.paddingBottom).toFloat() / view.keyboardLayout.rows.size
            view.keyboardLayout.rows.forEachIndexed { r, row ->
                var x = view.paddingLeft + (KeyboardLayout.ROW_WEIGHT - view.keyboardLayout.rowWeight(r)) / 2 * unit
                row.forEach { key ->
                    if (match(key)) return x + key.weight * unit / 2 to view.paddingTop + (r + 0.5f) * rowHeight
                    x += key.weight * unit
                }
            }
            error("touche absente")
        }

        private fun send(view: View, action: Int, x: Float, y: Float) {
            val now = SystemClock.uptimeMillis()
            MotionEvent.obtain(now, now, action, x, y, 0).let { view.dispatchTouchEvent(it); it.recycle() }
        }

        fun swipe(view: View, points: List<Pair<Float, Float>>, release: Boolean = true) {
            send(view, MotionEvent.ACTION_DOWN, points[0].first, points[0].second)
            points.zipWithNext().forEach { (a, b) ->
                for (t in 1..10) send(view, MotionEvent.ACTION_MOVE, a.first + (b.first - a.first) * t / 10, a.second + (b.second - a.second) * t / 10)
            }
            if (release) send(view, MotionEvent.ACTION_UP, points.last().first, points.last().second)
        }

        fun glide(view: KeyboardView, word: String, release: Boolean = true) =
            swipe(view, WordDictionary.fold(word).map { c -> center(view) { it.output == c.toString() } }, release)
    }

    private fun slide(type: KeyType, vararg dxDp: Int) {
        val (x, y) = center(keyboard) { it.type == type }
        swipe(keyboard, (listOf(0) + dxDp.toList()).map { x + it * 3f to y })
        ShadowLooper.idleMainLooper()
    }

    @Test fun `mots glisses a la suite`() {
        glide(keyboard, "bonjour"); ShadowLooper.idleMainLooper()
        assertEquals("bonjour ", service.text)
        glide(keyboard, "maintenant"); ShadowLooper.idleMainLooper()
        assertEquals("bonjour maintenant ", service.text)
        service.deleteBackward()
        assertEquals("un mot mal compris part en entier", "bonjour ", service.text)
        write("l'")
        glide(keyboard, "ordinateur")
        assertEquals("bonjour l'ordinateur ", service.text)
    }

    @Test fun `autre lecture du mot glisse`() {
        glide(keyboard, "pour"); ShadowLooper.idleMainLooper()
        val other = suggestions.first()
        click(root.find(SuggestionBarView::class.java)!!, other)
        assertEquals("$other ", service.text)
    }

    @Test fun `pas de glissement dans un mot de passe ni si desactive`() {
        start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        glide(keyboard, "bonjour")
        assertEquals("la derniere touche seulement", "r", service.text)
        PreferenceManager.getDefaultSharedPreferences(context).edit().putBoolean(KeyboardSettings.KEY_GLIDE, false).commit()
        start(InputType.TYPE_CLASS_TEXT)
        glide(keyboard, "bonjour")
        assertEquals("r", service.text)
    }

    @Test fun `curseur sur la barre d'espace`() {
        write("ab😂cd")
        slide(KeyType.SPACE, -40)   // 3 pas à gauche : d, c, 😂
        write("X")
        assertEquals("abX😂cd", service.text)
        slide(KeyType.SPACE, 200)   // bute sur la fin
        write("Y")
        assertEquals("abX😂cdY", service.text)
    }

    @Test fun `effacer par mots, et retablir en revenant`() {
        write("un deux trois 😂😂😂😂😂.")
        slide(KeyType.DELETE, -30)   // le contact efface « . », puis la rafale entière
        assertEquals("un deux trois ", service.text)
        write(".")
        slide(KeyType.DELETE, -56)
        assertEquals("un ", service.text)
        write("deux.")
        slide(KeyType.DELETE, -56, 0)
        assertEquals("un deux", service.text)
    }

    @Test fun `emoji assorti au mot`() {
        write("pizza")
        assertTrue("$suggestions", "🍕" in suggestions)
        click(root.find(SuggestionBarView::class.java)!!, "🍕")
        assertEquals("pizza 🍕", service.text)
    }

    @Test fun `presse-papiers - recents, sensibles, epingles`() {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        manager.setPrimaryClip(ClipData.newPlainText("", "adresse"))
        manager.setPrimaryClip(ClipData.newPlainText("", "secret").apply {
            description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
        })
        service.openTools()
        val panel = root.find(ToolsPanelView::class.java)!!
        assertTrue("adresse" in texts(panel))
        assertFalse("secret" in texts(panel))
        click(panel, "📌")
        assertEquals(listOf("adresse"), ClipHistory(context) { true }.pinned)
        click(panel, "adresse")
        assertEquals("adresse", service.text)
        assertFalse(panel.isVisible)
        service.onDestroy()
        assertTrue("rien d'autre que l'epingle n'est garde", ClipHistory(context) { true }.recent.isEmpty())
    }

    @Test fun `pave numerique et adresses`() {
        start(InputType.TYPE_CLASS_NUMBER)
        assertEquals(KeyboardLayouts.NUMBERS, keyboard.keyboardLayout)
        start(InputType.TYPE_CLASS_PHONE)
        assertEquals(KeyboardLayouts.PHONE, keyboard.keyboardLayout)
        start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        val labels = keyboard.keyboardLayout.rows.last().map { it.output }
        assertTrue("$labels", "@" in labels && "," !in labels)
        start(InputType.TYPE_CLASS_TEXT)
        assertTrue("," in keyboard.keyboardLayout.rows.last().map { it.output })
    }

    @Test fun `mode une main`() {
        val full = keyboard.width
        service.openTools()
        click(root.find(ToolsPanelView::class.java)!!, context.getString(app.emojet.keyboard.R.string.tool_one_hand))
        assertEquals(KeyboardSettings.OneHand.RIGHT, KeyboardSettings(context).oneHand)
        root = service.onCreateInputView()
        layout()
        assertTrue("${keyboard.width} / $full", keyboard.width < full * 0.85)
        glide(keyboard, "bonjour")
        assertEquals("bonjour ", service.text)
    }

    // --- Fresque ---
    private val multiLine = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
    private val fresco get() = root.find(app.emojet.keyboard.fresco.FrescoPanelView::class.java)!!

    @Test fun `mot geant a la place du mot tape`() {
        start(multiLine)
        write("Alors là franchement je dis mdr")
        service.openFresco(); layout()
        click(fresco, "🔥")
        click(fresco, context.getString(app.emojet.keyboard.R.string.fresco_insert))
        val lines = service.text.lines()
        assertEquals("Alors là franchement je dis ", lines[0])
        assertEquals("🔥⬜🔥⬜🔥🔥⬜⬜🔥🔥⬜", lines[2])
        assertEquals(1 + 7, lines.size)
        assertFalse(fresco.isVisible)
    }

    @Test fun `dessin au doigt, gomme et annulation`() {
        start(multiLine)
        service.openFresco(); layout()
        click(fresco, "🔥")
        val canvas = fresco.canvas
        val y = canvas.width / 11f * 4.5f   // 5e rangée
        val line = listOf(canvas.width * 0.02f to y, canvas.width * 0.98f to y)
        fun row() = (0 until 11).count { canvas.fresco[it, 4] == "🔥" }
        swipe(canvas, line)
        assertTrue("${row()}", row() >= 10)
        swipe(canvas, line)   // repasser efface
        assertEquals(0, row())
        click(fresco, "↶")
        assertTrue(row() >= 10)
        click(fresco, context.getString(app.emojet.keyboard.R.string.fresco_insert))
        assertEquals(9, service.text.lines().size)
    }

    @Test fun `modele repeint, et champ d'une seule ligne refuse`() {
        service.openFresco(); layout()
        click(fresco, "⭐")   // premier « ⭐ » : le modèle
        click(fresco, "🔥")
        assertEquals("🔥", fresco.canvas.fresco[5, 0])
        click(fresco, context.getString(app.emojet.keyboard.R.string.fresco_insert))
        assertEquals("", service.text)
        assertTrue(fresco.isVisible)
    }

    // --- Message secret ---
    private val secret get() = root.find(app.emojet.keyboard.secret.SecretPanelView::class.java)!!
    private fun string(id: Int) = context.getString(id)
    /** Attend le calcul fait hors du fil principal. */
    private fun waitForSecret(done: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000
        while (!done() && System.nanoTime() < end) { Thread.sleep(10); ShadowLooper.idleMainLooper() }
        assertTrue("${texts(secret)} / ${service.text}", done())
    }

    @Test fun `message secret avec cle - coder, copier, lire`() {
        write("Rendez-vous à midi")
        service.openMagic(); layout()
        click(root.find(MagicMenuView::class.java)!!, string(app.emojet.keyboard.R.string.secret_title)); layout()
        val key = listOf("🐱", "🍕", "🚀", "🌸")
        key.take(2).forEach { click(secret, it) }
        click(secret, string(app.emojet.keyboard.R.string.secret_encode))
        assertEquals("clé trop courte : rien n'est modifié", "Rendez-vous à midi", service.text)
        key.drop(2).forEach { click(secret, it) }
        click(secret, string(app.emojet.keyboard.R.string.secret_encode))
        waitForSecret { service.text.startsWith("🔐") }
        assertFalse(secret.isVisible)
        assertFalse("Rendez" in service.text)

        // Chez le destinataire : message copié, clé pas encore composée.
        val coded = service.text
        start(InputType.TYPE_CLASS_TEXT)
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("", coded))
        service.openSecret(); layout()
        waitForSecret { string(app.emojet.keyboard.R.string.secret_needs_key) in texts(secret) }
        key.forEach { click(secret, it) }
        click(secret, string(app.emojet.keyboard.R.string.secret_read))
        waitForSecret { "Rendez-vous à midi" in texts(secret) }
        assertEquals("", service.text)
    }

    @Test fun `un mot de passe n'est jamais lu par le message secret`() {
        start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        write("motdepasse")
        service.openSecret(); layout()
        assertFalse("motdepasse" in texts(secret))
        click(secret, string(app.emojet.keyboard.R.string.secret_encode))
        assertEquals("motdepasse", service.text)
    }
}
