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
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.InputMethodSubtype
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.isVisible
import androidx.core.view.WindowInsetsCompat
import app.emojet.keyboard.R
import app.emojet.keyboard.core.RepeatConfig
import app.emojet.keyboard.core.TextEditing
import app.emojet.keyboard.core.TextStyle
import app.emojet.keyboard.custom.CustomEmojiSender
import app.emojet.keyboard.custom.CustomEmojiStore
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
import app.emojet.keyboard.style.WallpaperDrawable
import app.emojet.keyboard.ui.EmojiEditorActivity
import app.emojet.keyboard.ui.SettingsActivity
import app.emojet.keyboard.suggest.PersonalWords
import app.emojet.keyboard.suggest.SuggestionBarView
import app.emojet.keyboard.suggest.WordContext
import app.emojet.keyboard.suggest.WordDictionaries
import app.emojet.keyboard.suggest.WordDictionary
import app.emojet.keyboard.suggest.WordSuggester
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
 * │   ├── SuggestionBarView     trois suggestions de mots (masquée avec le panneau emoji)
 * │   └── FrameLayout
 * │       ├── KeyboardView      lettres / symboles
 * │       └── EmojiPanelView    panneau emoji (même hauteur, affiché à la place)
 * ├── EmojiTonePopupView        teintes d'un emoji (glisser vers le haut)
 * ├── TextStylePickerView       choix du style d'écriture (bouton « Aa »)
 * ├── ImageNoticeView           « cette application n'accepte pas les images »
 * └── TextView « 😂 ×12 »       compteur de rafale, en surimpression
 * ```
 *
 * Confidentialité : ce service n'enregistre JAMAIS le texte saisi. Seuls les emojis
 * récemment utilisés et les mots que l'utilisateur ajoute lui-même (« ＋ mot ») sont mémorisés localement. L'application n'a pas la permission INTERNET.
 */
open class EmojetInputMethodService : InputMethodService(), KeyboardView.Listener, EmojiHost {

    private enum class Mode { LETTERS, SYMBOLS, SYMBOLS_2, EMOJI }

    private lateinit var settings: KeyboardSettings
    final override lateinit var repository: EmojiRepository
        private set
    final override var theme: KeyboardTheme = KeyboardTheme.LIGHT
        private set
    final override var emojiScale: Float = 1f
        private set
    private val customEmojiSender by lazy { CustomEmojiSender(this) }

    /** Style réellement appliqué au champ en cours ([TextStyle.NORMAL] pour un mot de passe, une adresse…). */
    private var activeTextStyle = TextStyle.NORMAL

    private var rootView: FrameLayout? = null
    private var keyboardView: KeyboardView? = null
    private var emojiPanel: EmojiPanelView? = null
    private var emojiStrip: EmojiStripView? = null
    private var suggestionBar: SuggestionBarView? = null
    private var searchBar: EmojiSearchBarView? = null
    private var tonePopup: EmojiTonePopupView? = null
    private var textStylePicker: TextStylePickerView? = null
    private var imageNotice: ImageNoticeView? = null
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
    private var lastRepeatHapticAt = 0L

    private val personalWords by lazy { PersonalWords(this) }
    private val refreshSuggestionsTask = Runnable { refreshSuggestions() }

    /**
     * Fin du texte juste après l'espace ajoutée par une suggestion, tant que rien d'autre n'est tapé :
     * une ponctuation remplace cette espace, et un appui sur Espace ne la double pas.
     */
    private var afterSuggestion: String? = null

    /** Dernière correction automatique, annulable par Effacer tant que rien d'autre n'est tapé. */
    private class Correction(val original: String, val typedWord: String, val replacement: String, val textAfter: String)
    private var lastCorrection: Correction? = null

    /** Mots rétablis par l'utilisateur : plus corrigés tant que le clavier reste en mémoire. Jamais enregistrés. */
    private val rejectedCorrections = HashSet<String>()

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
        afterSuggestion = null
        lastCorrection = null
        applyMode()
        emojiStrip?.refresh()
        updateShiftFromEditor()
        scheduleSuggestions()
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
        scheduleSuggestions()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    // ===========================================================================
    // Construction de l'interface
    // ===========================================================================

    private fun computeSignature(): String =
        "${settings.style()}|${settings.keyHeightDp}|${settings.showEmojiStrip}|${settings.numberRow}|${resources.configuration.orientation}"

    private fun buildInputView(): View {
        cancelAllGestures()
        updateLocaleAndLayout(inputMethodManager.currentInputMethodSubtype)
        val style = settings.style()
        theme = style.theme
        emojiScale = style.emojiScale
        viewSignature = computeSignature()

        val root = FrameLayout(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = WallpaperDrawable(context, style.wallpaper, style.palette.background, style.wallpaperDim)
        }

        val search = EmojiSearchBarView(this, this).apply { visibility = View.GONE }
        column.addView(search, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val strip = EmojiStripView(this, this)
        strip.visibility = if (settings.showEmojiStrip) View.VISIBLE else View.GONE
        column.addView(strip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(EmojiStripView.HEIGHT_DP)))

        val suggestions = SuggestionBarView(this, theme, ::pickSuggestion, ::addPersonalWord)
        column.addView(suggestions, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(SuggestionBarView.HEIGHT_DP)))

        // Le clavier est un peu moins haut en paysage pour laisser de la place à l'application.
        val landscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val keyHeight = dp(if (landscape) (settings.keyHeightDp * 0.75f).toInt() else settings.keyHeightDp)

        val keyboard = KeyboardView(this).apply {
            listener = this@EmojetInputMethodService
            this.style = style
            keyHeightPx = keyHeight
            heightInRows = if (settings.numberRow) 5 else 4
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

        val textStyles = TextStylePickerView(this, style) { chosen ->
            keyFeedback()
            if (chosen != null) {
                settings.textStyle = chosen
                applyTextStyle()
            }
        }
        root.addView(textStyles, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // Message « cette application n'accepte pas les images » + Partager / Copier.
        val notice = ImageNoticeView(this, style)
        root.addView(notice, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP
        })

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
        suggestionBar = suggestions
        this.tonePopup = tonePopup
        textStylePicker = textStyles
        imageNotice = notice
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
        if (settings.numberRow) lettersLayout = KeyboardLayouts.withNumberRow(lettersLayout)
        keyboardView?.alternatesDelayMs = settings.longPressMs
        keyboardView?.locale = locale
        applyTextStyle()
    }

    /** Applique le style d'écriture au champ courant, et le montre sur la barre d'espace. */
    private fun applyTextStyle() {
        activeTextStyle = if (acceptsStyledText(currentInputEditorInfo)) settings.textStyle else TextStyle.NORMAL
        val label = settings.spaceLabel.ifEmpty {
            locale.getDisplayLanguage(locale).replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
        }
        keyboardView?.spaceLabel = activeTextStyle.apply(label)
        emojiStrip?.setTextStyleActive(activeTextStyle != TextStyle.NORMAL)
    }

    // ===========================================================================
    // Suggestions de mots
    // ===========================================================================

    private fun suggestionLanguage(): String? =
        if (settings.wordSuggestions && acceptsSuggestions(currentInputEditorInfo)) settings.suggestionLanguage(locale) else null

    /** Recalcule les suggestions dès que possible, une seule fois même si plusieurs événements se suivent. */
    private fun scheduleSuggestions() {
        mainHandler.removeCallbacks(refreshSuggestionsTask)
        mainHandler.post(refreshSuggestionsTask)
    }

    @androidx.annotation.VisibleForTesting
    internal fun refreshSuggestions() {
        val bar = suggestionBar?.takeIf { it.isVisible } ?: return
        val language = suggestionLanguage() ?: return
        val dictionary = WordDictionaries.get(language)
        if (dictionary == null) {
            bar.show(emptyList(), null)
            WordDictionaries.prepare(this, language, ::scheduleSuggestions)
            return
        }
        val context = currentWord()
        when {
            context == null -> bar.show(emptyList(), null)
            context.word.isEmpty() -> {
                val words = WordSuggester(dictionary).predict(context.previous.orEmpty())
                bar.show(
                    when (shiftState) {
                        ShiftState.OFF -> words
                        ShiftState.ON -> words.map(WordSuggester::capitalize)
                        ShiftState.LOCKED -> words.map { it.uppercase(locale) }
                    },
                    null,
                )
            }
            else -> {
                val suggester = WordSuggester(dictionary, personalWords.all)
                val result = suggester.suggest(context.word, context.previous)
                // Ce qu'Espace va écrire est annoncé au centre de la barre.
                val correction = correctionOf(suggester, context)
                bar.show((listOfNotNull(correction) + result.words).distinct(), context.word.takeIf { result.unknown && allowsPersonalWords(currentInputEditorInfo) })
            }
        }
    }

    /** Mot sur lequel se trouve le curseur, ou null (sélection, milieu d'un mot, adresse…). */
    private fun currentWord(): WordContext? {
        val ic = currentInputConnection ?: return null
        if (!ic.getSelectedText(0).isNullOrEmpty()) return null
        val before = ic.getTextBeforeCursor(MAX_WORD_LOOKBEHIND, 0) ?: return null
        val after = ic.getTextAfterCursor(2, 0)
        if (!after.isNullOrEmpty() && Character.isLetterOrDigit(Character.codePointAt(after, 0))) return null
        return WordContext.parse(before, complete = before.length < MAX_WORD_LOOKBEHIND)
    }

    private fun correctionOf(suggester: WordSuggester, context: WordContext): String? =
        if (!settings.autoCorrect || context.word.lowercase() in rejectedCorrections) null
        else suggester.correction(context.word, context.previous)

    /**
     * Écrit [separator] (espace ou ponctuation) à la fin d'un mot, en corrigeant celui-ci si besoin.
     * Renvoie faux, sans rien écrire, s'il n'y a rien à corriger.
     */
    private fun commitWithCorrection(ic: InputConnection, separator: String): Boolean {
        val dictionary = suggestionLanguage()?.let(WordDictionaries::get) ?: return false
        if (!settings.autoCorrect) return false
        val current = currentWord()?.takeIf { it.word.isNotEmpty() } ?: return false
        val word = correctionOf(WordSuggester(dictionary, personalWords.all), current) ?: return false
        val original = ic.getTextBeforeCursor(current.length, 0)?.toString()?.takeIf { it.length == current.length } ?: return false
        val replacement = activeTextStyle.apply(word)
        ic.beginBatchEdit()
        ic.deleteSurroundingText(current.length, 0)
        ic.commitText(replacement + separator, 1)
        ic.endBatchEdit()
        lastCorrection = Correction(
            original + separator, current.word.lowercase(), replacement + separator,
            ic.getTextBeforeCursor(MAX_WORD_LOOKBEHIND, 0)?.toString().orEmpty(),
        )
        return true
    }

    /** Effacer juste après une correction : rend le mot tel qu'il avait été tapé, et ne le corrige plus. */
    private fun undoCorrection(ic: InputConnection): Boolean {
        val correction = lastCorrection ?: return false
        lastCorrection = null
        if (!correction.textAfter.endsWith(correction.replacement) ||
            ic.getTextBeforeCursor(MAX_WORD_LOOKBEHIND, 0)?.toString() != correction.textAfter
        ) return false
        rejectedCorrections += correction.typedWord
        ic.beginBatchEdit()
        ic.deleteSurroundingText(correction.replacement.length, 0)
        ic.commitText(correction.original, 1)
        ic.endBatchEdit()
        return true
    }

    /** Remplace le mot en cours par [word], suivi d'une espace. */
    private fun pickSuggestion(word: String) {
        val ic = currentInputConnection ?: return
        // On relit le champ : quelques lettres ont pu être tapées depuis l'affichage.
        val current = currentWord()
        if (current == null) { scheduleSuggestions(); return }
        keyFeedback()
        ic.beginBatchEdit()
        if (current.length > 0) ic.deleteSurroundingText(current.length, 0)
        ic.commitText(activeTextStyle.apply(word) + " ", 1)
        ic.endBatchEdit()
        onSuggestionCommitted(ic)
    }

    /** Ajoute aux mots personnels, à la demande explicite de l'utilisateur, le mot qu'il vient de taper. */
    private fun addPersonalWord(word: String) {
        val ic = currentInputConnection ?: return
        keyFeedback()
        personalWords.add(word)
        ic.commitText(" ", 1)
        onSuggestionCommitted(ic)
    }

    private fun onSuggestionCommitted(ic: InputConnection) {
        afterSuggestion = ic.getTextBeforeCursor(MAX_WORD_LOOKBEHIND, 0)?.toString()
        if (shiftState == ShiftState.ON) setShift(ShiftState.OFF)
        updateShiftFromEditor()
        scheduleSuggestions()
    }

    /** Vrai une seule fois, si le curseur est resté juste après l'espace ajoutée par une suggestion. */
    private fun consumeSuggestionSpace(ic: InputConnection): Boolean {
        val expected = afterSuggestion ?: return false
        afterSuggestion = null
        return expected.endsWith(' ') && ic.getTextBeforeCursor(MAX_WORD_LOOKBEHIND, 0)?.toString() == expected
    }

    private fun applyMode() {
        val keyboard = keyboardView ?: return
        val panel = emojiPanel ?: return
        tonePopup?.dismiss()
        textStylePicker?.dismiss()
        if (mode == Mode.EMOJI) searching = false
        searchBar?.visibility = if (searching) View.VISIBLE else View.GONE
        if (!searching) searchBar?.cancelGestures()
        emojiStrip?.visibility = if (settings.showEmojiStrip && !searching) View.VISIBLE else View.GONE
        val withSuggestions = suggestionLanguage() != null && !searching
        suggestionBar?.visibility = if (withSuggestions && mode != Mode.EMOJI) View.VISIBLE else View.GONE
        // Le panneau emoji prend la place de la barre de suggestions : la hauteur totale ne change pas.
        val panelHeight = keyboard.desiredHeight() + if (withSuggestions) dp(SuggestionBarView.HEIGHT_DP) else 0
        if (panel.layoutParams.height != panelHeight) panel.layoutParams = panel.layoutParams.apply { height = panelHeight }
        if (withSuggestions) scheduleSuggestions()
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
        textStylePicker?.dismiss()
        imageNotice?.dismiss()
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
        // Emoji créé : une image, envoyée une seule fois à la fin du geste (onEmojiGestureEnd).
        val custom = CustomEmojiStore.idOf(emoji) != null
        if (!custom) ic.commitText(emoji, 1)
        if (count == 1) {
            keyFeedback()
        } else {
            val now = SystemClock.uptimeMillis()
            // À pleine vitesse, un moteur de vibration ne suit plus : 25 impulsions par seconde au plus.
            if (settings.vibrateOnRepeat && now - lastRepeatHapticAt >= MIN_HAPTIC_INTERVAL_MS) {
                lastRepeatHapticAt = now
                rootView?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            if (custom && count >= CustomEmojiSender.MAX_COPIES) showCounter(emoji, CustomEmojiSender.MAX_COPIES, limit = true)
            else showCounter(emoji, count, limit = false)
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
        if (total > 0) {
            repository.recordUse(emoji)
            CustomEmojiStore.idOf(emoji)?.let { sendCustomEmoji(it, total) }
        }
        mainHandler.removeCallbacks(hideCounterTask)
        if (counterView?.visibility == View.VISIBLE) mainHandler.postDelayed(hideCounterTask, 700)
    }

    /** Envoie l'image d'un emoji créé ; si l'application refuse les images, propose partage et copie. */
    private fun sendCustomEmoji(id: String, count: Int) {
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo ?: return
        if (customEmojiSender.commit(ic, info, id, count)) {
            imageNotice?.dismiss()
            return
        }
        imageNotice?.show(
            onShare = { customEmojiSender.shareIntent(id, count)?.let { requestHideSelf(0); startActivity(it) } },
            onCopy = { customEmojiSender.copy(id, count) },
        )
    }

    @androidx.annotation.VisibleForTesting
    internal fun showCounter(emoji: String, count: Int, limit: Boolean) {
        if (!settings.showRepeatCounter) return
        val view = counterView ?: return
        mainHandler.removeCallbacks(hideCounterTask)
        val customId = CustomEmojiStore.idOf(emoji)
        val shown: CharSequence =
            if (customId == null) emoji else repository.customEmojis.asText(customId, (view.textSize * 1.2f).toInt())
        val template = getText(if (limit) R.string.repeat_counter_limit else R.string.repeat_counter)
        view.text = TextUtils.expandTemplate(template, shown, count.toString())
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

    override fun openSettings() = openScreen(SettingsActivity::class.java)

    override fun openEmojiCreator() = openScreen(EmojiEditorActivity::class.java)

    override fun openTextStyles() {
        textStylePicker?.show(settings.textStyle)
    }

    private fun openScreen(activity: Class<*>) {
        requestHideSelf(0)
        startActivity(
            Intent(this, activity)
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
        // « Bonjour ␣ » puis « , » → « Bonjour, » (en français, « ! » et « ? » gardent leur espace).
        val replacesSpace = consumeSuggestionSpace(ic) &&
            (text in ".,…)" || locale.language != "fr" && text in "!?;:")
        lastCorrection = null
        if (text !in WORD_ENDS || !commitWithCorrection(ic, activeTextStyle.apply(text))) {
            ic.beginBatchEdit()
            if (replacesSpace) ic.deleteSurroundingText(1, 0)
            ic.commitText(activeTextStyle.apply(text), 1)
            ic.endBatchEdit()
        }
        if (shiftState == ShiftState.ON) setShift(ShiftState.OFF)
        scheduleSuggestions()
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
        afterSuggestion = null
        scheduleSuggestions()
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
            return
        }
        if (undoCorrection(ic)) return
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
        if (consumeSuggestionSpace(ic)) {
            lastSpaceAt = now   // l'espace est déjà là
        } else if (settings.doubleSpacePeriod && now - lastSpaceAt < DOUBLE_SPACE_WINDOW_MS &&
            TextEditing.endsWithWordAndSpace(ic.getTextBeforeCursor(3, 0))
        ) {
            ic.beginBatchEdit()
            ic.deleteSurroundingText(1, 0)
            ic.commitText(". ", 1)
            ic.endBatchEdit()
            lastSpaceAt = 0L
        } else {
            lastCorrection = null
            if (!commitWithCorrection(ic, " ")) ic.commitText(" ", 1)
            lastSpaceAt = now
        }
        scheduleSuggestions()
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
            audioManager.playSoundEffect(soundEffect, settings.soundVolume)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    companion object {
        private const val MAX_GRAPHEME_LOOKBEHIND = 64
        private const val MAX_WORD_LOOKBEHIND = 128
        private val WORD_ENDS = setOf(".", ",", "!", "?", ";", ":", "…", ")")
        private const val DOUBLE_SPACE_WINDOW_MS = 450L
        private const val DOUBLE_TAP_SHIFT_MS = 350L
        private const val MIN_HAPTIC_INTERVAL_MS = 40L

        /** Pas de suggestions là où le texte n'est pas du langage courant, ni si l'application n'en veut pas. */
        internal fun acceptsSuggestions(info: EditorInfo?): Boolean =
            acceptsStyledText(info) && info!!.inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS == 0

        /** Navigation privée : l'application demande de ne rien retenir. */
        internal fun allowsPersonalWords(info: EditorInfo?): Boolean =
            info != null && info.imeOptions and EditorInfoCompat.IME_FLAG_NO_PERSONALIZED_LEARNING == 0

        /**
         * Les lettres stylées ne sont pas des lettres ordinaires pour un ordinateur : dans un mot de
         * passe, une adresse web ou e-mail, ou un numéro, elles rendraient la saisie invalide.
         */
        internal fun acceptsStyledText(info: EditorInfo?): Boolean {
            val type = info?.inputType ?: return false
            if (type and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
            return when (type and InputType.TYPE_MASK_VARIATION) {
                InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_URI,
                -> false
                else -> true
            }
        }
    }
}
