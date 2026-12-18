import sys
sys.argv = ['edge.py', '../data/matches.json']
exec(open('edge.py').read().split('p = run()')[0])
p = run(); k = 600
for cap in (1010, 20):
    d2 = d.copy(); d2[k] = cap if d[k] > 0 else -cap
    ch = np.abs(run(ds=d2) - p); print('margin', cap, 'at', k, '(real', d[k], '): >5 pts', (ch > .05).sum(), '>10 pts', (ch > .1).sum(), 'max', ch.max().round(3))
