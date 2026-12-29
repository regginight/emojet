# Avis de tiers / Third-party notices

## Suggestions de mots / Word suggestions

`app/src/main/assets/words_*.tsv` et `next_*.tsv` sont une adaptation, distribuée sous **CC BY-SA 4.0**, de :
FrequencyWords (Hermit Dave, OpenSubtitles 2018, CC BY-SA 4.0), Tatoeba (CC BY 2.0 FR) et des listes de mots
d'Android LatinIME (The Android Open Source Project, Apache 2.0). Cette licence ne concerne que ces fichiers
de données. Détail livré avec l'application : `app/src/main/assets/licenses/words.txt`.

## Polices des touches / Key fonts

Fredoka, Baloo 2, Comic Neue, Bangers, Caveat, Pacifico, Orbitron et Pixelify Sans (SIL Open Font License 1.1)
et Permanent Marker (Apache License 2.0) : sous-ensembles latins des paquets npm `@fontsource/*`, convertis
en TrueType dans `app/src/main/res/font/`. Les textes complets des licences sont livrés avec l'application
(`app/src/main/assets/licenses/fonts.txt`, Paramètres › « Licences des polices »).

## Unicode CLDR — noms et mots-clés des emojis

La recherche d'emoji par mot-clé utilise les noms et mots-clés (français et anglais)
des emojis publiés par le projet **Unicode CLDR 49.0.0**
(<https://cldr.unicode.org/>, paquets npm `cldr-annotations-full` et
`cldr-annotations-derived-full`).

Ces données sont extraites par `scripts/generate_emoji_keywords.py` vers
`app/src/main/assets/emoji_keywords*.tsv`, qui est livré dans l'application avec
l'avis ci-dessous (conformément à la licence). La liste des emojis acceptant une
teinte de peau (`SkinToneData.kt`) est dérivée des mêmes données par
`scripts/generate_skin_tones.py`.

The keyword search uses emoji names and keywords from **Unicode CLDR 49.0.0**,
distributed under the Unicode License V3:

```
Copyright © 2001–2026 Unicode, Inc.

UNICODE LICENSE V3

NOTICE TO USER: Carefully read the following legal agreement. BY
DOWNLOADING, INSTALLING, COPYING OR OTHERWISE USING DATA FILES, AND/OR
SOFTWARE, YOU UNEQUIVOCALLY ACCEPT, AND AGREE TO BE BOUND BY, ALL OF THE
TERMS AND CONDITIONS OF THIS AGREEMENT. IF YOU DO NOT AGREE, DO NOT
DOWNLOAD, INSTALL, COPY, DISTRIBUTE OR USE THE DATA FILES OR SOFTWARE.

Permission is hereby granted, free of charge, to any person obtaining a
copy of data files and any associated documentation (the "Data Files") or
software and any associated documentation (the "Software") to deal in the
Data Files or Software without restriction, including without limitation
the rights to use, copy, modify, merge, publish, distribute, and/or sell
copies of the Data Files or Software, and to permit persons to whom the
Data Files or Software are furnished to do so, provided that either (a)
this copyright and permission notice appear with all copies of the Data
Files or Software, or (b) this copyright and permission notice appear in
associated Documentation.

THE DATA FILES AND SOFTWARE ARE PROVIDED "AS IS", WITHOUT WARRANTY OF ANY
KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF
MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT OF
THIRD PARTY RIGHTS.

IN NO EVENT SHALL THE COPYRIGHT HOLDER OR HOLDERS INCLUDED IN THIS NOTICE
BE LIABLE FOR ANY CLAIM, OR ANY SPECIAL INDIRECT OR CONSEQUENTIAL DAMAGES,
OR ANY DAMAGES WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS,
WHETHER IN AN ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION,
ARISING OUT OF OR IN CONNECTION WITH THE USE OR PERFORMANCE OF THE DATA
FILES OR SOFTWARE.

Except as contained in this notice, the name of a copyright holder shall
not be used in advertising or otherwise to promote the sale, use or other
dealings in these Data Files or Software without prior written
authorization of the copyright holder.

SPDX-License-Identifier: Unicode-3.0
```

## Bibliothèques Android

Les bibliothèques AndroidX et Material Components sont distribuées sous licence
Apache 2.0 (<https://www.apache.org/licenses/LICENSE-2.0>).
