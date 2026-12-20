# single full pass, pure python lists like the java version would be (no BLAS): timing only
import json,math,time
M=json.load(open('data/matches.json')); pl={}
def v(m):
    A=[p['id'] for p in (m['a1'],m['a2']) if p];B=[p['id'] for p in (m['b1'],m['b2']) if p]
    return [(pl.setdefault(p,len(pl)),1/len(A)) for p in A]+[(pl.setdefault(p,len(pl)),-1/len(B)) for p in B]
V=[v(m) for m in M]; N=len(pl); Y=[m['sa']-m['sb'] for m in M]
def solve(A,b):
    A=[r[:]+[x] for r,x in zip(A,b)]
    for i in range(N):
        for j in range(i+1,N):
            f=A[j][i]/A[i][i]
            if f:
                for k in range(i,N+1):A[j][k]-=f*A[i][k]
    x=[0]*N
    for i in range(N-1,-1,-1): x[i]=(A[i][N]-sum(A[i][k]*x[k] for k in range(i+1,N)))/A[i][i]
    return x
def gram(rows,w):
    S=[[1/49 if i==j else 0. for j in range(N)] for i in range(N)]
    for r,wi in zip(rows,w):
        for i,a in r:
            for j,b in r:S[i][j]+=wi*a*b
    return S
t=time.perf_counter(); S=gram(V,[1/16]*len(V)); tg=time.perf_counter()-t
t=time.perf_counter(); solve(S,[1.]*N); ts=time.perf_counter()-t
print(f'players {N} | one gram over all matches {tg*1e3:.1f} ms | one solve {ts*1e3:.1f} ms (pure python)')
print(f'goal margin: one new match = 1 gram + 2 solves = {(tg+2*ts)*1e3:.0f} ms, full recalculation = {len(V)*2*ts:.1f} s')
print(f'bradley-terry: one new match ~ 6 newton steps = {6*(tg+ts)*1e3:.0f} ms, full recalculation (2 steps per match, avg half history) = {len(V)*2*(tg/2+ts):.1f} s')
