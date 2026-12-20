package app.emojet.keyboard.emoji

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import app.emojet.keyboard.core.HandlerScheduler
import app.emojet.keyboard.core.RepeatConfig
import app.emojet.keyboard.core.RepeatGestureController
import kotlin.math.hypot

/**
 * Adaptateur [View.OnTouchListener] → [RepeatGestureController].
 *
 * Posé sur chaque emoji (grille, barre rapide) et sur la touche « effacer » du panneau.
 * - appui court : 1 frappe au relâchement ;
 * - appui long : rafale tant que le doigt reste posé ;
 * - glissement avant la rafale : c'est un défilement, rien n'est écrit ;
 * - glissement VERS LE HAUT avant la rafale : [Callbacks.onSwipeUp] (choix de la teinte de
 *   peau de cet emoji) ; les listes d'emojis défilant horizontalement, ce geste est libre ;
 * - pendant la rafale, le parent (RecyclerView, HorizontalScrollView) n'a plus le droit
 *   d'intercepter le geste, pour que la rafale ne soit pas coupée par un léger mouvement.
 */
class RepeatTouchListener(
    configProvider: () -> RepeatConfig,
    fireOnPress: Boolean,
    private val callbacks: Callbacks,
) : View.OnTouchListener {

    interface Callbacks {
        fun onFire(view: View, count: Int)
        fun onRepeatStart(view: View) {}
        fun onLimitReached(view: View, count: Int) {}
        fun onGestureEnd(view: View, total: Int, wasRepeating: Boolean) {}

        /** Glissement vers le haut sur [view]. Renvoie vrai si le geste est pris en charge. */
        fun onSwipeUp(view: View): Boolean = false
    }

    private var currentView: View? = null
    private var downX = 0f
    private var downY = 0f
    /** Le geste en cours a ouvert le choix de teinte : on ignore la suite jusqu'au relâchement. */
    private var swipeHandled = false

    private val controller = RepeatGestureController(
        scheduler = HandlerScheduler(),
        configProvider = configProvider,
        fireOnPress = fireOnPress,
        listener = object : RepeatGestureController.Listener {
            override fun onFire(count: Int) {
                currentView?.let { callbacks.onFire(it, count) }
            }

            override fun onRepeatStart() {
                currentView?.let {
                    it.parent?.requestDisallowInterceptTouchEvent(true)
                    callbacks.onRepeatStart(it)
                }
            }

            override fun onLimitReached(count: Int) {
                currentView?.let { callbacks.onLimitReached(it, count) }
            }

            override fun onGestureEnd(total: Int, wasRepeating: Boolean) {
                val v = currentView ?: return
                v.isPressed = false
                callbacks.onGestureEnd(v, total, wasRepeating)
                currentView = null
            }
        },
    )

    @SuppressLint("ClickableViewAccessibility") // le clic accessibilité est géré par setOnClickListener côté adaptateur
    override fun onTouch(v: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                controller.cancel()
                currentView = v
                downX = event.rawX
                downY = event.rawY
                swipeHandled = false
                v.isPressed = true
                controller.press()
            }
            MotionEvent.ACTION_MOVE -> {
                if (swipeHandled) return true
                val slop = ViewConfiguration.get(v.context).scaledTouchSlop
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (hypot(dx, dy) > slop) {
                    if (controller.state == RepeatGestureController.State.PRESSED &&
                        isSwipeUp(dx, dy) && callbacks.onSwipeUp(v)
                    ) {
                        swipeHandled = true
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        controller.cancel()   // rien n'est écrit
                        v.isPressed = false
                        return true
                    }
                    controller.moveBeyondSlop()
                    if (controller.state == RepeatGestureController.State.IDLE) v.isPressed = false
                }
            }
            MotionEvent.ACTION_UP -> if (!swipeHandled) controller.release()
            MotionEvent.ACTION_CANCEL -> controller.cancel()
        }
        return true
    }

    /** À appeler quand le clavier se ferme, pour couper net une rafale en cours. */
    fun cancel() = controller.cancel()

    companion object {
        /** Mouvement (dx, dy) majoritairement vers le haut (moins de 45° de la verticale). */
        fun isSwipeUp(dx: Float, dy: Float): Boolean = dy < 0 && -dy > kotlin.math.abs(dx)
    }
}
