# Historique des versions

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
