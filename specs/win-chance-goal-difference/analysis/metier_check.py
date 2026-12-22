import io,contextlib,math,datetime as dt
from collections import Counter
import numpy as np
with contextlib.redirect_stdout(io.StringIO()):
    from eval import R, y, n, M
Phi=lambda x:.5*(1+math.erf(x/math.sqrt(2)))
ids=[r['ids'] for r in R]; pl=sorted({p for a,b in ids for p in a+b}); ix={p:i for i,p in enumerate(pl)}
ts=[r['m']['t'] for r in R]
day=np.array([dt.datetime.fromisoformat(t).timestamp()/86400 for t in ts])
marg=np.array([r['m']['sa']-r['m']['sb'] for r in R],float)
X=np.zeros((n,len(pl)))
for i,(a,b) in enumerate(ids):
    for p in a: X[i,ix[p]]+=1/len(a)
    for p in b: X[i,ix[p]]-=1/len(b)
def margin(hl,tau,sig):
    S=np.zeros((len(pl),)*2); c=np.zeros(len(pl)); out=np.full(n,.5); L0=np.eye(len(pl))/tau**2; lv=[]
    for i in range(n):
        if i: f=.5**((day[i]-day[i-1])/hl); S*=f; c*=f
        z=X[i]; sol=np.linalg.solve(S/sig**2+L0,np.c_[c/sig**2,z])
        out[i]=Phi(z@sol[:,0]/math.sqrt(sig**2+z@sol[:,1])); lv.append(sol[:,0]); S+=np.outer(z,z); c+=z*marg[i]
    return out, sol[:,0]
p,last_level=margin(120,7,4)
f=np.maximum(p,1-p); w=np.where(p>=.5,y,1-y)
print('n',n,'max fav chance',round(f.max(),4))
r=np.round(p*100)
print('displayed 100%/0%:',int(((r>=100)|(r<=0)).sum()),' fav>=95%:',int((f>=.95).sum()),' >=90%:',int((f>=.9).sum()))
for lo in (.9,.95):
    k=f>=lo; print(f'fav>={lo}: n',int(k.sum()),'fav won',round(w[k].mean(),3) if k.sum() else None)
print('exact 50%:',int((p==.5).sum()))
cnt=Counter(); anynew=allnew=under10=0
for i,(a,b) in enumerate(ids):
    c=[cnt[q] for q in a+b]
    anynew+=any(x==0 for x in c); allnew+=all(x==0 for x in c); under10+=any(x<10 for x in c)
    for q in a+b: cnt[q]+=1
print('matches with a first-timer',anynew,'all first-timers',allnew,'with a player <10 matches',under10)
print('1v1',sum(len(a)==1 and len(b)==1 for a,b in ids),'2v2',sum(len(a)==2 and len(b)==2 for a,b in ids),'mixed',sum(len(a)!=len(b) for a,b in ids))
lastd={}; gaps=[]
for i,(a,b) in enumerate(ids):
    for q in a+b:
        if q in lastd: gaps.append(day[i]-lastd[q])
        lastd[q]=day[i]
gaps=np.array(gaps); print('returns after >120d',int((gaps>120).sum()),'>365d',int((gaps>365).sum()),'max gap d',round(gaps.max()))
print('max matches same day',max(Counter(np.floor(day)).values()))
tc=Counter(ts); dup=[(t,c) for t,c in tc.items() if c>1]; print('timestamps shared by >1 match',len(dup),'matches involved',sum(c for t,c in dup),'max',max([c for t,c in dup],default=0))
print('first ts',ts[0],'last',ts[-1]); print('midnight ts',sum(t[11:19]=='00:00:00' for t in ts))
print('levels: max',round(last_level.max(),2),'min',round(last_level.min(),2))
k=(r>=100)|(r<=0); print('extreme displayed: fav won',w[k].tolist(),'fav chance',np.round(f[k],4).tolist(),'sizes',[ (len(ids[i][0]),len(ids[i][1])) for i in np.nonzero(k)[0]])
k=f>=.98; print('fav>=98%: n',int(k.sum()),'fav won',int(w[k].sum()))
from eval import p as pcur
solo=np.array([len(a)==1 for a,b in ids])
for nm,k in (('1v1',solo),('2v2',~solo)):
    print(nm,int(k.sum()),'brier margin',round(np.mean((p[k]-y[k])**2),3),'brier current',round(np.mean((pcur[k]-y[k])**2),3))
cnt=Counter(); u=np.zeros(n,bool)
for i,(a,b) in enumerate(ids):
    u[i]=any(cnt[q]<10 for q in a+b)
    for q in a+b: cnt[q]+=1
for nm,k in (('player<10',u),('all>=10',~u)):
    print(nm,int(k.sum()),'brier margin',round(np.mean((p[k]-y[k])**2),3),'brier current',round(np.mean((pcur[k]-y[k])**2),3))
