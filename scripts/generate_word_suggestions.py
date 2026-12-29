#!/usr/bin/env python3
"""Génère les données des suggestions de mots : app/src/main/assets/words_<langue>.tsv et next_<langue>.tsv

Usage : python3 scripts/generate_word_suggestions.py DOSSIER_DE_TELECHARGEMENT [langue…]

Sources (téléchargées dans le dossier indiqué si elles n'y sont pas déjà) :
  * AOSP LatinIME      orthographe : seuls les mots de ces listes sont proposés       Apache 2.0
  * FrequencyWords     fréquence dans les dialogues de sous-titres (OpenSubtitles)    CC BY-SA 4.0
  * Tatoeba            enchaînements de mots (« je » -> « suis ») et mots à apostrophe CC BY 2.0 FR
Les fichiers produits sont donc distribués sous CC BY-SA 4.0 (voir THIRD_PARTY_NOTICES.md).

words : une ligne par mot, triée par clé fold(), « mot<TAB>fréquence 1..255[<TAB>x] », x = potentiellement choquant.
next  : « mot<TAB>suivant suivant… » du plus au moins fréquent ; « ^ » = début de phrase.
"""
import base64, bz2, collections, gzip, math, re, sys, unicodedata, urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
MAX_WORDS = 80_000
MAX_NEXT = 6
AOSP = "https://android.googlesource.com/platform/packages/inputmethods/LatinIME/+/refs/heads/main/dictionaries/{}_wordlist.combined.gz?format=TEXT"
SUBTITLES = "https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/{0}/{0}_full.txt"
TATOEBA = "https://downloads.tatoeba.org/exports/per_language/{0}/{0}_sentences.tsv.bz2"
LANGS = {"fr": ("fr", "fra"), "en": ("en_US", "eng"), "de": ("de", "deu"), "es": ("es", "spa"), "it": ("it", "ita"),
         "pt": ("pt_BR", "por"), "nl": ("nl", "nld")}
SUBTITLE_NAMES = {"pt": "pt_br"}

# Écriture courante des messageries, absente des dictionnaires : mot -> occurrences par million.
CHAT = {
    "fr": {"mdr": 60, "ptdr": 20, "lol": 60, "svp": 30, "stp": 40, "slt": 15, "bisous": 60, "coucou": 80, "ok": 400,
           "ouais": 400, "bah": 60, "cc": 8, "dsl": 10, "tkt": 10, "bjr": 8, "rdv": 20, "perso": 15, "resto": 25,
           "aprem": 10, "emoji": 15, "emojis": 15, "selfie": 10, "Emojet": 2, "WhatsApp": 15, "Instagram": 15,
           # Contractions familières : connues, donc jamais « corrigées » (« jvais » n'est pas « j'avais »).
           "jvais": 5, "jsuis": 5, "chuis": 5, "chui": 3, "jpeux": 4, "jsais": 5, "jveux": 4, "jpense": 3, "jferai": 2,
           "jfais": 3, "jdois": 3, "jcrois": 3, "jviens": 3, "wesh": 5, "matcha": 1},
    "en": {"lol": 80, "omg": 40, "btw": 20, "thx": 15, "idk": 20, "brb": 8, "ok": 400, "gonna": 400, "wanna": 300,
           "gotta": 200, "emoji": 15, "emojis": 15, "selfie": 10, "haha": 60, "Emojet": 2, "WhatsApp": 15, "Instagram": 15},
}
# Prénoms omniprésents dans les phrases d'exemple de Tatoeba : ils fausseraient les enchaînements.
SKIP_NEXT = {"tom", "mary", "marie", "tom's", "mary's", "boston", "ziri", "sami", "layla", "yanni"}
TOKEN = re.compile(r"[^\W\d_]+(?:['-][^\W\d_]+)*")


def fold(word):
    """Clé de recherche ; doit rester identique à WordDictionary.fold() (vérifié par WordSuggesterTest)."""
    word = word.lower().replace("œ", "oe").replace("æ", "ae").replace("ß", "ss").replace("'", "").replace("-", "")
    return "".join(c for c in unicodedata.normalize("NFD", word) if not unicodedata.combining(c))


def fetch(folder, name, url, decode):
    path = folder / name
    if not path.exists():
        with urllib.request.urlopen(url, timeout=300) as r:
            path.write_bytes(decode(r.read()))
    return path.read_text(encoding="utf-8")


def generate(lang, folder):
    aosp_name, tatoeba_name = LANGS[lang]
    spelling = {}
    for line in fetch(folder, f"aosp_{lang}.txt", AOSP.format(aosp_name), lambda b: gzip.decompress(base64.b64decode(b))).splitlines():
        m = re.match(r" word=([^,]+),f=(\d+)", line)
        if m and int(m[2]) > 0 and "not_a_word" not in line and TOKEN.fullmatch(m[1]):
            spelling[m[1]] = (int(m[2]), "possibly_offensive" in line)

    subtitles = {}
    for line in fetch(folder, f"subtitles_{lang}.txt", SUBTITLES.format(SUBTITLE_NAMES.get(lang, lang)), bytes).splitlines():
        w, n = line.rsplit(" ", 1)
        subtitles[w] = int(n)
    sub_total = sum(subtitles.values())

    cased, pairs = collections.Counter(), collections.defaultdict(collections.Counter)
    for line in fetch(folder, f"tatoeba_{lang}.tsv", TATOEBA.format(tatoeba_name), bz2.decompress).splitlines():
        text = line.split("\t", 2)[2].replace("’", "'")
        # On coupe aux ponctuations : « oui, je » n'est pas un enchaînement « oui je ».
        for part in re.split(r"[.!?…]+", text):
            start = True
            for chunk in re.split(r"[,;:()«»\"—–]+", part):
                previous = "^" if start else None
                for w in TOKEN.findall(chunk):
                    if previous == "^" and w not in ("I",) and not w.startswith("I'"):
                        w = w if (w.lower() not in spelling and w in spelling) else w[0].lower() + w[1:]
                    if w not in spelling and w.lower() in spelling:
                        w = w.lower()
                    cased[w] += 1
                    if previous is not None and w.lower() not in SKIP_NEXT:
                        pairs[previous][w] += 1
                    previous, start = w, False
    tat_total = sum(cased.values())

    variants = collections.defaultdict(list)
    for w in spelling:
        variants[w.lower()].append(w)
    rate = {}
    for w, (f, _) in spelling.items():
        same = variants[w.lower()]
        weights = {v: cased[v] + 2 ** ((spelling[v][0] - 100) / 10) for v in same}
        share = weights[w] / sum(weights.values())        # « marie » / « Marie » se partagent les occurrences
        sub = subtitles.get(w.lower(), 0) / sub_total * 1e6 * share
        tat = cased[w] / tat_total * 1e6
        # Les sous-titres séparent « j' » et « ai » : pour ces mots, seul Tatoeba compte.
        spoken = tat if "'" in w else 0.8 * sub + 0.2 * min(tat, 10 * sub + 1)
        rate[w] = spoken + 0.02 * 2 ** ((f - 60) / 12)    # AOSP départage les mots rares
    for w, r in CHAT.get(lang, {}).items():
        rate[w] = max(rate.get(w, 0), r)
        spelling.setdefault(w, (0, False))
    top = sorted(rate, key=lambda w: (-rate[w], w))[:MAX_WORDS]
    high, low = math.log(rate[top[0]]), math.log(rate[top[-1]])
    freq = {w: max(1, round(1 + 254 * (math.log(rate[w]) - low) / (high - low))) for w in top}
    with open(ASSETS / f"words_{lang}.tsv", "w", encoding="utf-8", newline="\n") as out:
        for w in sorted(top, key=lambda w: (fold(w), w)):
            out.write(f"{w}\t{freq[w]}{chr(9) + 'x' if spelling[w][1] else ''}\n")

    lines = 0
    with open(ASSETS / f"next_{lang}.tsv", "w", encoding="utf-8", newline="\n") as out:
        merged = collections.defaultdict(collections.Counter)
        for p, nexts in pairs.items():
            merged[p.lower()].update(nexts)
        for p in sorted(merged):
            best = [w for w, n in merged[p].most_common(MAX_NEXT * 3)
                    if n >= 4 and w in freq and not spelling[w][1]][:MAX_NEXT]
            if best and (p == "^" or p in freq or any(v in freq for v in variants[p])):
                out.write(f"{p}\t{' '.join(best)}\n")
                lines += 1
    print(lang, len(top), "mots,", lines, "enchaînements ; début de phrase :", [w for w, _ in merged["^"].most_common(8)])


if __name__ == "__main__":
    target = Path(sys.argv[1])
    target.mkdir(parents=True, exist_ok=True)
    for language in sys.argv[2:] or LANGS:
        generate(language, target)
