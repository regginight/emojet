package app.emojet.keyboard.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import app.emojet.keyboard.R
import app.emojet.keyboard.emoji.EmojiViews
import app.emojet.keyboard.style.KeyboardStyle

/**
 * Bandeau affiché quand l'application ne sait pas recevoir l'image d'un emoji créé :
 * l'utilisateur peut la partager ou la copier au lieu de rester sans explication.
 */
@SuppressLint("ViewConstructor") // créé uniquement par le code
class ImageNoticeView(context: Context, style: KeyboardStyle) : LinearLayout(context) {

    private val message = TextView(context)
    private var onShare: () -> Unit = {}
    private var onCopy: () -> Boolean = { false }
    private val hide = Runnable { dismiss() }

    init {
        orientation = VERTICAL
        visibility = GONE
        isClickable = true
        val palette = style.palette
        setPadding(dp(14), dp(10), dp(8), dp(4))
        background = GradientDrawable().apply { setColor(palette.popupBackground); cornerRadius = dp(12).toFloat() }
        elevation = dp(6).toFloat()
        message.apply {
            setTextColor(palette.keyText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        }
        ViewCompat.setAccessibilityLiveRegion(message, ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE)
        addView(message)
        val buttons = LinearLayout(context).apply { gravity = Gravity.END }
        fun button(label: Int, action: () -> Unit) = buttons.addView(TextView(context).apply {
            setText(label)
            setTextColor(palette.keyText)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            setPadding(dp(14), 0, dp(14), 0)
            background = EmojiViews.pressableBackground(context, palette)
            setOnClickListener { action() }
        }, LayoutParams(LayoutParams.WRAP_CONTENT, dp(44)))
        button(R.string.action_close) { dismiss() }
        button(R.string.action_copy) {
            message.setText(if (onCopy()) R.string.image_copied else R.string.image_failed)
            restartTimer(2500)
        }
        button(R.string.action_share) { dismiss(); onShare() }
        addView(buttons)
    }

    fun show(onShare: () -> Unit, onCopy: () -> Boolean) {
        this.onShare = onShare
        this.onCopy = onCopy
        message.setText(R.string.image_not_accepted)
        isVisible = true
        restartTimer(9000)
    }

    fun dismiss() {
        removeCallbacks(hide)
        isVisible = false
    }

    private fun restartTimer(delayMs: Long) {
        removeCallbacks(hide)
        postDelayed(hide, delayMs)
    }

    private fun dp(v: Int) = EmojiViews.dp(context, v.toFloat())
}
