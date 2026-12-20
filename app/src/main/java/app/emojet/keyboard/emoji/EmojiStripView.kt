package app.emojet.keyboard.emoji

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import app.emojet.keyboard.R

/**
 * Barre rapide au-dessus des lettres : ⚙ + emojis récents/favoris.
 * Les emojis de cette barre acceptent eux aussi la rafale par appui long :
 * pas besoin d'ouvrir le panneau pour envoyer « 😂😂😂😂😂 ».
 */
@SuppressLint("ViewConstructor") // créé uniquement par le code
class EmojiStripView(context: Context, private val host: EmojiHost) : LinearLayout(context) {

    private val row = LinearLayout(context)

    private val touch = EmojiCells.touchListener(host)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val theme = host.theme
        setBackgroundColor(theme.background)

        val settings = ImageView(context).apply {
            setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_settings)?.mutate()?.apply { setTint(theme.keyHint) })
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = EmojiViews.pressableBackground(context, theme)
            contentDescription = context.getString(R.string.action_settings)
            setOnClickListener { host.keyFeedback(); host.openSettings() }
        }
        addView(settings, LayoutParams(dp(46), LayoutParams.MATCH_PARENT))

        val scroller = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        row.orientation = HORIZONTAL
        scroller.addView(row, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        addView(scroller, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        refresh()
    }

    /** Reconstruit la liste (à appeler quand la barre n'est pas touchée : ouverture du clavier…). */
    // Le toucher est géré par RepeatTouchListener ; TalkBack active la case via setOnClickListener.
    @SuppressLint("ClickableViewAccessibility")
    fun refresh() {
        row.removeAllViews()
        host.repository.quickBarEmojis().forEach { emoji ->
            val cell = EmojiViews.emojiCell(context, host.theme, 23f).apply {
                EmojiCells.bind(this, emoji, host)
                setOnTouchListener(touch)
                setOnClickListener(EmojiCells.clickOnce(host))
            }
            row.addView(cell, LayoutParams(dp(46), LayoutParams.MATCH_PARENT))
        }
    }

    fun cancelGestures() = touch.cancel()

    private fun dp(v: Int): Int = EmojiViews.dp(context, v.toFloat())

    companion object {
        const val HEIGHT_DP = 44
    }
}
