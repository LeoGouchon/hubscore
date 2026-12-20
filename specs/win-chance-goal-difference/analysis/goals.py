import json,math,datetime as dt, numpy as np
M=json.load(open('data/matches.json')); n=len(M); pl={}
rows=[([p['id'] for p in (m['a1'],m['a2']) if p],[p['id'] for p in (m['b1'],m['b2']) if p]) for m in M]
for a,b in rows:
    for p in a+b: pl.setdefault(p,len(pl))
X=np.zeros((n,len(pl)))
for i,(a,b) in enumerate(rows):
    for p in a:X[i,pl[p]]+=1/len(a)
    for p in b:X[i,pl[p]]-=1/len(b)
T=[dt.datetime.fromisoformat(m['t']) for m in M]; day=np.array([t.timestamp()/86400 for t in T])
q=np.array([t.year*4+(t.month-1)//3 for t in T]); q-=q.min()
sa=np.array([m['sa'] for m in M]); sb=np.array([m['sb'] for m in M]); d=(sa-sb).astype(float)
print('winner always at 10:',(np.maximum(sa,sb)==10).all(),'| loser score min/max',np.minimum(sa,sb).min(),np.minimum(sa,sb).max(),'| mean',np.minimum(sa,sb).mean().round(2))
hl,tau,sig=120,7,4; S=np.zeros((len(pl),)*2); c=np.zeros(len(pl)); mu=np.zeros(n); sd=np.zeros(n)
for i in range(n):
    if i: f=.5**((day[i]-day[i-1])/hl); S*=f; c*=f
    z=X[i]; sol=np.linalg.solve(S/sig**2+np.eye(len(pl))/tau**2,np.c_[c/sig**2,z]); mu[i]=z@sol[:,0]; sd[i]=math.sqrt(sig**2+z@sol[:,1])
    S+=np.outer(z,z); c+=z*d[i]
te=q>=2; los=np.minimum(sa,sb).astype(float); am=np.abs(mu); favwin=mu*d>0
print('held-out',te.sum(),'corr predicted/actual margin',np.corrcoef(mu[te],d[te])[0,1].round(2))
# loser goals given the favourite wins / given the underdog wins, fitted on past seasons only
pf=np.full(n,np.nan); base=np.full(n,np.nan)
for t in range(2,7):
    tr=q<t; k=tr&favwin; b=np.polyfit(am[k],los[k],1); pf[q==t]=b[0]*am[q==t]+b[1]; base[q==t]=los[k].mean()
k=te&favwin; e=lambda p:np.abs(p[k]-los[k])
print('favourite won:',k.sum(),'| loser-goal error: model',e(pf).mean().round(2),'constant',e(base).mean().round(2),'| within 1 goal',(e(np.round(pf))<=1).mean().round(2),'vs',(e(np.round(base))<=1).mean().round(2),'| within 2',(e(np.round(pf))<=2).mean().round(2),'vs',(e(np.round(base))<=2).mean().round(2))
D=(np.abs(pf-los)-np.abs(base-los))[k]; r=np.random.default_rng(0); bs=[D[r.integers(0,len(D),len(D))].mean() for _ in range(4000)]
print('error diff',D.mean().round(3),np.percentile(bs,[2.5,97.5]).round(3))
print('expected margin | n | fav wins | loser goals when fav wins: predicted, actual mean, 10-90%')
for lo,hi in [(0,1),(1,2),(2,3),(3,4),(4,6),(6,20)]:
    g=te&(am>=lo)&(am<hi); h=g&favwin
    print(f"{lo}-{hi} n={g.sum():4d} fav={favwin[g].mean():.2f} pred={pf[h].mean():.1f} real={los[h].mean():.1f} {np.percentile(los[h],[10,90])}")
