# Architecture technique d'Emojet

## Vue d'ensemble

```
app/src/main/java/app/emojet/keyboard/
├── core/                         Logique pure, sans Android (100 % testée en JVM)
│   ├── RepeatConfig.kt           Paramètres et calcul des délais de la rafale (accélération)
│   ├── RepeatGestureController.kt  ★ Machine à états appui court / appui long / rafale
│   ├── Scheduler.kt              Minuterie abstraite (+ HandlerScheduler pour Android)
│   ├── TextEditing.kt            Effacement par graphème (emojis composés, drapeaux…)
│   └── RecentEmojiList.kt        Liste LRU des emojis récents
├── emoji/
│   ├── EmojiData.kt              ~1 000 emojis en 9 catégories
│   ├── EmojiRepository.kt        Filtrage des emojis non affichables + récents (SharedPreferences) + recherche
│   ├── EmojiSearchIndex.kt       Recherche par mot-clé (logique pure, testée en JVM)
│   ├── EmojiSearchBarView.kt     Barre de recherche : champ + résultats (avec rafale)
│   ├── SkinTone.kt               Teintes de peau : appliquer / retirer une teinte (logique pure)
│   ├── SkinToneData.kt           GÉNÉRÉ : emojis teintables et leur forme 🏽
│   ├── RepeatTouchListener.kt    Pont MotionEvent → RepeatGestureController
│   ├── EmojiPanelView.kt         Panneau plein clavier (grille + onglets + effacer)
│   ├── EmojiStripView.kt         Barre rapide au-dessus des lettres
│   ├── EmojiAdapter.kt / EmojiViews.kt / EmojiHost.kt
├── keyboard/
│   ├── Key.kt / KeyboardLayout.kt   Modèle des touches, AZERTY / QWERTY / QWERTZ / symboles
│   ├── KeyboardView.kt           Vue dessinée sur Canvas : touches, accents, multi-touch, TalkBack
│   ├── KeyboardTheme.kt          Palettes claire / sombre
│   └── EnterAction.kt            Touche Entrée contextuelle + état Majuscule
├── ime/
│   └── EmojetInputMethodService.kt  ★ Le service de saisie Android (point d'entrée système)
├── settings/KeyboardSettings.kt  Lecture typée des réglages
└── ui/                           Assistant d'installation, Paramètres, Confidentialité
```

## La fonctionnalité centrale : la rafale

```
 doigt posé ─┬─ < 350 ms, doigt levé ............ 1 emoji (appui court)
             ├─ glissement avant 350 ms ......... 0 emoji (c'était un défilement)
             └─ 350 ms écoulées ................. rafale :
                   emoji n°1, +150 ms, n°2, +135 ms, n°3, +122 ms … (plancher 50 ms)
                   arrêt immédiat au relâchement, ou à la limite de sécurité (100 par défaut)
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

## Teintes de peau

* L'appui long étant pris par la rafale, la teinte est un **choix global** : bouton ✋ du panneau
  (rangée ✋ ✋🏻 ✋🏼 ✋🏽 ✋🏾 ✋🏿 à la place du titre) ou réglage `skin_tone` dans les Paramètres.
* `SkinToneData.kt` (généré par `scripts/generate_skin_tones.py` depuis les annotations dérivées
  CLDR) associe chaque emoji teintable à sa forme « intermédiaire » 🏽, en respectant les règles
  Unicode : `☝️` → `☝🏽` (le FE0F disparaît), `🏋️` → `🏋🏽`, `👨‍🦰` → `👨🏽‍🦰`, `💑` → `💑🏽`.
  `SkinTone.apply()` remplace 🏽 par la teinte choisie ; `SkinTone.baseOf()` fait l'inverse
  (utile pour la recherche, dont l'index ne connaît que les formes de base).
* `EmojiRepository` applique la teinte au panneau, à la barre rapide et aux résultats, et relit le
  réglage à chaque accès (cache par catégorie **et** teinte). Si la police ne sait afficher que la
  base, la base est gardée. Les récents restent tels qu'ils ont été envoyés.

## Effacement correct des emojis

Un emoji peut occuper jusqu'à 11+ unités UTF-16 (`👨‍👩‍👧‍👦`). `TextEditing.lastGraphemeLength()`
utilise `java.text.BreakIterator` (ICU sur Android) pour supprimer le dernier **graphème** entier.

## Confidentialité « par construction »

* Aucune permission dans le manifeste (pas d'`INTERNET`).
* Aucun SDK tiers en dehors d'AndroidX / Material.
* Le texte saisi n'est jamais lu, sauf les 64 derniers caractères avant le curseur, en mémoire,
  au moment d'effacer ou de détecter « double espace » — jamais stockés.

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
| `EmojiRepeatIntegrationTest` | Robolectric | vrais `MotionEvent` sur un emoji : 1 s d'appui = 8 emojis |
| `KeyboardViewTest` | Robolectric | frappe, majuscule, accent par appui long, effacer répété |
| `ScreenshotTest` | Robolectric (rendu natif) | construit le vrai service IME et produit les PNG |

```bash
./gradlew testDebugUnitTest            # tous les tests (≈ 30 s)
open app/build/reports/tests/testDebugUnitTest/index.html
```
