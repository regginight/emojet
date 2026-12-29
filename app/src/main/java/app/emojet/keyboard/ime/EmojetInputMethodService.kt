package app.emojet.keyboard.ime

import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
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
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.InputMethodSubtype
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.isVisible
import app.emojet.keyboard.R
import app.emojet.keyboard.core.RepeatConfig
import app.emojet.keyboard.core.TextEditing
import app.emojet.keyboard.core.TextStyle
import app.emojet.keyboard.custom.CustomEmojiSender
import app.emojet.keyboard.custom.CustomEmojiStore
import app.emojet.keyboard.emoji.EmojiCells
import app.emojet.keyboard.fresco.FrescoLetters
import app.emojet.keyboard.fresco.FrescoPanelView
import app.emojet.keyboard.secret.SecretCodec
import app.emojet.keyboard.secret.SecretPanelView
import app.emojet.keyboard.emoji.EmojiHost
import app.emojet.keyboard.emoji.EmojiViews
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
import app.emojet.keyboard.suggest.GlideDecoder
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
 * ├── MagicMenuView             menu ✨
 * ├── SecretPanelView           message secret en emojis
 * ├── FrescoPanelView           dessin et mots géants en emojis
 * ├── ToolsPanelView            outils et presse-papiers
 * ├── ImageNoticeView           « cette application n'accepte pas les images »
 * └── TextView « 😂 ×12 »       compteur de rafale, en surimpression
 * ```
 *
 * Confidentialité : ce service n'enregistre JAMAIS le texte saisi. Seuls les emojis
 * récemment utilisés et les mots que l'utilisateur ajoute lui-même (« ＋ mot ») sont mémorisés localement. L'application n'a pas la permission INTERNET.
 */
open class EmojetInputMethodService : InputMethodService(), KeyboardView.Listener, EmojiHost {

    private enum class Mode { LETTERS, SYMBOLS, SYMBOLS_2, NUMBERS, EMOJI }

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
    private var toolsPanel: ToolsPanelView? = null
    private var frescoPanel: FrescoPanelView? = null
    private var magicMenu: MagicMenuView? = null
    private var secretPanel: SecretPanelView? = null
    private val secretWorker = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val clips by lazy { ClipHistory(this) { settings.clipboardHistory } }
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

    /** Mot écrit en glissant : ses autres lectures possibles restent proposées juste après. */
    private class Glide(val committed: String, val alternatives: List<String>, val textAfter: String)
    private var lastGlide: Glide? = null

    /** Mots effacés par le glissement en cours sur Effacer, pour les rétablir en revenant à droite. */
    private val deletedWords = ArrayDeque<String>()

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
        clips.start()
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
                InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE, InputType.TYPE_CLASS_DATETIME -> Mode.NUMBERS
                else -> Mode.LETTERS
            }
            shiftState = ShiftState.OFF
        }
        afterSuggestion = null
        lastCorrection = null
        lastGlide = null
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
        clips.stop()
        secretWorker.shutdown()
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    // ===========================================================================
    // Construction de l'interface
    // ===========================================================================

    private fun computeSignature(): String =
        "${settings.style()}|${settings.keyHeightDp}|${settings.showEmojiStrip}|${settings.numberRow}|${settings.oneHand}|$voiceInputAvailable|${resources.configuration.orientation}"

    @android.annotation.SuppressLint("RtlHardcoded") // « une main » : côté physique du pouce, pas sens de lecture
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

        val suggestions = SuggestionBarView(
            this, theme, ::pickSuggestion, ::addPersonalWord, suggestedEmojiCell(),
            bindEmoji = { cell, emoji -> EmojiCells.bind(cell, emoji, suggestedEmojiHost) },
        )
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

        val tools = ToolsPanelView(this, style, toolActions)
        root.addView(tools, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val fresco = FrescoPanelView(this, style, frescoActions)
        root.addView(fresco, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val secret = SecretPanelView(this, style, secretWorker, secretActions)
        root.addView(secret, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val magic = MagicMenuView(this, style) { choice ->
            keyFeedback()
            magicMenu?.dismiss()
            when (choice) {
                MagicMenuView.Choice.FRESCO -> openFresco()
                MagicMenuView.Choice.SECRET -> openSecret()
                MagicMenuView.Choice.STYLES -> openTextStyles()
                null -> Unit
            }
        }
        root.addView(magic, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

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

        // Mode une main : le clavier se resserre, et l'espace libéré porte deux boutons.
        val free = if (settings.oneHand == KeyboardSettings.OneHand.OFF || landscape) 0 else (resources.displayMetrics.widthPixels * ONE_HAND_FREE).toInt()
        val freeLeft = if (settings.oneHand == KeyboardSettings.OneHand.RIGHT) free else 0
        val freeRight = free - freeLeft
        column.setPadding(freeLeft, 0, freeRight, 0)
        if (free > 0) root.addView(oneHandButtons(style.theme), 1, FrameLayout.LayoutParams(free, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_VERTICAL or if (freeLeft > 0) Gravity.LEFT else Gravity.RIGHT
        })

        // La barre de navigation ne doit recouvrir ni la dernière rangée, ni le bas des panneaux.
        NavigationBarSpace(column) { left, right, bottom ->
            column.setPadding(left + freeLeft, 0, right + freeRight, bottom)
            textStyles.setPadding(left, 0, right, bottom)
            tools.setPadding(left, 0, right, bottom)
            fresco.setPadding(left, 0, right, bottom)
            secret.setPadding(left, 0, right, bottom)
            magic.setPadding(left, 0, right, bottom)
        }.install()

        rootView = root
        keyboardView = keyboard
        emojiPanel = panel
        emojiStrip = strip
        searchBar = search
        suggestionBar = suggestions
        this.tonePopup = tonePopup
        textStylePicker = textStyles
        imageNotice = notice
        toolsPanel = tools
        frescoPanel = fresco
        secretPanel = secret
        magicMenu = magic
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
        repository.language = settings.suggestionLanguage(locale) ?: locale.language
        lettersLayout = when (settings.resolvedLayout(locale)) {
            KeyboardSettings.LayoutChoice.QWERTY -> if (locale.language == "es") KeyboardLayouts.QWERTY_ES else KeyboardLayouts.QWERTY
            KeyboardSettings.LayoutChoice.QWERTZ -> KeyboardLayouts.QWERTZ
            else -> KeyboardLayouts.AZERTY
        }
        lettersLayout = KeyboardLayouts.withAccentsOf(locale.language, lettersLayout)
        if (settings.numberRow) lettersLayout = KeyboardLayouts.withNumberRow(lettersLayout)
        when (addressKind(currentInputEditorInfo)) {
            InputType.TYPE_TEXT_VARIATION_URI -> lettersLayout = KeyboardLayouts.forAddress(lettersLayout, email = false)
            null -> Unit
            else -> lettersLayout = KeyboardLayouts.forAddress(lettersLayout, email = true)
        }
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

    private fun suggestionLanguage(): String? = if (settings.wordSuggestions) dictionaryLanguage() else null

    /** Dictionnaire utilisable dans ce champ (suggestions, frappe glissée), ou null. */
    private fun dictionaryLanguage(): String? =
        if (acceptsSuggestions(currentInputEditorInfo)) settings.suggestionLanguage(locale) else null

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
        val glide = lastGlide
        if (glide != null && textBeforeCursor() == glide.textAfter) {
            bar.show(glide.alternatives, null, suggestedEmoji(glide.committed.trim()))
            return
        }
        val context = currentWord()
        val emoji = context?.let { suggestedEmoji(it.word.ifEmpty { it.previous.orEmpty() }) }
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
                    null, emoji,
                )
            }
            else -> {
                val suggester = WordSuggester(dictionary, personalWords.all)
                val result = suggester.suggest(context.word, context.previous)
                // Ce qu'Espace va écrire est annoncé au centre de la barre.
                val correction = correctionOf(suggester, context)
                bar.show((listOfNotNull(correction) + result.words).distinct(), context.word.takeIf { result.unknown && allowsPersonalWords(currentInputEditorInfo) }, emoji)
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
        val glide = lastGlide
        if (glide != null && textBeforeCursor() == glide.textAfter) {   // autre lecture du mot glissé
            keyFeedback()
            ic.beginBatchEdit()
            ic.deleteSurroundingText(glide.committed.length, 0)
            ic.commitText(activeTextStyle.apply(word) + " ", 1)
            ic.endBatchEdit()
            onSuggestionCommitted(ic)
            return
        }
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
        lastGlide = null
        afterSuggestion = ic.getTextBeforeCursor(MAX_WORD_LOOKBEHIND, 0)?.toString()
        if (shiftState == ShiftState.ON) setShift(ShiftState.OFF)
        updateShiftFromEditor()
        scheduleSuggestions()
    }

    private fun textBeforeCursor(): String? = currentInputConnection?.getTextBeforeCursor(MAX_WORD_LOOKBEHIND, 0)?.toString()

    // --- Emoji assorti au mot ---

    private fun suggestedEmoji(word: String): String? =
        if (settings.suggestEmoji && word.length >= 3) repository.emojiFor(word) else null

    /** Comme le clavier lui-même, mais sépare l'emoji du mot qu'il suit : « pizza 🍕 ». */
    private val suggestedEmojiHost: EmojiHost by lazy {
        object : EmojiHost by this {
            override fun commitEmoji(emoji: String, count: Int) {
                if (count == 1) {
                    afterSuggestion = null
                    val ic = currentInputConnection
                    val before = ic?.getTextBeforeCursor(1, 0)
                    if (!before.isNullOrEmpty() && !before[0].isWhitespace()) ic.commitText(" ", 1)
                }
                this@EmojetInputMethodService.commitEmoji(emoji, count)
            }
        }
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility") // TalkBack passe par setOnClickListener
    private fun suggestedEmojiCell(): TextView = EmojiViews.emojiCell(this, theme, 23f).apply {
        setOnTouchListener(EmojiCells.touchListener(suggestedEmojiHost))
        setOnClickListener(EmojiCells.clickOnce(suggestedEmojiHost))
    }

    // --- Frappe glissée ---

    override fun onGlide(path: List<GlideDecoder.Point>, centers: Map<Char, GlideDecoder.Point>) {
        val ic = currentInputConnection ?: return
        val dictionary = dictionaryLanguage()?.let(WordDictionaries::get) ?: return
        val before = textBeforeCursor().orEmpty()
        val previous = WordContext.parse(before, complete = before.length < MAX_WORD_LOOKBEHIND)
        val words = GlideDecoder(dictionary, centers)
            .decode(path, previous?.let { it.word.ifEmpty { it.previous.orEmpty() } }, personalWords.all)
            .map {
                when (shiftState) {
                    ShiftState.OFF -> it
                    ShiftState.ON -> WordSuggester.capitalize(it)
                    ShiftState.LOCKED -> it.uppercase(locale)
                }
            }
        if (words.isEmpty()) return
        val glued = before.lastOrNull()?.let { it.isLetterOrDigit() || it.isLowSurrogate() || it in ",;:!?." } == true
        val committed = activeTextStyle.apply(words.first()) + " "
        ic.commitText((if (glued) " " else "") + committed, 1)
        lastCorrection = null
        onSuggestionCommitted(ic)
        lastGlide = Glide(committed, words.drop(1), textBeforeCursor().orEmpty())
    }

    // --- Curseur et effacement par glissement ---

    override fun onCursorMove(direction: Int) {
        if (searching) return
        val ic = currentInputConnection ?: return
        val near = (if (direction < 0) ic.getTextBeforeCursor(MAX_GRAPHEME_LOOKBEHIND, 0) else ic.getTextAfterCursor(MAX_GRAPHEME_LOOKBEHIND, 0))
        if (near.isNullOrEmpty()) return   // bord du champ : ne pas en sortir
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        if (extracted == null || extracted.selectionStart < 0) {
            sendDownUpKeyEvents(if (direction < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT)
        } else {
            val step = if (direction < 0) -TextEditing.lastGraphemeLength(near) else TextEditing.firstGraphemeLength(near)
            val from = extracted.startOffset + if (direction < 0) extracted.selectionStart else extracted.selectionEnd
            ic.setSelection((from + step).coerceAtLeast(0), (from + step).coerceAtLeast(0))
        }
        scheduleSuggestions()
    }

    override fun onDeleteWord() {
        if (searching) { updateSearchQuery { setLength(length - TextEditing.lastWordLength(this)) }; return }
        val ic = currentInputConnection ?: return
        lastCorrection = null
        val before = ic.getTextBeforeCursor(MAX_BURST_LOOKBEHIND, 0)
        if (before.isNullOrEmpty()) { deletedWords.addLast(""); return }
        val length = TextEditing.lastWordLength(before)
        deletedWords.addLast(before.substring(before.length - length))
        ic.deleteSurroundingText(length, 0)
        rootView?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        scheduleSuggestions()
    }

    override fun onRestoreWord() {
        val word = deletedWords.removeLastOrNull() ?: return
        if (word.isNotEmpty()) currentInputConnection?.commitText(word, 1)
        scheduleSuggestions()
    }

    // --- Outils ---

    override fun openTools() {
        clips.capture()
        toolsPanel?.show(clips.pinned, clips.recent)
    }

    private val toolActions = object : ToolsPanelView.Actions {
        override fun onTool(tool: ToolsPanelView.Tool) {
            keyFeedback()
            val ic = currentInputConnection
            when (tool) {
                ToolsPanelView.Tool.LEFT -> onCursorMove(-1)
                ToolsPanelView.Tool.RIGHT -> onCursorMove(1)
                ToolsPanelView.Tool.SELECT_ALL -> ic?.performContextMenuAction(android.R.id.selectAll)
                ToolsPanelView.Tool.CUT -> ic?.performContextMenuAction(android.R.id.cut)
                ToolsPanelView.Tool.COPY -> ic?.performContextMenuAction(android.R.id.copy)
                ToolsPanelView.Tool.PASTE -> { ic?.performContextMenuAction(android.R.id.paste); toolsPanel?.dismiss() }
                ToolsPanelView.Tool.ONE_HAND -> setOneHand(
                    if (settings.oneHand == KeyboardSettings.OneHand.OFF) KeyboardSettings.OneHand.RIGHT else KeyboardSettings.OneHand.OFF,
                )
            }
            // Le texte copié ou coupé rejoint la liste dès que l'application l'a placé dans le presse-papiers.
            if (tool == ToolsPanelView.Tool.CUT || tool == ToolsPanelView.Tool.COPY) {
                mainHandler.postDelayed({ if (toolsPanel?.isVisible == true) openTools() }, 200)
            }
        }

        override fun onPasteClip(text: String) {
            keyFeedback()
            currentInputConnection?.commitText(text, 1)
            toolsPanel?.dismiss()
            scheduleSuggestions()
        }

        override fun onPinClip(text: String, pinned: Boolean) {
            keyFeedback()
            clips.setPinned(text, pinned)
            toolsPanel?.show(clips.pinned, clips.recent)
        }

        override fun onClose() { keyFeedback(); toolsPanel?.dismiss() }
    }

    // --- Fresque ---

    override fun openMagic() { magicMenu?.show() }

    internal fun openFresco() { frescoPanel?.show() }

    private val frescoActions = object : FrescoPanelView.Actions {
        override fun brushes() = repository.quickBarEmojis().filter { CustomEmojiStore.idOf(it) == null }.take(12)
        override fun isSupported(emoji: String) = repository.isSupported(emoji)

        /** Toute la ligne si elle est courte (« je t'aime »), sinon son dernier mot. */
        override fun wordBeforeCursor(): String? {
            val line = textBeforeCursor()?.substringAfterLast('\n')?.trimStart() ?: return null
            return listOf(line, line.trimEnd().substringAfterLast(' ') + line.takeLastWhile { it == ' ' }).firstOrNull(FrescoLetters::fits)
        }

        override fun insertFresco(text: String, replaced: String?): Boolean {
            val ic = currentInputConnection ?: return false
            val multiLine = InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_IME_MULTI_LINE
            if ((currentInputEditorInfo?.inputType ?: 0) and multiLine == 0) return false   // les rangées seraient mises bout à bout
            ic.beginBatchEdit()
            if (replaced != null && textBeforeCursor()?.endsWith(replaced) == true) ic.deleteSurroundingText(replaced.length, 0)
            val before = textBeforeCursor().orEmpty()
            // La première rangée doit commencer en début de ligne pour rester alignée avec les autres.
            ic.commitText((if (before.isEmpty() || before.endsWith('\n')) "" else "\n") + text, 1)
            ic.endBatchEdit()
            lastCorrection = null
            lastGlide = null
            afterSuggestion = null
            scheduleSuggestions()
            return true
        }

        override fun onFrescoFeedback() = keyFeedback()
        override fun onCloseFresco() { frescoPanel?.dismiss() }
    }

    // --- Message secret ---

    internal fun openSecret() { secretPanel?.show() }

    private val secretActions = object : SecretPanelView.Actions {
        override var secretKey: List<String> = emptyList()

        /** Tout le texte du champ, autour du curseur : avant, sélection, après. */
        private fun fieldText(): Triple<String, String, String>? {
            if (!acceptsStyledText(currentInputEditorInfo)) return null
            val ic = currentInputConnection ?: return null
            return Triple(
                ic.getTextBeforeCursor(MAX_SECRET_LOOKUP, 0)?.toString().orEmpty(),
                ic.getSelectedText(0)?.toString().orEmpty(),
                ic.getTextAfterCursor(MAX_SECRET_LOOKUP, 0)?.toString().orEmpty(),
            )
        }

        override fun textToHide(): String? =
            fieldText()?.let { (before, selected, after) -> before + selected + after }?.takeIf { it.isNotBlank() && !SecretCodec.isSecret(it) }

        override fun receivedSecret(): String? =
            fieldText()?.let { (before, selected, after) -> before + selected + after }?.takeIf(SecretCodec::isSecret)
                ?: clips.current()?.takeIf(SecretCodec::isSecret)

        override fun replaceText(original: String, coded: String): Boolean {
            val ic = currentInputConnection ?: return false
            val (before, selected, after) = fieldText() ?: return false
            if (before + selected + after != original) return false   // le champ a changé entre-temps
            ic.beginBatchEdit()
            ic.commitText("", 1)   // retire la sélection
            ic.deleteSurroundingText(before.length, after.length)
            ic.commitText(coded, 1)
            ic.endBatchEdit()
            lastCorrection = null
            lastGlide = null
            afterSuggestion = null
            scheduleSuggestions()
            return true
        }

        override fun onSecretFeedback() = keyFeedback()
        override fun onCloseSecret() { secretPanel?.dismiss() }
    }

    private fun setOneHand(value: KeyboardSettings.OneHand) {
        settings.oneHand = value
        setInputView(buildInputView())
    }

    private fun oneHandButtons(theme: KeyboardTheme): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        fun button(symbol: String, label: Int, action: () -> Unit) = addView(TextView(context).apply {
            text = symbol
            gravity = Gravity.CENTER
            setTextColor(theme.onBackground)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            background = EmojiViews.pressableBackground(context, theme)
            contentDescription = getString(label)
            setOnClickListener { keyFeedback(); action() }
        }, LinearLayout.LayoutParams(dp(56), dp(56)))
        button("⤢", R.string.one_hand_exit) { setOneHand(KeyboardSettings.OneHand.OFF) }
        button("⇄", R.string.one_hand_switch) {
            setOneHand(if (settings.oneHand == KeyboardSettings.OneHand.RIGHT) KeyboardSettings.OneHand.LEFT else KeyboardSettings.OneHand.RIGHT)
        }
    }

    // --- Dictée : confiée au service vocal du téléphone, Emojet n'accède pas au micro ---

    private fun voiceInput(): Pair<String, InputMethodSubtype>? = runCatching {
        inputMethodManager.enabledInputMethodList.filter { it.packageName != packageName }.firstNotNullOfOrNull { ime ->
            inputMethodManager.getEnabledInputMethodSubtypeList(ime, true).firstOrNull { it.mode == "voice" }?.let { ime.id to it }
        }
    }.getOrNull()

    override val voiceInputAvailable: Boolean get() = voiceInput() != null

    override fun startVoiceInput() {
        val (id, subtype) = voiceInput() ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) switchInputMethod(id, subtype)
        else @Suppress("DEPRECATION") window?.window?.attributes?.token?.let { inputMethodManager.setInputMethodAndSubtype(it, id, subtype) }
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
        toolsPanel?.dismiss()
        frescoPanel?.dismiss()
        secretPanel?.dismiss()
        magicMenu?.dismiss()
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
        val glideLanguage = if (settings.glideTyping && mode == Mode.LETTERS && !searching) dictionaryLanguage() else null
        keyboard.glideEnabled = glideLanguage != null
        if (glideLanguage != null && !withSuggestions && WordDictionaries.get(glideLanguage) == null) {
            WordDictionaries.prepare(this, glideLanguage) {}
        }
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
                    Mode.NUMBERS ->
                        if (currentInputEditorInfo?.inputType?.and(InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_PHONE) KeyboardLayouts.PHONE
                        else KeyboardLayouts.NUMBERS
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
        toolsPanel?.dismiss()
        frescoPanel?.dismiss()
        secretPanel?.dismiss()
        magicMenu?.dismiss()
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
        deletedWords.clear()   // nouveau geste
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
        val glide = lastGlide
        lastGlide = null
        if (glide != null && textBeforeCursor() == glide.textAfter) {   // mot glissé mal compris : il part en entier
            ic.deleteSurroundingText(glide.committed.length, 0)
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
        private const val MAX_SECRET_LOOKUP = 4_000
        private const val MAX_BURST_LOOKBEHIND = 20_000
        private const val ONE_HAND_FREE = 0.2f
        private val WORD_ENDS = setOf(".", ",", "!", "?", ";", ":", "…", ")")
        private const val DOUBLE_SPACE_WINDOW_MS = 450L
        private const val DOUBLE_TAP_SHIFT_MS = 350L
        private const val MIN_HAPTIC_INTERVAL_MS = 40L

        /** Variante « adresse e-mail » ou « adresse web » du champ, ou null. */
        internal fun addressKind(info: EditorInfo?): Int? {
            val type = info?.inputType ?: return null
            if (type and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return null
            return (type and InputType.TYPE_MASK_VARIATION).takeIf {
                it == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS || it == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS || it == InputType.TYPE_TEXT_VARIATION_URI
            }
        }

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
