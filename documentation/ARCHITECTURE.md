# Architecture technique d'Emojet

## Vue d'ensemble

```
app/src/main/java/app/emojet/keyboard/
├── core/                         Logique pure, sans Android (100 % testée en JVM)
│   ├── RepeatConfig.kt           Paramètres et calcul des délais de la rafale (accélération)
│   ├── RepeatGestureController.kt  ★ Machine à états appui court / appui long / rafale
│   ├── Scheduler.kt              Minuterie abstraite (+ HandlerScheduler pour Android)
│   ├── TextStyle.kt              Styles d'écriture (alphabets Unicode : gras, script…)
│   ├── TextEditing.kt            Effacement par graphème (emojis composés, drapeaux…)
│   └── RecentEmojiList.kt        Liste LRU des emojis récents
├── emoji/
│   ├── EmojiData.kt              ~1 000 emojis en 9 catégories
│   ├── EmojiRepository.kt        Filtrage des emojis non affichables + récents (SharedPreferences) + recherche
│   ├── EmojiSearchIndex.kt       Recherche par mot-clé (logique pure, testée en JVM)
│   ├── EmojiSearchBarView.kt     Barre de recherche : champ + résultats (avec rafale)
│   ├── SkinTone.kt               Teintes de peau : appliquer / retirer une teinte (logique pure)
│   ├── SkinToneData.kt           GÉNÉRÉ : emojis teintables et leur forme 🏽
│   ├── EmojiToneMemory.kt        Teintes retenues emoji par emoji (sérialisation, logique pure)
│   ├── EmojiTonePopupView.kt     Bulle des 6 teintes d'un emoji (glisser vers le haut)
│   ├── EmojiCells.kt             Comportement commun des cases : rafale, glissement ↑, TalkBack
│   ├── RepeatTouchListener.kt    Pont MotionEvent → RepeatGestureController
│   ├── EmojiPanelView.kt         Panneau plein clavier (grille + onglets + effacer)
│   ├── EmojiStripView.kt         Barre rapide au-dessus des lettres
│   ├── EmojiAdapter.kt / EmojiViews.kt / EmojiHost.kt
├── keyboard/
│   ├── Key.kt / KeyboardLayout.kt   Modèle des touches, AZERTY / QWERTY / QWERTZ / symboles
│   ├── KeyboardView.kt           Vue dessinée sur Canvas : touches, accents, multi-touch, TalkBack
│   ├── KeyboardTheme.kt          Palettes de couleurs (13 thèmes)
│   └── EnterAction.kt            Touche Entrée contextuelle + état Majuscule
├── ime/
│   └── EmojetInputMethodService.kt  ★ Le service de saisie Android (point d'entrée système)
├── style/                        Apparence : KeyboardStyle (tout réuni), polices, fonds d'écran, couleurs
├── custom/                       Emojis créés : EmojiRecipe (recette JSON), EmojiComposer (dessin),
│                                 CustomEmojiStore (fichiers), CustomEmojiSender (envoi d'image)
├── suggest/                      Suggestions : WordDictionary (données), WordSuggester (calcul), WordContext
│                                 (mot sous le curseur), PersonalWords, SuggestionBarView
├── settings/KeyboardSettings.kt  Lecture typée des réglages
└── ui/                           Assistant, Paramètres, Apparence, atelier emoji, Mes emojis, Confidentialité
```

## La fonctionnalité centrale : la rafale

```
 doigt posé ─┬─ < 350 ms, doigt levé ............ 1 emoji (appui court)
             ├─ glissement avant 350 ms ......... 0 emoji (c'était un défilement)
             └─ 350 ms écoulées ................. rafale :
                   emoji n°1, +150 ms, n°2, +135 ms, n°3, +122 ms … (plancher 50 ms)
                   arrêt immédiat au relâchement, ou à la limite de sécurité (1 000 par défaut ; passé 100 emojis, le « turbo » descend jusqu'à 16 ms)
```

* `RepeatGestureController` ne connaît ni les vues ni le temps réel : il reçoit `press()`,
  `release()`, `cancel()`, `moveBeyondSlop()` et programme ses tâches via un `Scheduler`.
  Les tests (`RepeatGestureControllerTest`) utilisent un `FakeScheduler` à temps virtuel.
* `RepeatTouchListener` traduit les `MotionEvent`. Dès que la rafale démarre, il appelle
  `requestDisallowInterceptTouchEvent(true)` : la grille ne peut plus « voler » le geste pour défiler.
* Pourquoi ne rien écrire au contact ? Parce que l'utilisateur pose souvent le doigt sur un emoji
  pour faire défiler la grille. On attend donc le relâchement (appui court) ou le délai (appui long).
* La touche Effacer utilise le même contrôleur en mode `fireOnPress = true`.

## Recherche d'emoji par mot-clé

```
🔍 (onglet du panneau) → barre de recherche + clavier lettres → résultats en direct → appui (long) = emoji(s)
```

* **Données** : `app/src/main/assets/emoji_keywords.tsv` (≈ 200 Ko, chargé à la première recherche),
  une ligne par emoji : `emoji ⇥ nom_fr ⇥ mots_fr ⇥ nom_en ⇥ mots_en`. Généré depuis Unicode CLDR par
  `scripts/generate_emoji_keywords.py` (licence Unicode-3.0, avis inclus dans le fichier et dans
  `documentation/THIRD_PARTY_NOTICES.md`). Pour l'actualiser :
  `npm pack cldr-annotations-full cldr-annotations-derived-full`, décompresser dans `cldr/base` et
  `cldr/derived`, puis `python3 scripts/generate_emoji_keywords.py cldr`.
* **Correspondance** : la requête est normalisée (minuscules, sans accents, œ → oe) ; chaque mot doit
  être le début d'un mot du nom ou des mots-clés.
* **Classement** : mot exact du nom (10) > mot-clé exact (8) > début de mot ; bonus si la requête
  entière est le nom (+150) ou un mot-clé, ou le premier mot du nom (+100). À égalité : récents puis favoris, nom le plus court,
  ordre du panneau.
* **Saisie** : pendant la recherche, le service redirige lettres, Espace et Effacer vers la requête
  (rien n'est écrit dans l'application) ; la touche Entrée devient 🔍 et ferme la recherche.

## Suggestions de mots

`WordContext.parse()` lit le mot en cours et le précédent dans les 128 caractères avant le curseur (lettres
stylées comprises). `WordSuggester` cherche ensuite dans 80 000 mots triés par clé sans accent :

1. **complétion** : recherche dichotomique du préfixe, classement par fréquence dans les dialogues ;
2. **contexte** : bonus si le mot suit souvent le précédent (`next_xx.tsv`) ;
3. **correction** : si rien de courant ne convient, distance d'édition ≤ 1 (≤ 2 dès 6 lettres), après un
   filtre rapide par masque de lettres.

Mesuré par `WordSuggesterTest` sur 300 mots courants : 95 % des fautes simples retrouvées, 44 % de lettres
économisées. Les données se régénèrent avec
`python3 scripts/generate_word_suggestions.py DOSSIER`. Pour une autre langue : l'ajouter dans `LANGS`
(script) et `WordDictionaries.LANGUAGES`.

### Correction automatique

`WordSuggester.correction()` est bien plus stricte que les suggestions : mot inconnu d'au moins 5 lettres (2 s'il
ne manque qu'un accent ou une apostrophe), même initiale, mot fréquent, nettement devant le deuxième candidat.
Sur 400 fautes simples : environ 65 % corrigées, 2 % à tort. Le service l'applique dans `commitWithCorrection()` ;
Effacer l'annule (`undoCorrection()`) et le mot rejoint `rejectedCorrections`, gardé en mémoire vive seulement.

## Frappe glissée et autres gestes

`KeyboardView.updateSwipe()` reconnaît trois glissements, exclusifs entre eux : tracé d'un mot (parti d'une lettre,
au-delà d'une largeur de touche), curseur (parti d'Espace), effacement par mots (parti d'Effacer).

`GlideDecoder` ramène le tracé et le chemin idéal de chaque mot candidat (première et dernière lettres proches des
extrémités) à 40 points équidistants, puis classe par écart moyen, fréquence et mot précédent. Mesuré sur 400 mots
courants avec un tracé simulé imprécis : 91 % (français) et 96 % (anglais) dans les quatre propositions,
74 % et 83 % en première place.

## Fresque

Dossier `fresco/` : `Fresco` (grille → texte), `FrescoLetters` (lettres de 5 cases, largeur 11), `FrescoShape` (modèles),
`FrescoCanvasView` (dessin au doigt), `FrescoPanelView` (panneau). Onze emojis par rangée tiennent sur une ligne dans une
bulle de messagerie à la taille de texte normale. Le fond est lui aussi un emoji : une espace n'a pas la même largeur.
Un champ d'une seule ligne est refusé, car les rangées y seraient mises bout à bout. Aucun dessin n'est enregistré.

## Langues

Menus : `res/values` (anglais, par défaut) et `values-{fr,de,es,it,pt,nl}`. Écriture : `WordDictionaries.LANGUAGES`,
`xml/method.xml` et les fichiers `words_*`/`next_*`. Emojis : `emoji_keywords.tsv` (français + anglais) ou
`emoji_keywords_<langue>.tsv` (langue + anglais), choisi par `EmojiRepository.language`. Pour les 1 500 mots les plus courants,
seuls ceux de `LOCAL_WORDS` (`generate_emoji_keywords.py`) proposent un emoji. Ajouter une langue = ces quatre endroits,
une disposition dans `KeyboardLayouts.FIRST_ACCENTS`, puis `store()` dans `ScreenshotTest` et la fiche.

## Message secret

`SecretCodec` (JVM pur) écrit un octet par emoji, dans un alphabet de 256 emojis simples, après 🔐. Avec une clé : AES-256-GCM,
PBKDF2-HMAC-SHA256 (60 000 tours), sel aléatoire de 12 octets par message. Sans clé : brouillage, **pas** un chiffrement.
Une clé courte (4 emojis parmi 24 ≈ 330 000 combinaisons) arrête un curieux, pas une attaque informatique : ne pas
promettre davantage sur la fiche. Le format est figé par `SecretCodecTest.format stable`.
Le calcul se fait hors du fil principal ; la clé reste en mémoire vive et disparaît avec le service.

## Outils, presse-papiers, dictée

* `ClipHistory` : textes copiés en mémoire vive (une heure, 20 au plus), contenus `IS_SENSITIVE` ignorés ; seuls
  les textes épinglés sont enregistrés (`pinned_clips`).
* La dictée bascule vers le mode de saisie vocal du téléphone (`switchInputMethod`) ; aucun accès au micro. La balise
  `<queries>` du manifeste sert à savoir s'il existe.
* `EmojiSearchIndex.illustrating()` choisit l'emoji d'un mot ; une liste écarte les mots trop généraux.

## Teintes de peau

* L'appui long étant pris par la rafale, deux façons de choisir :
  * **par emoji** : glisser vers le haut sur l'emoji. `RepeatTouchListener` reconnaît le geste
    (`isSwipeUp` : premier déplacement au-delà du seuil, à moins de 45° de la verticale, avant la
    rafale), annule l'appui (rien n'est écrit) et appelle `EmojiHost.showEmojiTones()`. Le service
    affiche `EmojiTonePopupView` en surimpression (dans la fenêtre du clavier : une `PopupWindow`
    au-dessus de la barre rapide sortirait de la zone tactile du clavier). Choisir une teinte (toucher
    ou rafale) la retient dans `emoji_skin_tones` (`EmojiToneMemory`, « emoji⇥TEINTE » par ligne).
  * **pour tous** : bouton ✋ du panneau ou réglage `skin_tone` ; efface les choix par emoji.
* Pour que le glissement vers le haut soit libre, **la grille défile horizontalement**
  (`GridLayoutManager` HORIZONTAL, rangées selon la hauteur, une demi-colonne dépasse à droite).
  La barre rapide et les résultats de recherche défilaient déjà de côté.
* `SkinToneData.kt` (généré par `scripts/generate_skin_tones.py` depuis les annotations dérivées
  CLDR) associe chaque emoji teintable à sa forme « intermédiaire » 🏽, en respectant les règles
  Unicode : `☝️` → `☝🏽` (le FE0F disparaît), `🏋️` → `🏋🏽`, `👨‍🦰` → `👨🏽‍🦰`, `💑` → `💑🏽`.
  `SkinTone.apply()` remplace 🏽 par la teinte choisie ; `SkinTone.baseOf()` fait l'inverse
  (utile pour la recherche, dont l'index ne connaît que les formes de base).
* `EmojiRepository.toned()` : teinte de l'emoji si elle a été choisie, sinon teinte globale ; appliquée au panneau, à la barre rapide et aux résultats, et relit le
  réglage à chaque accès (cache par catégorie **et** teinte). Si la police ne sait afficher que la
  base, la base est gardée. Les récents restent tels qu'ils ont été envoyés.

## Effacement correct des emojis

Un emoji peut occuper jusqu'à 11+ unités UTF-16 (`👨‍👩‍👧‍👦`). `TextEditing.lastGraphemeLength()`
utilise `java.text.BreakIterator` (ICU sur Android) pour supprimer le dernier **graphème** entier.

## Apparence

`KeyboardSettings.style()` réunit tous les réglages visuels dans une valeur immuable, `KeyboardStyle`.
Le service compare ce style (via `computeSignature()`) à chaque ouverture et ne reconstruit ses vues que
s'il a changé. `KeyboardStyle.theme` calcule les couleurs effectives : avec un fond d'écran ou des touches
transparentes, le texte passe en clair ou en foncé selon ce qui se trouve réellement derrière lui.

**Police des touches ≠ style d'écriture.** Un clavier n'envoie que des caractères : il ne peut pas imposer
une police à une autre application. `KeyboardFont` change l'aspect du clavier ; `TextStyle` remplace les
lettres par leurs équivalents Unicode stylés, visibles chez le destinataire. Limites : lecteurs d'écran et
recherches les traitent mal ; `acceptsStyledText()` les interdit dans les mots de passe et adresses.

## Emojis créés

Ajouter un vrai emoji (texte) est impossible : seul le consortium Unicode le peut. Un emoji créé est donc
une image. Dans le clavier, il circule comme un jeton `custom:<id>` ; `commitEmoji()` ne fait que compter,
et `onEmojiGestureEnd()` envoie UNE image (`InputConnectionCompat.commitContent` + `FileProvider`) :

```
contentMimeTypes du champ → image/webp.wasticker → WebP 512×512 < 100 Ko
                          → image/png, image/*   → PNG transparent
                          → rien                 → ImageNoticeView : Partager / Copier
```

## Confidentialité « par construction »

* Aucune permission dans le manifeste (pas d'`INTERNET`).
* Photos (fond d'écran, emoji) : sélecteur système, une photo à la fois, copie privée réduite.
* Aucun SDK tiers en dehors d'AndroidX / Material.
* Le texte saisi n'est jamais lu, sauf les 128 derniers caractères avant le curseur, en mémoire,
  pour effacer, détecter « double espace » et suggérer des mots (davantage pour effacer une rafale
  entière) — jamais stockés.
* Seuls les mots ajoutés (« ＋ mot ») et les textes épinglés par l'utilisateur sont conservés ; aucun apprentissage automatique.

## Tests

| Fichier | Type | Ce qui est vérifié |
|---|---|---|
| `RepeatGestureControllerTest` | JVM | appui court, rafale, défilement, annulation, limite, effacer, réglages relus |
| `RepeatConfigTest` | JVM | calcul de l'accélération et du plancher |
| `TextEditingTest` | JVM | effacement : lettres, accents décomposés, emojis, teintes, drapeaux, ZWJ |
| `RecentEmojiListTest` | JVM | ordre, capacité, sérialisation |
| `KeyboardLayoutsTest` | JVM | largeurs des rangées, 26 lettres, touches essentielles, majuscules |
| `EmojiDataTest` | JVM | chaque emoji = 1 graphème, pas de doublon |
| `EmojiSearchIndexTest` | JVM | vrai fichier de mots-clés : « chat », « mdr », « cœur » = « coeur », drapeaux, anglais, classement |
| `EmojiSearchServiceTest` | Robolectric | 🔍 → taper « chat » dans le vrai service → résultats, effacer, Entrée ferme |
| `SkinToneTest` | JVM | 👍→👍🏾, ☝️→☝🏻, ZWJ, couples ; aller-retour et 1 seul graphème pour 129 × 6 formes |
| `SkinToneServiceTest` | Robolectric | ✋ → choix dans le vrai service → panneau, barre rapide, récents, recherche, réglage |
| `EmojiToneMemoryTest` | JVM | sérialisation des teintes par emoji, données invalides, détection du glissement ↑ |
| `SkinTonePerEmojiTest` | Robolectric | vrais gestes : glisser ↑ sur 🙏 → bulle → 🙏🏿 écrit et retenu ; rafale ; toucher à côté ; glissement horizontal ; grille horizontale |
| `EmojiRepeatIntegrationTest` | Robolectric | vrais `MotionEvent` sur un emoji : 1 s d'appui = 8 emojis |
| `KeyboardViewTest` | Robolectric | frappe, majuscule, accent par appui long, effacer répété |
| `TextStyleTest` | JVM | alphabets, exceptions Unicode, accents, emojis intacts, effacement |
| `StyleTest` | Robolectric | contraste de tous les thèmes et fonds, photo, polices, limite de rafale |
| `CustomEmojiTest` | Robolectric | recette, dessin, fichiers, envoi d'image par le vrai service, repli, mots de passe |
| `ScreensTest` | Robolectric | atelier (onglets, dessin, annuler, rotation), galerie, apparence |
| `MeasureTest` | Robolectric | la liste des styles ne change pas la hauteur du clavier |
| `WordSuggesterTest` | JVM | complétion, accents, fautes, contexte, mots choquants, qualité mesurée |
| `SuggestionServiceTest` | Robolectric | frappe et choix dans le vrai service, espaces, champs exclus, hauteur |
| `GlideDecoderTest` | JVM | mots tracés avec un doigt imprécis simulé, français et anglais |
| `GestureTest` | Robolectric | vrais gestes : glissement, curseur, effacement par mots, outils, une main, pavé |
| `EmojiForWordTest` | JVM | emoji assorti à un mot, mots généraux écartés |
| `FrescoTest` | JVM | lettres géantes, modèles, largeur constante |
| `SecretCodecTest` | JVM | aller-retour, mauvaise clé, message coupé, format figé, PBKDF2 conforme |
| `ScreenshotTest` | Robolectric (rendu natif) | construit le vrai service IME et produit les PNG |

```bash
./gradlew testDebugUnitTest            # tous les tests (≈ 30 s)
open app/build/reports/tests/testDebugUnitTest/index.html
```
