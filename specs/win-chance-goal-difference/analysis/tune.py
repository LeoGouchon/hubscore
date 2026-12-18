# Goal difference win chance: parameter grid, production values, and margin_strict shared with reference.py / check.py
import math
import numpy as np

# Production values, copied into WinChanceCalculatorServiceDefault (best mean log-loss over all matches)
HALF_LIFE_DAYS = 90
STRENGTH_PRIOR_SD = 7
GOAL_DIFFERENCE_NOISE_SD = 4
MAX_GOAL_DIFFERENCE = 20

HL = (60, 90, 120, 180, 240, 480, 5000)
TAU = (5, 7, 10, 14, 20)
SIG = (2.5, 3, 3.5, 4, 4.5, 5, 6)


def margin_strict(day, X, d, hl, tau, sig):
    """Raw P(team A wins) of each match (rows sorted by day), from strictly earlier matches only."""
    n, N = X.shape
    d = np.clip(np.asarray(d, float), -MAX_GOAL_DIFFERENCE, MAX_GOAL_DIFFERENCE)
    S = np.zeros((N, N)); c = np.zeros(N); out = np.zeros(n); pend = []; L0 = np.eye(N) / tau**2
    for i in range(n):
        if i and day[i] != day[i - 1]:  # same-instant matches are added only once the date moves on
            for j in pend: S += np.outer(X[j], X[j]); c += X[j] * d[j]
            pend = []
            f = .5 ** ((day[i] - day[i - 1]) / hl); S *= f; c *= f
        z = X[i]; sol = np.linalg.solve(S / sig**2 + L0, np.c_[c / sig**2, z])
        out[i] = .5 * (1 + math.erf(z @ sol[:, 0] / math.sqrt(sig**2 + z @ sol[:, 1]) / math.sqrt(2)))
        pend.append(i)
    return out


if __name__ == '__main__':
    import io, contextlib, datetime as dt
    with contextlib.redirect_stdout(io.StringIO()):
        from variants import R, y, n, Q, qi, L, brier
    ids = [r['ids'] for r in R]; pl = sorted({p for a, b in ids for p in a + b}); ix = {p: i for i, p in enumerate(pl)}
    day = np.array([dt.datetime.fromisoformat(r['m']['t']).timestamp() / 86400 for r in R])
    marg = np.array([r['m']['sa'] - r['m']['sb'] for r in R], float)
    X = np.zeros((n, len(pl)))
    for i, (a, b) in enumerate(ids):
        for p in a: X[i, ix[p]] += 1 / len(a)
        for p in b: X[i, ix[p]] -= 1 / len(b)
    grid = {(h, t, s): np.clip(margin_strict(day, X, marg, h, t, s), 1e-6, 1 - 1e-6) for h in HL for t in TAU for s in SIG}
    loss = {k: L(q) for k, q in grid.items()}
    te = qi >= 2

    def show(name, q):
        k = te & (q != .5); f = np.maximum(q, 1 - q); won = (q > .5) == (y == 1)
        print(f"{name:34s} n={te.sum()} brier={brier(q[te], y[te]):.4f} ll={L(q)[te].mean():.4f} "
              f"fav pred={f[k].mean():.3f} real={won[k].mean():.3f}")

    out = np.full(n, .5); chosen = []
    for t in range(2, len(Q)):  # pick on past seasons only, score on the next one
        b = min(grid, key=lambda k: loss[k][qi < t].mean()); chosen.append(b); out[qi == t] = grid[b][qi == t]
    print('matches', n, 'players', len(pl), 'seasons', Q)
    show('protocol (past seasons)', out); print('  chosen per season', chosen)
    best = min(grid, key=lambda k: loss[k].mean())
    show(f'production {best}', grid[best]); print('  mean log-loss, all matches', round(loss[best].mean(), 4))
    for axis, values, v in (('half-life', HL, best[0]), ('prior sd', TAU, best[1]), ('noise sd', SIG, best[2])):
        if v in (values[0], values[-1]) and v != 5000: print('  WARNING: best', axis, v, 'on the grid edge: extend', values)
