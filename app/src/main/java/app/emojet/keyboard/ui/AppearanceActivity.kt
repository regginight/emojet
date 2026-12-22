package app.emojet.keyboard.ui

import android.content.SharedPreferences
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import app.emojet.keyboard.R
import app.emojet.keyboard.keyboard.KeyboardLayouts
import app.emojet.keyboard.keyboard.KeyboardView
import app.emojet.keyboard.settings.KeyboardSettings
import app.emojet.keyboard.style.GradientPreset
import app.emojet.keyboard.style.KeyboardFont
import app.emojet.keyboard.style.PatternPreset
import app.emojet.keyboard.style.Wallpaper
import app.emojet.keyboard.style.WallpaperDrawable
import app.emojet.keyboard.style.WallpaperPhoto
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Paramètres › Personnaliser l'apparence : thème, couleurs, fond d'écran, police, forme des
 * touches… avec, en haut, un aperçu du vrai clavier mis à jour à chaque changement.
 */
class AppearanceActivity : AppCompatActivity(), SharedPreferences.OnSharedPreferenceChangeListener {

    private lateinit var settings: KeyboardSettings
    private lateinit var preview: FrameLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_appearance)
        EdgeToEdgeHelper.setup(this, R.id.toolbar, R.id.content)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        settings = KeyboardSettings(this)
        preview = findViewById(R.id.preview)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction().replace(R.id.settings_container, AppearanceFragment()).commit()
        }
        refreshPreview()
    }

    override fun onStart() {
        super.onStart()
        settings.prefs.registerOnSharedPreferenceChangeListener(this)
        refreshPreview()
    }

    override fun onStop() {
        settings.prefs.unregisterOnSharedPreferenceChangeListener(this)
        super.onStop()
    }

    override fun onSharedPreferenceChanged(prefs: SharedPreferences, key: String?) = refreshPreview()

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    /** Aperçu : le même [KeyboardView] que le clavier, réduit et non cliquable. */
    fun refreshPreview() {
        val style = settings.style()
        val keyboard = KeyboardView(this).apply {
            this.style = style
            keyHeightPx = dp((settings.keyHeightDp * 0.72f).toInt())
            keyboardLayout = when (settings.resolvedLayout()) {
                KeyboardSettings.LayoutChoice.QWERTY -> KeyboardLayouts.QWERTY
                KeyboardSettings.LayoutChoice.QWERTZ -> KeyboardLayouts.QWERTZ
                else -> KeyboardLayouts.AZERTY
            }
            spaceLabel = settings.spaceLabel.ifEmpty { getString(R.string.app_name) }
            setPadding(dp(3), dp(6), dp(3), dp(6))
            isEnabled = false
        }
        preview.removeAllViews()
        preview.background = WallpaperDrawable(this, style.wallpaper, style.palette.background, style.wallpaperDim)
        preview.addView(keyboard, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        // Écran transparent : l'aperçu ne réagit pas au toucher et TalkBack l'ignore.
        preview.addView(FrameLayout(this).apply { isClickable = true; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        preview.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    class AppearanceFragment : PreferenceFragmentCompat() {

        private lateinit var settings: KeyboardSettings

        // Sélecteur de photos du système : l'application n'accède qu'à la photo choisie, sans permission.
        private val pickPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri == null) return@registerForActivityResult
            val context = requireContext().applicationContext
            lifecycleScope.launch {
                val ok = withContext(Dispatchers.IO) { WallpaperPhoto.import(context, uri) }
                if (ok) {
                    applyWallpaper(Wallpaper.Photo)
                    (activity as? AppearanceActivity)?.refreshPreview()   // nouvelle photo, même réglage
                } else {
                    Toast.makeText(context, R.string.photo_unreadable, Toast.LENGTH_LONG).show()
                }
            }
        }

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            settings = KeyboardSettings(requireContext())
            setPreferencesFromResource(R.xml.preferences_appearance, rootKey)
            onClick(KeyboardSettings.KEY_THEME, ::chooseTheme)
            onClick(KeyboardSettings.KEY_WALLPAPER, ::chooseWallpaper)
            onClick(KeyboardSettings.KEY_FONT, ::chooseFont)
            colorPreference(KeyboardSettings.KEY_ACCENT_COLOR, R.string.pref_accent_title)
            colorPreference(KeyboardSettings.KEY_KEY_COLOR, R.string.pref_key_color_title)
            colorPreference(KeyboardSettings.KEY_TEXT_COLOR, R.string.pref_text_color_title)
            onClick(KeyboardSettings.KEY_RESET_APPEARANCE) {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.pref_reset_title)
                    .setMessage(R.string.pref_reset_message)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.pref_reset_confirm) { _, _ ->
                        settings.resetAppearance()
                        requireActivity().recreate()   // les curseurs reprennent leur position d'origine
                    }
                    .show()
            }
            refreshSummaries()
        }

        private fun onClick(key: String, action: () -> Unit) {
            findPreference<Preference>(key)?.setOnPreferenceClickListener { action(); true }
        }

        private fun colorPreference(key: String, title: Int) = onClick(key) {
            ColorPickerDialog.show(requireContext(), title, settings.prefs.getInt(key, 0), allowAuto = true) { color ->
                settings.prefs.edit { if (color == 0) remove(key) else putInt(key, color) }
                refreshSummaries()
            }
        }

        private fun chooseTheme() {
            val themes = KeyboardSettings.ThemeChoice.entries
            val items = themes.map { t ->
                val p = t.palette
                val icon = if (p == null) gradient(0xFFE8EAED.toInt(), 0xFF1B1C1E.toInt()) else gradient(p.background, p.key, p.accent)
                ChoiceDialog.Item(getString(t.labelRes), icon)
            }
            ChoiceDialog.show(requireContext(), R.string.pref_theme_title, items, themes.indexOf(settings.theme)) {
                settings.prefs.edit { putString(KeyboardSettings.KEY_THEME, themes[it].name) }
                refreshSummaries()
            }
        }

        private fun chooseFont() {
            val fonts = KeyboardFont.entries
            val current = fonts.indexOf(settings.style().font)
            val items = fonts.map { ChoiceDialog.Item("${it.label} — Aa Éé 123", typeface = it.typeface(requireContext())) }
            ChoiceDialog.show(requireContext(), R.string.pref_font_title, items, current) {
                settings.prefs.edit { putString(KeyboardSettings.KEY_FONT, fonts[it].name) }
                refreshSummaries()
            }
        }

        private fun chooseWallpaper() {
            val presets: List<Wallpaper> = GradientPreset.entries.map { Wallpaper.Gradient(it) } +
                PatternPreset.entries.map { Wallpaper.EmojiPattern(it) }
            val items = listOf(
                ChoiceDialog.Item(getString(R.string.wall_none)),
                ChoiceDialog.Item(getString(R.string.wall_photo)),
                ChoiceDialog.Item(getString(R.string.wall_color)),
            ) + presets.map { ChoiceDialog.Item(labelOf(it), WallpaperDrawable(requireContext(), it, 0, 0f)) }
            val selected = when (val w = settings.wallpaper) {
                Wallpaper.None -> 0
                Wallpaper.Photo -> 1
                is Wallpaper.Solid -> 2
                else -> 3 + presets.indexOf(w)
            }
            ChoiceDialog.show(requireContext(), R.string.pref_wallpaper_title, items, selected) { which ->
                when (which) {
                    0 -> { applyWallpaper(Wallpaper.None); WallpaperPhoto.delete(requireContext()) }
                    1 -> pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    2 -> ColorPickerDialog.show(
                        requireContext(), R.string.wall_color, (settings.wallpaper as? Wallpaper.Solid)?.color ?: 0, allowAuto = false,
                    ) { applyWallpaper(Wallpaper.Solid(it)) }
                    else -> applyWallpaper(presets[which - 3])
                }
            }
        }

        private fun applyWallpaper(wallpaper: Wallpaper) {
            val opacityKey = KeyboardSettings.KEY_KEY_OPACITY
            val first = settings.wallpaper == Wallpaper.None && wallpaper != Wallpaper.None
            settings.prefs.edit { putString(KeyboardSettings.KEY_WALLPAPER, wallpaper.key) }
            // Premier fond : des touches un peu transparentes pour qu'on le voie (réglable ensuite).
            if (first && settings.prefs.getInt(opacityKey, 100) == 100) {
                findPreference<androidx.preference.SeekBarPreference>(opacityKey)?.value = 75
            }
            if (view != null) refreshSummaries()
        }

        private fun labelOf(wallpaper: Wallpaper): String = getString(
            when (wallpaper) {
                Wallpaper.None -> R.string.wall_none
                Wallpaper.Photo -> R.string.wall_photo
                is Wallpaper.Solid -> R.string.wall_color
                is Wallpaper.Gradient -> wallpaper.preset.labelRes
                is Wallpaper.EmojiPattern -> wallpaper.preset.labelRes
            },
        )

        private fun refreshSummaries() {
            findPreference<Preference>(KeyboardSettings.KEY_THEME)?.summary = getString(settings.theme.labelRes)
            findPreference<Preference>(KeyboardSettings.KEY_WALLPAPER)?.summary = labelOf(settings.wallpaper)
            findPreference<Preference>(KeyboardSettings.KEY_FONT)?.summary = settings.style().font.label
            for (key in listOf(KeyboardSettings.KEY_ACCENT_COLOR, KeyboardSettings.KEY_KEY_COLOR, KeyboardSettings.KEY_TEXT_COLOR)) {
                val color = settings.prefs.getInt(key, 0)
                findPreference<Preference>(key)?.summary =
                    if (color == 0) getString(R.string.color_auto) else "#%06X".format(color and 0xFFFFFF)
            }
        }

        private fun gradient(vararg colors: Int): Drawable =
            GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors).apply {
                cornerRadius = requireContext().dp(6).toFloat()
                setStroke(1, 0x55888888)
            }
    }
}
