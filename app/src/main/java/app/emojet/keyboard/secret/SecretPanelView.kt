package app.emojet.keyboard.secret

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.view.ViewCompat
import app.emojet.keyboard.R
import app.emojet.keyboard.emoji.EmojiViews
import app.emojet.keyboard.style.KeyboardStyle
import java.util.concurrent.Executor

/**
 * Panneau « Message secret » : coder le texte du champ en emojis, ou lire le message secret copié.
 * La clé, facultative, est une suite d'emojis choisie sur le pavé ; elle ne quitte jamais la mémoire vive.
 */
@SuppressLint("ViewConstructor") // créé uniquement par le code
class SecretPanelView(
    context: Context,
    private val style: KeyboardStyle,
    private val worker: Executor,
    private val actions: Actions,
) : FrameLayout(context) {

    interface Actions {
        /** Texte du champ à coder, ou null si le champ est vide ou ne s'y prête pas (mot de passe…). */
        fun textToHide(): String?

        /** Message secret reçu : dans le presse-papiers, ou déjà dans le champ. */
        fun receivedSecret(): String?
        fun replaceText(original: String, coded: String): Boolean

        /** Dernière clé composée, gardée en mémoire le temps d'une conversation. */
        var secretKey: List<String>
        fun onSecretFeedback()
        fun onCloseSecret()
    }

    private val palette = style.palette
    private val title = label("", 13f, palette.keyText).apply { alpha = 0.75f }
    private val body = label("", 16f, palette.keyText)
    private val keyLabel = label("", 15f)
    private val encodeButton = action(R.string.secret_encode) { encode() }
    private val readButton = action(R.string.secret_read) { read() }
    private var outgoing: String? = null
    private var received: String? = null
    private var request = 0
    private val mainHandler = Handler(Looper.getMainLooper())

    init {
        visibility = GONE
        isClickable = true   // rien ne traverse vers les touches cachées dessous
        setBackgroundColor(palette.background)
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), 0, dp(8), dp(6)) }

        val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(label(context.getString(R.string.secret_header), 15f).apply { setPadding(dp(6), 0, 0, 0) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(button("✕", context.getString(R.string.action_close), 18f) { actions.onCloseSecret() }, LinearLayout.LayoutParams(dp(48), dp(38)))
        column.addView(header)

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = card(palette.key)
            setPadding(dp(12), dp(7), dp(12), dp(7))
        }
        card.addView(title)
        card.addView(ScrollView(context).apply { addView(body) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        ViewCompat.setAccessibilityLiveRegion(body, ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE)
        column.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val keyRow = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        keyRow.addView(keyLabel.apply { setPadding(dp(6), 0, 0, 0); maxLines = 1 }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        keyRow.addView(button("⌫", context.getString(R.string.secret_key_delete), 18f) {
            actions.secretKey = actions.secretKey.dropLast(1)
            refreshKey()
        }, LinearLayout.LayoutParams(dp(48), dp(34)))
        column.addView(keyRow)

        val pad = GridLayout(context).apply { columnCount = PAD_COLUMNS }
        PAD.forEach { emoji ->
            pad.addView(button(emoji, emoji, 21f) {
                if (actions.secretKey.size < MAX_KEY) actions.secretKey += emoji
                refreshKey()
            }, GridLayout.LayoutParams().apply { width = 0; height = dp(34); columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f) })
        }
        column.addView(pad)

        val buttons = LinearLayout(context)
        listOf(encodeButton, readButton).forEach { b ->
            buttons.addView(b, LinearLayout.LayoutParams(0, dp(42), 1f).apply { setMargins(dp(3), dp(4), dp(3), 0) })
        }
        column.addView(buttons)
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        ViewCompat.setAccessibilityPaneTitle(this, context.getString(R.string.secret_title))
    }

    fun show() {
        received = actions.receivedSecret()
        outgoing = actions.textToHide()
        encodeButton.isVisible = outgoing != null || received == null
        readButton.isVisible = received != null
        isVisible = true
        refreshKey()
        val text = outgoing
        when {
            received != null -> read()
            text == null -> say(R.string.secret_help_title, context.getString(R.string.secret_help))
            else -> say(R.string.secret_to_encode, text)
        }
    }

    fun dismiss() {
        isVisible = false
        request++              // un calcul en cours ne doit plus rien afficher
        received = null
        outgoing = null
        body.text = ""         // le message lu ne reste pas dans la vue
    }

    private fun refreshKey() {
        val key = actions.secretKey
        keyLabel.text = if (key.isEmpty()) context.getString(R.string.secret_no_key) else context.getString(R.string.secret_key, key.joinToString(""))
    }

    private fun encode() {
        val text = outgoing ?: return say(R.string.secret_help_title, context.getString(R.string.secret_help))
        if (text.length > SecretCodec.MAX_LENGTH) return say(R.string.secret_to_encode, context.getString(R.string.secret_too_long, SecretCodec.MAX_LENGTH))
        val key = actions.secretKey
        // Une clé d'un ou deux emojis se devinerait en quelques secondes.
        if (key.isNotEmpty() && key.size < MIN_KEY) return say(R.string.secret_to_encode, context.getString(R.string.secret_key_short, MIN_KEY))
        compute({ SecretCodec.encode(text, key) }) { coded ->
            if (actions.replaceText(text, coded + "\n" + context.getString(R.string.secret_signature))) actions.onCloseSecret()
        }
    }

    private fun read() {
        val message = received ?: return
        val key = actions.secretKey
        compute({ SecretCodec.decode(message, key) }) { result ->
            when (result) {
                is SecretCodec.Result.Message -> say(R.string.secret_received, result.text)
                SecretCodec.Result.NeedsKey -> say(R.string.secret_received, context.getString(R.string.secret_needs_key))
                SecretCodec.Result.WrongKey -> say(R.string.secret_received, context.getString(R.string.secret_wrong_key))
                SecretCodec.Result.Unreadable -> say(R.string.secret_received, context.getString(R.string.secret_unreadable))
            }
        }
    }

    private fun <T> compute(work: () -> T, done: (T) -> Unit) {
        val id = ++request
        body.text = "…"
        worker.execute {
            val result = work()
            mainHandler.post { if (id == request) done(result) }
        }
    }

    private fun say(heading: Int, text: String) {
        title.setText(heading)
        body.text = text
    }

    private fun action(text: Int, onClick: () -> Unit) = label(context.getString(text), 15f, palette.onAccent).apply {
        gravity = Gravity.CENTER
        setTypeface(typeface, Typeface.BOLD)
        background = card(palette.accent)
        setOnClickListener { actions.onSecretFeedback(); onClick() }
    }

    private fun button(symbol: String, description: String, size: Float, onClick: () -> Unit) = label(symbol, size).apply {
        gravity = Gravity.CENTER
        background = EmojiViews.pressableBackground(context, palette)
        contentDescription = description
        setOnClickListener { actions.onSecretFeedback(); onClick() }
    }

    private fun card(color: Int) = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(color) }

    private fun label(value: String, sizeSp: Float, color: Int = palette.onBackground) = TextView(context).apply {
        text = value
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    }

    /** Le panneau prend la place du clavier, il ne doit pas le faire grandir. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        else setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), 0)
    }

    private fun dp(v: Int) = EmojiViews.dp(context, v.toFloat())

    internal companion object {
        const val PAD_COLUMNS = 8
        const val MIN_KEY = 4
        const val MAX_KEY = 8

        /** Emojis bien distincts les uns des autres : la clé se dicte à voix haute. */
        val PAD = listOf(
            "🐱", "🐶", "🦄", "🐸", "🐙", "🦋", "🐝", "🐢",
            "🍕", "🍓", "🍌", "🍩", "🌵", "🌸", "🌙", "🌈",
            "🚀", "🚲", "🎈", "🎸", "⚽", "👑", "💎", "🔥",
        )
    }
}
