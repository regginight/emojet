package app.emojet.keyboard.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import app.emojet.keyboard.R
import app.emojet.keyboard.emoji.EmojiViews
import app.emojet.keyboard.style.KeyboardStyle

/** Menu du bouton ✨ : fresque, message secret, style d'écriture. */
@SuppressLint("ViewConstructor") // créé uniquement par le code
class MagicMenuView(context: Context, style: KeyboardStyle, private val onChoice: (Choice?) -> Unit) : FrameLayout(context) {

    enum class Choice(val icon: String, val title: Int, val summary: Int) {
        FRESCO("🎨", R.string.fresco_title, R.string.fresco_summary),
        SECRET("🔐", R.string.secret_title, R.string.secret_summary),
        STYLES("𝓐𝓪", R.string.text_style_title, R.string.text_style_summary),
    }

    private val palette = style.palette

    init {
        visibility = GONE
        isClickable = true   // rien ne traverse vers les touches cachées dessous
        setBackgroundColor(palette.background)
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(label("✨ " + context.getString(R.string.magic_title), 15f, palette.onBackground).apply { setPadding(dp(14), 0, 0, 0) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(label("✕", 18f, palette.onBackground).apply {
            gravity = Gravity.CENTER
            background = EmojiViews.pressableBackground(context, palette)
            contentDescription = context.getString(R.string.action_close)
            setOnClickListener { onChoice(null) }
        }, LinearLayout.LayoutParams(dp(48), dp(42)))
        column.addView(header)

        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), 0, dp(8), dp(6)) }
        Choice.entries.forEach { choice ->
            val row = LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(palette.key) }
                setPadding(dp(6), dp(8), dp(12), dp(8))
                minimumHeight = dp(64)
                addView(label(choice.icon, 24f, palette.keyText).apply { gravity = Gravity.CENTER; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO },
                    LinearLayout.LayoutParams(dp(56), LinearLayout.LayoutParams.WRAP_CONTENT))
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(label(context.getString(choice.title), 16f, palette.keyText).apply { setTypeface(typeface, Typeface.BOLD) })
                    addView(label(context.getString(choice.summary), 13f, palette.keyText).apply { alpha = 0.75f })
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                setOnClickListener { onChoice(choice) }
            }
            list.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        }
        column.addView(ScrollView(context).apply { addView(list) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        ViewCompat.setAccessibilityPaneTitle(this, context.getString(R.string.magic_title))
    }

    fun show() { isVisible = true }
    fun dismiss() { isVisible = false }

    private fun label(value: String, sizeSp: Float, color: Int) = TextView(context).apply {
        text = value
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        else setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), 0)
    }

    private fun dp(v: Int) = EmojiViews.dp(context, v.toFloat())
}
