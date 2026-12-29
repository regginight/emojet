# Emojet 😂😂😂

**Le clavier Android où il suffit de rester appuyé sur un emoji pour l'écrire en boucle.**
Fini de tapoter dix fois sur 😂 : posez le doigt, la rafale part, levez le doigt, elle s'arrête.

<p>
<img src="store/screenshots/fr/01_fr_emoji_burst_light.png" width="200">
<img src="store/screenshots/fr/02_fr_my_emojis_panel.png" width="200">
<img src="store/screenshots/fr/04_fr_look_galaxy.png" width="200">
<img src="store/screenshots/fr/03_fr_look_sunset.png" width="200">
</p>

## Fonctionnalités

**Rafale d'emojis** (la raison d'être de l'application)
- Appui court = 1 emoji ; appui long = rafale continue jusqu'au relâchement.
- Accélération progressive, compteur en direct « 😂 ×27 », vibration à chaque emoji.
- Disponible dans le panneau emoji **et** dans la barre rapide au-dessus des lettres.
- 1 000 emojis par appui par défaut, jusqu'à « Sans limite », avec un mode turbo passé 100.
- Délai, vitesse, accélération, limite : tout est réglable.

**Vos propres emojis** 🎨
- Atelier : forme, couleur, yeux, bouche, sourcils, accessoires, photo, dessin au doigt, texte, hasard 🎲.
- Envoyés comme images (un emoji personnel n'existe pas dans Unicode) dans les applications qui les acceptent ;
  sinon, partage ou copie. La rafale fonctionne : une image contenant tous les exemplaires.

**À votre goût** ⚙
- Fond d'écran (photo, dégradés, motifs, couleur), 13 thèmes, couleurs libres, 13 polices, forme des touches…
  avec aperçu en direct.
- Bouton ✨ : écrire en 𝗴𝗿𝗮𝘀, 𝘪𝘵𝘢𝘭𝘪𝘲𝘶𝘦, 𝓼𝓬𝓻𝓲𝓹𝓽… partout où l'on tape du texte.

**Fresque d'emojis**
- Dessin au doigt avec des emojis, mots en lettres géantes et 8 modèles, écrits comme du texte ordinaire.

**Message secret**
- Le texte devient des emojis que seul Emojet relit, avec une clé facultative faite d'emojis (AES-256, hors ligne).

**Clavier complet**
- **Frappe glissée**, curseur sur la barre d'espace, effacement par mots, mode une main, dictée du téléphone.
- **Outils et presse-papiers** : sélection, copie, textes récents (en mémoire seulement) et épinglés.
- **Emoji assorti** au mot tapé, avec rafale.
- **Suggestions de mots** en français, anglais, allemand, espagnol, italien, portugais et néerlandais, hors ligne : fin du mot, accents, fautes de frappe, mot suivant.
- **Correction automatique** sur Espace, annulée par un appui sur Effacer ; désactivable.
- Menus dans ces 7 langues ; recherche d'emojis dans la langue du clavier et en anglais.
- AZERTY / QWERTY / QWERTZ (automatique selon la langue), accents par appui long (é è ê à ç…).
- Majuscule automatique, verrouillage par double appui, double espace = point.
- Effacer intelligent (un emoji composé 👨‍👩‍👧 ou un drapeau 🇫🇷 s'efface d'un coup), avec répétition.
- Touche Entrée contextuelle (Envoyer, Rechercher, Suivant…), 2 pages de symboles.
- ~1 000 emojis en 9 catégories + récents ; les emojis non pris en charge par le téléphone sont masqués.
- **Recherche d'emoji par mot-clé** (🔍), en français et en anglais : « chat », « cœur », « mdr », « pizza »…
  insensible aux accents, plusieurs mots possibles, la rafale marche aussi sur les résultats.
- **Teintes de peau** : 👋 👋🏻 👋🏼 👋🏽 👋🏾 👋🏿
  - **par emoji** : glisser vers le haut sur 👍 → bulle des 6 teintes ; la teinte choisie est retenue
    pour cet emoji (toucher = 1, maintenir = rafale) ;
  - **pour tous** : bouton ✋ du panneau emoji ou Paramètres.
- Grille d'emojis à défilement horizontal (le glissement vers le haut est réservé aux teintes).
- Thèmes clair / sombre / système, hauteur des touches réglable, compatible TalkBack.
- Appui long sur Espace = changer de clavier.

**Confidentialité** : aucune permission, pas d'accès Internet, aucune donnée collectée.

## Caractéristiques techniques

| | |
|---|---|
| Langage | Kotlin (compilé nativement par AGP 9) |
| Android minimum | 7.0 (API 24) |
| Android cible | 16 (API 36) — exigence Google Play 2026 |
| Compilé avec | API 37, Android Gradle Plugin 9.5.3, Gradle 9.9.4, JDK 17+ (21 recommandé) |
| Dépendances | AndroidX core, appcompat, preference, recyclerview, customview, Material 3 |
| Taille | ≈ 5,2 Mo (bundle) |
| Tests | 244 tests (JVM + Robolectric), lint sans erreur |

## Démarrage rapide

### Avec Android Studio (le plus simple)
1. Installez [Android Studio](https://developer.android.com/studio) (version récente prenant en charge AGP 9.5).
2. **File › Open** → choisissez ce dossier. Android Studio installe le SDK manquant tout seul.
3. Branchez votre téléphone (Options pour les développeurs › Débogage USB activé) et cliquez ▶ **Run**.
4. Sur le téléphone, l'assistant Emojet vous guide pour activer le clavier.

### En ligne de commande
```bash
# Prérequis : JDK 17+ et le SDK Android (variable ANDROID_HOME ou fichier local.properties)
./gradlew assembleDebug          # APK de test : app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug           # installe sur le téléphone branché
./gradlew testDebugUnitTest      # lance les 244 tests
./gradlew lintDebug              # contrôle qualité Google
./gradlew bundleRelease          # bundle pour le Play Store (voir la publication)
```

`local.properties` (non versionné) indique où se trouve le SDK :
```properties
sdk.dir=/chemin/vers/Android/Sdk
```

## Publier sur le Play Store

👉 **Tout est détaillé pas à pas dans [documentation/PUBLICATION_PLAY_STORE.md](documentation/PUBLICATION_PLAY_STORE.md)**
(compte développeur, clé de signature, politique de confidentialité, formulaire « Sécurité des données »,
classification, test fermé obligatoire, mise en production, mises à jour).

Déjà prêts dans le dépôt :

| Élément | Emplacement |
|---|---|
| Textes de la fiche (FR + EN), notes de version | `store/listing/` |
| Icône 512 px, bannière 1024×500 | `store/` |
| Captures d'écran 1080×1920 (FR + EN) | `store/screenshots/` |
| Politique de confidentialité (en ligne) | https://regginight.github.io/emojet/ — publiée par GitHub Pages depuis le dossier `docs/` (lui seul) |
| Création de la clé d'importation | `scripts/create-upload-keystore.sh` |
| Intégration continue GitHub | `.github/workflows/android.yml` |

⚠️ **Avant le premier envoi** : remplacez l'identifiant `app.emojet.keyboard` par le vôtre dans
`app/build.gradle.kts`.

## Régénérer les captures et visuels

```bash
./gradlew testDebugUnitTest --tests '*ScreenshotTest*'   # rend le vrai clavier en PNG
pip install pillow
python3 scripts/generate_store_assets.py                 # compose les visuels du Play Store
```

## Documentation

- [documentation/ARCHITECTURE.md](documentation/ARCHITECTURE.md) — organisation du code, fonctionnement de la rafale, tests.
- [documentation/PUBLICATION_PLAY_STORE.md](documentation/PUBLICATION_PLAY_STORE.md) — publication complète.
- [CHANGELOG.md](CHANGELOG.md) — historique des versions.
- [documentation/THIRD_PARTY_NOTICES.md](documentation/THIRD_PARTY_NOTICES.md) — licences tierces (Unicode CLDR).

## Pistes pour la suite

- Suggestions de mots / correction orthographique.
- Glisser sur la barre d'espace pour déplacer le curseur.
