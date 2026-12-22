package app.emojet.keyboard.custom

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt
import kotlin.random.Random

enum class FaceShape { CIRCLE, SQUIRCLE, CAT, BEAR, BUNNY, HEART, STAR, GHOST, CLOUD, FLOWER, DROP, ALIEN, NONE }
enum class Eyes { DOTS, BIG, HAPPY, SLEEPY, WINK, HEARTS, STARS, CROSSES, TEARY, KITTY, CYCLOPS, ROBOT, MONEY, DIZZY, NONE }
enum class Brows { NONE, RAISED, ANGRY, SAD, FLAT, ONE_UP }
enum class Mouth { SMILE, LAUGH, GRIN, SMIRK, TONGUE, KISS, OPEN, FLAT, SAD, WAVY, TEETH, VAMPIRE, CAT, NONE }
enum class Extra {
    BLUSH, FRECKLES, TEARS, SWEAT, GLASSES, SUNGLASSES, MUSTACHE, BEARD, CROWN, PARTY_HAT, TOP_HAT, SANTA_HAT,
    BOW, FLOWER, HALO, HORNS, HEADPHONES,
}

/** Trait dessiné au doigt. [points] : x0, y0, x1, y1… dans le repère 0–100 de l'emoji. */
data class Stroke(val color: Int, val width: Float, val eraser: Boolean, val points: List<Float>)

/**
 * « Recette » d'un emoji créé par l'utilisateur : tout ce qu'il faut pour le redessiner à
 * n'importe quelle taille et le modifier plus tard. Immuable : annuler = revenir à la précédente.
 */
data class EmojiRecipe(
    val shape: FaceShape = FaceShape.CIRCLE,
    val color: Int = DEFAULT_COLOR,
    val eyes: Eyes = Eyes.DOTS,
    val eyeScale: Float = 1f,
    val brows: Brows = Brows.NONE,
    val mouth: Mouth = Mouth.SMILE,
    val mouthScale: Float = 1f,
    val extras: Set<Extra> = emptySet(),
    /** Une photo remplit la forme du visage (image conservée à part). */
    val hasPhoto: Boolean = false,
    val photoScale: Float = 1f,
    val photoX: Float = 0f,
    val photoY: Float = 0f,
    val strokes: List<Stroke> = emptyList(),
    val text: String = "",
    val textColor: Int = 0xFFFFFFFF.toInt(),
) {

    fun toggle(extra: Extra) = copy(extras = if (extra in extras) extras - extra else extras + extra)

    fun toJson(): String = JSONObject().apply {
        put("version", 1)
        put("shape", shape.name)
        put("color", color)
        put("eyes", eyes.name)
        put("eyeScale", eyeScale.toDouble())
        put("brows", brows.name)
        put("mouth", mouth.name)
        put("mouthScale", mouthScale.toDouble())
        put("extras", JSONArray(extras.map { it.name }))
        put("hasPhoto", hasPhoto)
        put("photoScale", photoScale.toDouble())
        put("photoX", photoX.toDouble())
        put("photoY", photoY.toDouble())
        put("text", text)
        put("textColor", textColor)
        put("strokes", JSONArray(strokes.map { s ->
            JSONObject().apply {
                put("color", s.color)
                put("width", s.width.toDouble())
                put("eraser", s.eraser)
                // Au dixième d'unité : invisible à l'œil, trois fois moins de texte.
                put("points", JSONArray(s.points.map { (it * 10).roundToInt() }))
            }
        }))
    }.toString()

    companion object {
        const val DEFAULT_COLOR = 0xFFFFCC33.toInt()
        const val MAX_TEXT = 14

        /** Lit une recette ; toute valeur absente ou inconnue reprend sa valeur par défaut. */
        fun fromJson(raw: String): EmojiRecipe {
            val o = JSONObject(raw)
            val d = EmojiRecipe()
            fun float(key: String, default: Float) = o.optDouble(key, default.toDouble()).toFloat()
            return EmojiRecipe(
                shape = enumOr(o.optString("shape"), d.shape),
                color = o.optInt("color", d.color),
                eyes = enumOr(o.optString("eyes"), d.eyes),
                eyeScale = float("eyeScale", 1f),
                brows = enumOr(o.optString("brows"), d.brows),
                mouth = enumOr(o.optString("mouth"), d.mouth),
                mouthScale = float("mouthScale", 1f),
                extras = o.optJSONArray("extras")?.let { a ->
                    (0 until a.length()).mapNotNull { i -> Extra.entries.firstOrNull { it.name == a.optString(i) } }.toSet()
                }.orEmpty(),
                hasPhoto = o.optBoolean("hasPhoto"),
                photoScale = float("photoScale", 1f),
                photoX = float("photoX", 0f),
                photoY = float("photoY", 0f),
                text = o.optString("text").take(MAX_TEXT),
                textColor = o.optInt("textColor", d.textColor),
                strokes = o.optJSONArray("strokes")?.let { a ->
                    (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { s ->
                        val points = s.optJSONArray("points") ?: JSONArray()
                        Stroke(
                            color = s.optInt("color"),
                            width = s.optDouble("width", 4.0).toFloat(),
                            eraser = s.optBoolean("eraser"),
                            points = (0 until points.length()).map { points.optInt(it) / 10f },
                        )
                    }
                }.orEmpty(),
            )
        }

        private inline fun <reified T : Enum<T>> enumOr(name: String, default: T): T =
            enumValues<T>().firstOrNull { it.name == name } ?: default

        /** Emoji au hasard (bouton 🎲) ; toujours avec des yeux et une bouche. */
        fun random(random: Random = Random.Default): EmojiRecipe = EmojiRecipe(
            shape = FaceShape.entries.filter { it != FaceShape.NONE }.random(random),
            color = PALETTE.dropLast(2).random(random),
            eyes = Eyes.entries.filter { it != Eyes.NONE }.random(random),
            brows = Brows.entries.random(random),
            mouth = Mouth.entries.filter { it != Mouth.NONE }.random(random),
            extras = Extra.entries.shuffled(random).take(random.nextInt(0, 3)).toSet(),
        )

        /** Couleurs proposées d'un geste (une couleur libre est toujours possible). */
        val PALETTE: List<Int> = listOf(
            0xFFFFCC33, 0xFFFF9F43, 0xFFFF6B6B, 0xFFFF8AC4, 0xFFB388FF, 0xFF7C6CF2, 0xFF54A0FF, 0xFF48DBFB,
            0xFF1DD1A1, 0xFF8BD450, 0xFFC4E538, 0xFFE0AC69, 0xFFC68642, 0xFF8D5524, 0xFFFFDBAC, 0xFFBDC3C7,
            0xFFFFFFFF, 0xFF2D3436,
        ).map { it.toInt() }
    }
}
