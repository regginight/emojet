package app.emojet.keyboard.emoji

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
 * Barre rapide au-dessus des lettres : ⚙ Paramètres, « Aa » style d'écriture, outils, fresque, dictée, puis les
 * emojis récents/favoris.
 * Les emojis de cette barre acceptent eux aussi la rafale par appui long :
 * pas besoin d'ouvrir le panneau pour envoyer « 😂😂😂😂😂 ».
 */
@SuppressLint("ViewConstructor") // créé uniquement par le code
class EmojiStripView(context: Context, private val host: EmojiHost) : LinearLayout(context) {

    private val row = LinearLayout(context)
    private val stylesButton: TextView

    private val touch = EmojiCells.touchListener(host)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val theme = host.theme
        setBackgroundColor(theme.background)

        addView(iconButton(R.drawable.ic_settings, R.string.action_settings) { host.openSettings() }, LayoutParams(dp(BUTTON_DP), LayoutParams.MATCH_PARENT))

        val styles = TextView(context).apply {
            text = context.getString(R.string.text_style_button)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setTypeface(Typeface.SERIF, Typeface.BOLD_ITALIC)
            setTextColor(theme.onBackground)
            gravity = Gravity.CENTER
            background = EmojiViews.pressableBackground(context, theme)
            contentDescription = context.getString(R.string.text_style_title)
            setOnClickListener { host.keyFeedback(); host.openTextStyles() }
        }
        stylesButton = styles
        addView(styles, LayoutParams(dp(BUTTON_DP), LayoutParams.MATCH_PARENT))
        addView(iconButton(R.drawable.ic_clipboard, R.string.tools_title) { host.openTools() }, LayoutParams(dp(BUTTON_DP), LayoutParams.MATCH_PARENT))
        addView(iconButton(R.drawable.ic_brush, R.string.fresco_title) { host.openFresco() }, LayoutParams(dp(BUTTON_DP), LayoutParams.MATCH_PARENT))
        if (host.voiceInputAvailable) {
            addView(iconButton(R.drawable.ic_mic, R.string.voice_input) { host.startVoiceInput() }, LayoutParams(dp(BUTTON_DP), LayoutParams.MATCH_PARENT))
        }

        val scroller = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        row.orientation = HORIZONTAL
        scroller.addView(row, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        addView(scroller, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        refresh()
    }

    private fun iconButton(icon: Int, label: Int, action: () -> Unit) = ImageView(context).apply {
        setImageDrawable(ContextCompat.getDrawable(context, icon)?.mutate()?.apply { setTint(host.theme.onBackground) })
        scaleType = ImageView.ScaleType.FIT_CENTER
        setPadding(dp(9), dp(11), dp(9), dp(11))
        background = EmojiViews.pressableBackground(context, host.theme)
        contentDescription = context.getString(label)
        setOnClickListener { host.keyFeedback(); action() }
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

    /** Le bouton « Aa » prend la couleur d'accent quand un style d'écriture est actif. */
    fun setTextStyleActive(active: Boolean) {
        val theme = host.theme
        stylesButton.setTextColor(if (active) theme.onAccent else theme.onBackground)
        stylesButton.background =
            if (active) GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(theme.accent) }
            else EmojiViews.pressableBackground(context, theme)
    }

    fun cancelGestures() = touch.cancel()

    private fun dp(v: Int): Int = EmojiViews.dp(context, v.toFloat())

    companion object {
        const val HEIGHT_DP = 44
        private const val BUTTON_DP = 40
    }
}
