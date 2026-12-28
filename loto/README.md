# Grilles de loto

Page web autonome (`index.html`) : comparaison des prochains tirages, grilles peu jouées, probabilités, système réducteur, vérification.
Elle **ne prédit pas** les tirages ; elle maximise le gain attendu si une grille sort.

Reconstruire : télécharger et décompresser les historiques FDJ dans un dossier, y ajouter
`grandloto_manuel.csv` tant que la FDJ n'a pas publié le Grand Loto du 25/12/2026, puis

    python3 -I analyse.py DOSSIER_CSV donnees.json
    python3 -I essai_motifs.py DOSSIER_CSV essai.json
    python3 -c "import json; d=json.load(open('donnees.json')); n=json.load(open('essai.json')); [d[k].update(rep=n[k]['rep']) for k in ('loto','em')]; json.dump(d,open('donnees.json','w'),separators=(',',':'))"
    python3 -c "p=open('modele.html').read(); open('index.html','w').write(p.replace('/*DATA*/', open('donnees.json').read()))"

`essai_motifs.py` compare aussi un modèle plus riche (suites, blocs) : il prévoit mieux les gains
mais ne choisit pas de meilleures grilles, donc la page ne l'utilise pas.

Jackpots annoncés et tirages spéciaux : constantes `SPEC` et `ANN` de `modele.html`.
Les règles du Loto changent le 4 octobre 2027 (prix, gains) : la page sera alors à revoir.
