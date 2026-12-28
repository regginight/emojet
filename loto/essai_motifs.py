"""Essai : modèle par rang avec forme des combinaisons, comparé à la méthode de la page sur des tirages non vus.

Résultat (décembre 2026) : gains mieux prévus, mais grilles choisies pas meilleures. Non retenu.
Même usage que analyse.py.

DOSSIER_CSV : fichiers décompressés de
https://www.fdj.fr/jeux-de-tirage/loto/historique et .../euromillions-my-million/historique
"""
import csv, glob, json, math, os, sys
import numpy as np

ABC = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

def num(x):
    x = (x or "").strip().replace(",", ".").replace(" ", "")
    try: return float(x)
    except ValueError: return 0.0

def date(s):
    s = s.strip()
    if "/" in s:
        d, m, y = s.split("/")
        return f"{int(y) + (2000 if len(y) == 2 else 0)}-{m}-{d}"
    return f"{s[:4]}-{s[4:6]}-{s[6:]}"

def load(root, kind):
    out = {}
    for f in glob.glob(os.path.join(root, "**", "*.csv"), recursive=True):
        b = os.path.basename(f)
        if b.startswith("euromillions") != (kind == "em"): continue
        with open(f, encoding="latin1") as h:
            rows = csv.reader(h, delimiter=";"); head = [c.strip() for c in next(rows)]
            for r in rows:
                if len(r) < 12: continue
                d = dict(zip(head, r)); g = lambda k: d.get(k, "")
                balls = [int(num(g(f"boule_{i}"))) for i in range(1, 6)]
                if kind == "em":
                    ex = [int(num(g("etoile_1"))), int(num(g("etoile_2")))]
                    s = "_Euro_Millions" if "rapport_du_rang1_Euro_Millions" in d else ""
                    w = [num(g(f"nombre_de_gagnant_au_rang{k}{s}_en_europe")) for k in range(1, 14)]
                    p = [num(g(f"rapport_du_rang{k}{s}")) for k in range(1, 14)]
                else:
                    ex = [int(num(g("numero_chance")))]
                    w = [num(g(f"nombre_de_gagnant_au_rang{k}")) for k in range(1, 10)]
                    p = [num(g(f"rapport_du_rang{k}")) for k in range(1, 10)]
                if min(balls) < 1 or min(ex) < 1: continue
                t = "g" if "grandloto" in b or "lotonoel" in b else "s" if "superloto" in b else "n"
                out[(date(g("date_de_tirage")), t)] = dict(d=date(g("date_de_tirage")), t=t, b=sorted(balls), e=sorted(ex), w=w, p=p)
    return [out[k] for k in sorted(out)]

def ridge(X, y, lam):
    X = np.column_stack([np.ones(len(X)), X]); P = np.eye(X.shape[1]) * lam; P[0, 0] = 0
    return np.linalg.solve(X.T @ X + P, X.T @ y)

def onehot(rows, key, n):
    X = np.zeros((len(rows), n))
    for i, r in enumerate(rows):
        for v in r[key]: X[i, v - 1] = 1
    return X

RANKS = {"loto": [(5, 1), (5, 0), (4, 1), (4, 0), (3, 1), (3, 0), (2, 1), (2, 0)],
         "em": [(5, 2), (5, 1), (5, 0), (4, 2), (4, 1), (4, 0), (3, 2), (2, 2), (3, 1), (3, 0), (1, 2), (2, 1), (2, 0)]}

def motifs(B):
    """Forme de la combinaison : suites, tout <=31, blocs bas et haut, terminaisons, dizaines."""
    B = np.sort(B, axis=1); d = np.diff(B, axis=1)
    rep = lambda M: 4 - (np.diff(np.sort(M, axis=1), axis=1) > 0).sum(1)
    return np.column_stack([(d == 1).sum(1), (B <= 31).all(1), (B <= 12).sum(1) ** 2, (B > 31).sum(1) ** 2, rep(B % 10), rep((B - 1) // 10)]).astype(float)

def design(B, E, nb, ne):
    n = len(B); X = np.zeros((n, nb + ne))
    for j in range(5): X[np.arange(n), B[:, j] - 1] = 1
    for j in range(E.shape[1]): X[np.arange(n), nb + E[:, j] - 1] = 1
    return np.hstack([X, motifs(B)])

def uniform(rng, n, nb, ne, pe):
    return np.argsort(rng.random((n, nb)), 1)[:, :5] + 1, np.argsort(rng.random((n, ne)), 1)[:, :pe] + 1

def learn(X, L, yr, lam, solid):
    """Un modèle ridge par rang : log(gain) selon les numéros sortis. Les rangs très rares réutilisent le rang solide le plus proche."""
    D = X - X.mean(0); W = []
    for k in range(L.shape[1]):
        if k in solid: W.append(None); continue
        t = L[:, k].copy(); ok = np.isfinite(t)
        for v in np.unique(yr): t[ok & (yr == v)] -= t[ok & (yr == v)].mean()
        A = X[ok].copy()
        for v in np.unique(yr[ok]): A[yr[ok] == v] -= A[yr[ok] == v].mean(0)
        W.append(np.linalg.solve(A.T @ A + np.diag(lam), A.T @ t[ok]))
    for k, src in solid.items(): W[k] = W[src]
    return np.array(W)

def best(W, val, P, ranks, nb, ne, pe, rng, n):
    """Tire n grilles parmi celles dont le gain moyen prévu est le plus haut (même algorithme que la page)."""
    B, E = uniform(rng, n * 10, nb, ne, pe); v = np.zeros(len(B)); R = 12
    for k in range(1, len(ranks)):
        b, e = ranks[k]; f = np.zeros(len(B))
        for _ in range(R):
            q = np.take_along_axis(B, np.argsort(rng.random(B.shape), 1), 1); r = np.take_along_axis(E, np.argsort(rng.random(E.shape), 1), 1)
            o = fill(rng, B, 5 - b, nb); u = fill(rng, E, pe - e, ne)
            D = np.hstack([q[:, :b], o]); d = np.hstack([r[:, :e], u])
            f += np.exp(design(D, d, nb, ne) @ W[k - 1])
        v += P[k] * val[k - 1] * f / R
    i = np.argsort(-v)[:n]; return B[i], E[i]

def fill(rng, G, k, n):
    """k numéros tirés hors de la grille G."""
    Z = rng.random((len(G), n)); np.put_along_axis(Z, G - 1, 9, 1)
    return np.argsort(Z, 1)[:, :k] + 1

def replay(B, E, DB, DE, Pay, ranks):
    """Gain réel moyen par rang quand la grille y tombe, sur les tirages donnés."""
    nb = max(B.max(), DB.max()) + 1; one = lambda M, n: np.eye(n)[M].sum(1)
    hb = one(B, nb) @ one(DB, nb).T; he = one(E, 13) @ one(DE, 13).T; out = []
    for k in range(1, len(ranks)):
        M = (hb == ranks[k][0]) & (he == ranks[k][1]); w = M.sum(0); ok = Pay[:, k] > 0
        out.append((w[ok] * Pay[ok, k]).sum() / max(1, w[ok].sum()))
    return np.array(out)

def main(root, dst):
    res = {}; C = math.comb
    for kind, nb, ne, pe, since in (("loto", 49, 10, 1, "2019-11-04"), ("em", 50, 12, 2, "2016-09-27")):
        D = load(root, kind); n = len(D); ranks = RANKS[kind]
        P = np.array([C(5, b) * C(nb - 5, 5 - b) * C(pe, e) * C(ne - pe, pe - e) / C(nb, 5) / C(ne, pe) for b, e in ranks])
        c = np.bincount(np.array([r["b"] for r in D]).ravel(), minlength=nb + 1)[1:]; e = n * 5 / nb
        stat = lambda z: ((z - e) ** 2).sum() / e * (nb - 1) / (nb - 5); rng = np.random.default_rng(1)
        sims = [stat(np.bincount(np.argsort(rng.random((n, nb)), 1)[:, :5].ravel(), minlength=nb)) for _ in range(1000)]
        pv = float(np.mean(np.array(sims) >= stat(c)))
        R = [r for r in D if r["d"] >= since and (kind == "em" or r["t"] == "n") and r["w"][len(ranks) - 1] > 0]
        B, E = np.array([r["b"] for r in R]), np.array([r["e"] for r in R]); Pay = np.array([r["p"] for r in R])[:, :len(ranks)]
        yr = np.array([int(r["d"][:4]) for r in R]); X = design(B, E, nb, ne)
        with np.errstate(divide="ignore"): L = np.where(Pay[:, 1:] > 0, np.log(Pay[:, 1:]), np.nan)
        solid = {0: 2, 1: 2} if kind == "loto" else {0: 4, 1: 4, 2: 4}
        lam = np.r_[np.full(nb + ne, 1.), np.full(6, 5.)]; old = np.r_[np.full(nb + ne, 1.), np.full(6, 1e9)]
        cut = int(len(R) * .7); T = slice(cut, None); W = learn(X[:cut], L[:cut], yr[:cut], lam, solid); V = learn(X[:cut], L[:cut], yr[:cut], old, solid)
        def score(W):
            out = []
            for k in range(L.shape[1]):
                p, t = X[T] @ W[k], L[T, k]; o = np.isfinite(t); out.append(round(float(np.corrcoef(p[o], t[o])[0, 1]), 3))
            return out
        r_new = score(W); print(kind, n, D[-1]["d"], "p", pv, "test", len(R) - cut); print("  corr sans motifs", score(V)); print("  corr avec motifs", r_new)
        val = np.array([np.median(Pay[:cut, k][Pay[:cut, k] > 0]) for k in range(1, len(ranks))])
        # ancienne méthode : numéros les moins populaires, additif
        lw, le = OLD[kind](R[:cut]); m = 4000; u = uniform(rng, m * 10, nb, ne, pe)
        so = lw[u[0] - 1].sum(1) + le[u[1] - 1].sum(1); i = np.argsort(so)[:m]
        strat = {"hasard": uniform(rng, m * 5, nb, ne, pe), "ancienne": (u[0][i], u[1][i]), "nouvelle": best(W, val, P, ranks, nb, ne, pe, rng, m)}
        rep = {}
        for s, (b, x) in strat.items():
            g = replay(b, x, B[T], E[T], Pay[T], ranks); rep[s] = g; k = [j for j in range(len(g)) if j not in solid]
            print("  ", s, "gain moyen par grille, rangs courants", round(float((P[1:] * g)[k].sum()), 4), np.round(g[k], 1))
        k = [j for j in range(len(ranks) - 1) if j not in solid]
        W = learn(X, L, yr, lam, solid); base = []
        rb, re_ = uniform(rng, 40000, nb, ne, pe); U = design(rb, re_, nb, ne); off = np.log(np.exp(-(U @ W.T)).mean(0))
        for j in range(L.shape[1]):
            t = L[-150:, j]; o = np.isfinite(t); base.append(round(float(np.exp(np.mean(t[o] - X[-150:][o] @ W[j] - off[j]))), 2))
        lw, le = OLD[kind](R)
        res[kind] = dict(n=n, first=D[0]["d"], last=D[-1]["d"], draws="".join("".join(ABC[v] for v in r["b"] + r["e"]) for r in D), pv=round(pv, 3),
                         lw=np.round(lw, 3).tolist(), le=np.round(le, 3).tolist(), nm=len(R), nt=len(R) - cut, corr=r_new,
                         W=np.round(W, 3).tolist(), off=np.round(off, 3).tolist(), base=base,
                         rep={s: round(float((P[1:] * g)[k].sum()), 3) for s, g in rep.items()})
        print("  base", base, "rep", res[kind]["rep"], "motifs rang", np.round(W[2 if kind == "loto" else 4][-6:], 3))
        if kind == "loto":
            for t in "sg":
                Q = [r for r in D if r["t"] == t and r["d"] >= "2017-10" and r["w"][7] > 0 and r["p"][8] <= (3.01 if t == "s" else 5.01)]
                if t == "g": Q = [r for r in D if r["t"] == t]
                Z = design(np.array([r["b"] for r in Q]), np.array([r["e"] for r in Q]), nb, ne) @ W.T; a = b_ = 0
                SHR = {"s": [.0638, .0208, .0936, .0447, .2012, .1252, .4507], "g": [.0506, .0309, .1114, .0532, .2395, .1118, .4026]}[t]
                y = np.array([[np.log(r["w"][k + 1] / P[k + 1]) if r["w"][k + 1] > 200 else np.nan for k in range(7)] for r in Q])
                y = y - np.nanmean(y[:, 3:], 1)[:, None]; z = -Z; z = z - z[:, 3:].mean(1)[:, None]; o = np.isfinite(y[:, 3:])
                sl = (z[:, 3:][o] * (y[:, 3:] - np.nanmean(y[:, 3:], 0))[o]).sum() / (z[:, 3:][o] ** 2).sum(); print("  amortissement", t, len(Q), round(float(sl), 2))
                res["d" + t] = round(float(sl), 2)
    json.dump(res, open(dst, "w"), separators=(",", ":"))

def old_loto(R):
    W = np.array([r["w"] for r in R]); return old_fit(R, 49, 10, np.log((W[:, 4] + W[:, 5]) / (W[:, 6] + W[:, 7])), np.log((W[:, 0] + W[:, 2] + W[:, 4] + W[:, 6]) / (W[:, 1] + W[:, 3] + W[:, 5] + W[:, 7])))
def old_em(R):
    W = np.array([r["w"] for r in R]); return old_fit(R, 50, 12, np.log((W[:, 6] + W[:, 8] + W[:, 9]) / (W[:, 7] + W[:, 11] + W[:, 12])), np.log(W[:, 7] / W[:, 12]))
def old_fit(R, nb, ne, y, z):
    """Popularité de chaque numéro, seule : version de Noël, gardée comme référence et pour la carte de la page."""
    a = ridge(onehot(R, "b", nb), y, 1.)[1:]; b = ridge(onehot(R, "e", ne), z, 1.)[1:]; return (a - a.mean()) * 5, b - b.mean()
OLD = {"loto": old_loto, "em": old_em}

main(sys.argv[1], sys.argv[2])
