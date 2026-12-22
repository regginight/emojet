package app.emojet.keyboard.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.isEmpty
import androidx.core.view.isVisible
import app.emojet.keyboard.R
import app.emojet.keyboard.emoji.EmojiViews
import app.emojet.keyboard.style.KeyboardStyle

/**
 * Panneau « Outils », par-dessus le clavier : boutons d'édition, puis textes épinglés et
 * textes copiés récemment (toucher = coller, 📌 = garder).
 */
@SuppressLint("ViewConstructor") // créé uniquement par le code
class ToolsPanelView(context: Context, private val style: KeyboardStyle, private val actions: Actions) : FrameLayout(context) {

    enum class Tool(val symbol: String, val label: Int) {
        LEFT("◀", R.string.tool_left),
        RIGHT("▶", R.string.tool_right),
        SELECT_ALL("▣", R.string.tool_select_all),
        CUT("✂", R.string.tool_cut),
        COPY("⧉", R.string.tool_copy),
        PASTE("📋", R.string.tool_paste),
        ONE_HAND("◨", R.string.tool_one_hand),
    }

    interface Actions {
        fun onTool(tool: Tool)
        fun onPasteClip(text: String)
        fun onPinClip(text: String, pinned: Boolean)
        fun onClose()
    }

    private val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), 0, dp(8), dp(8)) }

    init {
        visibility = GONE
        isClickable = true   // rien ne traverse vers les touches cachées dessous
        val palette = style.palette
        setBackgroundColor(palette.background)
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(label(context.getString(R.string.tools_title), 15f).apply { setPadding(dp(14), 0, 0, 0) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(label("✕", 18f).apply {
            gravity = Gravity.CENTER
            background = EmojiViews.pressableBackground(context, palette)
            contentDescription = context.getString(R.string.action_close)
            setOnClickListener { actions.onClose() }
        }, LinearLayout.LayoutParams(dp(48), dp(40)))
        column.addView(header)

        val tools = LinearLayout(context).apply { setPadding(dp(5), 0, dp(5), dp(4)) }
        Tool.entries.forEach { tool ->
            val button = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = card(palette.key)
                contentDescription = context.getString(tool.label)
                addView(label(tool.symbol, 16f, palette.keyText).apply { gravity = Gravity.CENTER })
                addView(label(context.getString(tool.label), 10f, palette.keyText).apply { gravity = Gravity.CENTER; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
                setOnClickListener { actions.onTool(tool) }
            }
            tools.addView(button, LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        column.addView(tools)
        column.addView(ScrollView(context).apply { addView(list) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        ViewCompat.setAccessibilityPaneTitle(this, context.getString(R.string.tools_title))
    }

    fun show(pinned: List<String>, recent: List<String>) {
        list.removeAllViews()
        pinned.forEach { list.addView(row(it, pinned = true), rowParams()) }
        recent.filter { it !in pinned }.forEach { list.addView(row(it, pinned = false), rowParams()) }
        if (list.isEmpty()) {
            list.addView(label(context.getString(R.string.clipboard_empty), 14f).apply { setPadding(dp(8), dp(12), dp(8), 0) })
        }
        isVisible = true
    }

    fun dismiss() { isVisible = false }

    private fun row(text: String, pinned: Boolean): View = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        background = card(style.palette.key)
        addView(label(text, 14f, style.palette.keyText).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(12), dp(10), dp(4), dp(10))
            setOnClickListener { actions.onPasteClip(text) }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(label("📌", 16f).apply {
            gravity = Gravity.CENTER
            alpha = if (pinned) 1f else 0.35f
            contentDescription = context.getString(if (pinned) R.string.clip_unpin else R.string.clip_pin)
            setOnClickListener { actions.onPinClip(text, !pinned) }
        }, LinearLayout.LayoutParams(dp(48), dp(44)))
    }

    private fun rowParams() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        .apply { setMargins(0, dp(3), 0, dp(3)) }

    private fun card(color: Int) = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(color) }

    private fun label(value: String, sizeSp: Float, color: Int = style.palette.onBackground) = TextView(context).apply {
        text = value
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    }

    /** Comme [TextStylePickerView] : la liste ne doit pas faire grandir le clavier. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        else setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), 0)
    }

    private fun dp(v: Int) = EmojiViews.dp(context, v.toFloat())
}
