#!/usr/bin/env python3
"""
Génère app/src/main/java/app/emojet/keyboard/emoji/SkinToneData.kt : la liste des emojis
d'Emojet qui acceptent une teinte de peau, avec leur forme « teinte moyenne » (🏽).

Source : annotations dérivées Unicode CLDR, qui listent chaque séquence avec teinte
(👋🏽, 🧑🏽‍💻, 🧑🏽‍🤝‍🧑🏽…). L'application remplace ensuite 🏽 par la teinte choisie.

Même prérequis que scripts/generate_emoji_keywords.py (dossier CLDR avec base/ et derived/) :
    python3 scripts/generate_skin_tones.py /tmp/cldr
"""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from generate_emoji_keywords import ROOT, load_emojis  # noqa: E402

OUTPUT = ROOT / "app/src/main/java/app/emojet/keyboard/emoji/SkinToneData.kt"
FE0F = "\ufe0f"
MEDIUM = "\U0001F3FD"
TONES = {chr(c) for c in range(0x1F3FB, 0x1F400)}


def toned_keys(cldr: Path) -> dict[str, str]:
    """Séquences CLDR n'utilisant QUE la teinte moyenne, indexées par la base sans FE0F."""
    out = {}
    for lang in ("en", "fr"):
        data = json.loads((cldr / f"derived/annotationsDerived/{lang}/annotations.json").read_text(encoding="utf-8"))
        for key in data["annotationsDerived"]["annotations"]:
            k = key.replace(FE0F, "")
            if MEDIUM in k and not (set(k) & (TONES - {MEDIUM})):
                out.setdefault(k.replace(MEDIUM, ""), k)
    return out


def apply_like(base: str, key: str) -> str | None:
    """Recompose la forme teintée à partir de la base COMPLÈTE (avec ses FE0F),
    en plaçant 🏽 exactement là où CLDR le place ; un FE0F suivant une teinte disparaît."""
    marks, i = [], 0
    for ch in key:
        if ch == MEDIUM:
            marks.append(i)
        else:
            i += 1
    stripped = [c for c in base if c != FE0F]
    out, n, skip_fe0f = [], 0, False
    for c in base:
        if c == FE0F:
            if not skip_fe0f:
                out.append(c)
            skip_fe0f = False
            continue
        out.append(c)
        n += 1
        skip_fe0f = False
        if n in marks:
            out.append(MEDIUM)
            skip_fe0f = True
    result = "".join(out)
    return result if result.replace(FE0F, "") == key and len(stripped) == i else None


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    cldr = Path(sys.argv[1])
    version = json.loads((cldr / "derived/package.json").read_text())["version"]
    keys = toned_keys(cldr)
    pairs = []
    for e in load_emojis():
        k = keys.get(e.replace(FE0F, ""))
        if k:
            t = apply_like(e, k)
            if t is None:
                sys.exit(f"Impossible de recomposer {e!r} d'après {k!r}")
            pairs.append((e, t))
    body = "\n".join(f"        {b} {t}" for b, t in pairs)
    OUTPUT.write_text(f'''package app.emojet.keyboard.emoji

// FICHIER GÉNÉRÉ par scripts/generate_skin_tones.py depuis Unicode CLDR {version}
// (licence Unicode-3.0, voir documentation/THIRD_PARTY_NOTICES.md). Ne pas modifier à la main.

/**
 * Emojis acceptant une teinte de peau : « base forme_teinte_moyenne » ({len(pairs)} emojis).
 * [SkinTone.apply] remplace la teinte moyenne 🏽 par la teinte choisie.
 */
internal object SkinToneData {{
    val MEDIUM_FORMS: Map<String, String> by lazy {{
        RAW.trim().lines().associate {{ line ->
            val (base, toned) = line.trim().split(' ')
            base to toned
        }}
    }}

    private const val RAW = """
{body}
    """
}}
''', encoding="utf-8")
    print(f"{len(pairs)} emojis teintables → {OUTPUT.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
