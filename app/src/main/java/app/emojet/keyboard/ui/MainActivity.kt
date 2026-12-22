package app.emojet.keyboard.ui

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import app.emojet.keyboard.R
import app.emojet.keyboard.ime.EmojetInputMethodService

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
    private lateinit var tryCard: View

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
        findViewById<Button>(R.id.appearance_button).setOnClickListener {
            startActivity(Intent(this, AppearanceActivity::class.java))
        }
        findViewById<Button>(R.id.create_emoji_button).setOnClickListener {
            startActivity(Intent(this, EmojiEditorActivity::class.java))
        }
        findViewById<Button>(R.id.my_emojis_button).setOnClickListener {
            startActivity(Intent(this, MyEmojisActivity::class.java))
        }
        acceptImages(findViewById(R.id.try_field), findViewById(R.id.try_image))
        findViewById<Button>(R.id.privacy_button).setOnClickListener {
            startActivity(Intent(this, PrivacyPolicyActivity::class.java))
        }
    }

    /** Le champ d'essai accepte aussi les images : on peut y tester ses propres emojis. */
    private fun acceptImages(field: View, image: ImageView) {
        ViewCompat.setOnReceiveContentListener(field, arrayOf("image/*")) { _, payload ->
            val (images, rest) = payload.partition { it.uri != null }.let { it.first to it.second }
            images?.clip?.getItemAt(0)?.uri?.let {
                image.setImageURI(it)
                image.isVisible = true
            }
            rest   // le texte suit son cours normal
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
        val ours = ComponentName(this, EmojetInputMethodService::class.java)
        return ComponentName.unflattenFromString(current) == ours
    }
}
