package app.emojet.keyboard.core

import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Paramètres de la répétition automatique (« rafale ») déclenchée par un appui long.
 *
 * Chronologie d'un appui long sur un emoji, avec les valeurs par défaut :
 *
 * ```
 * t=0 ms      doigt posé            → rien n'est écrit (ça pourrait être un défilement)
 * t=350 ms    initialDelayMs écoulé → 1er emoji écrit, la rafale commence
 * t=500 ms    +150 ms               → 2e emoji
 * t=635 ms    +135 ms (accélération)→ 3e emoji
 * ...         l'intervalle diminue jusqu'à minIntervalMs
 * doigt levé                        → la rafale s'arrête immédiatement
 * ```
 *
 * @property initialDelayMs temps d'appui avant que la rafale ne démarre.
 * @property intervalMs intervalle entre deux emojis au début de la rafale.
 * @property minIntervalMs intervalle plancher atteint grâce à l'accélération.
 * @property accelerate si vrai, l'intervalle est multiplié par [accelerationFactor] à chaque emoji.
 * @property accelerationFactor facteur appliqué à chaque répétition (entre 0 et 1).
 * @property maxRepeats limite de sécurité : nombre maximal d'emojis par appui ([UNLIMITED] = aucune).
 * @property turboIntervalMs mode « turbo » des très longues rafales : passé [TURBO_START] emojis,
 *   l'intervalle descend encore, progressivement, jusqu'à cette valeur à [TURBO_FULL] emojis
 *   (null = pas de turbo). Sans lui, écrire 1 000 emojis prendrait près d'une minute.
 */
data class RepeatConfig(
    val initialDelayMs: Long = DEFAULT_INITIAL_DELAY_MS,
    val intervalMs: Long = DEFAULT_INTERVAL_MS,
    val minIntervalMs: Long = DEFAULT_MIN_INTERVAL_MS,
    val accelerate: Boolean = true,
    val accelerationFactor: Double = DEFAULT_ACCELERATION_FACTOR,
    val maxRepeats: Int = DEFAULT_MAX_REPEATS,
    val turboIntervalMs: Long? = null,
) {
    init {
        require(initialDelayMs >= 0) { "initialDelayMs doit être positif" }
        require(intervalMs > 0) { "intervalMs doit être > 0" }
        require(minIntervalMs > 0) { "minIntervalMs doit être > 0" }
        require(accelerationFactor > 0.0 && accelerationFactor <= 1.0) {
            "accelerationFactor doit être dans ]0, 1]"
        }
        require(maxRepeats >= 1) { "maxRepeats doit être >= 1" }
    }

    /**
     * Délai à attendre avant d'écrire l'emoji suivant, sachant que [alreadyFired]
     * emojis ont déjà été écrits pendant la rafale (>= 1).
     */
    fun delayAfter(alreadyFired: Int): Long {
        val n = max(1, alreadyFired)
        if (!accelerate) return intervalMs
        val floor = minOf(minIntervalMs, intervalMs)
        val accelerated = (intervalMs * accelerationFactor.pow(n - 1)).roundToLong()
        val base = max(floor, accelerated)
        val turbo = turboIntervalMs ?: return base
        if (n <= TURBO_START || turbo >= base) return base
        val progress = ((n - TURBO_START).toDouble() / (TURBO_FULL - TURBO_START)).coerceAtMost(1.0)
        return (base + (turbo - base) * progress).roundToLong()
    }

    companion object {
        const val DEFAULT_INITIAL_DELAY_MS = 350L
        const val DEFAULT_INTERVAL_MS = 150L
        const val DEFAULT_MIN_INTERVAL_MS = 40L
        const val DEFAULT_ACCELERATION_FACTOR = 0.9
        const val DEFAULT_MAX_REPEATS = 1_000
        const val UNLIMITED = Int.MAX_VALUE
        const val DEFAULT_TURBO_INTERVAL_MS = 16L
        const val TURBO_START = 100
        const val TURBO_FULL = 250

        /** Réglages utilisés pour la touche « effacer » : démarrage rapide, cadence soutenue. */
        val DELETE = RepeatConfig(
            initialDelayMs = 400L,
            intervalMs = 70L,
            minIntervalMs = 35L,
            accelerate = true,
            accelerationFactor = 0.95,
            maxRepeats = 10_000,
        )
    }
}
