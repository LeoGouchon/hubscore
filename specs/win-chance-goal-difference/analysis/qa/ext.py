import sys
sys.argv = ['edge.py', '../data/matches.json']
exec(open('edge.py').read().split('p = run()')[0])
p = run(); f = np.maximum(p, 1 - p); win = np.where(p >= .5, d > 0, d < 0)
for lo in (.95, .98, .995):
    k = f >= lo; print(f'fav >= {lo}: n={k.sum()} underdog won={(~win[k]).sum()}')
k = np.nonzero(f >= .995)[0]; print([(int(i), round(float(p[i]), 4), int(d[i]), len(rows[i][0])) for i in k])
