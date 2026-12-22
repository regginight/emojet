package app.emojet.keyboard.emoji

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.emojet.keyboard.R
import app.emojet.keyboard.core.RepeatConfig
import kotlin.math.max

/**
 * Panneau emoji plein clavier :
 * ```
 * ┌──────────────────────────────────────────┐
 * │ Smileys & émotions          (titre)   ✋ │  ← ✋ = teinte de peau
 * │   (ou, une fois ✋ touché : ✋ ✋🏻 ✋🏼 ✋🏽 ✋🏾 ✋🏿)  │
 * │ 😀 😃 😄 😁 😆 😅 🤣 😂 …  ← grille, défile │
 * │ 🙂 🙃 😉 😊 😇 🥰 😍 🤩 …    de côté ↔      │
 * │ maintenir = rafale ; glisser ↑ = teintes │
 * ├──────────────────────────────────────────┤
 * │ ABC │ 🕘 😀 👋 🐶 🍔 ⚽ 🚗 💡 ❤️ 🏁 │ ⌫ │
 * └──────────────────────────────────────────┘
 * ```
 */
// ViewConstructor : créé uniquement par le code. ClickableViewAccessibility : le toucher passe par
// RepeatTouchListener, TalkBack active les boutons via setOnClickListener.
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class EmojiPanelView(context: Context, private val host: EmojiHost) : LinearLayout(context) {

    private val emojiTouch = EmojiCells.touchListener(host)

    private val deleteTouch = RepeatTouchListener(
        configProvider = { RepeatConfig.DELETE },
        fireOnPress = true,
        callbacks = object : RepeatTouchListener.Callbacks {
            override fun onFire(view: View, count: Int) {
                if (count == 1) host.keyFeedback()
                host.deleteBackward()
            }
        },
    )

    private val title = TextView(context)
    private val grid = RecyclerView(context)
    private val adapter = EmojiAdapter(host, emojiTouch)
    // Défilement horizontal : un glissement vers le haut sur un emoji ouvre ses teintes.
    private val layoutManager = GridLayoutManager(context, 4, RecyclerView.HORIZONTAL, false)
    private val tabs = LinearLayout(context)
    private val tabViews = HashMap<EmojiCategory, TextView>()
    private val emptyView = TextView(context)
    private val titleBar = LinearLayout(context)
    private val toneButton = TextView(context)
    private val tonePicker = LinearLayout(context)
    private val toneViews = HashMap<SkinTone, TextView>()

    var currentCategory: EmojiCategory = EmojiCategory.SMILEYS
        private set

    init {
        orientation = VERTICAL
        val theme = host.theme
        setBackgroundColor(theme.background)

        // --- En-tête : titre de la catégorie + bouton de teinte de peau ---
        val header = FrameLayout(context)
        titleBar.orientation = HORIZONTAL
        titleBar.gravity = Gravity.CENTER_VERTICAL
        title.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(theme.onBackground)
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(12), 0, dp(4), 0)
            gravity = Gravity.CENTER_VERTICAL
            isAllCaps = true
        }
        titleBar.addView(title, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        // Toujours visibles, quelle que soit la catégorie : créer son emoji, et les Paramètres.
        val create = TextView(context).apply {
            setText(R.string.create_emoji_short)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(theme.onAccent)
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(dp(12), 0, dp(12), 0)
            background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(theme.accent) }
            contentDescription = context.getString(R.string.create_emoji)
            setOnClickListener { host.keyFeedback(); host.openEmojiCreator() }
        }
        titleBar.addView(create, LayoutParams(LayoutParams.WRAP_CONTENT, dp(28)))
        val settings = ImageView(context).apply {
            setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_settings)?.mutate()?.apply { setTint(theme.onBackground) })
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(9), dp(8), dp(9), dp(8))
            background = EmojiViews.pressableBackground(context, theme)
            contentDescription = context.getString(R.string.action_settings)
            setOnClickListener { host.keyFeedback(); host.openSettings() }
        }
        titleBar.addView(settings, LayoutParams(dp(42), LayoutParams.MATCH_PARENT))
        toneButton.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER
            background = EmojiViews.pressableBackground(context, theme)
            setOnClickListener { host.keyFeedback(); showTonePicker(true) }
        }
        titleBar.addView(toneButton, LayoutParams(dp(44), LayoutParams.MATCH_PARENT))
        header.addView(titleBar, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        // Sélecteur (masqué) : un choix pour toutes les teintes ; s'applique à tous les emojis.
        tonePicker.orientation = HORIZONTAL
        tonePicker.visibility = GONE
        SkinTone.entries.forEach { tone ->
            val option = TextView(context).apply {
                text = tone.sample
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                gravity = Gravity.CENTER
                contentDescription = context.getString(toneLabel(tone))
                setOnClickListener { selectSkinTone(tone) }
            }
            toneViews[tone] = option
            tonePicker.addView(option, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        header.addView(tonePicker, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, dp(HEADER_HEIGHT_DP)))
        updateToneButton()

        // --- Grille ---
        val gridFrame = FrameLayout(context)
        grid.layoutManager = layoutManager
        grid.adapter = adapter
        grid.setHasFixedSize(true)
        grid.itemAnimator = null
        grid.clipToPadding = false
        grid.setPadding(dp(4), 0, dp(4), dp(4))
        grid.isHorizontalScrollBarEnabled = true
        gridFrame.addView(grid, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        emptyView.apply {
            gravity = Gravity.CENTER
            setTextColor(theme.onBackground)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(24), 0, dp(24), 0)
            visibility = GONE
        }
        gridFrame.addView(emptyView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        addView(gridFrame, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        // --- Barre du bas ---
        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(theme.modifierKey)
        }
        val abc = TextView(context).apply {
            text = context.getString(R.string.key_label_abc)
            setTextColor(theme.keyText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = EmojiViews.pressableBackground(context, theme)
            contentDescription = context.getString(R.string.key_desc_letters)
            setOnClickListener { host.keyFeedback(); host.backToLetters() }
        }
        bar.addView(abc, LayoutParams(dp(58), LayoutParams.MATCH_PARENT))

        val scroller = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
        }
        tabs.orientation = HORIZONTAL
        // Premier onglet : la recherche par mot-clé.
        val searchTab = ImageView(context).apply {
            setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_key_search)?.mutate()?.apply { setTint(theme.keyText) })
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(11), dp(11), dp(11), dp(11))
            background = EmojiViews.pressableBackground(context, theme)
            contentDescription = context.getString(R.string.search_open)
            setOnClickListener { host.keyFeedback(); host.openSearch() }
        }
        tabs.addView(searchTab, LayoutParams(dp(44), LayoutParams.MATCH_PARENT))
        EmojiCategory.entries.forEach { cat ->
            val tab = TextView(context).apply {
                text = cat.icon
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                gravity = Gravity.CENTER
                contentDescription = context.getString(cat.titleRes)
                setOnClickListener { host.keyFeedback(); showTonePicker(false); showCategory(cat) }
            }
            tabViews[cat] = tab
            tabs.addView(tab, LayoutParams(dp(44), LayoutParams.MATCH_PARENT))
        }
        scroller.addView(tabs, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        bar.addView(scroller, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))

        val delete = ImageView(context).apply {
            setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_key_delete)?.mutate()?.apply { setTint(theme.keyText) })
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = EmojiViews.pressableBackground(context, theme)
            contentDescription = context.getString(R.string.key_desc_delete)
            setOnTouchListener(deleteTouch)
            setOnClickListener { host.deleteBackward() }   // TalkBack
        }
        bar.addView(delete, LayoutParams(dp(58), LayoutParams.MATCH_PARENT))
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, dp(BAR_HEIGHT_DP)))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fitGrid(w, h - dp(HEADER_HEIGHT_DP) - dp(BAR_HEIGHT_DP))
    }

    /**
     * Rangées selon la hauteur ; largeur des cases telle qu'une DEMI-colonne dépasse à droite :
     * l'utilisateur voit immédiatement que la grille défile de côté.
     */
    private fun fitGrid(width: Int, height: Int) {
        val usableH = height - grid.paddingTop - grid.paddingBottom
        val usableW = width - grid.paddingLeft - grid.paddingRight
        if (usableH <= 0 || usableW <= 0) return
        val rows = max(if (host.emojiScale > 1.15f) 2 else MIN_ROWS, usableH / dp((EmojiAdapter.CELL_HEIGHT_DP * host.emojiScale).toInt()))
        if (rows != layoutManager.spanCount) layoutManager.spanCount = rows
        val columns = max(4, usableW / dp((EmojiAdapter.MIN_CELL_WIDTH_DP * host.emojiScale).toInt()) - 1)
        adapter.cellWidthPx = (usableW / (columns + 0.5f)).toInt()
    }

    /** Ouvre le panneau sur la catégorie la plus utile : les récents s'il y en a. */
    fun showDefaultCategory() {
        showTonePicker(false)
        updateToneButton()   // la teinte a pu changer dans les Paramètres
        showCategory(if (host.repository.recentEmojis().isNotEmpty()) EmojiCategory.RECENT else EmojiCategory.SMILEYS)
    }

    fun showCategory(category: EmojiCategory, keepScroll: Boolean = false) {
        currentCategory = category
        val list = host.repository.emojis(category)
        adapter.submit(list)
        if (!keepScroll) grid.scrollToPosition(0)
        title.setText(category.titleRes)
        val noCreation = category == EmojiCategory.CUSTOM && list.size == 1   // la seule case « ＋ »
        emptyView.setText(if (noCreation) R.string.emoji_custom_empty else R.string.emoji_recent_empty)
        emptyView.visibility = if (list.isEmpty() || noCreation) VISIBLE else GONE
        grid.visibility = if (noCreation) INVISIBLE else VISIBLE
        if (noCreation) emptyView.setOnClickListener { host.keyFeedback(); host.openEmojiCreator() }
        else { emptyView.setOnClickListener(null); emptyView.isClickable = false }
        val theme = host.theme
        tabViews.forEach { (cat, view) ->
            view.background = if (cat == category) {
                GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(theme.key)
                }
            } else {
                EmojiViews.pressableBackground(context, theme)
            }
            view.isSelected = cat == category
        }
    }

    /** Affiche (ou referme) la rangée de choix de teinte à la place du titre. */
    fun showTonePicker(open: Boolean) {
        tonePicker.visibility = if (open) VISIBLE else GONE
        titleBar.visibility = if (open) INVISIBLE else VISIBLE
        if (!open) return
        val current = host.repository.skinTone
        val theme = host.theme
        toneViews.forEach { (tone, view) ->
            view.background = if (tone == current) {
                GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(theme.key) }
            } else {
                EmojiViews.pressableBackground(context, theme)
            }
            view.isSelected = tone == current
        }
    }

    val isTonePickerOpen: Boolean get() = tonePicker.isVisible

    /**
     * Applique [tone] à TOUS les emojis (panneau, barre rapide, recherche) et le mémorise ;
     * les teintes choisies emoji par emoji (glisser vers le haut) sont oubliées.
     */
    fun selectSkinTone(tone: SkinTone) {
        host.keyFeedback()
        host.repository.setGlobalSkinTone(tone)
        showTonePicker(false)
        updateToneButton()
        showCategory(currentCategory, keepScroll = true)
        host.onSkinToneChanged()
    }

    private fun updateToneButton() {
        val tone = host.repository.skinTone
        toneButton.text = tone.sample
        toneButton.contentDescription =
            context.getString(R.string.skin_tone_button, context.getString(toneLabel(tone)))
    }

    private fun toneLabel(tone: SkinTone): Int = EmojiTonePopupView.toneLabel(tone)

    /** Réaffiche la catégorie courante sans bouger (après un changement de teinte). */
    fun refresh() {
        if (currentCategory != EmojiCategory.RECENT) showCategory(currentCategory, keepScroll = true)
        updateToneButton()
    }

    /** Coupe toute rafale en cours (clavier fermé). */
    fun cancelGestures() {
        emojiTouch.cancel()
        deleteTouch.cancel()
    }

    private fun dp(v: Int): Int = EmojiViews.dp(context, v.toFloat())

    companion object {
        const val MIN_ROWS = 3
        const val HEADER_HEIGHT_DP = 38
        const val BAR_HEIGHT_DP = 46
    }
}
