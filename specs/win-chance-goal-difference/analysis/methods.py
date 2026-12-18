import io,contextlib,math,itertools,time
with contextlib.redirect_stdout(io.StringIO()):
    from variants import *
Phi=lambda x:.5*(1+math.erf(x/math.sqrt(2))); phi=lambda x:math.exp(-x*x/2)/math.sqrt(2*math.pi)
ids=[r['ids'] for r in R]; pl=sorted({p for a,b in ids for p in a+b}); ix={p:i for i,p in enumerate(pl)}
day=np.array([dt.datetime.fromisoformat(r['m']['t']).timestamp()/86400 for r in R])
marg=np.array([r['m']['sa']-r['m']['sb'] for r in R],float)
X=np.zeros((n,len(pl)))
for i,(a,b) in enumerate(ids):
    for p in a: X[i,ix[p]]+=1/len(a)
    for p in b: X[i,ix[p]]-=1/len(b)
duos=sorted({tuple(sorted(t)) for a,b in ids for t in (a,b) if len(t)==2}); dx={d:i for i,d in enumerate(duos)}
XD=np.zeros((n,len(duos)))
for i,(a,b) in enumerate(ids):
    if len(a)==2: XD[i,dx[tuple(sorted(a))]]+=1
    if len(b)==2: XD[i,dx[tuple(sorted(b))]]-=1
def elo_bin(k,div):                       # plain elo: win/loss only, never reset
    E=np.zeros(len(pl)); out=np.zeros(n)
    for i in range(n):
        out[i]=1/(1+10**(-(X[i]@E)/div)); E+=np.sign(X[i])*k*(y[i]-out[i])
    return out
def trueskill(beta,tau):                  # prior sigma fixed to 1, tau per sqrt(day)
    mu=np.zeros(len(pl)); s2=np.ones(len(pl)); last=np.full(len(pl),np.nan); out=np.zeros(n)
    for i in range(n):
        x=X[i]; k=np.nonzero(x)[0]
        for j in k:
            if not np.isnan(last[j]): s2[j]=min(1,s2[j]+tau**2*(day[i]-last[j]))
            last[j]=day[i]
        c=math.sqrt(beta**2+(x[k]**2*s2[k]).sum()); t=(x[k]*mu[k]).sum()/c; out[i]=Phi(t)
        s=1 if y[i] else -1; u=s*t; v=phi(u)/max(Phi(u),1e-9); w=v*(v+u)
        mu[k]+=s*x[k]*s2[k]/c*v; s2[k]*=np.maximum(1-x[k]**2*s2[k]/c**2*w,1e-4)
    return out
def bt(hl,lam,Z=X,pen=None):              # Bradley-Terry: ridge logistic refitted before each match
    pen=np.full(Z.shape[1],lam) if pen is None else pen; b=np.zeros(Z.shape[1]); out=np.full(n,.5)
    for i in range(1,n):
        w=.5**((day[i]-day[:i])/hl); A=Z[:i]
        for _ in range(2 if i>50 else 6):
            q=1/(1+np.exp(-A@b)); b=b+np.linalg.solve((A*(w*q*(1-q))[:,None]).T@A+np.diag(pen),A.T@(w*(y[:i]-q))-pen*b)
        out[i]=1/(1+math.exp(-Z[i]@b))
    return out
def margin(hl,tau,sig,Z=X,tauv=None):     # bayesian ridge on goal difference -> P(diff>0)
    tv=np.full(Z.shape[1],tau) if tauv is None else tauv
    S=np.zeros((Z.shape[1],)*2); c=np.zeros(Z.shape[1]); out=np.full(n,.5); L0=np.diag(1/tv**2)
    for i in range(n):
        if i: f=.5**((day[i]-day[i-1])/hl); S*=f; c*=f
        z=Z[i]; sol=np.linalg.solve(S/sig**2+L0,np.c_[c/sig**2,z])
        out[i]=Phi(z@sol[:,0]/math.sqrt(sig**2+z@sol[:,1])); S+=np.outer(z,z); c+=z*marg[i]
    return out
fam={}
fam['Elo win/loss only']={(k,400):elo_bin(k,400) for k in (8,12,16,24,32,40,50,65)}
fam['TrueSkill']={(b,t):trueskill(b,t) for b in (.5,.75,1,1.5,2,3) for t in (0,.01,.02,.04,.08)}
t0=time.time()
fam['Bradley-Terry + decay']={(h,l):bt(h,l) for h in (60,120,240,480,5000) for l in (.3,1,3)}
fam['Goal margin']={(h,t,s):margin(h,t,s) for h in (60,120,240,480,5000) for t in (2,4,7) for s in (4,5,6,7)}
ZZ=np.c_[X,XD]
fam['Goal margin + duo']={(h,t,s,d):margin(h,t,s,ZZ,np.r_[np.full(len(pl),t),np.full(len(duos),d)]) for h in (120,240,5000) for t in (2,4,7) for s in (5,6) for d in (.5,1,2)}
fam['Elo app 30/70-style (walked)']={(w,v):P(D[(w,10,10)],v) for w in W for v in DIV}
fam['Elo app no threshold (walked)']={(w,v):P(D[(w,0,0)],v) for w in W for v in DIV}
print('players',len(pl),'duos',len(duos),'fit time',round(time.time()-t0),'s')
def walkp(f):
    out=np.full(n,.5); ch=[]; l={k:L(np.clip(q,1e-6,1-1e-6)) for k,q in f.items()}
    for t in range(2,7):
        b=min(f,key=lambda k:l[k][qi<t].mean()); ch.append(b); out[qi==t]=f[b][qi==t]
    return np.clip(out,1e-6,1-1e-6),ch
def line(nm,pp,ref,ch=''):
    d=(L(pp)-L(ref))[te]; bs=[d[rng.integers(0,len(d),len(d))].mean() for _ in range(4000)]
    k=te&(pp!=.5); f=np.maximum(pp,1-pp); a=((pp>.5)==(y==1))
    print(f"{nm:32s} ll={L(pp)[te].mean():.4f} brier={brier(pp[te],y[te]):.4f} acc={a[k].mean():.3f} pred={f[k].mean():.3f} slope={fit(logit(pp[te]),y[te])[0]:.2f} vs ref d={d.mean():+.4f} [{np.percentile(bs,2.5):+.4f},{np.percentile(bs,97.5):+.4f}] seasons {sum((L(pp)-L(ref))[qi==t].mean()<0 for t in range(2,7))}/5",ch)
cand=P(D[(.3,10,10)],440); res={}
print('\nref = proposed 30/70 div440 (constants picked in hindsight)')
line('current 70/30 div600',P(D[cur],600),cand); line('proposed 30/70 div440',cand,cand)
for nm,f in fam.items(): res[nm],ch=walkp(f); line(nm,res[nm],cand,ch)
print('\nbest in hindsight per family')
for nm,f in fam.items():
    b=min(f,key=lambda k:L(np.clip(f[k],1e-6,1-1e-6))[te].mean()); line(nm,np.clip(f[b],1e-6,1-1e-6),cand,b)
print('\nsame walked protocol, ref = app elo walked')
for nm in res: line(nm,res[nm],res['Elo app 30/70-style (walked)'])
avg=(res['Bradley-Terry + decay']+res['Goal margin']+res['TrueSkill'])/3; line('average of 3',avg,cand)
