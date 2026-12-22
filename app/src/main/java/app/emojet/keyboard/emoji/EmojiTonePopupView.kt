package app.emojet.keyboard.emoji

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import app.emojet.keyboard.R
import kotlin.math.max
import kotlin.math.min

/**
 * Bulle des teintes d'UN emoji, ouverte en glissant vers le haut sur cet emoji :
 * ```
 *        ┌──────────────────────────────┐
 *        │ 👍  👍🏻  👍🏼 [👍🏽] 👍🏾  👍🏿 │   ← [ ] = teinte actuelle de cet emoji
 *        └──────────────────────────────┘
 *                     👍  (emoji d'origine)
 * ```
 * - toucher une teinte : l'écrit une fois et la retient pour cet emoji ;
 * - la maintenir : rafale dans cette teinte (puis retenue elle aussi) ;
 * - toucher à côté : referme la bulle sans rien écrire.
 *
 * Vue en surimpression sur tout le clavier (la bulle reste dans la fenêtre du clavier :
 * une fenêtre « popup » au-dessus de la barre rapide sortirait de la zone tactile du clavier).
 */
// ViewConstructor : créé uniquement par le code. ClickableViewAccessibility : voir EmojiCells.
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class EmojiTonePopupView(context: Context, private val host: EmojiHost) : FrameLayout(context) {

    private val bubble = LinearLayout(context)
    private val cells = ArrayList<TextView>()

    /** Emoji de base actuellement proposé (null si la bulle est fermée). */
    var baseEmoji: String? = null
        private set

    /** Variantes affichées, dans l'ordre de [SkinTone.entries] (exposé pour les tests). */
    val variants: List<String> get() = cells.map { it.tag as String }

    val isShowing: Boolean get() = isVisible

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
                val variant = view.tag as? String ?: return
                host.onEmojiGestureEnd(variant, total)
                if (total > 0) choose(view.getTag(R.id.skin_tone_tag) as SkinTone)
            }
        },
    )

    init {
        visibility = GONE
        isClickable = true
        bubble.orientation = LinearLayout.HORIZONTAL
        val pad = dp(4)
        bubble.setPadding(pad, pad, pad, pad)
        bubble.background = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setColor(host.theme.popupBackground)
            setStroke(dp(1), host.theme.keyPressed)
        }
        bubble.elevation = dp(8).toFloat()
        // TalkBack annonce l'apparition de la bulle (« Choisir la teinte de peau »).
        ViewCompat.setAccessibilityPaneTitle(bubble, context.getString(R.string.skin_tone_choose))
        SkinTone.entries.forEach { tone ->
            val cell = EmojiViews.emojiCell(context, host.theme, 26f).apply {
                setTag(R.id.skin_tone_tag, tone)
                setOnTouchListener(touch)
                // TalkBack (double tape) : une frappe, teinte retenue.
                setOnClickListener { v ->
                    val variant = v.tag as String
                    host.commitEmoji(variant, 1)
                    host.onEmojiGestureEnd(variant, 1)
                    choose(tone)
                }
            }
            cells += cell
            bubble.addView(cell, LinearLayout.LayoutParams(dp(CELL_WIDTH_DP), dp(CELL_HEIGHT_DP)))
        }
        addView(bubble, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    /** Toucher en dehors de la bulle : on referme, sans rien écrire. */
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) dismiss()
        return true
    }

    /** Ouvre la bulle des teintes de [emoji] au-dessus de [anchor] (ou en dessous s'il n'y a pas la place). */
    fun show(anchor: View, emoji: String) {
        touch.cancel()
        val base = SkinTone.baseOf(emoji)
        baseEmoji = base
        val current = host.repository.toneFor(base)
        SkinTone.entries.forEachIndexed { i, tone ->
            val variant = tone.apply(base)
            cells[i].apply {
                text = variant
                tag = variant
                contentDescription = context.getString(R.string.skin_tone_variant, variant, context.getString(toneLabel(tone)))
                isSelected = tone == current
                background = if (tone == current) {
                    GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(host.theme.keyPressed) }
                } else {
                    EmojiViews.pressableBackground(context, host.theme)
                }
            }
        }
        visibility = VISIBLE
        bubble.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
        val bw = bubble.measuredWidth
        val bh = bubble.measuredHeight

        // Position de l'emoji touché dans cette vue.
        val (ax, ay) = positionOf(anchor)
        // La bulle était masquée : on prend la taille du parent (celle qu'elle va occuper).
        val w = (parent as? View)?.width?.takeIf { it > 0 } ?: width
        val h = (parent as? View)?.height?.takeIf { it > 0 } ?: height
        val x = (ax + anchor.width / 2 - bw / 2).coerceIn(dp(4), max(dp(4), w - bw - dp(4)))
        val above = ay - bh - dp(4)
        val y = if (above >= 0) above else min(ay + anchor.height + dp(4), max(0, h - bh))
        (bubble.layoutParams as LayoutParams).apply { leftMargin = x; topMargin = y }
        bubble.requestLayout()
    }

    /**
     * Coin haut-gauche de [view] dans les coordonnées de cette vue : on remonte les parents
     * jusqu'à l'ancêtre commun (en tenant compte du défilement des listes).
     */
    private fun positionOf(view: View): Pair<Int, Int> {
        val ancestor = parent as? View
        var x = 0f
        var y = 0f
        var v: View? = view
        while (v != null && v !== ancestor) {
            x += v.left + v.translationX - (if (v !== view) v.scrollX else 0)
            y += v.top + v.translationY - (if (v !== view) v.scrollY else 0)
            v = v.parent as? View
        }
        if (v == null) {   // pas dans le même arbre de vues : repli sur les coordonnées fenêtre
            val me = IntArray(2).also { getLocationInWindow(it) }
            val a = IntArray(2).also { view.getLocationInWindow(it) }
            return (a[0] - me[0]) to (a[1] - me[1])
        }
        return (x - left).toInt() to (y - top).toInt()
    }

    fun dismiss() {
        touch.cancel()
        visibility = GONE
        baseEmoji = null
    }

    /** Retient [tone] pour l'emoji affiché, referme la bulle et rafraîchit les listes. */
    private fun choose(tone: SkinTone) {
        val base = baseEmoji ?: return
        host.repository.setEmojiTone(base, tone)
        dismiss()
        host.onSkinToneChanged()
    }

    private fun dp(v: Int): Int = EmojiViews.dp(context, v.toFloat())

    companion object {
        const val CELL_WIDTH_DP = 46
        const val CELL_HEIGHT_DP = 50

        fun toneLabel(tone: SkinTone): Int = when (tone) {
            SkinTone.DEFAULT -> R.string.skin_tone_default
            SkinTone.LIGHT -> R.string.skin_tone_light
            SkinTone.MEDIUM_LIGHT -> R.string.skin_tone_medium_light
            SkinTone.MEDIUM -> R.string.skin_tone_medium
            SkinTone.MEDIUM_DARK -> R.string.skin_tone_medium_dark
            SkinTone.DARK -> R.string.skin_tone_dark
        }
    }
}
