import io,contextlib
with contextlib.redirect_stdout(io.StringIO()):
    from variants import *
for nm,c in (('current',(cur,600)),('30/70 div440',((.3,10,10),440)),('30/70 div440 no threshold',((.3,0,0),440))):
    pt=P(D[c[0]],c[1]); f=np.maximum(pt,1-pt); w_=np.where(pt>=.5,y,1-y); k0=te&(pt!=.5)
    print(nm,'fav pred',round(f[k0].mean(),3),'real',round(w_[k0].mean(),3),'brier',round(brier(pt[te],y[te]),4))
    for lo,hi in [(.5,.6),(.6,.7),(.7,.8),(.8,.9),(.9,1.01)]:
        k=k0&(f>=lo)&(f<hi); c_=k.sum(); print(f"  {lo:.1f}-{hi:.1f} n={c_:4d} pred={f[k].mean():.3f} real={w_[k].mean():.3f} CI={np.round(wilson(w_[k].sum(),c_),3)}")
