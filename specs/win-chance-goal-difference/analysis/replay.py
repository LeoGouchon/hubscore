import json, math, datetime as dt
from collections import defaultdict
M=json.load(open('data/matches.json'))
def jround(x): return math.floor(x+0.5)   # Java Math.round
def K(d): return jround(15*math.log(max(1,min(20,d))+1))
def score(a,b):
    f=0.7+0.3*(abs(a-b)/max(a,b))**0.1
    return f if a>b else 1-f
def exp(a,b,div=600): return 1/(1+10**((b-a)/div))
def season(t):
    d=dt.datetime.fromisoformat(t)            # UTC; check the quarter edges separately
    return (d.year,(d.month-1)//3)
def replay(M, kfac=1.0, div=600, scorefn=score, Kfn=K, rnd=True):
    """Rows hold only pre-match info: raw global/seasonal elo and match counts per player."""
    G=defaultdict(lambda:1500); S=defaultdict(lambda:1500); ng=defaultdict(int); ns=defaultdict(int)
    rows=[]
    for m in M:
        q=season(m['t'])
        A=[p['id'] for p in (m['a1'],m['a2']) if p]; B=[p['id'] for p in (m['b1'],m['b2']) if p]
        rows.append(dict(A=[(G[p],S[q,p],ng[p],ns[q,p]) for p in A],B=[(G[p],S[q,p],ng[p],ns[q,p]) for p in B],
                         y=int(m['sa']>m['sb']),m=m,q=q,ids=(A,B)))
        k=Kfn(abs(m['sa']-m['sb']))*kfac; f=jround if rnd else (lambda x:x)
        for E,key in ((G,lambda p:p),(S,lambda p:(q,p))):
            ea=exp(sum(E[key(p)] for p in A)/len(A),sum(E[key(p)] for p in B)/len(B),div)
            da=f(k*(scorefn(m['sa'],m['sb'])-ea)); db=f(k*(scorefn(m['sb'],m['sa'])-(1-ea)))
            for p in A:E[key(p)]+=da
            for p in B:E[key(p)]+=db
        for p in A+B: ng[p]+=1; ns[q,p]+=1
    return rows
def current(g,s,n,nq):
    g=g if n>=10 else 1500
    return g if nq<10 else .7*s+.3*g
def pred(r,fn=current,div=600):
    a=sum(fn(*x) for x in r['A'])/len(r['A']); b=sum(fn(*x) for x in r['B'])/len(r['B'])
    return exp(a,b,div)
if __name__=='__main__':
    R=replay(M); bad=0; gbad=0; gn=0
    for r in R:
        m=r['m']
        if abs(pred(r)-m['p'])>1e-9: bad+=1
        for side,ps in (('A',(m['a1'],m['a2'])),('B',(m['b1'],m['b2']))):
            for x,p in zip(r[side],[p for p in ps if p]):
                if p['g'] is not None: gn+=1; gbad+= x[0]!=p['g']
    print('matches whose win chance differs from API:',bad,'/',len(R)); print('global elo differs:',gbad,'/',gn)
    for i,r in enumerate(R):
        if abs(pred(r)-r['m']['p'])>1e-9:
            print('first diff at',i,r['m']['t'],pred(r),r['m']['p'],r['A'],r['m']['a1'],r['m']['a2'],r['B'],r['m']['b1'],r['m']['b2']);break
