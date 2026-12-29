# Publier Emojet sur le Google Play Store — guide pas à pas

Ce guide part de zéro. Comptez **1 à 2 heures de travail** pour vous, puis **2 à 4 semaines**
d'attente imposées par Google pour un nouveau compte personnel (test fermé obligatoire, voir étape 6).

---

## Étape 0 — Ce qu'il vous faut

| Élément | Où | Coût |
|---|---|---|
| Un compte Google | — | gratuit |
| Un compte développeur Google Play | https://play.google.com/console/signup | **25 $ une fois** |
| Une pièce d'identité (vérification obligatoire) | lors de l'inscription | — |
| Un téléphone Android | pour la vérification du compte et les tests | — |
| Une adresse e-mail de contact publique | affichée sur la fiche | — |
| Une URL publique pour la politique de confidentialité | étape 3 | gratuit |
| Android Studio **ou** JDK 21 + SDK Android | pour compiler | gratuit |

> 💡 Compte **personnel** ou **organisation** ? Un compte « organisation » (entreprise avec numéro
> D-U-N-S) n'est pas soumis au test fermé de 14 jours de l'étape 6. Pour un particulier : compte personnel.

---

## Étape 1 — L'identifiant de l'application

L'identifiant est `app.emojet.keyboard` (`applicationId` dans `app/build.gradle.kts`).
Il doit être **unique sur tout le Play Store** et **ne pourra plus jamais changer** après le premier envoi.

- Si la Play Console l'accepte au premier import (étape 6), gardez-le.
- Si elle répond « Le nom de package est déjà utilisé », changez `applicationId`
  (par exemple `com.votrenom.emojet`), reconstruisez le bundle (étape 2) et réimportez.
  Inutile de toucher à `namespace` : il ne concerne que le code.

---

## Étape 2 — Construire le bundle signé (sur votre ordinateur)

Google Play exige un **Android App Bundle (.aab)** signé avec votre **clé d'importation**.
Google re-signe ensuite l'application avec sa propre clé (« Play App Signing », obligatoire).

**La clé d'importation** est le fichier `upload-keystore.jks` (alias `key0`, le nom par défaut) créé dans Android Studio, avec son
mot de passe. Gardez les deux à deux endroits sûrs, hors du dossier du projet.
*(Après le premier envoi, signez toujours avec cette même clé : une autre serait refusée par Google.)*

**Avec Android Studio** : **Build › Generate Signed App Bundle or APK… › Android App Bundle**, choisissez la clé,
puis **release** et **Create**. Le fichier est créé dans `app/release/app-release.aab`.

**En ligne de commande** :

1. Récupérez le projet : `git clone https://github.com/regginight/emojet.git` puis `cd emojet`.
2. Créez à la racine un fichier `keystore.properties` (ignoré par git, **ne le publiez jamais**) :
   ```properties
   storeFile=/chemin/complet/vers/upload-keystore.jks
   storePassword=le_mot_de_passe
   keyAlias=key0
   keyPassword=le_mot_de_passe
   ```
3. Construisez (Android Studio installe le SDK ; en ligne de commande il faut JDK 21 + SDK Android) :
   ```bash
   ./gradlew clean testDebugUnitTest lintDebug bundleRelease
   ```
   Résultat : `app/build/outputs/bundle/release/app-release.aab` (≈ 5 Mo).
4. Vérifiez la signature : `jarsigner -verify app/build/outputs/bundle/release/app-release.aab`
   doit afficher `jar verified.`

> Envoyez directement la **dernière version** (voir `versionName` / `versionCode` dans
> `app/build.gradle.kts`) : inutile de publier les anciennes. Le bundle `Emojet-1.0.0.aab`
> est signé avec une ancienne clé abandonnée : ne l'envoyez pas. **À chaque nouvelle version**, augmentez `versionCode`
> et `versionName`, sinon la Play Console refuse l'envoi.

---

## Étape 3 — Mettre la politique de confidentialité en ligne

La politique est publiée avec GitHub Pages directement depuis ce dépôt (`regginight/emojet`),
à partir du dossier `docs/`, qui ne contient QUE la politique (`index.html`, sa copie
`privacy-policy.html` et `.nojekyll`). Le code, le README et cette documentation ne sont pas publiés.

1. Une seule fois : sur GitHub, ouvrez `regginight/emojet` › **Settings › Pages** ›
   **Source : Deploy from a branch** › **Branch : `main`**, dossier **`/docs`** › **Save**.
   *(Le dépôt est public : GitHub Pages est donc gratuit. Si vous le repassez en privé, Pages exige un abonnement GitHub Pro, sinon la politique ne sera plus en ligne.)*
2. Après 1 à 2 minutes, la page est disponible à :
   **https://regginight.github.io/emojet/**
3. Ouvrez-la dans un navigateur pour vérifier, puis collez cette URL dans la Play Console (étape 5.1).

⚠️ Ne mettez rien d'autre dans `docs/` : tout ce qui s'y trouve devient public.
Pour modifier la politique, éditez `docs/index.html` et `docs/privacy-policy.html` (identiques),
ainsi que le texte `privacy_body` des fichiers `strings.xml`.

---

## Étape 4 — Créer l'application dans la Play Console

1. https://play.google.com/console → **Créer une application**.
2. Remplissez :
   - **Nom** : `Emojet – Clavier emoji`
   - **Langue par défaut** : Français – fr-FR
   - **Application ou jeu** : Application
   - **Sans frais ou payante** : Sans frais *(irréversible : une appli gratuite ne peut pas devenir payante)*
   - Cochez les déclarations (règles du programme, lois d'exportation américaines).
3. **Créer l'application**.

---

## Étape 5 — Remplir « Configurer votre application » (tableau de bord)

Chaque section ci-dessous apparaît dans **Tableau de bord › Configurer votre application**.
Les réponses correspondent exactement au code de ce projet.

### 5.1 Règles relatives aux applications › Politique de confidentialité
Collez l'URL de l'étape 3.

### 5.2 Accès aux applications
**Toutes les fonctionnalités sont disponibles sans restriction d'accès** (pas de compte, pas de connexion).

### 5.3 Annonces
**Non, mon application ne contient pas d'annonces.**

### 5.4 Classification du contenu
- Catégorie : **Toutes les autres catégories d'applications** (ou « Utilitaires, productivité, communication »).
- Questions sur la violence, la sexualité, le langage, les substances : **Non** partout.
- « Les utilisateurs peuvent-ils interagir ou échanger du contenu ? » : **Non** (le clavier ne transmet rien ; c'est l'application de messagerie qui le fait).
- « L'application partage-t-elle la position ? » : **Non**. « Achats numériques ? » : **Non**.
- Résultat attendu : **PEGI 3 / Tout public**.

### 5.5 Public cible
- Tranches d'âge : **13-15, 16-17, 18 et plus** (recommandé : ne pas cocher les moins de 13 ans pour
  éviter les exigences « Familles », même si l'application est inoffensive).
- « Pourrait-elle attirer involontairement les enfants ? » : **Non**.

### 5.6 Application d'actualités
**Non.**

### 5.7 Sécurité des données (Data safety)
| Question | Réponse |
|---|---|
| Votre application collecte-t-elle ou partage-t-elle des types de données utilisateur obligatoires ? | **Non** |
| *(si demandé)* Toutes les données sont-elles chiffrées en transit ? | Sans objet — aucune donnée transmise |
| *(si demandé)* Les utilisateurs peuvent-ils demander la suppression ? | Les données restent sur l'appareil ; « Effacer les emojis récents » dans les Paramètres, ou désinstallation |

Justification technique (à garder pour vous en cas de contrôle) : l'application ne déclare
**aucune permission** (pas d'`INTERNET`), ne contient **aucun SDK tiers** de collecte, et les seules
données persistées (réglages, emojis récents et créés, mots ajoutés, textes épinglés) restent sur l'appareil. Selon la définition de Google,
des données qui ne quittent pas l'appareil ne sont pas « collectées ».

### 5.8 Applications gouvernementales / financières / santé
**Non** partout.

### 5.9 Catégorie et coordonnées (Présence sur le Play Store › Paramètres)
- Catégorie : **Outils** (ou **Communication**).
- E-mail : votre adresse de contact. Site web : facultatif.

### 5.10 Fiche principale du Play Store
Tout est prêt dans le dossier `store/` :

| Champ | Fichier |
|---|---|
| Nom, descriptions courte et complète | `store/listing/fr-FR.md` (et `en-US.md` pour la traduction anglaise) |
| Icône 512 × 512 | `store/icon-512.png` |
| Image de présentation 1024 × 500 | `store/feature-graphic-1024x500.png` |
| Captures téléphone (2 à 8 ; 8 par langue) | `store/screenshots/fr/*.png` |

Pour ajouter les autres langues : **Fiche principale › Gérer les traductions › Ajouter vos propres traductions**, puis cochez :

| Langue dans la console | Textes | Captures | Bannière |
|---|---|---|---|
| Anglais (États-Unis) – en-US | `store/listing/en-US.md` | `store/screenshots/en/` | `store/feature-graphic-1024x500-en.png` |
| Allemand – de-DE | `store/listing/de-DE.md` | `store/screenshots/de/` | `…-de.png` |
| Espagnol (Espagne) – es-ES | `store/listing/es-ES.md` | `store/screenshots/es/` | `…-es.png` |
| Italien – it-IT | `store/listing/it-IT.md` | `store/screenshots/it/` | `…-it.png` |
| Portugais (Brésil) – pt-BR | `store/listing/pt-BR.md` | `store/screenshots/pt/` | `…-pt.png` |
| Néerlandais – nl-NL | `store/listing/nl-NL.md` | `store/screenshots/nl/` | `…-nl.png` |

Les notes de version des 7 langues se collent en une fois : `store/listing/notes-de-version.txt` (gardez seulement les
langues ajoutées à la fiche).

> 📸 Google recommande aussi au moins une **vraie** capture prise sur téléphone. Une fois l'application
> installée, faites une capture (Marche/Arrêt + Volume bas) pendant une rafale dans une messagerie
> et ajoutez-la en première position : c'est la plus convaincante.

---

## Étape 6 — Test fermé (obligatoire pour les nouveaux comptes personnels)

Depuis novembre 2023, un compte personnel créé récemment doit faire tester l'application par
**au moins 12 testeurs, inscrits en continu pendant au moins 14 jours**, avant de pouvoir demander
l'accès à la production. *(Vérifiez le nombre exact affiché dans votre Play Console : Google l'a déjà ajusté.)*

1. **Tests › Test fermé › Créer un canal** (ou utiliser « Alpha »).
2. **Testeurs** : créez une liste d'adresses Gmail (amis, famille, collègues — 12 minimum).
3. **Créer une version** :
   - Acceptez **Play App Signing** (« Utiliser la clé de signature générée par Google »).
   - Importez `app-release.aab`.
   - Notes de version : copiez celles de `store/listing/fr-FR.md`.
4. **Examiner la version › Lancer le déploiement**.
5. Envoyez le **lien d'inscription** (onglet Testeurs) à vos testeurs : chacun doit cliquer
   « Devenir testeur » puis installer l'application depuis le Play Store.
6. Attendez 14 jours avec ≥ 12 testeurs inscrits. Demandez-leur d'utiliser vraiment le clavier.
7. **Tableau de bord › Demander l'accès à la production** : répondez au questionnaire
   (comment avez-vous recruté les testeurs, quels retours, quels changements…).

> Le premier examen par Google prend généralement de **quelques heures à 7 jours**.

---

## Étape 7 — Publication en production

1. **Production › Créer une version** → réutilisez le même `.aab` (ou une version plus récente).
2. **Pays et régions** : ajoutez tous les pays (ou seulement la francophonie).
3. **Examiner › Lancer le déploiement en production** (vous pouvez commencer à 20 % des utilisateurs).
4. Après validation par Google, l'application est visible sur le Play Store. 🎉

---

## Étape 8 — Publier une mise à jour

1. Modifiez le code, puis dans `app/build.gradle.kts` :
   ```kotlin
   versionCode = 14          // toujours +1 par rapport au dernier envoi
   versionName = "3.3.2"
   ```
2. `./gradlew clean testDebugUnitTest lintDebug bundleRelease`
3. Play Console › Production › **Créer une version** › importez le nouvel `.aab`.

### Obligation annuelle : le niveau d'API cible
Google impose chaque année (fin août) de cibler une version récente d'Android.
Ce projet cible **API 36 (Android 16)**, exigé pour les nouvelles applications depuis août 2026.
Avant **août 2027**, passez `targetSdk = 37` dans `app/build.gradle.kts`, testez sur un appareil
Android 17, puis publiez une mise à jour.

---

## Problèmes fréquents

| Message | Solution |
|---|---|
| « Le nom de package est déjà utilisé » | Changez `applicationId` (étape 1). |
| « Vous devez utiliser un code de version différent » | Augmentez `versionCode`. |
| « Votre APK ou Android App Bundle doit être signé » | `keystore.properties` absent : relancez l'étape 2. |
| « Clé d'importation incorrecte » | Vous avez signé avec une autre clé : utilisez le `.jks` d'origine, ou demandez une réinitialisation de la clé d'importation (Play Console › Intégrité de l'application). |
| Refus « Politique relative aux claviers / données personnelles » | Vérifiez que la politique est en ligne, que la Sécurité des données dit « Aucune donnée collectée », et répondez au refus en précisant que l'application n'a pas la permission INTERNET. |
| « Votre application cible un niveau d'API trop ancien » | Voir « Obligation annuelle » ci-dessus. |
