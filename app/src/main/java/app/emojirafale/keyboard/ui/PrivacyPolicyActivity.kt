package app.emojirafale.keyboard.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import app.emojirafale.keyboard.R

/** Affiche la politique de confidentialité intégrée (copie de docs/privacy-policy.html). */
class PrivacyPolicyActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_privacy)
        EdgeToEdgeHelper.setup(this, R.id.toolbar, R.id.scroll)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}
