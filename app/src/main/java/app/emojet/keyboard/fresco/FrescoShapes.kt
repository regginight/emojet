package app.emojet.keyboard.fresco

/** Modèles prêts à envoyer. « # » = pinceau choisi, « . » = fond, les lettres sont des couleurs fixes. */
enum class FrescoShape(val icon: String, vararg val lines: String) {
    HEART(
        "❤️",
        "...........", "..##...##..", ".####.####.", ".#########.", ".#########.", "..#######..", "...#####...", "....###....", ".....#.....",
    ),
    SMILEY(
        "🙂",
        "...yyyyy...", "..yyyyyyy..", ".yyykykyyy.", ".yyykykyyy.", ".yyyyyyyyy.", ".yykyyykyy.", ".yyykkkyyy.", "..yyyyyyy..", "...yyyyy...",
    ),
    STAR(
        "⭐",
        ".....#.....", ".....#.....", "....###....", "###########", ".#########.", "..#######..", "..#######..", ".####.####.", ".##.....##.",
    ),
    GHOST(
        "👻",
        "...#####...", "..#######..", ".#########.", ".##kk#kk##.", ".##kk#kk##.", ".#########.", ".#########.", ".#########.", ".#.##.##.#.",
    ),
    CAT(
        "🐱",
        ".#.......#.", ".##.....##.", ".#########.", ".##k###k##.", ".##k###k##.", ".####r####.", ".###k#k###.", "..#######..", "...#####...",
    ),
    FLOWER(
        "🌼",
        "....###....", "..#######..", ".###yyy###.", ".###yyy###.", "..##yyy##..", "....###....", ".....g.....", "..gg.g.gg..", "...ggggg...",
    ),
    CAKE(
        "🎂",
        "..o..o..o..", "..r..r..r..", "..r..r..r..", ".#########.", ".#n##n##n#.", ".nnnnnnnnn.", ".#########.", ".nnnnnnnnn.", "###########",
    ),
    ROCKET(
        "🚀",
        ".....r.....", "....rrr....", "....###....", "....#b#....", "....#b#....", "...r###r...", "..rr###rr..", ".....o.....", "....oyo....",
    );

    /** Le modèle peint avec [brush]. Une couleur que le téléphone n'affiche pas est remplacée par le pinceau. */
    fun paint(brush: String, supported: (String) -> Boolean = { true }): Fresco {
        val fresco = Fresco(Fresco.COLUMNS, Fresco.ROWS)
        lines.forEachIndexed { r, line ->
            line.forEachIndexed { c, code ->
                fresco[c, r] = when (code) {
                    '.' -> null
                    '#' -> brush
                    else -> COLORS.getValue(code).takeIf(supported) ?: brush
                }
            }
        }
        return fresco
    }

    companion object {
        internal val COLORS = mapOf(
            'r' to "🟥", 'o' to "🟧", 'y' to "🟨", 'g' to "🟩", 'b' to "🟦", 'n' to "🟫", 'k' to "⬛",
        )
    }
}
