package app.emojirafale.keyboard.ui

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import app.emojirafale.keyboard.R
import app.emojirafale.keyboard.ime.RafaleInputMethodService

/**
 * Écran d'accueil = assistant d'installation en 3 étapes :
 * 1. activer le clavier dans les réglages Android ;
 * 2. le choisir comme clavier actif ;
 * 3. l'essayer dans un champ de test.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var step1Button: Button
    private lateinit var step1Status: TextView
    private lateinit var step2Button: Button
    private lateinit var step2Status: TextView
    private lateinit var tryCard: android.view.View

    private val imm by lazy { getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        EdgeToEdgeHelper.setup(this, R.id.toolbar, R.id.scroll)

        step1Button = findViewById(R.id.step1_button)
        step1Status = findViewById(R.id.step1_status)
        step2Button = findViewById(R.id.step2_button)
        step2Status = findViewById(R.id.step2_status)
        tryCard = findViewById(R.id.try_card)

        step1Button.setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        step2Button.setOnClickListener { imm.showInputMethodPicker() }
        findViewById<Button>(R.id.settings_button).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<Button>(R.id.privacy_button).setOnClickListener {
            startActivity(Intent(this, PrivacyPolicyActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        refreshSteps()
    }

    /** Le sélecteur de clavier est une fenêtre système : on rafraîchit quand on récupère le focus. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) refreshSteps()
    }

    private fun refreshSteps() {
        val enabled = isKeyboardEnabled()
        val selected = enabled && isKeyboardSelected()

        setStatus(step1Status, enabled)
        step1Button.isEnabled = !enabled
        setStatus(step2Status, selected)
        step2Button.isEnabled = enabled && !selected
        tryCard.isVisible = selected
    }

    private fun setStatus(view: TextView, done: Boolean) {
        view.setText(if (done) R.string.setup_status_done else R.string.setup_status_todo)
        view.setTextColor(ContextCompat.getColor(this, if (done) R.color.status_done else R.color.status_todo))
    }

    private fun isKeyboardEnabled(): Boolean =
        imm.enabledInputMethodList.any { it.packageName == packageName }

    private fun isKeyboardSelected(): Boolean {
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: return false
        val ours = ComponentName(this, RafaleInputMethodService::class.java)
        return ComponentName.unflattenFromString(current) == ours
    }
}
