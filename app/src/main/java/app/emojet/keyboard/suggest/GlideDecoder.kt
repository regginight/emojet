package app.emojet.keyboard.suggest

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * Frappe glissée : retrouve le mot tracé en passant d'une lettre à l'autre sans lever le doigt.
 *
 * Le tracé et le chemin idéal de chaque mot (segments reliant le centre de ses touches) sont ramenés à
 * [SAMPLES] points régulièrement espacés, puis comparés point à point. La fréquence du mot et le mot
 * précédent départagent les chemins voisins. Logique pure, testée en JVM.
 *
 * @param centers centre de chaque lettre (« a » à « z »), en largeurs de touche.
 */
class GlideDecoder(private val dictionary: WordDictionary, private val centers: Map<Char, Point>) {

    data class Point(val x: Float, val y: Float)

    private val px = FloatArray(SAMPLES)
    private val py = FloatArray(SAMPLES)
    private val wx = FloatArray(SAMPLES)
    private val wy = FloatArray(SAMPLES)
    private val cornersX = FloatArray(MAX_LETTERS)
    private val cornersY = FloatArray(MAX_LETTERS)

    /** Mots possibles pour [path] (en largeurs de touche), du plus au moins probable. */
    fun decode(path: List<Point>, previous: String?, personal: Collection<String> = emptyList(), limit: Int = 4): List<String> {
        if (path.size < 2) return emptyList()
        val length = resample(FloatArray(path.size) { path[it].x }, FloatArray(path.size) { path[it].y }, path.size, px, py)
        val starts = near(path.first())
        val ends = near(path.last())
        if (starts.isEmpty() || ends.isEmpty()) return emptyList()
        val expected = previous?.let(dictionary::wordsAfter).orEmpty()
        val scores = HashMap<String, Float>()

        fun consider(word: String, key: String, frequency: Int) {
            if (key.length < 2 || key.last() !in ends) return
            val distance = distanceTo(key, length) ?: return
            var score = frequency * FREQUENCY_WEIGHT - distance
            if (word in expected) score += EXPECTED_BONUS
            if (score > (scores[word] ?: Float.NEGATIVE_INFINITY)) scores[word] = score
        }

        for (letter in starts) {
            var i = dictionary.lowerBound(letter.toString())
            while (i < dictionary.size && dictionary.keys[i][0] == letter) {
                if (!dictionary.isSensitive(i)) consider(dictionary.words[i], dictionary.keys[i], dictionary.frequency(i))
                i++
            }
        }
        for (word in personal) WordDictionary.fold(word).let { if (it.isNotEmpty() && it[0] in starts) consider(word, it, PERSONAL_FREQUENCY) }
        return scores.entries.sortedByDescending { it.value }.take(limit).map { it.key }
    }

    /** Écart moyen (en touches) entre le tracé et le chemin idéal de [key], ou null s'il est trop grand. */
    private fun distanceTo(key: String, pathLength: Float): Float? {
        if (key.length > MAX_LETTERS) return null
        var n = 0
        var ideal = 0f
        for (c in key) {
            val p = centers[c] ?: return null
            if (n > 0) ideal += hypot(p.x - cornersX[n - 1], p.y - cornersY[n - 1])
            cornersX[n] = p.x
            cornersY[n] = p.y
            n++
        }
        val gap = abs(ideal - pathLength)
        if (gap > 1.5f + 0.35f * maxOf(ideal, pathLength)) return null
        resample(cornersX, cornersY, n, wx, wy)
        var sum = 0f
        for (i in 0 until SAMPLES) {
            sum += hypot(px[i] - wx[i], py[i] - wy[i])
            if (sum > MAX_DISTANCE * SAMPLES) return null
        }
        return sum / SAMPLES + LENGTH_WEIGHT * gap
    }

    private fun near(p: Point): Set<Char> =
        centers.entries.map { it.key to hypot(it.value.x - p.x, it.value.y - p.y) }
            .filter { it.second < 1.6f }.sortedBy { it.second }.take(4).map { it.first }.toSet()

    companion object {
        private const val SAMPLES = 40
        private const val MAX_LETTERS = 40
        private const val MAX_DISTANCE = 1.1f
        private const val LENGTH_WEIGHT = 0.04f
        private const val FREQUENCY_WEIGHT = 1f / 420f
        private const val EXPECTED_BONUS = 0.12f
        private const val PERSONAL_FREQUENCY = 170

        /** Répartit [SAMPLES] points à intervalles réguliers le long de la ligne ; renvoie sa longueur. */
        private fun resample(x: FloatArray, y: FloatArray, n: Int, outX: FloatArray, outY: FloatArray): Float {
            var total = 0f
            for (i in 1 until n) total += hypot(x[i] - x[i - 1], y[i] - y[i - 1])
            val step = total / (SAMPLES - 1)
            outX[0] = x[0]; outY[0] = y[0]
            var segment = 1
            var walked = 0f            // longueur parcourue au début du segment
            for (s in 1 until SAMPLES) {
                val target = min(s * step, total)
                while (segment < n - 1 && walked + hypot(x[segment] - x[segment - 1], y[segment] - y[segment - 1]) < target) {
                    walked += hypot(x[segment] - x[segment - 1], y[segment] - y[segment - 1])
                    segment++
                }
                if (n == 1) { outX[s] = x[0]; outY[s] = y[0]; continue }
                val d = hypot(x[segment] - x[segment - 1], y[segment] - y[segment - 1])
                val t = if (d == 0f) 0f else ((target - walked) / d).coerceIn(0f, 1f)
                outX[s] = x[segment - 1] + t * (x[segment] - x[segment - 1])
                outY[s] = y[segment - 1] + t * (y[segment] - y[segment - 1])
            }
            return total
        }
    }
}
