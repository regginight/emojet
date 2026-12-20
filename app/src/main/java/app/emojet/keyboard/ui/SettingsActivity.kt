package app.emojet.keyboard.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import app.emojet.keyboard.BuildConfig
import app.emojet.keyboard.R
import app.emojet.keyboard.emoji.EmojiRepository
import app.emojet.keyboard.settings.KeyboardSettings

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
            findPreference<Preference>(KeyboardSettings.KEY_PRIVACY)?.setOnPreferenceClickListener {
                startActivity(Intent(requireContext(), PrivacyPolicyActivity::class.java))
                true
            }
            findPreference<Preference>(KeyboardSettings.KEY_VERSION)?.summary =
                "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        }
    }
}
