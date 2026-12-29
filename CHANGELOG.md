# Historique des versions

## 3.3.1 (versionCode 13) — en préparation
- **Nouveau logo** : icône de l'application, icône à thème (Android 13+) et icône du Play Store.
- Logo et visuels de promotion dans `store/marque` (`node scripts/generate_brand.js`).

## 3.3.0 (versionCode 12) — 29 décembre 2026
- **Emojet en 7 langues** : menus, aide et politique de confidentialité en allemand, espagnol, italien, portugais
  (Brésil) et néerlandais, en plus du français et de l'anglais.
- **Écrire en portugais et en néerlandais** : suggestions, correction, écriture en glissant.
- Recherche d'emojis et emoji proposé pour chaque mot dans la langue du clavier.
- Accents rangés selon la langue (« ã » d'abord en portugais), « ß » par appui long sur « s » en allemand.
- Android 13 et plus : la langue d'Emojet peut se choisir dans les réglages du téléphone.
- Plus d'emoji proposé d'office pour une origine, une religion, un handicap ou une maladie.
- Fiche Play Store, captures et bannières dans les 7 langues.

## 3.2.0 (versionCode 11) — 29 décembre 2026
- **Message secret** : votre texte devient une suite d'emojis, que seul Emojet sait relire. Avec une clé faite de
  4 à 8 emojis, il est chiffré (AES-256) ; sans clé, c'est un jeu, lisible par tout Emojet.
- **Bouton ✨** : la Fresque, le message secret et les styles d'écriture au même endroit (il remplace « Aa » et le pinceau).
- Toujours aucune permission : tout se calcule sur le téléphone.

## 3.1.0 (versionCode 10) — 29 décembre 2026
- **Fresque d'emojis** (bouton pinceau) : dessinez au doigt avec vos emojis, dans le clavier.
- **Mot géant** : tapez « mdr », touchez le pinceau, et il s'écrit en lettres géantes faites d'emojis.
- 8 modèles (cœur, smiley, étoile, fantôme, chat, fleur, gâteau, fusée), à repeindre avec n'importe quel emoji.
- Le résultat est du texte ordinaire : aucune image, aucune permission.

## 3.0.1 (versionCode 9) — 22 décembre 2026
- La barre des 3 boutons d'Android ne recouvre plus la dernière rangée du clavier dans les applications en
  plein écran (YouTube…), ni après une rotation ou un changement de réglage.

## 3.0.0 (versionCode 8) — 22 décembre 2026
- **Écrire en glissant** : tracez un mot de lettre en lettre ; ses autres lectures sont proposées juste après.
- **Un emoji pour chaque mot** : « pizza » propose 🍕, avec rafale par appui long.
- **Gestes** : glisser sur Espace déplace le curseur ; glisser à gauche depuis Effacer retire les mots un à un
  (une rafale d'emojis d'un coup), revenir à droite les rétablit.
- **Outils et presse-papiers** : tout sélectionner, couper, copier, coller, textes récents (une heure, en mémoire
  seulement) et textes épinglés.
- **Dictée** par le service vocal du téléphone, s'il est activé.
- **Mode une main**, à droite ou à gauche.
- **Pavé numérique** pour les nombres, téléphones et dates ; « @ », « / » et « .com » dans les adresses.
- **Allemand, espagnol, italien** : suggestions, correction et glissement ; clavier espagnol avec « ñ ».
- « Astuces et gestes » dans les Paramètres. Toujours aucune permission.

## 2.2.0 (versionCode 7) — 22 décembre 2026
- **Correction automatique** sur Espace ou une ponctuation : « etait » → était, « bonjuor » → bonjour.
  - Le mot qui sera écrit est annoncé au centre de la barre de suggestions.
  - Effacer juste après rend le mot d'origine, qui n'est alors plus corrigé.
  - Prudente : ne touche ni aux mots connus ou ajoutés, ni aux sigles, ni aux noms en milieu de phrase,
    ni aux cas ambigus. Désactivable dans les Paramètres.

## 2.1.0 (versionCode 6) — 22 décembre 2026
- **Suggestions de mots** : trois propositions au-dessus des lettres, en français et en anglais.
  - Fin du mot (« bonj » → bonjour), accents et apostrophes (« etait » → était, « jai » → j'ai),
    fautes de frappe (« bonjuor » → bonjour), mot suivant (« joyeux » → anniversaire).
  - Espace ajoutée après le mot choisi, et retirée avant une virgule ou un point.
  - « ＋ mot » ajoute un mot inconnu à « Mes mots » (Paramètres). Rien n'est appris automatiquement.
  - Absentes des mots de passe, adresses et champs qui n'en veulent pas ; désactivables.
- Tout fonctionne hors ligne ; toujours aucune permission.

## 2.0.0 (versionCode 5) — 22 décembre 2026
- **Créez vos propres emojis** : bouton « ＋ Créer » dans le panneau emoji, onglet 🎨 « Mes emojis ».
  - Atelier : 13 formes, couleur libre, 15 regards, 14 bouches, sourcils, 17 accessoires, dessin au
    doigt (gomme, annuler), photo dans la forme choisie, texte court, bouton 🎲 « Au hasard ».
  - Un emoji créé n'existe pas dans Unicode : il est envoyé comme IMAGE (sticker si l'application
    annonce ce format). La rafale envoie une seule image contenant tous les exemplaires (900 au plus).
    Si l'application n'accepte pas les images : partager ou copier.
  - Galerie : modifier, dupliquer, partager, supprimer.
- **Rafale bien au-delà de 100** : 1 000 emojis par appui par défaut, réglable jusqu'à « Sans limite » ;
  mode turbo passé 100 emojis (1 000 emojis en moins de 30 s).
- **Personnaliser l'apparence**, avec aperçu en direct : fond d'écran (photo, 12 dégradés, 5 motifs,
  couleur), 13 thèmes, couleurs libres, 13 polices de touches, taille et gras, forme, opacité, espacement
  et arrondi des touches, taille des emojis, texte de la barre d'espace.
- **Style d'écriture** (bouton « Aa ») : 𝗴𝗿𝗮𝘀, 𝘪𝘵𝘢𝘭𝘪𝘲𝘶𝘦, 𝓼𝓬𝓻𝓲𝓹𝓽, ⓑⓤⓛⓛⓔⓢ… 14 styles, désactivés d'office dans
  les mots de passe et les adresses.
- Bouton ⚙ Paramètres aussi dans le panneau emoji ; rangée de chiffres, durée d'appui des accents et
  volume du son réglables.
- Toujours aucune permission.

## 1.3.0 (versionCode 4)
- **Teinte par emoji** : glisser vers le haut sur une main ou une personne ouvre une bulle avec
  ses 6 teintes. Toucher une teinte l'écrit, la maintenir lance la rafale ; la teinte est
  retenue pour CET emoji (dans le panneau, la barre rapide et la recherche). Toucher à côté
  referme la bulle sans rien écrire. Avec TalkBack : action « Choisir la teinte de peau ».
- **La grille d'emojis défile désormais de côté** (comme sur iPhone), pour laisser le
  glissement vers le haut libre ; une demi-colonne dépasse à droite pour le signaler.
- Le bouton ✋ (et le réglage) reste la teinte pour TOUS les emojis : le choisir efface les
  teintes choisies emoji par emoji.

## 1.2.0 (versionCode 3)
- **Teintes de peau** : bouton ✋ à droite du titre du panneau emoji (ou Paramètres ›
  « Teinte de peau des emojis ») : jaune par défaut, claire, moyennement claire, intermédiaire,
  moyennement foncée, foncée.
  - Un seul choix pour tout le clavier (l'appui long restant réservé à la rafale) : 129 emojis
    concernés (mains, personnes, métiers, sports, couples…), dans le panneau, la barre rapide
    et les résultats de recherche — rafale comprise.
  - Liste des emojis teintables générée depuis Unicode CLDR (scripts/generate_skin_tones.py).
  - Si le téléphone ne sait pas afficher une variante teintée, l'emoji de base est conservé.
- Recherche : « pouce » propose 👍 avant 👎.

## 1.1.0 (versionCode 2)
- **Recherche d'emoji par mot-clé** : touche 🔍 en tête des onglets du panneau emoji.
  - En français et en anglais (« chat », « cœur », « mdr », « cat », « lol »…), sans tenir compte
    des accents ni des majuscules ; plusieurs mots possibles (« rire larmes »), début de mot suffisant.
  - Les 1 414 emojis ont un nom et des mots-clés (données Unicode CLDR 49, licence Unicode-3.0).
  - Résultats classés par pertinence, vos emojis récents en premier à pertinence égale.
  - La rafale fonctionne aussi sur les résultats (appui long).
  - Recherche 100 % locale : rien n'est envoyé ni enregistré.

## 1.0.0 (versionCode 1) — 20 décembre 2026
Première version.
- Rafale d'emojis par appui long (délai, vitesse, accélération, limite de sécurité, compteur, vibration).
- Panneau de ~1 000 emojis en 9 catégories + emojis récents ; barre rapide au-dessus des lettres.
- Clavier AZERTY / QWERTY / QWERTZ, accents par appui long, 2 pages de symboles.
- Majuscule automatique, verrouillage majuscule, double espace = point.
- Effacement par graphème (emojis composés, drapeaux) avec répétition.
- Touche Entrée contextuelle, thèmes clair / sombre / système, hauteur des touches réglable.
- Accessibilité TalkBack.
- Aucune permission, aucune collecte de données.
