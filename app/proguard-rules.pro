# Règles R8 pour EmojiRafale.
# Le service de saisie, les activités et les vues personnalisées sont référencés
# depuis le manifeste et les XML : AGP génère automatiquement les règles « keep »
# correspondantes (aapt_rules). Rien de plus n'est nécessaire ici.

# Conserver les numéros de ligne dans les rapports de plantage de la Play Console,
# tout en masquant le nom des fichiers sources.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
