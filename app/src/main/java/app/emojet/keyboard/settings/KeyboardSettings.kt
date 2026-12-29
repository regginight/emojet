package app.emojet.keyboard.settings

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import app.emojet.keyboard.R
import app.emojet.keyboard.core.RepeatConfig
import app.emojet.keyboard.core.TextStyle
import app.emojet.keyboard.keyboard.KeyboardTheme
import app.emojet.keyboard.style.ColorTools
import app.emojet.keyboard.style.KeyLook
import app.emojet.keyboard.style.KeyboardFont
import app.emojet.keyboard.style.KeyboardStyle
import app.emojet.keyboard.style.Wallpaper
import app.emojet.keyboard.style.WallpaperPhoto
import app.emojet.keyboard.suggest.WordDictionaries
import java.util.Locale

/**
 * Lecture typée des réglages (écran « Paramètres », fichier res/xml/preferences.xml).
 * Les clés et valeurs par défaut DOIVENT rester synchronisées avec preferences.xml et
 * preferences_appearance.xml.
 */
class KeyboardSettings(private val context: Context) {

    val prefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)

    enum class LayoutChoice { AUTO, AZERTY, QWERTY, QWERTZ }
    enum class ThemeChoice(val labelRes: Int, val palette: KeyboardTheme?) {
        SYSTEM(R.string.theme_system, null),   // clair ou sombre selon le téléphone
        LIGHT(R.string.theme_light, KeyboardTheme.LIGHT),
        DARK(R.string.theme_dark, KeyboardTheme.DARK),
        AMOLED(R.string.theme_amoled, KeyboardTheme.AMOLED),
        OCEAN(R.string.theme_ocean, KeyboardTheme.OCEAN),
        FOREST(R.string.theme_forest, KeyboardTheme.FOREST),
        LAVENDER(R.string.theme_lavender, KeyboardTheme.LAVENDER),
        CANDY(R.string.theme_candy, KeyboardTheme.CANDY),
        SUNSET(R.string.theme_sunset, KeyboardTheme.SUNSET),
        MINT(R.string.theme_mint, KeyboardTheme.MINT),
        LEMON(R.string.theme_lemon, KeyboardTheme.LEMON),
        COFFEE(R.string.theme_coffee, KeyboardTheme.COFFEE),
        NEON(R.string.theme_neon, KeyboardTheme.NEON),
    }

    // --- Rafale d'emojis -----------------------------------------------------
    val repeatEnabled: Boolean get() = prefs.getBoolean(KEY_REPEAT_ENABLED, true)
    val repeatInitialDelayMs: Int get() = prefs.getInt(KEY_REPEAT_DELAY, RepeatConfig.DEFAULT_INITIAL_DELAY_MS.toInt())
    val repeatIntervalMs: Int get() = prefs.getInt(KEY_REPEAT_INTERVAL, RepeatConfig.DEFAULT_INTERVAL_MS.toInt())
    val repeatAccelerate: Boolean get() = prefs.getBoolean(KEY_REPEAT_ACCELERATE, true)
    /** Nombre maximal d'emojis par appui ; « 0 » = sans limite. */
    val repeatMax: Int
        get() = when (val max = prefs.getString(KEY_REPEAT_LIMIT, null)?.toIntOrNull()) {
            null -> RepeatConfig.DEFAULT_MAX_REPEATS
            0 -> RepeatConfig.UNLIMITED
            else -> max.coerceAtLeast(1)
        }
    val showRepeatCounter: Boolean get() = prefs.getBoolean(KEY_REPEAT_COUNTER, true)

    /** Configuration de répétition des emojis construite à partir des réglages. */
    fun emojiRepeatConfig(): RepeatConfig {
        val interval = repeatIntervalMs.coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS).toLong()
        return RepeatConfig(
            initialDelayMs = repeatInitialDelayMs.coerceIn(MIN_DELAY_MS, MAX_DELAY_MS).toLong(),
            intervalMs = interval,
            minIntervalMs = (interval / 3).coerceAtLeast(MIN_INTERVAL_FLOOR_MS),
            accelerate = repeatAccelerate,
            maxRepeats = if (repeatEnabled) repeatMax else 1,
            turboIntervalMs = RepeatConfig.DEFAULT_TURBO_INTERVAL_MS,
        )
    }

    // --- Clavier ---------------------------------------------------------------
    val layout: LayoutChoice
        get() = runCatching { LayoutChoice.valueOf(prefs.getString(KEY_LAYOUT, "AUTO")!!) }
            .getOrDefault(LayoutChoice.AUTO)

    /** Disposition effective : en mode AUTO, AZERTY pour le français, QWERTZ pour l'allemand, sinon QWERTY. */
    fun resolvedLayout(locale: Locale = currentLocale()): LayoutChoice = when (val l = layout) {
        LayoutChoice.AUTO -> when (locale.language) {
            "fr" -> if (locale.country == "CH" || locale.country == "CA") LayoutChoice.QWERTY else LayoutChoice.AZERTY
            "de" -> LayoutChoice.QWERTZ
            else -> LayoutChoice.QWERTY
        }
        else -> l
    }

    val autoCapitalize: Boolean get() = prefs.getBoolean(KEY_AUTO_CAP, true)
    val doubleSpacePeriod: Boolean get() = prefs.getBoolean(KEY_DOUBLE_SPACE, true)
    val showEmojiStrip: Boolean get() = prefs.getBoolean(KEY_EMOJI_STRIP, true)
    val keyHeightDp: Int get() = prefs.getInt(KEY_KEY_HEIGHT, DEFAULT_KEY_HEIGHT_DP).coerceIn(40, 72)

    // --- Retour sensoriel ------------------------------------------------------
    val vibrateOnKeypress: Boolean get() = prefs.getBoolean(KEY_VIBRATE, true)
    val vibrateOnRepeat: Boolean get() = prefs.getBoolean(KEY_VIBRATE_REPEAT, true)
    val soundOnKeypress: Boolean get() = prefs.getBoolean(KEY_SOUND, false)

    // --- Apparence -------------------------------------------------------------
    val theme: ThemeChoice
        get() = runCatching { ThemeChoice.valueOf(prefs.getString(KEY_THEME, "SYSTEM")!!) }
            .getOrDefault(ThemeChoice.SYSTEM)

    private fun systemIsDark(): Boolean = (context.resources.configuration.uiMode and
        Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    /** Thème choisi + couleurs personnalisées éventuelles (0 = automatique). */
    private fun palette(): KeyboardTheme {
        var palette = theme.palette ?: KeyboardTheme.of(systemIsDark())
        val keyColor = prefs.getInt(KEY_KEY_COLOR, 0)
        if (keyColor != 0) palette = KeyboardTheme.build(palette.background, keyColor, palette.accent)
        val textColor = prefs.getInt(KEY_TEXT_COLOR, 0)
        if (textColor != 0) {
            palette = palette.copy(keyText = textColor, keyHint = ColorTools.blend(textColor, palette.key, 0.30f))
        }
        val accent = prefs.getInt(KEY_ACCENT_COLOR, 0)
        if (accent != 0) {
            palette = palette.copy(
                accent = accent,
                onAccent = ColorTools.readableOn(accent),
                popupSelected = ColorTools.lighten(accent, 0.25f),
            )
        }
        return palette
    }

    /** Fond d'écran effectif : une photo effacée ou non restaurée équivaut à « aucun ». */
    val wallpaper: Wallpaper
        get() = Wallpaper.parse(prefs.getString(KEY_WALLPAPER, null))
            .takeUnless { it == Wallpaper.Photo && WallpaperPhoto.stamp(context) == 0L } ?: Wallpaper.None

    /** Toute l'apparence du clavier. */
    fun style(): KeyboardStyle {
        val wallpaper = wallpaper
        val palette = palette()
        return KeyboardStyle(
            palette = palette,
            customText = prefs.getInt(KEY_TEXT_COLOR, 0) != 0,
            wallpaperColor = when (wallpaper) {
                Wallpaper.None -> palette.background
                is Wallpaper.Solid -> wallpaper.color
                is Wallpaper.Gradient -> wallpaper.preset.colors.let { it[it.size / 2] }
                is Wallpaper.EmojiPattern -> wallpaper.preset.background
                Wallpaper.Photo -> WallpaperPhoto.averageColor(context) ?: palette.background
            },
            font = KeyboardFont.fromName(prefs.getString(KEY_FONT, null)),
            bold = prefs.getBoolean(KEY_BOLD, false),
            textScale = prefs.getInt(KEY_TEXT_SIZE, 100).coerceIn(70, 140) / 100f,
            cornerDp = prefs.getInt(KEY_CORNER, KeyboardStyle.DEFAULT_CORNER_DP).coerceIn(0, 30),
            gapDp = prefs.getInt(KEY_GAP, KeyboardStyle.DEFAULT_GAP_DP).coerceIn(0, 12),
            look = KeyLook.fromName(prefs.getString(KEY_KEY_LOOK, null)),
            keyOpacity = prefs.getInt(KEY_KEY_OPACITY, 100).coerceIn(10, 100) / 100f,
            shadow = prefs.getBoolean(KEY_SHADOW, true),
            showHints = prefs.getBoolean(KEY_HINTS, true),
            emojiScale = prefs.getInt(KEY_EMOJI_SIZE, 100).coerceIn(80, 150) / 100f,
            wallpaper = wallpaper,
            wallpaperDim = prefs.getInt(KEY_WALLPAPER_DIM, DEFAULT_WALLPAPER_DIM).coerceIn(0, 90) / 100f,
            photoStamp = if (wallpaper == Wallpaper.Photo) WallpaperPhoto.stamp(context) else 0L,
        )
    }

    /** Remet l'apparence d'origine (sans toucher aux autres réglages). */
    fun resetAppearance() {
        prefs.edit { APPEARANCE_KEYS.forEach(::remove) }
        WallpaperPhoto.delete(context)
    }

    // --- Écriture --------------------------------------------------------------
    /** Style des lettres envoyées aux applications (𝗴𝗿𝗮𝘀, 𝓼𝓬𝓻𝓲𝓹𝓽…). */
    var textStyle: TextStyle
        get() = TextStyle.fromName(prefs.getString(KEY_TEXT_STYLE, null))
        set(value) = prefs.edit { putString(KEY_TEXT_STYLE, value.name) }

    val wordSuggestions: Boolean get() = prefs.getBoolean(KEY_SUGGESTIONS, true)

    val autoCorrect: Boolean get() = prefs.getBoolean(KEY_AUTO_CORRECT, true)

    val glideTyping: Boolean get() = prefs.getBoolean(KEY_GLIDE, true)
    val suggestEmoji: Boolean get() = prefs.getBoolean(KEY_SUGGEST_EMOJI, true)
    val clipboardHistory: Boolean get() = prefs.getBoolean(KEY_CLIPBOARD, true)

    /** Clavier resserré d'un côté, pour écrire avec un seul pouce. */
    enum class OneHand { OFF, RIGHT, LEFT }
    var oneHand: OneHand
        get() = OneHand.entries.firstOrNull { it.name == prefs.getString(KEY_ONE_HAND, null) } ?: OneHand.OFF
        set(value) = prefs.edit { putString(KEY_ONE_HAND, value.name) }

    /** Langue du dictionnaire (« fr », « en », « de »…), ou null s'il n'y en a pas pour la langue du clavier. */
    fun suggestionLanguage(locale: Locale): String? {
        val chosen = prefs.getString(KEY_SUGGESTION_LANGUAGE, null)
        return (if (chosen in WordDictionaries.LANGUAGES) chosen else locale.language).takeIf { it in WordDictionaries.LANGUAGES }
    }

    val numberRow: Boolean get() = prefs.getBoolean(KEY_NUMBER_ROW, false)
    /** Texte personnalisé de la barre d'espace (vide = nom de la langue). */
    val spaceLabel: String get() = prefs.getString(KEY_SPACE_LABEL, null).orEmpty().trim().take(24)
    val longPressMs: Long get() = prefs.getInt(KEY_LONG_PRESS, DEFAULT_LONG_PRESS_MS).coerceIn(150, 800).toLong()
    /** Volume des sons de touche, de 0 à 1. */
    val soundVolume: Float get() = prefs.getInt(KEY_SOUND_VOLUME, 50).coerceIn(0, 100) / 100f

    private fun currentLocale(): Locale = context.resources.configuration.locales[0] ?: Locale.getDefault()

    companion object {
        const val KEY_REPEAT_ENABLED = "repeat_enabled"
        const val KEY_REPEAT_DELAY = "repeat_initial_delay"
        const val KEY_REPEAT_INTERVAL = "repeat_interval"
        const val KEY_REPEAT_ACCELERATE = "repeat_accelerate"
        // Nouvelle clé en 2.0 : l'ancienne (« repeat_max ») gardait 100 en mémoire chez les utilisateurs.
        const val KEY_REPEAT_LIMIT = "repeat_limit"
        const val KEY_REPEAT_COUNTER = "repeat_counter"
        const val KEY_LAYOUT = "keyboard_layout"
        const val KEY_AUTO_CAP = "auto_capitalize"
        const val KEY_DOUBLE_SPACE = "double_space_period"
        const val KEY_EMOJI_STRIP = "show_emoji_strip"
        const val KEY_KEY_HEIGHT = "key_height"
        const val KEY_SKIN_TONE = "skin_tone"
        const val KEY_VIBRATE = "vibrate_on_keypress"
        const val KEY_VIBRATE_REPEAT = "vibrate_on_repeat"
        const val KEY_SOUND = "sound_on_keypress"
        const val KEY_THEME = "theme"
        const val KEY_TEXT_STYLE = "text_style"
        const val KEY_SUGGESTIONS = "word_suggestions"
        const val KEY_GLIDE = "glide_typing"
        const val KEY_SUGGEST_EMOJI = "suggest_emoji"
        const val KEY_CLIPBOARD = "clipboard_history"
        const val KEY_ONE_HAND = "one_hand"
        const val KEY_AUTO_CORRECT = "auto_correct"
        const val KEY_SUGGESTION_LANGUAGE = "suggestion_language"
        const val KEY_PERSONAL_WORDS = "personal_words"
        const val KEY_NUMBER_ROW = "number_row"
        const val KEY_SPACE_LABEL = "space_label"
        const val KEY_LONG_PRESS = "long_press_delay"
        const val KEY_SOUND_VOLUME = "sound_volume"
        const val KEY_ACCENT_COLOR = "accent_color"
        const val KEY_KEY_COLOR = "key_color"
        const val KEY_TEXT_COLOR = "text_color"
        const val KEY_WALLPAPER = "wallpaper"
        const val KEY_WALLPAPER_DIM = "wallpaper_dim"
        const val KEY_FONT = "key_font"
        const val KEY_BOLD = "key_bold"
        const val KEY_TEXT_SIZE = "key_text_size"
        const val KEY_KEY_LOOK = "key_look"
        const val KEY_CORNER = "key_corner"
        const val KEY_GAP = "key_gap"
        const val KEY_KEY_OPACITY = "key_opacity"
        const val KEY_SHADOW = "key_shadow"
        const val KEY_HINTS = "key_hints"
        const val KEY_EMOJI_SIZE = "emoji_size"
        const val KEY_RESET_APPEARANCE = "reset_appearance"
        const val KEY_OPEN_APPEARANCE = "open_appearance"
        const val KEY_OPEN_MY_EMOJIS = "open_my_emojis"
        const val KEY_TIPS = "tips"
        const val KEY_LICENSES = "licenses"
        const val KEY_CLEAR_RECENTS = "clear_recents"
        const val KEY_PRIVACY = "privacy_policy"
        const val KEY_VERSION = "version"

        val APPEARANCE_KEYS = listOf(
            KEY_THEME, KEY_ACCENT_COLOR, KEY_KEY_COLOR, KEY_TEXT_COLOR, KEY_WALLPAPER, KEY_WALLPAPER_DIM,
            KEY_FONT, KEY_BOLD, KEY_TEXT_SIZE, KEY_KEY_LOOK, KEY_CORNER, KEY_GAP, KEY_KEY_OPACITY,
            KEY_SHADOW, KEY_HINTS, KEY_EMOJI_SIZE, KEY_KEY_HEIGHT, KEY_SPACE_LABEL,
        )

        const val DEFAULT_WALLPAPER_DIM = 20
        const val DEFAULT_LONG_PRESS_MS = 300
        const val DEFAULT_KEY_HEIGHT_DP = 54
        const val MIN_DELAY_MS = 150
        const val MAX_DELAY_MS = 1000
        const val MIN_INTERVAL_MS = 30
        const val MAX_INTERVAL_MS = 600
        const val MIN_INTERVAL_FLOOR_MS = 25L
    }
}
