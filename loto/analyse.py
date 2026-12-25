"""Analyse des historiques officiels FDJ. Usage : python3 -I analyse.py DOSSIER_CSV sortie.json

DOSSIER_CSV : fichiers décompressés de
https://www.fdj.fr/jeux-de-tirage/loto/historique et .../euromillions-my-million/historique
"""
import csv, glob, json, math, os, sys
from collections import defaultdict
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

def main(root, dst):
    res = {}
    for kind, nb, ne, since in (("loto", 49, 10, "2019-11-04"), ("em", 50, 12, "2016-09-27")):
        D = load(root, kind)
        print(kind, len(D), D[0]["d"], D[-1]["d"], "max extra", max(max(r["e"]) for r in D))
        c = np.zeros(nb)
        for r in D:
            for b in r["b"]: c[b - 1] += 1
        n = len(D); e = n * 5 / nb
        chi = ((c - e) ** 2).sum() / e * (nb - 1) / (nb - 5)  # variance corrigée : tirage sans remise
        rng = np.random.default_rng(1); sims = []
        for _ in range(4000):
            z = np.bincount(np.argsort(rng.random((n, nb)), axis=1)[:, :5].ravel(), minlength=nb) if _ < 1000 else None
            if z is None: break
            sims.append(((z - e) ** 2).sum() / e * (nb - 1) / (nb - 5))
        pv = float(np.mean(np.array(sims) >= chi))
        print("  chi2", chi, "ddl", nb - 1, "p", pv)
        # popularité : rapport (3 bons)/(2 bons), indépendant du nombre de joueurs
        R = [r for r in D if r["d"] >= since and (kind == "em" or r["t"] == "n")]
        W = np.array([r["w"] for r in R])
        if kind == "loto": ok = (W[:, 7] > 0) & (W[:, 6] > 0) & (W[:, 5] > 0) & (W[:, 4] > 0)
        else: ok = (W[:, 12] > 0) & (W[:, 11] > 0) & (W[:, 7] > 0) & (W[:, 8] > 0) & (W[:, 9] > 0)
        R = [r for r, o in zip(R, ok) if o]; W = W[ok]; Pay = np.array([r["p"] for r in R])
        if kind == "loto":
            y = np.log((W[:, 4] + W[:, 5]) / (W[:, 6] + W[:, 7]))
            z = np.log((W[:, 0] + W[:, 2] + W[:, 4] + W[:, 6]) / (W[:, 1] + W[:, 3] + W[:, 5] + W[:, 7]))
        else:
            y = np.log((W[:, 6] + W[:, 8] + W[:, 9]) / (W[:, 7] + W[:, 11] + W[:, 12]))
            z = np.log(W[:, 7] / W[:, 12])
        X, Z = onehot(R, "b", nb), onehot(R, "e", ne)
        cut = int(len(R) * .7)
        bt = ridge(X[:cut], y[:cut], 1.0); zt = ridge(Z[:cut], z[:cut], 1.0)
        r1 = np.corrcoef(X[cut:] @ bt[1:], y[cut:])[0, 1]; r2 = np.corrcoef(Z[cut:] @ zt[1:], z[cut:])[0, 1]
        print("  tirages modèle", len(R), "test", len(R) - cut, "corr hors échantillon numéros", r1, "extra", r2)
        lw = ridge(X, y, 1.0)[1:]; lw -= lw.mean(); lw *= 5
        le = ridge(Z, z, 1.0)[1:]; le -= le.mean()
        print("  poids", {i + 1: round(math.exp(v), 2) for i, v in enumerate(lw)})
        print("  extra", {i + 1: round(math.exp(v), 2) for i, v in enumerate(le)})
        # effet sur les gains : élasticité des rapports, et quintiles hors échantillon
        # poids appris sur les 70 % anciens, appliqués aux 30 % récents
        St = X @ (bt[1:] - bt[1:].mean()) * 5; zc = zt[1:] - zt[1:].mean(); Et = Z @ zc
        S, E = X @ lw, Z @ le
        yr = np.array([int(r["d"][:4]) for r in R]); el = []; base = []
        for k in range(1, Pay.shape[1]):
            m = Pay[:, k] > 0
            A = np.column_stack([S[m], E[m]] + [(yr[m] == v).astype(float) for v in np.unique(yr[m])])
            q = np.linalg.lstsq(A, np.log(Pay[m, k]), rcond=None)[0]; el.append([round(float(q[0]), 4), round(float(q[1]), 4)])
            recent = m & (np.arange(len(R)) >= len(R) - 150)
            base.append(round(float(np.exp(np.mean(np.log(Pay[recent, k]) - S[recent] * q[0] - E[recent] * q[1]))), 2))
        T = np.arange(cut, len(R)); qs = np.array_split(T[np.argsort(St[T])], 5)
        rk = range(1, Pay.shape[1])
        quint = [[round(float(np.median(Pay[q, k][Pay[q, k] > 0])), 2) for q in qs] for k in rk]
        print("  élasticités", el); print("  base", base); print("  quintiles", quint)
        # nombre de grilles
        if kind == "loto": pmin = (math.comb(44, 5) + 5 * math.comb(44, 4)) / math.comb(49, 5) / 10; N = W[:, 8] / pmin
        else: N = W[:, 12] / (math.comb(5, 2) * math.comb(45, 3) / math.comb(50, 5) * 45 / 66)
        print("  grilles/tirage récents", np.median(N[-60:]), "jackpot médian")
        if kind == "loto":
            gl = []
            for r in D:
                if r["t"] == "g":
                    N = r["w"][8] / pmin / math.exp(le[r["e"][0] - 1]); pay = sum(a * b for a, b in zip(r["w"], r["p"]))
                    s = sum(lw[b - 1] for b in r["b"])
                    gl.append(dict(d=r["d"], N=round(N), won=r["w"][0], p=r["p"], w=r["w"], ret=round((pay + 2e6) / N, 3)))
                    print("  GL", gl[-1], "S", round(s, 2), "E", r["e"])
            res["gl"] = gl
        else: print("  dernier", R[-1])
        res[kind] = dict(n=n, first=D[0]["d"], last=D[-1]["d"], draws="".join("".join(ABC[v] for v in r["b"] + r["e"]) for r in D),
                         star12=sum(r["d"] < since for r in D), chi=round(chi, 1), pv=round(pv, 3), lw=[round(float(v), 3) for v in lw], le=[round(float(v), 3) for v in le],
                         r=[round(float(r1), 2), round(float(r2), 2)], nm=len(R), nt=len(R) - cut, el=el, base=base, quint=quint)
    json.dump(res, open(dst, "w"), separators=(",", ":"))

main(sys.argv[1], sys.argv[2])
