package app.emojet.keyboard.emoji

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import app.emojet.keyboard.R

/**
 * Barre de recherche d'emoji, affichée au-dessus des lettres pendant une recherche :
 * ```
 * ┌───────────────────────────────────────────┐
 * │ ←  🔍 chat|                               │  requête (tapée avec le clavier)
 * │ 🐱 😺 🐈 😸 😹 😻 😼 😽 🙀 😿 😾 🐈‍⬛ …       │  résultats (appui long = rafale)
 * └───────────────────────────────────────────┘
 * ```
 * Requête vide : les emojis récents sont proposés.
 */
// ViewConstructor : créé uniquement par le code. ClickableViewAccessibility : le toucher passe
// par RepeatTouchListener, TalkBack active les cases via setOnClickListener.
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class EmojiSearchBarView(context: Context, private val host: EmojiHost) : LinearLayout(context) {

    private val queryView = TextView(context)
    private val resultsRow = LinearLayout(context)
    private val resultsScroller = HorizontalScrollView(context)
    private val emptyView = TextView(context)

    /** Emojis actuellement proposés (exposé pour les tests). */
    var results: List<String> = emptyList()
        private set

    var query: String = ""
        private set

    private val touch = RepeatTouchListener(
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

    init {
        orientation = VERTICAL
        val theme = host.theme
        setBackgroundColor(theme.background)

        // --- Ligne 1 : retour + champ de requête ---
        val top = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val back = ImageView(context).apply {
            setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_arrow_back)?.mutate()?.apply { setTint(theme.keyText) })
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = EmojiViews.pressableBackground(context, theme)
            contentDescription = context.getString(R.string.action_back)
            setOnClickListener { host.keyFeedback(); host.closeSearch() }
        }
        top.addView(back, LayoutParams(dp(46), LayoutParams.MATCH_PARENT))

        val field = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, dp(10), 0)
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(theme.key)
            }
        }
        val icon = ImageView(context).apply {
            setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_key_search)?.mutate()?.apply { setTint(theme.keyHint) })
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        field.addView(icon, LayoutParams(dp(18), dp(18)))
        queryView.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(theme.keyText)
            setHintTextColor(theme.keyHint)
            hint = context.getString(R.string.search_hint)
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.START   // on garde la fin de la requête visible
            setPadding(dp(8), 0, 0, 0)
        }
        field.addView(queryView, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        top.addView(field, LayoutParams(0, dp(36), 1f).apply { marginEnd = dp(8) })
        addView(top, LayoutParams(LayoutParams.MATCH_PARENT, dp(TOP_HEIGHT_DP)))

        // --- Ligne 2 : résultats ---
        val bottom = android.widget.FrameLayout(context)
        resultsScroller.isHorizontalScrollBarEnabled = false
        resultsRow.orientation = HORIZONTAL
        resultsScroller.addView(resultsRow, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        bottom.addView(resultsScroller, android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.MATCH_PARENT))
        emptyView.apply {
            setTextColor(theme.keyHint)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            visibility = GONE
        }
        bottom.addView(emptyView, android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.MATCH_PARENT))
        addView(bottom, LayoutParams(LayoutParams.MATCH_PARENT, dp(RESULTS_HEIGHT_DP)))
    }

    /** Met à jour la requête affichée et recalcule les résultats. */
    fun setQuery(newQuery: String) {
        query = newQuery
        queryView.text = newQuery
        val list = if (newQuery.isBlank()) host.repository.recentEmojis() else host.repository.search(newQuery)
        showResults(list)
    }

    private fun showResults(list: List<String>) {
        results = list
        resultsRow.removeAllViews()
        list.forEach { emoji ->
            val cell = EmojiViews.emojiCell(context, host.theme, 25f).apply {
                text = emoji
                tag = emoji
                contentDescription = emoji
                setOnTouchListener(touch)
                setOnClickListener { host.commitEmoji(emoji, 1); host.onEmojiGestureEnd(emoji, 1) }
            }
            resultsRow.addView(cell, LayoutParams(dp(48), LayoutParams.MATCH_PARENT))
        }
        resultsScroller.scrollTo(0, 0)
        emptyView.visibility = if (list.isEmpty()) VISIBLE else GONE
        emptyView.setText(if (query.isBlank()) R.string.search_type_to_start else R.string.search_no_result)
    }

    fun cancelGestures() = touch.cancel()

    private fun dp(v: Int): Int = EmojiViews.dp(context, v.toFloat())

    companion object {
        const val TOP_HEIGHT_DP = 44
        const val RESULTS_HEIGHT_DP = 50
    }
}
