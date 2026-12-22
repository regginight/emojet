package app.emojet.keyboard.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import app.emojet.keyboard.BuildConfig
import app.emojet.keyboard.R
import app.emojet.keyboard.core.TextStyle
import app.emojet.keyboard.emoji.EmojiRepository
import app.emojet.keyboard.ime.TextStylePickerView
import app.emojet.keyboard.settings.KeyboardSettings
import app.emojet.keyboard.suggest.PersonalWords
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Écran « Paramètres ». Accessible depuis l'application, depuis l'icône ⚙ du clavier,
 * et depuis Réglages Android > Clavier > Emojet (déclaré dans res/xml/method.xml).
 */
class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        EdgeToEdgeHelper.setup(this, R.id.toolbar, R.id.settings_container)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.settings_container, SettingsFragment())
                .commit()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    class SettingsFragment : PreferenceFragmentCompat() {
        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.preferences, rootKey)

            open(KeyboardSettings.KEY_OPEN_APPEARANCE, AppearanceActivity::class.java)
            open(KeyboardSettings.KEY_OPEN_MY_EMOJIS, MyEmojisActivity::class.java)
            open(KeyboardSettings.KEY_PRIVACY, PrivacyPolicyActivity::class.java)
            findPreference<Preference>(KeyboardSettings.KEY_TEXT_STYLE)?.setOnPreferenceClickListener { chooseTextStyle(); true }
            findPreference<Preference>(KeyboardSettings.KEY_PERSONAL_WORDS)?.setOnPreferenceClickListener { showPersonalWords(); true }
            findPreference<Preference>(KeyboardSettings.KEY_TIPS)?.setOnPreferenceClickListener {
                MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.pref_tips_title).setMessage(R.string.tips_body)
                    .setPositiveButton(android.R.string.ok, null).show()
                true
            }
            findPreference<Preference>(KeyboardSettings.KEY_LICENSES)?.setOnPreferenceClickListener { showLicenses(); true }

            // Teinte globale = pour TOUS les emojis : on oublie les choix faits emoji par emoji.
            findPreference<Preference>(KeyboardSettings.KEY_SKIN_TONE)?.setOnPreferenceChangeListener { _, _ ->
                EmojiRepository.clearEmojiTones(requireContext())
                true
            }
            findPreference<Preference>(KeyboardSettings.KEY_CLEAR_RECENTS)?.setOnPreferenceClickListener {
                EmojiRepository.clearRecents(requireContext())
                Toast.makeText(requireContext(), R.string.pref_clear_recents_done, Toast.LENGTH_SHORT).show()
                true
            }
            findPreference<Preference>(KeyboardSettings.KEY_VERSION)?.summary =
                "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        }

        /** Le style a pu être changé depuis le clavier (bouton « Aa »). */
        override fun onResume() {
            super.onResume()
            refreshTextStyle()
        }

        private fun open(key: String, activity: Class<*>) {
            findPreference<Preference>(key)?.setOnPreferenceClickListener {
                startActivity(Intent(requireContext(), activity))
                true
            }
        }

        private fun refreshTextStyle() {
            val style = KeyboardSettings(requireContext()).textStyle
            findPreference<Preference>(KeyboardSettings.KEY_TEXT_STYLE)?.summary =
                style.apply(getString(TextStylePickerView.labelOf(style)))
        }

        private fun chooseTextStyle() {
            val settings = KeyboardSettings(requireContext())
            val styles = TextStyle.entries
            val items = styles.map { ChoiceDialog.Item(it.apply(getString(TextStylePickerView.labelOf(it)))) }
            ChoiceDialog.show(requireContext(), R.string.text_style_title, items, styles.indexOf(settings.textStyle)) {
                settings.textStyle = styles[it]
                refreshTextStyle()
            }
        }

        /** Liste des mots ajoutés ; les mots décochés sont retirés à la validation. */
        private fun showPersonalWords() {
            val store = PersonalWords(requireContext())
            val words = store.all
            val dialog = MaterialAlertDialogBuilder(requireContext())
            if (words.isEmpty()) {
                dialog.setTitle(R.string.pref_personal_words_title).setMessage(R.string.personal_words_empty)
                    .setPositiveButton(android.R.string.ok, null).show()
                return
            }
            val kept = BooleanArray(words.size) { true }
            dialog.setTitle(R.string.personal_words_hint)
                .setMultiChoiceItems(words.toTypedArray(), kept) { _, i, checked -> kept[i] = checked }
                .setPositiveButton(android.R.string.ok) { _, _ -> store.all = words.filterIndexed { i, _ -> kept[i] } }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }

        private fun showLicenses() {
            val text = listOf("licenses/words.txt", "licenses/fonts.txt").joinToString("\n\n") { file ->
                requireContext().assets.open(file).bufferedReader().use { it.readText() }
            }
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.pref_licenses_title)
                .setMessage(text)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
    }
}
