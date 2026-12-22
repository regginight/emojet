package app.emojet.keyboard.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputFilter
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import app.emojet.keyboard.R
import app.emojet.keyboard.custom.Brows
import app.emojet.keyboard.custom.CustomEmojiStore
import app.emojet.keyboard.custom.EmojiComposer
import app.emojet.keyboard.custom.EmojiRecipe
import app.emojet.keyboard.custom.Extra
import app.emojet.keyboard.custom.Eyes
import app.emojet.keyboard.custom.FaceShape
import app.emojet.keyboard.custom.Mouth
import app.emojet.keyboard.custom.Stroke
import app.emojet.keyboard.style.ImageImport
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Création en cours : survit à la rotation de l'écran. */
class EmojiEditorModel : ViewModel() {
    var loaded = false
    /** Emoji en cours de modification, ou null pour une création. */
    var id: String? = null
    var recipe = EmojiRecipe()
    var photo: Bitmap? = null
    var dirty = false
    var tab = 0
    private val history = ArrayDeque<EmojiRecipe>()

    val canUndo: Boolean get() = history.isNotEmpty()

    fun change(next: EmojiRecipe) {
        if (next == recipe) return
        history.addLast(recipe)
        if (history.size > 80) history.removeFirst()
        recipe = next
        dirty = true
    }

    fun undo() {
        recipe = history.removeLastOrNull() ?: return
        dirty = true
    }
}

/**
 * Atelier « Créer mon emoji » : visage à composer (forme, couleur, yeux, sourcils, bouche,
 * accessoires), photo, dessin au doigt et texte. Le résultat rejoint « Mes emojis » 🎨 du clavier.
 */
class EmojiEditorActivity : AppCompatActivity() {

    private enum class Tab(val label: Int) {
        SHAPE(R.string.editor_shape), COLOR(R.string.editor_color), EYES(R.string.editor_eyes), MOUTH(R.string.editor_mouth),
        BROWS(R.string.editor_brows), EXTRAS(R.string.editor_extras), DRAW(R.string.editor_draw),
        PHOTO(R.string.editor_photo), TEXT(R.string.editor_text),
    }

    private val model: EmojiEditorModel by viewModels()
    private val store by lazy { CustomEmojiStore(this) }
    private val composer by lazy { EmojiComposer(this) }
    private lateinit var canvas: EmojiCanvasView
    private lateinit var panel: FrameLayout
    private lateinit var undoButton: MaterialButton
    private var saving = false

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val photo = withContext(Dispatchers.IO) { ImageImport.decode(applicationContext, uri, PHOTO_MAX_SIDE) }
            if (photo == null) {
                Toast.makeText(this@EmojiEditorActivity, R.string.photo_unreadable, Toast.LENGTH_LONG).show()
                return@launch
            }
            model.photo = photo
            canvas.photo = photo
            // Un visage dessiné par-dessus une photo gêne presque toujours : on le retire (il reste disponible).
            val r = model.recipe
            update(r.copy(hasPhoto = true, photoScale = 1f, photoX = 0f, photoY = 0f, eyes = Eyes.NONE, mouth = Mouth.NONE, brows = Brows.NONE))
            showTab(Tab.PHOTO)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_emoji_editor)
        EdgeToEdgeHelper.setup(this, R.id.toolbar, R.id.content)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        if (!model.loaded) load(savedInstanceState)
        setTitle(if (model.id == null) R.string.create_emoji else R.string.editor_edit_title)
        supportActionBar?.title = title

        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        findViewById<LinearLayout>(R.id.content).orientation = if (landscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        for (id in intArrayOf(R.id.stage, R.id.tools)) {
            findViewById<View>(id).layoutParams = LinearLayout.LayoutParams(
                if (landscape) 0 else ViewGroup.LayoutParams.MATCH_PARENT,
                if (landscape) ViewGroup.LayoutParams.MATCH_PARENT else 0,
                if (landscape || id == R.id.tools) 1f else 0.92f,
            )
        }

        canvas = findViewById(R.id.canvas)
        panel = findViewById(R.id.panel)
        canvas.photo = model.photo
        canvas.recipe = model.recipe
        canvas.listener = object : EmojiCanvasView.Listener {
            override fun onStroke(stroke: Stroke) {
                if (model.recipe.strokes.sumOf { it.points.size } > MAX_POINTS) {
                    canvas.invalidate()
                    Toast.makeText(this@EmojiEditorActivity, R.string.editor_draw_full, Toast.LENGTH_SHORT).show()
                    return
                }
                update(model.recipe.copy(strokes = model.recipe.strokes + stroke))
            }
            override fun onPhotoMoved(recipe: EmojiRecipe) = update(recipe)
        }
        undoButton = findViewById(R.id.undo)
        undoButton.setOnClickListener {
            model.undo()
            refresh()
            showTab(Tab.entries[model.tab])
        }
        findViewById<View>(R.id.random).setOnClickListener {
            val r = model.recipe
            // Le hasard ne touche ni au dessin, ni à la photo, ni au texte.
            update(EmojiRecipe.random().copy(
                strokes = r.strokes, text = r.text, textColor = r.textColor,
                hasPhoto = r.hasPhoto, photoScale = r.photoScale, photoX = r.photoX, photoY = r.photoY,
            ))
            showTab(Tab.entries[model.tab])
        }

        val tabs = findViewById<TabLayout>(R.id.tabs)
        Tab.entries.forEach { tabs.addTab(tabs.newTab().setText(it.label), it.ordinal == model.tab) }
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) { model.tab = tab.position; showTab(Tab.entries[tab.position]) }
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
        refresh()
        showTab(Tab.entries[model.tab])

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = leave()
        })
    }

    private fun load(state: Bundle?) {
        model.loaded = true
        model.id = intent.getStringExtra(EXTRA_ID)?.takeIf(store::exists)
        model.id?.let { id ->
            store.recipe(id)?.let { model.recipe = it }
            model.photo = store.photo(id)
        }
        // Application arrêtée par le système pendant la création : on reprend la dernière recette.
        state?.getString(STATE_RECIPE)?.let { raw ->
            runCatching { EmojiRecipe.fromJson(raw) }.getOrNull()?.let {
                model.recipe = if (model.photo == null) it.copy(hasPhoto = false) else it
                model.dirty = true
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // Un Bundle trop gros ferait planter l'application : au-delà, le modèle en mémoire suffit.
        if (model.dirty) model.recipe.toJson().takeIf { it.length < 100_000 }?.let { outState.putString(STATE_RECIPE, it) }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, MENU_SAVE, 0, R.string.action_save).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM or MenuItem.SHOW_AS_ACTION_WITH_TEXT)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == MENU_SAVE) { save(); return true }
        return super.onOptionsItemSelected(item)
    }

    override fun onSupportNavigateUp(): Boolean {
        leave()
        return true
    }

    private fun leave() {
        if (!model.dirty) { finish(); return }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.editor_leave_title)
            .setMessage(R.string.editor_leave_message)
            .setPositiveButton(R.string.action_save) { _, _ -> save() }
            .setNegativeButton(R.string.editor_leave_discard) { _, _ -> finish() }
            .setNeutralButton(android.R.string.cancel, null)
            .show()
    }

    private fun save() {
        if (saving) return
        saving = true
        val recipe = model.recipe
        lifecycleScope.launch {
            val id = withContext(Dispatchers.IO) { store.save(recipe, model.photo, model.id) }
            saving = false
            Toast.makeText(this@EmojiEditorActivity, if (id != null) R.string.editor_saved else R.string.editor_save_failed, Toast.LENGTH_LONG).show()
            if (id != null) finish()
        }
    }

    // --- Mise à jour ---------------------------------------------------------------

    private fun update(recipe: EmojiRecipe) {
        model.change(recipe)
        refresh()
    }

    private fun refresh() {
        canvas.recipe = model.recipe
        undoButton.isEnabled = model.canUndo
    }

    private fun showTab(tab: Tab) {
        canvas.mode = when (tab) {
            Tab.DRAW -> EmojiCanvasView.Mode.DRAW
            Tab.PHOTO -> EmojiCanvasView.Mode.PHOTO
            else -> EmojiCanvasView.Mode.VIEW
        }
        if (model.tab != tab.ordinal) {   // demandé par le code (retour du sélecteur de photo)
            findViewById<TabLayout>(R.id.tabs).getTabAt(tab.ordinal)?.select()
            return
        }
        panel.removeAllViews()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(16))
        }
        when (tab) {
            Tab.SHAPE -> options(column, FaceShape.entries, { it == model.recipe.shape }, { copy(shape = it) }, R.array.shape_names)
            Tab.COLOR -> colors(column, model.recipe.color) { update(model.recipe.copy(color = it)) }
            Tab.EYES -> {
                slider(column, R.string.editor_size, 50, 160, (model.recipe.eyeScale * 100).toInt()) { copy(eyeScale = it / 100f) }
                options(column, Eyes.entries, { it == model.recipe.eyes }, { copy(eyes = it) }, R.array.eyes_names)
            }
            Tab.MOUTH -> {
                slider(column, R.string.editor_size, 50, 160, (model.recipe.mouthScale * 100).toInt()) { copy(mouthScale = it / 100f) }
                options(column, Mouth.entries, { it == model.recipe.mouth }, { copy(mouth = it) }, R.array.mouth_names)
            }
            Tab.BROWS -> options(column, Brows.entries, { it == model.recipe.brows }, { copy(brows = it) }, R.array.brows_names)
            Tab.EXTRAS -> options(column, Extra.entries, { it in model.recipe.extras }, { toggle(it) }, R.array.extra_names,
                preview = { copy(extras = setOf(it)) })
            Tab.DRAW -> drawPanel(column)
            Tab.PHOTO -> photoPanel(column)
            Tab.TEXT -> textPanel(column)
        }
        panel.addView(ScrollView(this).apply { addView(column) })
    }

    /** Grille de vignettes : chaque choix est montré sur l'emoji en cours. */
    private fun <T> options(
        column: LinearLayout, values: List<T>, isSelected: (T) -> Boolean, apply: EmojiRecipe.(T) -> EmojiRecipe,
        names: Int, preview: EmojiRecipe.(T) -> EmojiRecipe = apply,
    ) {
        val labels = resources.getStringArray(names)
        val grid = GridLayout(this)
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val available = resources.displayMetrics.widthPixels / (if (landscape) 2 else 1) - dp(24)
        val columns = (available / dp(74)).coerceAtLeast(3)
        grid.columnCount = columns
        val views = ArrayList<Thumbnail>()
        values.forEachIndexed { i, value ->
            val view = Thumbnail(this).apply {
                recipe = model.recipe.copy(strokes = emptyList(), text = "").preview(value)
                chosen = isSelected(value)
                contentDescription = labels[i]
                setOnClickListener {
                    update(model.recipe.apply(value))
                    views.forEachIndexed { j, v -> v.chosen = isSelected(values[j]) }
                }
            }
            views += view
            grid.addView(view, GridLayout.LayoutParams().apply {
                width = available / columns - dp(6)
                height = width
                setMargins(dp(3), dp(3), dp(3), dp(3))
            })
        }
        column.addView(grid)
    }

    @SuppressLint("ViewConstructor")
    private inner class Thumbnail(context: Context) : View(context) {
        var recipe = EmojiRecipe()
        var chosen = false
            set(value) {
                field = value
                isSelected = value
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(if (value) 0x33FF8F00 else 0x14808080)
                    if (value) setStroke(dp(2), 0xFFFF8F00.toInt())
                }
            }

        init { isFocusable = true }

        override fun onDraw(canvas: Canvas) {
            val inset = width * 0.12f
            canvas.translate(inset, inset)
            composer.draw(canvas, width - 2 * inset, recipe, model.photo)
        }
    }

    /** Rangées de couleurs toutes prêtes + couleur libre. */
    private fun colors(column: LinearLayout, current: Int, onPick: (Int) -> Unit) {
        val grid = GridLayout(this).apply { columnCount = (resources.configuration.screenWidthDp.coerceAtMost(420) - 24) / 54 }
        val swatches = LinkedHashMap<Int, View>()
        fun select(color: Int) = swatches.forEach { (c, v) -> v.background = colorSwatch(this, c, c == color) }
        fun params() = GridLayout.LayoutParams().apply { width = dp(44); height = dp(44); setMargins(dp(5), dp(5), dp(5), dp(5)) }
        EmojiRecipe.PALETTE.forEach { c ->
            val v = View(this).apply {
                contentDescription = "#%06X".format(c and 0xFFFFFF)
                setOnClickListener { select(c); onPick(c) }
            }
            swatches[c] = v
            grid.addView(v, params())
        }
        select(current)
        column.addView(grid)
        column.addView(button(R.string.editor_other_color) {
            ColorPickerDialog.show(this, R.string.editor_color, current, allowAuto = false) { select(it); onPick(it) }
        })
    }

    private fun slider(column: LinearLayout, label: Int, min: Int, max: Int, value: Int, live: Boolean = true, apply: EmojiRecipe.(Int) -> EmojiRecipe) =
        slider(column, label, min, max, value, onMove = { if (live) canvas.recipe = model.recipe.apply(it) }, onDone = { update(model.recipe.apply(it)) })

    private fun slider(column: LinearLayout, label: Int, min: Int, max: Int, value: Int, onMove: (Int) -> Unit, onDone: (Int) -> Unit) {
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(TextView(this).apply { setText(label) })
        row.addView(SeekBar(this).apply {
            this.max = max - min
            progress = value - min
            contentDescription = getString(label)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    // Clavier ou TalkBack : aucun évènement « fin de glissement », on valide aussitôt.
                    if (bar.isPressed) onMove(p + min) else onDone(p + min)
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = onDone(bar.progress + min)
            })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        column.addView(row)
    }

    private fun drawPanel(column: LinearLayout) {
        hint(column, R.string.editor_draw_hint)
        slider(column, R.string.editor_pen_width, 1, 16, canvas.penWidth.toInt(), onMove = { canvas.penWidth = it.toFloat() }, onDone = { canvas.penWidth = it.toFloat() })
        val row = LinearLayout(this)
        val eraser = button(R.string.editor_eraser) {}
        fun showEraser() {
            eraser.alpha = if (canvas.eraser) 1f else 0.75f
            eraser.setText(if (canvas.eraser) R.string.editor_eraser_on else R.string.editor_eraser)
        }
        eraser.setOnClickListener { canvas.eraser = !canvas.eraser; showEraser() }
        showEraser()
        row.addView(eraser)
        row.addView(button(R.string.editor_clear_drawing) { update(model.recipe.copy(strokes = emptyList())) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) })
        column.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) })
        colors(column, canvas.penColor) { canvas.penColor = it; canvas.eraser = false; showEraser() }
    }

    private fun photoPanel(column: LinearLayout) {
        hint(column, if (model.recipe.hasPhoto) R.string.editor_photo_move_hint else R.string.editor_photo_hint)
        column.addView(button(if (model.recipe.hasPhoto) R.string.editor_photo_change else R.string.editor_photo_pick) {
            pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        })
        if (model.recipe.hasPhoto) {
            // Sans pincer (TalkBack, une seule main) : le même réglage au curseur.
            slider(column, R.string.editor_zoom, 30, 600, (model.recipe.photoScale * 100).toInt()) { copy(photoScale = it / 100f) }
            column.addView(button(R.string.editor_photo_remove) {
                update(model.recipe.copy(hasPhoto = false))
                showTab(Tab.PHOTO)
            })
        }
    }

    private fun textPanel(column: LinearLayout) {
        column.addView(EditText(this).apply {
            setText(model.recipe.text)
            setHint(R.string.editor_text_hint)
            isSingleLine = true
            filters = arrayOf(InputFilter.LengthFilter(EmojiRecipe.MAX_TEXT))
            doAfterTextChanged { update(model.recipe.copy(text = it?.toString().orEmpty())) }
        })
        colors(column, model.recipe.textColor) { update(model.recipe.copy(textColor = it)) }
    }

    private fun hint(column: LinearLayout, text: Int) = column.addView(TextView(this).apply { setText(text); setPadding(0, 0, 0, dp(6)) })

    private fun button(label: Int, action: () -> Unit) =
        MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            setText(label)
            setOnClickListener { action() }
        }

    companion object {
        const val EXTRA_ID = "emoji_id"
        private const val STATE_RECIPE = "recipe"
        private const val MENU_SAVE = 1
        private const val PHOTO_MAX_SIDE = 800
        private const val MAX_POINTS = 40_000

        fun edit(context: Context, id: String): Intent =
            Intent(context, EmojiEditorActivity::class.java).putExtra(EXTRA_ID, id)
    }
}
