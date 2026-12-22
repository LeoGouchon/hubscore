# QA: extremes of the goal-margin chance, tie handling, symmetry (params 120/7/4)
import json, math, sys, datetime as dt, numpy as np
M = json.load(open(sys.argv[1]))
Phi = lambda x: .5 * (1 + math.erf(x / math.sqrt(2)))
pl = {}
rows = []
for m in M:
    A = [p['id'] for p in (m['a1'], m['a2']) if p]; B = [p['id'] for p in (m['b1'], m['b2']) if p]
    for p in A + B: pl.setdefault(p, len(pl))
    rows.append((A, B))
n, N = len(M), len(pl)
X = np.zeros((n, N))
for i, (a, b) in enumerate(rows):
    for p in a: X[i, pl[p]] += 1 / len(a)
    for p in b: X[i, pl[p]] -= 1 / len(b)
day = np.array([dt.datetime.fromisoformat(m['t']).timestamp() / 86400 for m in M])
d = np.array([m['sa'] - m['sb'] for m in M], float)
def run(hl=120, tau=7, sig=4, strict=False, Xs=X, ds=d):
    S = np.zeros((N, N)); c = np.zeros(N); out = np.zeros(n); pend = []
    L0 = np.eye(N) / tau**2
    for i in range(n):
        if i:
            if strict and day[i] != day[i-1] or not strict:
                for j in pend: S += np.outer(Xs[j], Xs[j]); c += Xs[j] * ds[j]
                pend = []
            f = .5 ** ((day[i] - day[i-1]) / hl); S *= f; c *= f
            for j in range(len(pend)): pass
        z = Xs[i]; sol = np.linalg.solve(S / sig**2 + L0, np.c_[c / sig**2, z])
        out[i] = Phi(z @ sol[:, 0] / math.sqrt(sig**2 + z @ sol[:, 1]))
        pend.append(i)
    return out
p = run()
print('first match', p[0], '| min', p.min().round(4), 'max', p.max().round(4), '| >=.95 or <=.05:', ((p >= .95) | (p <= .05)).sum(), '| >=.995 or <=.005:', ((p >= .995) | (p <= .005)).sum())
ps = run(strict=True)
diff = np.abs(p - ps); print('strict-earlier vs sequential: matches changed', (diff > 1e-12).sum(), 'max diff', diff.max().round(3), 'last changed index', np.nonzero(diff > 1e-12)[0].max())
# symmetry: swap teams -> 1-p
pw = run(Xs=-X, ds=-d); print('swap A/B max |p + p_swapped - 1|', np.abs(p + pw - 1).max())
# extreme typo: one match 10 vs -1000 at index 600
d2 = d.copy(); k = 600; d2[k] = 1010 if d[k] > 0 else -1010
p2 = run(ds=d2); ch = np.abs(p2 - p); print('typo 1010 margin at', k, ': later matches changed by >5 pts', (ch > .05).sum(), 'max change', ch.max().round(3), 'min/max p', p2.min().round(4), p2.max().round(4))
print('Brier last 1085', np.mean((p[-1085:] - (d[-1085:] > 0))**2).round(4))
