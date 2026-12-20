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
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.emojet.keyboard.R
import app.emojet.keyboard.core.RepeatConfig
import kotlin.math.max

/**
 * Panneau emoji plein clavier :
 * ```
 * ┌──────────────────────────────────────────┐
 * │ Smileys & émotions          (titre)      │
 * │ 😀 😃 😄 😁 😆 😅 🤣 😂   ← grille        │
 * │ …   (maintenir un emoji = rafale)        │
 * ├──────────────────────────────────────────┤
 * │ ABC │ 🕘 😀 👋 🐶 🍔 ⚽ 🚗 💡 ❤️ 🏁 │ ⌫ │
 * └──────────────────────────────────────────┘
 * ```
 */
// ViewConstructor : créé uniquement par le code. ClickableViewAccessibility : le toucher passe par
// RepeatTouchListener, TalkBack active les boutons via setOnClickListener.
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class EmojiPanelView(context: Context, private val host: EmojiHost) : LinearLayout(context) {

    private val emojiTouch = RepeatTouchListener(
        configProvider = { host.emojiRepeatConfig() },
        fireOnPress = false,
        callbacks = object : RepeatTouchListener.Callbacks {
            override fun onFire(view: View, count: Int) {
                (view.tag as? String)?.let { host.commitEmoji(it, count) }
            }

            override fun onRepeatStart(view: View) {
                (view.tag as? String)?.let { host.onEmojiRepeatStart(it) }
            }

            override fun onLimitReached(view: View, count: Int) {
                (view.tag as? String)?.let { host.onEmojiLimitReached(it, count) }
            }

            override fun onGestureEnd(view: View, total: Int, wasRepeating: Boolean) {
                (view.tag as? String)?.let { host.onEmojiGestureEnd(it, total) }
            }
        },
    )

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
    private val layoutManager = GridLayoutManager(context, 8)
    private val tabs = LinearLayout(context)
    private val tabViews = HashMap<EmojiCategory, TextView>()
    private val emptyView = TextView(context)

    var currentCategory: EmojiCategory = EmojiCategory.SMILEYS
        private set

    init {
        orientation = VERTICAL
        val theme = host.theme
        setBackgroundColor(theme.background)

        // --- Titre de la catégorie ---
        title.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(theme.keyHint)
            setPadding(dp(12), dp(6), dp(12), dp(2))
            isAllCaps = true
        }
        addView(title, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // --- Grille ---
        val gridFrame = FrameLayout(context)
        grid.layoutManager = layoutManager
        grid.adapter = adapter
        grid.setHasFixedSize(true)
        grid.itemAnimator = null
        grid.clipToPadding = false
        grid.setPadding(dp(4), 0, dp(4), dp(4))
        grid.isVerticalScrollBarEnabled = true
        gridFrame.addView(grid, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        emptyView.apply {
            gravity = Gravity.CENTER
            setTextColor(theme.keyHint)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setText(R.string.emoji_recent_empty)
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
                setOnClickListener { host.keyFeedback(); showCategory(cat) }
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
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, dp(46)))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val cell = dp(EmojiAdapter.MIN_CELL_WIDTH_DP.toInt())
        val span = max(6, (w - grid.paddingLeft - grid.paddingRight) / cell)
        if (span != layoutManager.spanCount) layoutManager.spanCount = span
    }

    /** Ouvre le panneau sur la catégorie la plus utile : les récents s'il y en a. */
    fun showDefaultCategory() {
        showCategory(if (host.repository.recentEmojis().isNotEmpty()) EmojiCategory.RECENT else EmojiCategory.SMILEYS)
    }

    fun showCategory(category: EmojiCategory) {
        currentCategory = category
        val list = host.repository.emojis(category)
        adapter.submit(list)
        grid.scrollToPosition(0)
        title.setText(category.titleRes)
        emptyView.visibility = if (list.isEmpty()) VISIBLE else GONE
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

    /** Coupe toute rafale en cours (clavier fermé). */
    fun cancelGestures() {
        emojiTouch.cancel()
        deleteTouch.cancel()
    }

    private fun dp(v: Int): Int = EmojiViews.dp(context, v.toFloat())
}
