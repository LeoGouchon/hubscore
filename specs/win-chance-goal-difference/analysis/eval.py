from replay import *
import numpy as np
rng=np.random.default_rng(0)
R=replay(M); y=np.array([r['y'] for r in R]); p=np.array([pred(r) for r in R]); n=len(R)
eps=1e-12
def ll(p,y): return -np.mean(y*np.log(p+eps)+(1-y)*np.log(1-p+eps))
def brier(p,y): return np.mean((p-y)**2)
def logit(p): return np.log(p/(1-p))
def fit(x,y,icpt=False,it=50):
    X=np.c_[x,np.ones(len(x))] if icpt else x[:,None]; w=np.zeros(X.shape[1])
    for _ in range(it):
        q=1/(1+np.exp(-X@w)); w+=np.linalg.solve((X*(q*(1-q))[:,None]).T@X,X.T@(y-q))
    return w
def wilson(k,n,z=1.96):
    c=(k/n+z*z/2/n)/(1+z*z/n); h=z*np.sqrt(k/n*(1-k/n)/n+z*z/4/n/n)/(1+z*z/n); return c-h,c+h
def auc(p,y):
    a=p[y==1];b=p[y==0]; return ((a[:,None]>b).mean()+.5*(a[:,None]==b).mean())
def summary(name,p,y):
    d=p!=.5; acc=((p>.5)==(y==1))[d].mean()
    bs=[fit(logit(p[i]),y[i])[0] for i in (rng.integers(0,len(y),len(y)) for _ in range(500))]
    print(f"{name:34s} n={len(y):5d} acc={acc:.3f} auc={auc(p,y):.3f} brier={brier(p,y):.4f} ll={ll(p,y):.4f} slope={fit(logit(p),y)[0]:.2f} [{np.percentile(bs,2.5):.2f},{np.percentile(bs,97.5):.2f}]")
if __name__=='__main__':
    print('coin flip brier=.25 ll=.6931 | team A wins',y.mean(), wilson(y.sum(),n))
    print('icpt/slope fit',fit(logit(p),y,True))
    summary('current, all',p,y)
    f=np.maximum(p,1-p); w=np.where(p>=.5,y,1-y)
    print('\ncalibration, favourite side (p=.5 excluded)'); d=p!=.5
    print('max predicted',f.max(),'quantiles',np.quantile(f,[.1,.25,.5,.75,.9,.99]).round(3))
    for lo,hi in [(.5,.55),(.55,.6),(.6,.65),(.65,.7),(.7,.75),(.75,.8),(.8,.85),(.85,1.01)]:
        k=d&(f>=lo)&(f<hi); c=k.sum()
        if c: print(f"{lo:.2f}-{hi:.2f} n={c:4d} predicted={f[k].mean():.3f} actual={w[k].mean():.3f} CI={np.round(wilson(w[k].sum(),c),3)}")
    print('mean favourite predicted',f[d].mean(),'actual',w[d].mean())
    print()
    minn=np.array([min(x[2] for x in r['A']+r['B']) for r in R]); mins=np.array([min(x[3] for x in r['A']+r['B']) for r in R]); solo=np.array([len(r['A'])==1 for r in R])
    for nm,k in [('someone <10 global',minn<10),('all >=10 global',minn>=10),('all>=10 gl, someone <10 season',(minn>=10)&(mins<10)),('all >=10 season',mins>=10),('1v1',solo),('2v2',~solo)]: summary(nm,p[k],y[k])
    for q in sorted({r['q'] for r in R}):
        k=np.array([r['q']==q for r in R]); summary(f'season {q[0]} T{q[1]+1}',p[k],y[k])
    sd=np.abs([m['sa']-m['sb'] for m in M]); print('\nmean "score" given to winner',np.mean([score(10,10-x) for x in sd]),'diff dist',np.bincount(sd))
