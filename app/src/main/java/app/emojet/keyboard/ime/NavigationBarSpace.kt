package app.emojet.keyboard.ime

import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.max

/**
 * Réserve, sous le clavier, la place de la barre de navigation (3 boutons).
 *
 * Une application en plein écran (YouTube…) déclare la barre masquée, donc de hauteur visible nulle, alors
 * qu'Android la réaffiche par-dessus le clavier. On se fie donc à la place qu'elle occupe quand elle est
 * affichée, moins l'espace déjà libre sous [view]. Le contrôle est refait avant chaque dessin : une vue
 * reconstruite (rotation, réglage modifié) ne reçoit pas toujours de nouvelles marges du système.
 */
internal class NavigationBarSpace(
    private val view: View,
    private val rootInsets: () -> WindowInsetsCompat? = { ViewCompat.getRootWindowInsets(view) },
    private val apply: (left: Int, right: Int, bottom: Int) -> Unit,
) : ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {

    private var visible = androidx.core.graphics.Insets.NONE
    private var applied: Triple<Int, Int, Int>? = null
    private var observer: ViewTreeObserver? = null

    fun install() {
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            visible = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            update()
            insets
        }
        view.addOnAttachStateChangeListener(this)
    }

    /** Vrai si les marges ont changé. */
    fun update(): Boolean {
        val wanted = Triple(visible.left, visible.right, max(visible.bottom, covered()))
        if (wanted == applied) return false
        applied = wanted
        apply(wanted.first, wanted.second, wanted.third)
        return true
    }

    /** Hauteur de [view] que la barre recouvrirait. Avant Android 11, le système réserve lui-même cette place. */
    private fun covered(): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || view.height == 0) return 0
        val bar = rootInsets()?.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.navigationBars())?.bottom ?: return 0
        val location = IntArray(2).also(view::getLocationInWindow)
        val freeBelow = view.rootView.height - (location[1] + view.height)
        return (bar - max(freeBelow, 0)).coerceAtLeast(0)
    }

    override fun onPreDraw(): Boolean = !update()   // marges changées : on redispose avant de dessiner

    override fun onViewAttachedToWindow(v: View) {
        observer = v.viewTreeObserver.also { it.addOnPreDrawListener(this) }
        ViewCompat.requestApplyInsets(v)
    }

    override fun onViewDetachedFromWindow(v: View) {
        (observer?.takeIf { it.isAlive } ?: v.viewTreeObserver).removeOnPreDrawListener(this)
        observer = null
    }
}
