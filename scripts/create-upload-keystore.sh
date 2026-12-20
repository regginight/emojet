#!/usr/bin/env bash
# Crée la clé d'importation (upload key) utilisée pour signer les envois au Play Store
# et le fichier keystore.properties lu par app/build.gradle.kts.
#
# Usage : ./scripts/create-upload-keystore.sh
#
# ⚠️  SAUVEGARDEZ le fichier .jks ET les mots de passe hors de l'ordinateur
#     (gestionnaire de mots de passe + clé USB). Ils ne sont JAMAIS envoyés sur git.
#     Avec « Play App Signing » (obligatoire), une clé d'importation perdue peut être
#     réinitialisée via le support Google, mais cela prend plusieurs jours.
set -euo pipefail
cd "$(dirname "$0")/.."

KEYSTORE="upload-keystore.jks"
ALIAS="upload"

if [[ -f "$KEYSTORE" ]]; then
  echo "Le fichier $KEYSTORE existe déjà : abandon pour ne pas l'écraser." >&2
  exit 1
fi

read -r -s -p "Mot de passe de la clé (6 caractères minimum) : " PASS; echo
read -r -s -p "Confirmez le mot de passe : " PASS2; echo
[[ "$PASS" == "$PASS2" ]] || { echo "Les mots de passe diffèrent." >&2; exit 1; }
[[ ${#PASS} -ge 6 ]] || { echo "Mot de passe trop court." >&2; exit 1; }
read -r -p "Votre nom ou celui de votre entreprise (ex. Jean Dupont) : " CN

keytool -genkeypair -v \
  -keystore "$KEYSTORE" -storetype PKCS12 \
  -alias "$ALIAS" -keyalg RSA -keysize 4096 -validity 10000 \
  -storepass "$PASS" -keypass "$PASS" \
  -dname "CN=${CN}"

cat > keystore.properties <<PROPS
storeFile=$KEYSTORE
storePassword=$PASS
keyAlias=$ALIAS
keyPassword=$PASS
PROPS
chmod 600 keystore.properties "$KEYSTORE"

echo
echo "✅ Clé créée : $KEYSTORE  (alias : $ALIAS)"
echo "✅ keystore.properties créé (ignoré par git)."
echo "➡️  Construisez maintenant le bundle : ./gradlew bundleRelease"
