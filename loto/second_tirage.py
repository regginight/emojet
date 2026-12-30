"""2nd tirage du Loto : effet de la popularité, puis trois grilles optimisées ensemble.

Usage : python3 -I second_tirage.py DOSSIER_CSV donnees.json JACKPOT_M GRILLES_M
Modèle appris sur les 70 % de tirages anciens, gains réels mesurés sur les 30 % récents.
"""
import csv, glob, json, math, sys
import numpy as np
C = math.comb; num = lambda x: float((x or "0").strip().replace(",", ".").replace(" ", "") or 0)
f = glob.glob(sys.argv[1] + "/**/loto_201911.csv", recursive=True)[0]
L = [r for r in csv.DictReader(open(f, encoding="latin1"), delimiter=";")][::-1]
one = lambda M, n: np.eye(n + 1, dtype=np.float32)[M].sum(1)
A = np.array([[int(num(r[f"boule_{i}"])) for i in range(1, 6)] for r in L]); ch = np.array([int(num(r["numero_chance"])) for r in L])
B = np.array([[int(num(r[f"boule_{i}_second_tirage"])) for i in range(1, 6)] for r in L])
w = np.array([[num(r[f"nombre_de_gagnant_au_rang{i}"]) for i in range(1, 10)] for r in L]); G1 = np.array([[num(r[f"rapport_du_rang{i}"]) for i in range(1, 10)] for r in L])
G2 = np.array([[num(r[f"rapport_du_rang{i}_second_tirage"]) for i in range(1, 5)] for r in L])
y = np.log((w[:, 4] + w[:, 5]) / (w[:, 6] + w[:, 7])); cut = int(len(L) * .7)
def fit(n):
    X = one(A[:n], 49)[:, 1:]; X = X - X.mean(0); b = np.linalg.solve(X.T @ X + np.eye(49), X.T @ (y[:n] - y[:n].mean())); return 5 * (b - b.mean())
rng = np.random.default_rng(3); lw = fit(cut); U = np.argsort(rng.random((60000, 49)), 1)[:, :5] + 1
s = lw[U - 1].sum(1); sel = {"hasard": U[:15000], "peu jouées": U[np.argsort(s)[:3000]]}
P2 = [C(5, b) * C(44, 5 - b) / C(49, 5) for b in (5, 4, 3, 2)]
for k, g in sel.items():
    H1, H2 = (one(g, 49) @ one(D[cut:], 49).T for D in (A, B)); av = lambda H, G, m: ((H == m).sum(0) * G).sum() / (H == m).sum()
    e = [av(H2, G2[cut:, j], 5 - j) for j in (1, 2)]
    m1 = sum(P2[j] * .9 * av(H1, G1[cut:, r], 5 - j) + P2[j] * .1 * av(H1, G1[cut:, q], 5 - j) for j, r, q in ((1, 3, 2), (2, 5, 4), (3, 7, 6)))
    print(f"{k:12s} 2nd tirage : 4 bons {e[0]:.0f} €, 3 bons {e[1]:.1f} €, retour {P2[0]*1e5+P2[1]*e[0]+P2[2]*e[1]+P2[3]*3:.3f} € pour 0,80 € | Loto hors rangs 1, 2, 9 et codes : {m1:.3f} €")
X = lw[B[:, :] - 1].sum(1)
print("pentes (rang 2, rang 3), apprentissage seul :", [round(float(np.polyfit(X[:cut], np.log(G2[:cut, j]), 1)[0]), 3) for j in (1, 2)])
print("corrélation hors échantillon :", [round(float(np.corrcoef(X[cut:], np.log(G2[cut:, j]))[0, 1]), 3) for j in (1, 2)])
lw = fit(len(L)); X = lw[B - 1].sum(1); print("pentes et bases, tous tirages :", [[round(float(a), 3), round(float(np.exp(b)), 1)] for a, b in (np.polyfit(X[-300:], np.log(G2[-300:, j]), 1) for j in (1, 2))])
# chance d'au moins un gain pour 3 grilles : numéros et Chance distincts ou non (calcul par simulation, tirages communs)
n = 400000; D = np.argsort(rng.random((n, 49)), 1)[:, :5] + 1; O = one(D, 49); c = rng.integers(1, 11, n); D2 = one(np.argsort(rng.random((n, 49)), 1)[:, :5] + 1, 49)
for nom, g, e in (("séparées", [[1,2,3,4,5],[6,7,8,9,10],[11,12,13,14,15]], [1,2,3]), ("2 numéros communs", [[1,2,3,4,5],[1,2,6,7,8],[1,2,9,10,11]], [1,2,3]), ("même Chance", [[1,2,3,4,5],[6,7,8,9,10],[11,12,13,14,15]], [1,1,1])):
    a = np.zeros(n, bool); b = np.zeros(n, bool)
    for q, z in zip(g, e): a |= (O[:, q].sum(1) >= 2) | (c == z); b |= D2[:, q].sum(1) >= 2
    print(f"{nom:18s} au moins un gain : {a.mean():.3f} sans, {(a|b).mean():.3f} avec 2nd tirage")
# effet réel de la popularité d'une grille / effet prévu par la formule additive de la page
h = json.load(open(sys.argv[2])); el = h["loto"]["el"]; a, b = sel["hasard"], sel["peu jouées"]; lt = fit(cut); dS = lt[b - 1].sum(1).mean() - lt[a - 1].sum(1).mean(); out = []
for M, G, j, m, p in ((A, G1, 3, 4, el[2][0]), (A, G1, 5, 3, el[4][0]), (A, G1, 7, 2, el[6][0]), (B, G2, 1, 4, -1.04), (B, G2, 2, 3, -.86)):
    v = [((lambda H: ((H == m).sum(0) * G[cut:, j]).sum() / (H == m).sum())(one(g, 49) @ one(M[cut:], 49).T)) for g in (a, b)]; out.append(math.log(v[1] / v[0]) / (p * dS * m / 5))
print("part réelle de l'effet prévu (4, 3, 2 bons ; 2nd : 4, 3) :", np.round(out, 2))
