#!/usr/bin/env python3
"""
Génère app/src/main/assets/emoji_keywords.tsv : noms et mots-clés (FR + EN) de chaque
emoji d'Emojet, à partir des annotations officielles Unicode CLDR.

Prérequis (une seule fois) :
    mkdir -p /tmp/cldr && cd /tmp/cldr
    npm pack cldr-annotations-full cldr-annotations-derived-full
    mkdir base derived
    tar -xzf cldr-annotations-full-*.tgz -C base --strip-components=1
    tar -xzf cldr-annotations-derived-full-*.tgz -C derived --strip-components=1

Usage (depuis la racine du projet) :
    python3 scripts/generate_emoji_keywords.py /tmp/cldr

Format de sortie (une ligne par emoji, séparateur TAB) :
    emoji  nom_fr  mots-clés_fr (séparés par |)  nom_en  mots-clés_en
Les lignes commençant par # sont des commentaires.

Les autres langues ont chacune leur fichier emoji_keywords_<langue>.tsv (emoji, nom, mots-clés),
chargé en plus de l'anglais. Ses lignes « =<TAB>emoji<TAB>mots » disent quel emoji proposer pour
un mot courant (LOCAL_WORDS), ou aucun : sinon « Morgen » (matin) donnerait 💖. À lancer après
generate_word_suggestions.py, qui fournit la liste des mots courants.
"""
import json
import re
import sys
import unicodedata
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
EMOJI_DATA = ROOT / "app/src/main/java/app/emojet/keyboard/emoji/EmojiData.kt"
OUTPUT = ROOT / "app/src/main/assets/emoji_keywords.tsv"
LANGS = ["fr", "en"]
COMMON = 1500   # parmi les mots les plus courants, seuls ceux de LOCAL_WORDS proposent un emoji
LOCAL_WORDS = {
    "de": """😂 haha hahaha lol lachen lustig witzig|❤️ liebe herz verliebt|🥰 liebling|😘 kuss kusse kussen|🙏 danke bitte|👋 hallo hey tschuss|🎂 geburtstag|
        🎉 party feiern gluckwunsch|🥳 fest|😢 traurig weinen|😴 schlafen mude|👍 okay super klasse toll|😎 cool|🔥 feuer|☀️ sonne|🌙 mond|🎄 weihnachten|👶 baby|🏠 haus zuhause|
        🙈 ups|🎁 geschenk|💰 geld|☕ kaffee|🍺 bier|🍷 wein|💦 wasser|🚗 auto|🚆 zug|✈️ flugzeug|🚢 schiff|🐕 hund|🐈 katze|🐎 pferd|🎵 musik|📞 telefon|🔑 schlussel|
        📚 bucher|📖 buch lesen|🏫 schule|🏥 krankenhaus|🚓 polizei|🤯 wow verruckt|👑 konig|😡 wutend|💍 hochzeit|⚽ fussball|🍀 gluck|💡 idee|⏰ spat|🌹 rose|💃 tanzen""",
    "es": """😂 jaja jajaja jajajaja risa divertido gracioso|❤️ amor corazon|🥰 carino|😘 beso besos|🙏 gracias|👋 hola adios|🎂 cumpleanos|🎉 fiesta felicidades|
        😢 triste llorar|😴 dormir sueno cansado|👍 vale perfecto genial|🔥 fuego|☀️ sol|🌙 luna|🎄 navidad|👶 bebe|🏠 casa|🙈 uy|🎁 regalo|💰 dinero|☕ cafe|🍺 cerveza|🍷 vino|
        💦 agua|🚗 coche|🚆 tren|✈️ avion|🚢 barco|🐕 perro|🐈 gato|🐎 caballo|🎵 musica|📞 telefono|📚 libros|📖 libro leer|🏫 escuela|🏥 hospital|🚓 policia|🤯 loco|👑 rey|
        😡 enfadado|💍 boda|⚽ futbol|🍀 suerte|💡 idea|⏰ tarde|🌹 rosa|💃 bailar|💩 mierda|👗 vestido|🌊 mar""",
    "it": """😂 ahah ahaha ahahah ridere divertente|❤️ amore cuore|🥰 tesoro|😘 bacio baci|🙏 grazie|👋 ciao|🎂 compleanno|🎉 festa auguri|😢 triste piangere|😴 dormire sonno stanco|
        👍 perfetto ottimo|👏 bravo|🔥 fuoco|☀️ sole|🌙 luna|🎄 natale|👶 bambino|🏠 casa|🙈 ops|🎁 regalo|💰 soldi denaro|☕ caffe|🍺 birra|🍷 vino|💦 acqua|🚗 macchina auto|🚆 treno|
        ✈️ aereo|🚢 nave|🐕 cane|🐈 gatto|🐎 cavallo|🎵 musica canzone|📞 telefono|🔑 chiave|📚 libri|📖 libro leggere|🏫 scuola|🏥 ospedale|🚓 polizia|🤯 pazzo|👑 re|😡 arrabbiato|
        💍 matrimonio|⚽ calcio|🍀 fortuna|💡 idea|⏰ ritardo|🌹 rosa|💃 ballare|🌊 mare""",
    "pt": """😂 haha kkk kkkk kkkkk rsrs engracado|❤️ amor coracao|🥰 querido querida|😘 beijo beijos bjs|🙏 obrigado obrigada|👋 ola oi tchau|🎂 aniversario|🎉 festa parabens|
        😢 triste chorar|😴 dormir sono cansado|👍 otimo perfeito legal|🔥 fogo|☀️ sol|🌙 lua|🎄 natal|👶 bebe|🏠 casa|🙈 ops|🎁 presente|💰 dinheiro|☕ cafe|🍺 cerveja|🍷 vinho|
        💦 agua|🚗 carro|🚌 onibus|🚆 trem|✈️ aviao|🚢 navio|🐕 cachorro|🐈 gato|🐎 cavalo|🎵 musica|📞 telefone|📚 livros|📖 livro ler|🏫 escola|🏥 hospital|🚓 policia|🤯 louco|
        👑 rei|😡 bravo|💍 casamento|⚽ futebol|🍀 sorte|💡 ideia|⏰ atrasado|🌹 rosa|💃 dancar|🌊 mar praia|💩 merda""",
    "nl": """😂 haha hahaha lol lachen grappig|❤️ liefde hart|🥰 schat lieverd|😘 kus kusje kusjes|🙏 bedankt dank dankjewel|👋 hallo hoi doei|🎂 verjaardag|🎉 feest gefeliciteerd|
        😢 verdrietig huilen|😴 slapen moe|👍 prima oke geweldig|🔥 vuur|☀️ zon|🌙 maan|🎄 kerstmis kerst|👶 baby|🏠 huis thuis|🙈 oeps|🎁 cadeau|💰 geld|☕ koffie|🍺 bier|🍷 wijn|
        💦 water|🚗 auto|🚆 trein|🚌 bus|✈️ vliegtuig|🚢 schip|🚲 fiets|🐕 hond|🐈 kat|🐎 paard|🎵 muziek|📞 telefoon|🔑 sleutel|📚 boeken|📖 boek lezen|🏫 school|🏥 ziekenhuis|
        🚓 politie|🤯 gek|👑 koning|😡 boos|💍 bruiloft trouwen|⚽ voetbal|🍀 geluk|💡 idee|⏰ laat|🌹 roos|💃 dansen""",
}


def load_emojis() -> list[str]:
    """Lit les blocs « private val XXX = \"\"\" … \"\"\" » de EmojiData.kt, dans l'ordre."""
    src = EMOJI_DATA.read_text(encoding="utf-8")
    seen, out = set(), []
    for block in re.findall(r'"""(.*?)"""', src, re.S):
        for e in block.split():
            if e not in seen:
                seen.add(e)
                out.append(e)
    fav = re.search(r'DEFAULT_FAVORITES = parse\("([^"]*)"\)', src)
    for e in (fav.group(1).split() if fav else []):
        if e not in seen:
            seen.add(e)
            out.append(e)
    return out


def load_annotations(cldr: Path, lang: str) -> dict:
    base = json.loads((cldr / f"base/annotations/{lang}/annotations.json").read_text(encoding="utf-8"))
    derived = json.loads((cldr / f"derived/annotationsDerived/{lang}/annotations.json").read_text(encoding="utf-8"))
    merged = dict(derived["annotationsDerived"]["annotations"])
    merged.update(base["annotations"]["annotations"])
    return merged


def lookup(ann: dict, emoji: str):
    """CLDR stocke souvent les emojis SANS le sélecteur de variante U+FE0F."""
    for key in (emoji, emoji.replace("\ufe0f", ""), emoji + "\ufe0f"):
        if key in ann:
            return ann[key]
    return None


def clean(s: str) -> str:
    return s.replace("\t", " ").replace("|", " ").replace("\u202f", " ").replace("\u00a0", " ").strip()


def normalize(word: str) -> str:
    """Comme EmojiSearchIndex.normalize()."""
    word = word.lower().replace("œ", "oe").replace("æ", "ae").replace("ß", "ss")
    word = "".join(c for c in unicodedata.normalize("NFD", word) if unicodedata.category(c) != "Mn")
    return re.sub(r"[\W_]+", " ", word).strip()


def local_words(lang: str, ann: dict, emojis: list[str]) -> list[str]:
    chosen = {}
    for part in LOCAL_WORDS[lang].split("|"):
        emoji, *words = part.split()
        chosen.update({w: emoji for w in words})
        assert emoji in emojis, emoji
    known = {normalize(k) for e in emojis if (a := lookup(ann, e)) for k in a.get("default", []) + a.get("tts", [])}
    words = [l.split("\t") for l in (OUTPUT.parent / f"words_{lang}.tsv").read_text(encoding="utf-8").splitlines()]
    words.sort(key=lambda w: -int(w[1]))
    silent = sorted({normalize(w[0]) for w in words[:COMMON]} & known - set(chosen))
    lines = [f"=\t{e}\t{' '.join(w for w in chosen if chosen[w] == e)}" for e in dict.fromkeys(chosen.values())]
    return lines + ["=\t\t" + " ".join(w for w in silent if " " not in w)]


def license_notice(cldr: Path) -> list[str]:
    """Avis de copyright + licence Unicode V3, à livrer AVEC les données (condition de la licence)."""
    text = (cldr / "base/LICENSE").read_text(encoding="utf-8").splitlines()
    copyright_line = next(l for l in text if l.startswith("Copyright"))
    start = next(i for i, l in enumerate(text) if l.startswith("NOTICE TO USER"))
    return [copyright_line, "", "UNICODE LICENSE V3", ""] + text[start:]


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    cldr = Path(sys.argv[1])
    emojis = load_emojis()
    annotations = {lang: load_annotations(cldr, lang) for lang in LANGS}
    version = json.loads((cldr / "base/package.json").read_text())["version"]

    lines = [
        f"# Généré par scripts/generate_emoji_keywords.py depuis Unicode CLDR {version} (licence Unicode-3.0,",
        "# voir documentation/THIRD_PARTY_NOTICES.md). Ne pas modifier à la main.",
        "#",
        f"# Data from Unicode CLDR {version}: https://cldr.unicode.org/",
        *[f"# {l}".rstrip() for l in license_notice(cldr)],
        "#",
        "# emoji\tnom_fr\tmots_cles_fr\tnom_en\tmots_cles_en",
    ]
    missing = []
    for e in emojis:
        cols = [e]
        found = False
        for lang in LANGS:
            a = lookup(annotations[lang], e)
            if a:
                found = True
                name = clean(a.get("tts", [""])[0])
                keywords = sorted({clean(k) for k in a.get("default", []) if clean(k)})
                cols += [name, "|".join(keywords)]
            else:
                cols += ["", ""]
        if not found:
            missing.append(e)
        lines.append("\t".join(cols))

    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"{len(emojis)} emojis, {len(emojis) - len(missing)} annotés → {OUTPUT.relative_to(ROOT)}")
    if missing:
        print("Sans annotation :", " ".join(missing))

    for lang in LOCAL_WORDS:
        ann = load_annotations(cldr, lang)
        local = lines[:lines.index("# emoji\tnom_fr\tmots_cles_fr\tnom_en\tmots_cles_en")] + ["# emoji\tnom\tmots_cles"]
        local += local_words(lang, ann, emojis)
        count = 0
        for e in emojis:
            a = lookup(ann, e)
            if a:
                count += 1
                local.append("\t".join([e, clean(a.get("tts", [""])[0]), "|".join(sorted({clean(k) for k in a.get("default", []) if clean(k)}))]))
        (OUTPUT.parent / f"emoji_keywords_{lang}.tsv").write_text("\n".join(local) + "\n", encoding="utf-8")
        print(lang, count, "annotés")


if __name__ == "__main__":
    main()
