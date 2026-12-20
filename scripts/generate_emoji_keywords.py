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
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
EMOJI_DATA = ROOT / "app/src/main/java/app/emojet/keyboard/emoji/EmojiData.kt"
OUTPUT = ROOT / "app/src/main/assets/emoji_keywords.tsv"
LANGS = ["fr", "en"]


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


if __name__ == "__main__":
    main()
