# Grilles de Noël

Page web autonome (`index.html`) : grilles peu jouées, probabilités, système réducteur, vérification.
Elle **ne prédit pas** les tirages ; elle maximise le gain attendu si une grille sort.

Reconstruire : télécharger et décompresser les historiques FDJ dans un dossier, puis

    python3 -I analyse.py DOSSIER_CSV donnees.json
    python3 -c "p=open('modele.html').read(); open('index.html','w').write(p.replace('/*DATA*/', open('donnees.json').read()))"
