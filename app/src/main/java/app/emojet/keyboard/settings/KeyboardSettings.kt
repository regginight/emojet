package app.emojet.keyboard.settings

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.preference.PreferenceManager
import app.emojet.keyboard.core.RepeatConfig
import java.util.Locale

/**
 * Lecture typée des réglages (écran « Paramètres », fichier res/xml/preferences.xml).
 * Les clés et valeurs par défaut DOIVENT rester synchronisées avec preferences.xml.
 */
class KeyboardSettings(private val context: Context) {

    val prefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)

    enum class LayoutChoice { AUTO, AZERTY, QWERTY, QWERTZ }
    enum class ThemeChoice { SYSTEM, LIGHT, DARK }

    // --- Rafale d'emojis -----------------------------------------------------
    val repeatEnabled: Boolean get() = prefs.getBoolean(KEY_REPEAT_ENABLED, true)
    val repeatInitialDelayMs: Int get() = prefs.getInt(KEY_REPEAT_DELAY, RepeatConfig.DEFAULT_INITIAL_DELAY_MS.toInt())
    val repeatIntervalMs: Int get() = prefs.getInt(KEY_REPEAT_INTERVAL, RepeatConfig.DEFAULT_INTERVAL_MS.toInt())
    val repeatAccelerate: Boolean get() = prefs.getBoolean(KEY_REPEAT_ACCELERATE, true)
    val repeatMax: Int get() = prefs.getInt(KEY_REPEAT_MAX, RepeatConfig.DEFAULT_MAX_REPEATS)
    val showRepeatCounter: Boolean get() = prefs.getBoolean(KEY_REPEAT_COUNTER, true)

    /** Configuration de répétition des emojis construite à partir des réglages. */
    fun emojiRepeatConfig(): RepeatConfig {
        val interval = repeatIntervalMs.coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS).toLong()
        return RepeatConfig(
            initialDelayMs = repeatInitialDelayMs.coerceIn(MIN_DELAY_MS, MAX_DELAY_MS).toLong(),
            intervalMs = interval,
            minIntervalMs = (interval / 3).coerceAtLeast(MIN_INTERVAL_FLOOR_MS),
            accelerate = repeatAccelerate,
            maxRepeats = if (repeatEnabled) repeatMax.coerceIn(MIN_REPEATS, MAX_REPEATS) else 1,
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

    fun isDark(): Boolean = when (theme) {
        ThemeChoice.DARK -> true
        ThemeChoice.LIGHT -> false
        ThemeChoice.SYSTEM -> (context.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    private fun currentLocale(): Locale = context.resources.configuration.locales[0] ?: Locale.getDefault()

    companion object {
        const val KEY_REPEAT_ENABLED = "repeat_enabled"
        const val KEY_REPEAT_DELAY = "repeat_initial_delay"
        const val KEY_REPEAT_INTERVAL = "repeat_interval"
        const val KEY_REPEAT_ACCELERATE = "repeat_accelerate"
        const val KEY_REPEAT_MAX = "repeat_max"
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
        const val KEY_CLEAR_RECENTS = "clear_recents"
        const val KEY_PRIVACY = "privacy_policy"
        const val KEY_VERSION = "version"

        const val DEFAULT_KEY_HEIGHT_DP = 54
        const val MIN_DELAY_MS = 150
        const val MAX_DELAY_MS = 1000
        const val MIN_INTERVAL_MS = 30
        const val MAX_INTERVAL_MS = 600
        const val MIN_INTERVAL_FLOOR_MS = 25L
        const val MIN_REPEATS = 5
        const val MAX_REPEATS = 500
    }
}
