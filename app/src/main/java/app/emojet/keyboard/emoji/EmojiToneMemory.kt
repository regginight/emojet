package app.emojet.keyboard.emoji

/**
 * Sérialisation des teintes choisies emoji par emoji : une ligne « emoji⇥TEINTE » par emoji.
 * Logique pure, testée en JVM. Les lignes invalides ou les emojis non teintables sont ignorés.
 */
internal object EmojiToneMemory {

    fun parse(raw: String?): Map<String, SkinTone> {
        if (raw.isNullOrEmpty()) return emptyMap()
        val out = LinkedHashMap<String, SkinTone>()
        raw.lineSequence().forEach { line ->
            val parts = line.split('\t')
            if (parts.size != 2) return@forEach
            val emoji = SkinTone.baseOf(parts[0])
            val tone = SkinTone.entries.firstOrNull { it.name == parts[1] } ?: return@forEach
            if (SkinTone.supports(emoji)) out[emoji] = tone
        }
        return out
    }

    fun serialize(tones: Map<String, SkinTone>): String =
        tones.entries.joinToString("\n") { (emoji, tone) -> "${SkinTone.baseOf(emoji)}\t${tone.name}" }
}
