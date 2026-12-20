package app.emojirafale.keyboard.core

/**
 * Machine à états qui transforme un appui (doigt posé → doigt levé) en une
 * ou plusieurs « frappes ». C'est le cœur de la fonctionnalité principale de
 * l'application : maintenir un emoji appuyé l'écrit en boucle.
 *
 * États :
 * ```
 *            press()                 initialDelay écoulé
 *   IDLE ─────────────▶ PRESSED ──────────────────────▶ REPEATING
 *    ▲                    │  release() → 1 frappe (tap)      │ tick → frappe, tick → frappe…
 *    │                    │  cancel()/moveBeyondSlop() → 0   │
 *    └────────────────────┴──────────────────────────────────┘ release()/cancel()
 * ```
 *
 * Deux modes :
 * - [fireOnPress] = `false` (emojis) : rien n'est écrit au contact, pour ne pas
 *   écrire d'emoji quand l'utilisateur veut juste faire défiler la grille.
 *   Un appui court écrit 1 emoji au relâchement ; un appui long lance la rafale.
 * - [fireOnPress] = `true` (touche effacer) : action immédiate au contact,
 *   puis répétition si le doigt reste posé.
 *
 * Cette classe ne dépend pas d'Android : elle est entièrement testée en JVM.
 */
class RepeatGestureController(
    private val scheduler: Scheduler,
    private val configProvider: () -> RepeatConfig,
    private val fireOnPress: Boolean,
    private val listener: Listener,
) {

    /** Évènements émis par le contrôleur. */
    interface Listener {
        /** Une frappe doit être produite. [count] = numéro de la frappe dans ce geste (1, 2, 3…). */
        fun onFire(count: Int)

        /** L'appui long vient d'être reconnu : la rafale démarre. */
        fun onRepeatStart() {}

        /** La limite de sécurité [RepeatConfig.maxRepeats] est atteinte : la rafale est mise en pause. */
        fun onLimitReached(count: Int) {}

        /** Le geste est terminé. [total] = nombre de frappes produites (0 si annulé avant toute frappe). */
        fun onGestureEnd(total: Int, wasRepeating: Boolean) {}
    }

    enum class State { IDLE, PRESSED, REPEATING }

    var state: State = State.IDLE
        private set

    /** Nombre de frappes produites pendant le geste en cours. */
    var count: Int = 0
        private set

    private var config: RepeatConfig = configProvider()

    private val startRepeatTask = Runnable { startRepeating() }
    private val tickTask = Runnable { tick() }

    /** Le doigt vient de se poser. */
    fun press() {
        if (state != State.IDLE) cancel()
        config = configProvider()          // relu à chaque geste : les réglages s'appliquent sans redémarrage
        count = 0
        state = State.PRESSED
        if (fireOnPress) fire()
        scheduler.schedule(config.initialDelayMs, startRepeatTask)
    }

    /** Le doigt s'est levé normalement. */
    fun release() {
        when (state) {
            State.IDLE -> return
            State.PRESSED -> if (!fireOnPress) fire()   // appui court = une seule frappe
            State.REPEATING -> Unit
        }
        finish()
    }

    /** Le geste est annulé (défilement de la grille, fenêtre fermée…). Aucune frappe supplémentaire. */
    fun cancel() {
        if (state == State.IDLE) return
        finish()
    }

    /**
     * Le doigt a glissé au-delà du seuil de déplacement. Avant le début de la rafale,
     * on considère qu'il s'agit d'un défilement et on annule. Pendant la rafale,
     * on continue (l'utilisateur peut bouger légèrement son pouce sans tout arrêter).
     */
    fun moveBeyondSlop() {
        if (state == State.PRESSED) cancel()
    }

    private fun startRepeating() {
        if (state != State.PRESSED) return
        state = State.REPEATING
        listener.onRepeatStart()
        fire()
        scheduleNextOrStop()
    }

    private fun tick() {
        if (state != State.REPEATING) return
        fire()
        scheduleNextOrStop()
    }

    private fun scheduleNextOrStop() {
        if (count >= config.maxRepeats) {
            listener.onLimitReached(count)
            return   // on reste en REPEATING jusqu'au relâchement, sans rien écrire de plus
        }
        scheduler.schedule(config.delayAfter(count), tickTask)
    }

    private fun fire() {
        count++
        listener.onFire(count)
    }

    private fun finish() {
        scheduler.cancel(startRepeatTask)
        scheduler.cancel(tickTask)
        val wasRepeating = state == State.REPEATING
        state = State.IDLE
        listener.onGestureEnd(count, wasRepeating)
    }
}
