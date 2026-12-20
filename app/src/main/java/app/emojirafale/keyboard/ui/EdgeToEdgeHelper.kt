package app.emojirafale.keyboard.ui

import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * Android 15+ affiche les applications « bord à bord » (sous les barres système).
 * Cet utilitaire ajoute les marges nécessaires : barre d'état au-dessus de la Toolbar,
 * barre de navigation et clavier sous le contenu.
 */
object EdgeToEdgeHelper {

    fun setup(activity: AppCompatActivity, toolbarId: Int, contentId: Int) {
        val toolbar = activity.findViewById<Toolbar>(toolbarId)
        activity.setSupportActionBar(toolbar)

        ViewCompat.setOnApplyWindowInsetsListener(toolbar) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.updatePadding(top = bars.top, left = bars.left, right = bars.right)
            insets
        }
        val content = activity.findViewById<View>(contentId)
        ViewCompat.setOnApplyWindowInsetsListener(content) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime(),
            )
            v.updatePadding(left = bars.left, right = bars.right, bottom = bars.bottom)
            insets
        }
    }
}
