from eval import *
Q=sorted({r['q'] for r in R}); qi=np.array([Q.index(r['q']) for r in R])
def mk(w,hg=10,hs=10):
    def f(g,s,n,nq):
        g=g if n>=hg else 1500
        return g if nq<hs else w*s+(1-w)*g
    return f
def diff(fn): return np.array([sum(fn(*x) for x in r['A'])/len(r['A'])-sum(fn(*x) for x in r['B'])/len(r['B']) for r in R])
def P(d,div): return 1/(1+10**(-d/div))
DIV=list(range(200,801,20)); W=[0,.1,.2,.3,.4,.5,.6,.7,.8,.9,1]
D={(w,hg,hs):diff(mk(w,hg,hs)) for w in W for hg,hs in [(10,10),(0,10),(0,0)]}
L=lambda p:-(y*np.log(p)+(1-y)*np.log(1-p))
LL={(k,v):L(P(d,v)) for k,d in D.items() for v in DIV}
BR={k:None for k in LL}
def walk(cands):
    """Pick the best candidate on past seasons only, score it on the next one."""
    out=np.full(n,np.nan); pr=np.full(n,np.nan); ch=[]
    for t in range(2,len(Q)):
        tr=qi<t; te=qi==t; b=min(cands,key=lambda c:LL[c][tr].mean()); ch.append(b)
        out[te]=LL[b][te]; pr[te]=P(D[b[0]],b[1])[te]
    return out,pr,ch
te=qi>=2; base=LL[((.7,10,10),600)]
def rep(name,out,pr,ch=None):
    d=(out-base)[te]; bs=[d[rng.integers(0,len(d),len(d))].mean() for _ in range(4000)]
    pt,yt=pr[te],y[te]; k=pt!=.5; f=np.maximum(pt,1-pt)[k]; a=((pt>.5)==(yt==1))[k]
    won=sum((out-base)[qi==t].mean()<0 for t in range(2,len(Q)))
    print(f"{name:38s} ll={out[te].mean():.4f} d={d.mean():+.4f} [{np.percentile(bs,2.5):+.4f},{np.percentile(bs,97.5):+.4f}] brier={brier(pt,yt):.4f} fav pred={f.mean():.3f} real={a.mean():.3f} slope={fit(logit(pt),yt)[0]:.2f} better {won}/5",ch or '')
print('held-out matches',te.sum())
cur=(.7,10,10)
rep('current 70/30 div600',base,P(D[cur],600))
rep('divisor only',*walk([(cur,v) for v in DIV]))
rep('divisor+weight',*walk([((w,10,10),v) for w in W for v in DIV]))
rep('divisor+weight, raw global',*walk([((w,0,10),v) for w in W for v in DIV]))
rep('divisor+weight, raw all',*walk([((w,0,0),v) for w in W for v in DIV]))
for v in (340,360,380,400,420,440): rep(f'fixed 70/30 div{v}',LL[(cur,v)],P(D[cur],v))
for w in (0,.3,.5,.7,1): rep(f'fixed w={w} div400',LL[((w,10,10),400)],P(D[(w,10,10)],400))
print('\nall-data best divisor 70/30',min(DIV,key=lambda v:LL[(cur,v)].mean()))
for w in W: 
    v=min(DIV,key=lambda v:LL[((w,10,10),v)].mean()); print('w',w,'best div',v,'ll',round(LL[((w,10,10),v)].mean(),4))
print('\ncalibration held-out, div fitted on past'); _,pr,_=walk([(cur,v) for v in DIV])
for nm,pp in (('old 600',P(D[cur],600)),('fitted',pr)):
    pt,yt=pp[te],y[te]; f=np.maximum(pt,1-pt); w_=np.where(pt>=.5,yt,1-yt)
    for lo,hi in [(.5,.6),(.6,.7),(.7,.8),(.8,.9),(.9,1.01)]:
        k=(f>=lo)&(f<hi)&(pt!=.5); c=k.sum()
        if c: print(f"{nm} {lo:.1f}-{hi:.1f} n={c:4d} pred={f[k].mean():.3f} real={w_[k].mean():.3f} CI={np.round(wilson(w_[k].sum(),c),3)}")
print('\n=== isolate weight effect at equal divisor (held-out), vs 70/30 same divisor')
def paired(a,b,mask):
    d=(LL[a]-LL[b])[mask]; bs=[d[rng.integers(0,len(d),len(d))].mean() for _ in range(4000)]
    return f"d={d.mean():+.4f} [{np.percentile(bs,2.5):+.4f},{np.percentile(bs,97.5):+.4f}]"
for v in (400,440,480):
    for w in (0,.2,.3,.5,1): print('div',v,'w',w,paired(((w,10,10),v),(cur,v),te), 'seasons better',sum((LL[((w,10,10),v)]-LL[(cur,v)])[qi==t].mean()<0 for t in range(2,7)),'/5')
print('\n=== vs current, held-out, per season ll')
for c in [(cur,600),(cur,400),((.3,10,10),440),((0,10,10),460),((0,0,10),460),((.3,0,0),440)]:
    pt=P(D[c[0]],c[1]); ok=pt!=.5
    f=np.maximum(pt,1-pt); print(c,'vs current',paired(c,(cur,600),te),'acc',round(((pt>.5)==(y==1))[te&ok].mean(),3),'pred',round(f[te&ok].mean(),3),'slope',round(fit(logit(pt[te]),y[te])[0],2),[round(LL[c][qi==t].mean(),3) for t in range(7)])
print('\n=== calibration held-out, global only div460')
pt=P(D[(0,10,10)],460); f=np.maximum(pt,1-pt); w_=np.where(pt>=.5,y,1-y)
for lo,hi in [(.5,.6),(.6,.7),(.7,.8),(.8,.9),(.9,1.01)]:
    k=te&(f>=lo)&(f<hi)&(pt!=.5); c=k.sum(); print(f"{lo:.1f}-{hi:.1f} n={c:4d} pred={f[k].mean():.3f} real={w_[k].mean():.3f} CI={np.round(wilson(w_[k].sum(),c),3)}")
