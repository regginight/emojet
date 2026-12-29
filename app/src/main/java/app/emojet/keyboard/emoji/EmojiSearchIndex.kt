package app.emojet.keyboard.emoji

import java.text.Normalizer
import java.util.Locale

/**
 * Index de recherche d'emojis par mot-clé (français + anglais, ou une autre langue + anglais), construit à partir de
 * `assets/emoji_keywords.tsv` (généré depuis Unicode CLDR par scripts/generate_emoji_keywords.py).
 *
 * Règles de recherche :
 * - insensible à la casse et aux accents (« coeur » = « cœur » = « CŒUR ») ;
 * - chaque mot de la requête doit être le DÉBUT d'un mot du nom ou des mots-clés
 *   (« ri lar » trouve 😂 « visage riant aux larmes ») ;
 * - les résultats sont classés : correspondance exacte > nom > mot-clé ; à égalité,
 *   d'abord les emojis « préférés » (récents de l'utilisateur puis favoris populaires :
 *   « mdr » propose 😂 avant 😹), puis l'emoji au nom le plus court (le plus « central » :
 *   🐈 « chat » avant 😺 « chat qui sourit »), puis l'ordre du panneau emoji.
 *
 * Logique pure, sans dépendance Android : testée en JVM.
 */
class EmojiSearchIndex private constructor(
    private val entries: List<Entry>,
    /** Emoji choisi pour un mot courant de la langue (vide = ne rien proposer). */
    private val frequentWords: Map<String, String>,
) {

    private class Entry(
        val emoji: String,
        val order: Int,
        /** Noms complets normalisés (« visage riant aux larmes », « face with tears of joy »). */
        val names: List<String>,
        /** Mots-clés complets normalisés (« pleurer de rire », « mdr »…). */
        val keywords: List<String>,
        val nameWords: Set<String>,
        val keywordWords: Set<String>,
        /** Nom et mots-clés dans la langue du clavier seulement : « Gift » (poison) n'est pas un cadeau en allemand. */
        val localNames: List<String> = names,
        val localKeywords: List<String> = keywords,
    ) {
        /** Longueur du nom le plus court : plus il est court, plus l'emoji est générique. */
        val shortestName: Int = names.minOfOrNull { it.length } ?: Int.MAX_VALUE
    }

    val size: Int get() = entries.size

    fun contains(emoji: String): Boolean = entries.any { it.emoji == emoji }

    /**
     * Emojis correspondant à [query], du plus pertinent au moins pertinent.
     * Renvoie une liste vide pour une requête vide ou sans lettre/chiffre.
     *
     * @param preferred emojis à placer en tête à pertinence égale, du plus au moins préféré
     *   (typiquement : récents de l'utilisateur + favoris par défaut).
     */
    fun search(query: String, limit: Int = DEFAULT_LIMIT, preferred: List<String> = emptyList()): List<String> {
        val normalized = normalize(query)
        val tokens = normalized.split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()

        val scored = ArrayList<Pair<Entry, Int>>()
        for (entry in entries) {
            var score = 0
            var allTokensMatch = true
            for (token in tokens) {
                val s = tokenScore(entry, token)
                if (s == 0) { allTokensMatch = false; break }
                score += s
            }
            if (!allTokensMatch) continue
            if (entry.names.any { it == normalized }) score += 150
            // « pouce » : 👍 « pouce vers le haut » vaut 👎 dont « pouce » est un mot-clé exact
            else if (entry.keywords.any { it == normalized } ||
                entry.names.any { it.startsWith("$normalized ") }) score += 100
            else if (entry.names.any { it.startsWith(normalized) }) score += 40
            else if (entry.keywords.any { it.startsWith(normalized) }) score += 20
            scored += entry to score
        }
        val rank = HashMap<String, Int>(preferred.size * 2)
        preferred.forEachIndexed { i, e -> rank.putIfAbsent(e, i) }
        return scored
            .sortedWith(
                compareByDescending<Pair<Entry, Int>> { it.second }
                    .thenBy { rank[it.first.emoji] ?: Int.MAX_VALUE }
                    .thenBy { it.first.shortestName }
                    .thenBy { it.first.order },
            )
            .take(limit)
            .map { it.first.emoji }
    }

    /** Emoji qui illustre exactement [word] (« pizza » → 🍕), ou null. Un nom l'emporte sur un mot-clé. */
    fun illustrating(word: String, preferred: List<String> = emptyList()): String? {
        val normalized = normalize(word)
        if (normalized.length < 3 || normalized in SENSITIVE) return null
        frequentWords[normalized]?.let { return it.takeIf(String::isNotEmpty) }
        entries.firstOrNull { normalized in it.localNames }?.let { return it.emoji }
        val matches = entries.filter { normalized in it.localKeywords }
        return (preferred.firstNotNullOfOrNull { p -> matches.firstOrNull { it.emoji == p } } ?: matches.firstOrNull())?.emoji
    }

    private fun tokenScore(e: Entry, token: String): Int = when {
        token in e.nameWords -> 10
        token in e.keywordWords -> 8
        e.nameWords.any { it.startsWith(token) } -> 4
        e.keywordWords.any { it.startsWith(token) } -> 2
        else -> 0
    }

    companion object {
        const val DEFAULT_LIMIT = 60

        /** Mots très courants dont l'emoji attendu n'est pas le premier résultat (vide = ne rien proposer). */
        private val FREQUENT_WORDS: Map<String, String> = HashMap<String, String>().apply {
            fun add(emoji: String, words: String) { words.split(' ').forEach { this[it] = emoji } }
            add("😂", "mdr lol ptdr haha hahaha rire drole funny lmao")
            add("❤️", "amour coeur love aime adore heart liebe amor amore")
            add("🙏", "merci thanks please pitie danke gracias grazie")
            add("😘", "bisous bisou bises kiss kisses besos baci")
            add("👋", "salut coucou bonjour hello bye hallo hola ciao")
            add("🎂", "anniversaire birthday geburtstag cumpleanos compleanno")
            add("🎉", "bravo fete felicitations congrats party")
            add("😢", "triste sad pleure")
            add("😴", "dodo dormir sleep fatigue tired nuit")
            add("👍", "okay super top parfait perfect")
            add("🔥", "feu fire")
            add("☀️", "soleil sun sonne sole")
            add("🎄", "noel christmas weihnachten navidad natale")
            add("👶", "bebe baby")
            add("🏠", "maison home house")
            add("🙈", "oups oops")
            add("⏰", "retard late")
            add("🤯", "dingue")
            add("🎁", "cadeau gift")
            add("🌙", "lune moon")
            // Homonymes, verbes et mots trop généraux : l'emoji trouvé serait surprenant.
            add("", "tout tous une des les aux pas que qui son mon ton part face main bien avec dans pour sur non oui est " +
                "mais plus moi quoi ici rien comment ete bon temps voir peu vie monde parler pere deja mal fille mere mort jour petit " +
                "soir desole savoir moins travail enfants peur fils parle grand tete air ami vite contre sens petite amis partie question " +
                "hommes aide perdu place point sang yeux chercher parle premier terre attention compris enfant fin jeune type bureau gros " +
                "demander femmes filles fort guerre personnes garcon mains pardon vue chef heureux affaires arriver bientot docteur dur " +
                "jeu marche mauvais securite attendre fou regarder tomber garde penser retour capitaine tour entendre bois payer piece " +
                "service prix simple sure marie langue bras change courant doute impossible apprendre homme femme personne people visage " +
                "bouton corps objet gens nom mot voix arriere bas haut droite gauche deux trois quatre cinq sept huit neuf dix zero " +
                "the and you for not are was has had his her him one two how who why what this that all can will day time man men person " +
                "know but like here think well got see where look way little help sorry mean sure first life work again last away call " +
                "long maybe stop talk won done keep let name old believe father place three big bad girl next nice world ask fine mother " +
                "saw care course hear looking room getting job listen together friend mind woman boy dead door everyone dad friends hard " +
                "idea once pretty ready real bit head knows move play end gone lost open soon hold huh miss run children guess mom speak " +
                "true business change later under watch young afraid case death die doctor easy excuse eyes five gotta second sit thinking " +
                "wish chance crazy four hands married taking waiting city close deal game hit hours hurt kid point set truth whatever " +
                "behind check child country daughter died french high mine office playing shut side walk answer cut fight free girls stand " +
                "war women blood front light lives shot black couple full small wonder order send six boys drive hurry lady meeting pick " +
                "sent sick boss earth glad honey red running scared write fast human serious sort sound ten white class control catch " +
                "future lie age born clean difficult fall hang back down left right hand body button word new nouveau off out over with")
        }
        /**
         * Origines, religions, handicaps, maladies : dans toutes les langues, aucun emoji proposé d'office
         * (CLDR associe « japonais » à 👹). La recherche, elle, les trouve toujours.
         */
        private val SENSITIVE = ("japon japonais japonaise chine chinois chinoise inde indien indienne mexicain juif juive juifs musulman gros grosse sourd aveugle voile " +
            "japan japanese china chinese india indian mexican jew jews jewish muslim deaf blind fat ugly turban cancer " +
            "japaner japanisch chinesisch jude juden moslem krebs taub " +
            "japones japonesa mexicano judio judios sordo ciego " +
            "giappone giapponese cina cinese indiano messicano ebreo ebrei musulmano africa cancro sordo cieco disabile brutto " +
            "japao chines chinesa judeu judeus muculmano surdo cego deficiente " +
            "japans japanse chinees jood joden doof ").trim().split(' ').toSet()

        /** Préfixe des commentaires (« # » + espace : « #️⃣ » reste une ligne de données). */
        private const val COMMENT = "# "
        private val MARKS = Regex("\\p{Mn}+")
        private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")

        /** Minuscules, sans accents, ligatures dépliées, ponctuation remplacée par des espaces. */
        fun normalize(text: String): String {
            val lower = text.lowercase(Locale.ROOT)
                .replace("œ", "oe").replace("æ", "ae").replace("ß", "ss")
            val noAccents = MARKS.replace(Normalizer.normalize(lower, Normalizer.Form.NFD), "")
            return NON_WORD.replace(noAccents, " ").trim()
        }

        /**
         * Construit l'index depuis les lignes du fichier TSV
         * (`emoji \t nom_fr \t mots_fr \t nom_en \t mots_en`, lignes « # … » de commentaire ignorées).
         * Seuls les emojis listés dans [allowed] sont indexés, dans cet ordre (s'il est fourni).
         * [local] : lignes d'`emoji_keywords_<langue>.tsv`, qui remplacent alors le français.
         */
        fun parse(lines: Sequence<String>, allowed: List<String>? = null, local: Sequence<String>? = null): EmojiSearchIndex {
            val localLines = HashMap<String, List<String>>()
            val localWords = HashMap<String, String>()
            local?.filter { it.isNotBlank() && it != "#" && !it.startsWith(COMMENT) }?.forEach { line ->
                val cols = line.split('\t')
                if (cols[0] == "=") cols[2].split(' ').forEach { localWords[it] = cols[1] } else localLines[cols[0]] = cols
            }
            val byEmoji = HashMap<String, List<String>>()
            lines.filter { it.isNotBlank() && it != "#" && !it.startsWith(COMMENT) }.forEach { line ->
                val cols = line.split('\t')
                if (cols.isNotEmpty() && cols[0].isNotEmpty()) byEmoji[cols[0]] = cols
            }
            val order = allowed ?: byEmoji.keys.toList()
            val entries = order.mapIndexedNotNull { i, emoji ->
                val cols = byEmoji[emoji] ?: return@mapIndexedNotNull null
                fun names(vararg texts: String?) = texts.filterNotNull().map(::normalize).filter { it.isNotEmpty() }
                fun keywords(vararg texts: String?) = texts.filterNotNull()
                    .flatMap { it.split('|') }.map(::normalize).filter { it.isNotEmpty() }.distinct()
                val own = if (local == null) null else localLines[emoji].orEmpty()
                val names = names(if (own == null) cols.getOrNull(1) else own.getOrNull(1), cols.getOrNull(3))
                val keywords = keywords(if (own == null) cols.getOrNull(2) else own.getOrNull(2), cols.getOrNull(4))
                Entry(
                    emoji = emoji,
                    order = i,
                    names = names,
                    keywords = keywords,
                    nameWords = names.flatMap { it.split(' ') }.filter { it.isNotEmpty() }.toSet(),
                    keywordWords = keywords.flatMap { it.split(' ') }.filter { it.isNotEmpty() }.toSet(),
                    localNames = if (own == null) names else names(own.getOrNull(1)),
                    localKeywords = if (own == null) keywords else keywords(own.getOrNull(2)),
                )
            }
            return EmojiSearchIndex(entries, if (local == null) FREQUENT_WORDS else localWords)
        }
    }
}
