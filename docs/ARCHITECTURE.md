# Architecture technique d'EmojiRafale

## Vue d'ensemble

```
app/src/main/java/app/emojirafale/keyboard/
├── core/                         Logique pure, sans Android (100 % testée en JVM)
│   ├── RepeatConfig.kt           Paramètres et calcul des délais de la rafale (accélération)
│   ├── RepeatGestureController.kt  ★ Machine à états appui court / appui long / rafale
│   ├── Scheduler.kt              Minuterie abstraite (+ HandlerScheduler pour Android)
│   ├── TextEditing.kt            Effacement par graphème (emojis composés, drapeaux…)
│   └── RecentEmojiList.kt        Liste LRU des emojis récents
├── emoji/
│   ├── EmojiData.kt              ~1 000 emojis en 9 catégories
│   ├── EmojiRepository.kt        Filtrage des emojis non affichables + récents (SharedPreferences)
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
│   └── RafaleInputMethodService.kt  ★ Le service de saisie Android (point d'entrée système)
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
| `EmojiRepeatIntegrationTest` | Robolectric | vrais `MotionEvent` sur un emoji : 1 s d'appui = 8 emojis |
| `KeyboardViewTest` | Robolectric | frappe, majuscule, accent par appui long, effacer répété |
| `ScreenshotTest` | Robolectric (rendu natif) | construit le vrai service IME et produit les PNG |

```bash
./gradlew testDebugUnitTest            # tous les tests (≈ 30 s)
open app/build/reports/tests/testDebugUnitTest/index.html
```
