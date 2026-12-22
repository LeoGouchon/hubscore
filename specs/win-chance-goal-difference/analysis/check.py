# Replays margin_strict on the matches read back from the local API (fetch.mjs file) and checks the published chances
import json, sys
from datetime import datetime
import numpy as np
from tune import margin_strict, HALF_LIFE_DAYS, STRENGTH_PRIOR_SD, GOAL_DIFFERENCE_NOISE_SD

M = sorted(json.load(open(sys.argv[1])), key=lambda m: datetime.fromisoformat(m['t']))
times = [datetime.fromisoformat(m['t']) for m in M]
teams = [([p['id'] for p in (m['a1'], m['a2']) if p], [p['id'] for p in (m['b1'], m['b2']) if p]) for m in M]
ix = {p: i for i, p in enumerate(sorted({p for a, b in teams for p in a + b}))}
X = np.zeros((len(M), len(ix)))
for i, (a, b) in enumerate(teams):
    for p in a: X[i, ix[p]] += 1 / len(a)
    for p in b: X[i, ix[p]] -= 1 / len(b)
day = np.array([t.timestamp() / 86400 for t in times])
d = [m['sa'] - m['sb'] for m in M]

expected = np.clip(margin_strict(day, X, d, HALF_LIFE_DAYS, STRENGTH_PRIOR_SD, GOAL_DIFFERENCE_NOISE_SD), .01, .99)
published = np.array([np.nan if m['p'] is None else m['p'] for m in M], float)
y = np.array([m['sa'] > m['sb'] for m in M], float)
ok = ~np.isnan(published)
quarter = [(t.year, (t.month - 1) // 3) for t in times]  # calendar quarters in UTC, as in variants.py
last5 = np.array([q in sorted(set(quarter))[-5:] for q in quarter]) & ok

print('matches', len(M), '| null chances', (~ok).sum(), '(expected 0)')
print('max |published - Python|', np.abs(published[ok] - expected[ok]).max(), '(expected <= 1e-6)')
print('Brier of published chances, last 5 seasons', last5.sum(), 'matches:',
      round(np.mean((published[last5] - y[last5]) ** 2), 4), '(expected <= 0.180; 0.205 before)')
