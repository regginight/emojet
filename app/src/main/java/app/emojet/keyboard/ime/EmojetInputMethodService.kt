package app.emojet.keyboard.ime

import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.InputMethodSubtype
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.core.view.WindowInsetsCompat
import app.emojet.keyboard.R
import app.emojet.keyboard.core.RepeatConfig
import app.emojet.keyboard.core.TextEditing
import app.emojet.keyboard.emoji.EmojiHost
import app.emojet.keyboard.emoji.EmojiPanelView
import app.emojet.keyboard.emoji.EmojiRepository
import app.emojet.keyboard.emoji.EmojiSearchBarView
import app.emojet.keyboard.emoji.EmojiTonePopupView
import app.emojet.keyboard.emoji.EmojiStripView
import app.emojet.keyboard.keyboard.EnterAction
import app.emojet.keyboard.keyboard.Key
import app.emojet.keyboard.keyboard.KeyType
import app.emojet.keyboard.keyboard.KeyboardLayout
import app.emojet.keyboard.keyboard.KeyboardLayouts
import app.emojet.keyboard.keyboard.KeyboardTheme
import app.emojet.keyboard.keyboard.KeyboardView
import app.emojet.keyboard.keyboard.ShiftState
import app.emojet.keyboard.settings.KeyboardSettings
import app.emojet.keyboard.ui.SettingsActivity
import java.util.Locale

/**
 * Service de saisie (IME) d'Emojet. C'est la classe que le système Android lance
 * quand l'utilisateur a choisi ce clavier.
 *
 * Arborescence de vues créée par [buildInputView] :
 * ```
 * FrameLayout (racine)
 * ├── LinearLayout vertical
 * │   ├── EmojiSearchBarView    recherche d'emoji (visible seulement pendant une recherche)
 * │   ├── EmojiStripView        ⚙ + emojis rapides (rafale possible)
 * │   └── FrameLayout
 * │       ├── KeyboardView      lettres / symboles
 * │       └── EmojiPanelView    panneau emoji (même hauteur, affiché à la place)
 * └── TextView « 😂 ×12 »       compteur de rafale, en surimpression
 * ```
 *
 * Confidentialité : ce service n'enregistre JAMAIS le texte saisi. Seuls les emojis
 * récemment utilisés sont mémorisés localement. L'application n'a pas la permission INTERNET.
 */
class EmojetInputMethodService : InputMethodService(), KeyboardView.Listener, EmojiHost {

    private enum class Mode { LETTERS, SYMBOLS, SYMBOLS_2, EMOJI }

    private lateinit var settings: KeyboardSettings
    override lateinit var repository: EmojiRepository
        private set
    override var theme: KeyboardTheme = KeyboardTheme.LIGHT
        private set

    private var rootView: FrameLayout? = null
    private var keyboardView: KeyboardView? = null
    private var emojiPanel: EmojiPanelView? = null
    private var emojiStrip: EmojiStripView? = null
    private var searchBar: EmojiSearchBarView? = null
    private var tonePopup: EmojiTonePopupView? = null
    private var counterView: TextView? = null
    private var viewSignature = ""

    private var mode = Mode.LETTERS

    /**
     * Recherche d'emoji en cours : le clavier de lettres reste affiché, mais ce qui est tapé
     * alimente [searchQuery] au lieu d'être envoyé à l'application.
     */
    private var searching = false
    private val searchQuery = StringBuilder()
    private var editorEnterAction = EnterAction.NEW_LINE
    private var shiftState = ShiftState.OFF
    private var lettersLayout: KeyboardLayout = KeyboardLayouts.AZERTY
    private var locale: Locale = Locale.getDefault()
    private var lastShiftTapAt = 0L
    private var lastSpaceAt = 0L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val hideCounterTask = Runnable { counterView?.animate()?.alpha(0f)?.setDuration(180)?.withEndAction { counterView?.visibility = View.GONE } }
    private val audioManager by lazy { getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    private val inputMethodManager by lazy { getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager }

    // ===========================================================================
    // Cycle de vie
    // ===========================================================================

    override fun onCreate() {
        super.onCreate()
        settings = KeyboardSettings(this)
        repository = EmojiRepository(this)
    }

    override fun onCreateInputView(): View = buildInputView()

    /** Le mode plein écran (paysage) masque l'application : on le désactive pour garder le contexte visible. */
    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        // Les réglages ont pu changer (thème, hauteur…) : on reconstruit la vue si nécessaire.
        if (computeSignature() != viewSignature) setInputView(buildInputView())

        updateLocaleAndLayout(inputMethodManager.currentInputMethodSubtype)
        editorEnterAction = EnterAction.from(info)

        if (!restarting) {
            searching = false
            searchQuery.clear()
            mode = when (info.inputType and InputType.TYPE_MASK_CLASS) {
                InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE, InputType.TYPE_CLASS_DATETIME -> Mode.SYMBOLS
                else -> Mode.LETTERS
            }
            shiftState = ShiftState.OFF
        }
        applyMode()
        emojiStrip?.refresh()
        updateShiftFromEditor()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        cancelAllGestures()
        super.onFinishInputView(finishingInput)
    }

    override fun onCurrentInputMethodSubtypeChanged(newSubtype: InputMethodSubtype?) {
        super.onCurrentInputMethodSubtypeChanged(newSubtype)
        updateLocaleAndLayout(newSubtype)
        applyMode()
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        updateShiftFromEditor()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    // ===========================================================================
    // Construction de l'interface
    // ===========================================================================

    private fun computeSignature(): String =
        "${settings.isDark()}|${settings.keyHeightDp}|${settings.showEmojiStrip}|${resources.configuration.orientation}"

    private fun buildInputView(): View {
        cancelAllGestures()
        updateLocaleAndLayout(inputMethodManager.currentInputMethodSubtype)
        theme = KeyboardTheme.of(settings.isDark())
        viewSignature = computeSignature()

        val root = FrameLayout(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(theme.background)
        }

        val search = EmojiSearchBarView(this, this).apply { visibility = View.GONE }
        column.addView(search, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val strip = EmojiStripView(this, this)
        strip.visibility = if (settings.showEmojiStrip) View.VISIBLE else View.GONE
        column.addView(strip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(EmojiStripView.HEIGHT_DP)))

        // Le clavier est un peu moins haut en paysage pour laisser de la place à l'application.
        val landscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val keyHeight = dp(if (landscape) (settings.keyHeightDp * 0.75f).toInt() else settings.keyHeightDp)

        val keyboard = KeyboardView(this).apply {
            listener = this@EmojetInputMethodService
            this.theme = this@EmojetInputMethodService.theme
            keyHeightPx = keyHeight
            setPadding(dp(3), dp(4), dp(3), dp(6))
        }
        val panel = EmojiPanelView(this, this).apply { visibility = View.GONE }

        val container = FrameLayout(this)
        container.addView(keyboard, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        container.addView(panel, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, keyboard.desiredHeight()))
        column.addView(container, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // Bulle des teintes d'un emoji (glisser vers le haut), en surimpression sur tout le clavier.
        val tonePopup = EmojiTonePopupView(this, this)
        root.addView(tonePopup, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // Compteur de rafale « 😂 ×12 », en surimpression en haut du clavier.
        val counter = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTextColor(theme.onAccent)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(4), dp(14), dp(4))
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(theme.accent)
            }
            elevation = dp(4).toFloat()
            visibility = View.GONE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        root.addView(counter, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            topMargin = dp(4)
        })

        // Android 15+ (bord à bord) : on évite que la barre de navigation recouvre la dernière rangée.
        ViewCompat.setOnApplyWindowInsetsListener(column) { v, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            v.setPadding(nav.left, 0, nav.right, nav.bottom)
            insets
        }

        rootView = root
        keyboardView = keyboard
        emojiPanel = panel
        emojiStrip = strip
        searchBar = search
        this.tonePopup = tonePopup
        counterView = counter
        keyboard.keyboardLayout = lettersLayout
        updateLocaleAndLayout(inputMethodManager.currentInputMethodSubtype)
        applyMode()
        return root
    }

    private fun updateLocaleAndLayout(subtype: InputMethodSubtype?) {
        val tag = subtype?.languageTag.orEmpty()
        locale = if (tag.isNotEmpty()) Locale.forLanguageTag(tag)
        else resources.configuration.locales[0] ?: Locale.getDefault()
        lettersLayout = when (settings.resolvedLayout(locale)) {
            KeyboardSettings.LayoutChoice.QWERTY -> KeyboardLayouts.QWERTY
            KeyboardSettings.LayoutChoice.QWERTZ -> KeyboardLayouts.QWERTZ
            else -> KeyboardLayouts.AZERTY
        }
        keyboardView?.locale = locale
        keyboardView?.spaceLabel = locale.getDisplayLanguage(locale)
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }

    private fun applyMode() {
        val keyboard = keyboardView ?: return
        val panel = emojiPanel ?: return
        tonePopup?.dismiss()
        if (mode == Mode.EMOJI) searching = false
        searchBar?.visibility = if (searching) View.VISIBLE else View.GONE
        if (!searching) searchBar?.cancelGestures()
        emojiStrip?.visibility = if (settings.showEmojiStrip && !searching) View.VISIBLE else View.GONE
        keyboard.enterAction = if (searching) EnterAction.SEARCH else editorEnterAction
        when (mode) {
            Mode.EMOJI -> {
                keyboard.cancelActive()
                keyboard.visibility = View.INVISIBLE    // garde la hauteur : pas de « saut » de l'application
                if (panel.visibility != View.VISIBLE) panel.showDefaultCategory()
                panel.visibility = View.VISIBLE
            }
            else -> {
                panel.cancelGestures()
                panel.visibility = View.GONE
                keyboard.visibility = View.VISIBLE
                keyboard.keyboardLayout = when (mode) {
                    Mode.SYMBOLS -> KeyboardLayouts.SYMBOLS
                    Mode.SYMBOLS_2 -> KeyboardLayouts.SYMBOLS_2
                    else -> lettersLayout
                }
                keyboard.shiftState = if (mode == Mode.LETTERS) shiftState else ShiftState.OFF
            }
        }
    }

    private fun setMode(newMode: Mode) {
        if (mode == newMode) return
        if (mode == Mode.EMOJI) emojiStrip?.refresh()
        mode = newMode
        applyMode()
        if (newMode == Mode.LETTERS) updateShiftFromEditor()
    }

    private fun cancelAllGestures() {
        tonePopup?.dismiss()
        keyboardView?.cancelActive()
        emojiPanel?.cancelGestures()
        emojiStrip?.cancelGestures()
        searchBar?.cancelGestures()
        mainHandler.removeCallbacks(hideCounterTask)
        counterView?.visibility = View.GONE
    }

    // ===========================================================================
    // KeyboardView.Listener
    // ===========================================================================

    override fun onKey(key: Key, text: String?) {
        when (key.type) {
            KeyType.CHARACTER -> text?.let { commitTyped(it) }
            KeyType.SHIFT -> handleShift()
            KeyType.DELETE -> deleteBackward()
            KeyType.SPACE -> handleSpace()
            KeyType.ENTER -> handleEnter()
            KeyType.TO_SYMBOLS -> setMode(Mode.SYMBOLS)
            KeyType.TO_SYMBOLS_2 -> setMode(Mode.SYMBOLS_2)
            KeyType.TO_LETTERS -> setMode(Mode.LETTERS)
            KeyType.EMOJI -> {
                searching = false   // pendant une recherche, la touche emoji ramène au panneau
                setMode(Mode.EMOJI)
                applyMode()
            }
        }
    }

    override fun onAlternate(text: String) = commitTyped(text)

    override fun onDelete() = deleteBackward()

    override fun onSpaceLongPress() {
        inputMethodManager.showInputMethodPicker()
    }

    override fun onKeyDownFeedback(key: Key) {
        playFeedback(
            when (key.type) {
                KeyType.DELETE -> AudioManager.FX_KEYPRESS_DELETE
                KeyType.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                KeyType.ENTER -> AudioManager.FX_KEYPRESS_RETURN
                else -> AudioManager.FX_KEYPRESS_STANDARD
            },
        )
    }

    // ===========================================================================
    // EmojiHost
    // ===========================================================================

    override fun emojiRepeatConfig(): RepeatConfig = settings.emojiRepeatConfig()

    override fun commitEmoji(emoji: String, count: Int) {
        val ic = currentInputConnection ?: return
        ic.commitText(emoji, 1)
        if (count == 1) {
            keyFeedback()
        } else {
            if (settings.vibrateOnRepeat) {
                rootView?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            showCounter(emoji, count, limit = false)
        }
    }

    override fun onEmojiRepeatStart(emoji: String) {
        mainHandler.removeCallbacks(hideCounterTask)
    }

    override fun onEmojiLimitReached(emoji: String, count: Int) {
        rootView?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        showCounter(emoji, count, limit = true)
    }

    override fun onEmojiGestureEnd(emoji: String, total: Int) {
        if (total > 0) repository.recordUse(emoji)
        mainHandler.removeCallbacks(hideCounterTask)
        if (counterView?.visibility == View.VISIBLE) mainHandler.postDelayed(hideCounterTask, 700)
    }

    @androidx.annotation.VisibleForTesting
    internal fun showCounter(emoji: String, count: Int, limit: Boolean) {
        if (!settings.showRepeatCounter) return
        val view = counterView ?: return
        mainHandler.removeCallbacks(hideCounterTask)
        view.text = if (limit) getString(R.string.repeat_counter_limit, emoji, count)
        else getString(R.string.repeat_counter, emoji, count)
        if (view.visibility != View.VISIBLE) {
            view.animate().cancel()
            view.alpha = 1f
            view.visibility = View.VISIBLE
        }
    }

    override fun keyFeedback() = playFeedback(AudioManager.FX_KEYPRESS_STANDARD)

    override fun backToLetters() = setMode(Mode.LETTERS)

    override fun openSearch() {
        searching = true
        searchQuery.clear()
        searchBar?.setQuery("")
        shiftState = ShiftState.OFF
        mode = Mode.LETTERS
        applyMode()
    }

    override fun closeSearch() {
        if (!searching) return
        searching = false
        searchQuery.clear()
        setMode(Mode.EMOJI)
        applyMode()
    }

    /** Ajoute (ou retire) du texte à la requête de recherche et met les résultats à jour. */
    private fun updateSearchQuery(edit: StringBuilder.() -> Unit) {
        searchQuery.edit()
        searchBar?.setQuery(searchQuery.toString())
    }

    override fun onSkinToneChanged() {
        emojiStrip?.refresh()
        emojiPanel?.takeIf { it.isVisible }?.refresh()
        if (searching) searchBar?.refresh()
    }

    override fun showEmojiTones(anchor: View, emoji: String) {
        keyFeedback()
        tonePopup?.show(anchor, emoji)
    }

    override fun openSettings() {
        requestHideSelf(0)
        startActivity(
            Intent(this, SettingsActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        )
    }

    // ===========================================================================
    // Édition de texte
    // ===========================================================================

    private fun commitTyped(text: String) {
        if (searching) {
            updateSearchQuery { append(text) }
            if (shiftState == ShiftState.ON) setShift(ShiftState.OFF)
            return
        }
        val ic = currentInputConnection ?: return
        ic.commitText(text, 1)
        if (shiftState == ShiftState.ON) setShift(ShiftState.OFF)
    }

    /**
     * Efface le dernier graphème (lettre ou emoji complet, même composé),
     * ou la sélection si du texte est sélectionné.
     */
    override fun deleteBackward() {
        if (searching) {
            if (searchQuery.isNotEmpty()) {
                updateSearchQuery { setLength(length - TextEditing.lastGraphemeLength(this)) }
            }
            return
        }
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
            return
        }
        val before = ic.getTextBeforeCursor(MAX_GRAPHEME_LOOKBEHIND, 0)
        if (before.isNullOrEmpty()) {
            // Champ vide ou application qui n'expose pas son texte (terminal…) : touche physique.
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            return
        }
        ic.deleteSurroundingText(TextEditing.lastGraphemeLength(before), 0)
    }

    private fun handleSpace() {
        if (searching) {
            if (searchQuery.isNotEmpty() && !searchQuery.endsWith(" ")) updateSearchQuery { append(' ') }
            return
        }
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        if (settings.doubleSpacePeriod && now - lastSpaceAt < DOUBLE_SPACE_WINDOW_MS &&
            TextEditing.endsWithWordAndSpace(ic.getTextBeforeCursor(3, 0))
        ) {
            ic.beginBatchEdit()
            ic.deleteSurroundingText(1, 0)
            ic.commitText(". ", 1)
            ic.endBatchEdit()
            lastSpaceAt = 0L
        } else {
            ic.commitText(" ", 1)
            lastSpaceAt = now
        }
        if (mode == Mode.SYMBOLS || mode == Mode.SYMBOLS_2) {
            val info = currentInputEditorInfo
            val numeric = info != null && (info.inputType and InputType.TYPE_MASK_CLASS) != InputType.TYPE_CLASS_TEXT
            if (!numeric) setMode(Mode.LETTERS)   // comme les claviers usuels : espace ramène aux lettres
        }
    }

    private fun handleEnter() {
        if (searching) {   // « Rechercher » : on revient au panneau emoji
            closeSearch()
            return
        }
        val ic = currentInputConnection ?: return
        val action = EnterAction.from(currentInputEditorInfo)
        if (action == EnterAction.NEW_LINE) sendKeyChar('\n') else ic.performEditorAction(action.imeAction)
    }

    private fun handleShift() {
        val now = SystemClock.uptimeMillis()
        val next = when (shiftState) {
            ShiftState.OFF -> ShiftState.ON
            ShiftState.ON -> if (now - lastShiftTapAt < DOUBLE_TAP_SHIFT_MS) ShiftState.LOCKED else ShiftState.OFF
            ShiftState.LOCKED -> ShiftState.OFF
        }
        lastShiftTapAt = now
        setShift(next)
    }

    private fun setShift(state: ShiftState) {
        shiftState = state
        if (mode == Mode.LETTERS) keyboardView?.shiftState = state
    }

    /** Majuscule automatique en début de phrase, selon ce que demande le champ de texte. */
    private fun updateShiftFromEditor() {
        if (searching || mode != Mode.LETTERS || shiftState == ShiftState.LOCKED) return
        if (!settings.autoCapitalize) {
            return
        }
        val info = currentInputEditorInfo ?: return
        val ic = currentInputConnection ?: return
        val caps = if (info.inputType != InputType.TYPE_NULL) ic.getCursorCapsMode(info.inputType) else 0
        setShift(if (caps != 0) ShiftState.ON else ShiftState.OFF)
    }

    private fun playFeedback(soundEffect: Int) {
        if (settings.vibrateOnKeypress) {
            rootView?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
        if (settings.soundOnKeypress) {
            audioManager.playSoundEffect(soundEffect, -1f)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    companion object {
        private const val MAX_GRAPHEME_LOOKBEHIND = 64
        private const val DOUBLE_SPACE_WINDOW_MS = 450L
        private const val DOUBLE_TAP_SHIFT_MS = 350L
    }
}
