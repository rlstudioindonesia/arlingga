import sys; sys.path.insert(0,'/tmp/claude-0/tools')
from glb_load import load
import numpy as np
SRC='/root/.claude/uploads/c8856525-7d1d-5ca2-ba42-3a4106883378/2feab2bd-Meshy_AI_Blue_Scarf_Wolf_1108050650_texture.glb'
def normalized():
    j,binb,acc=load(SRC)
    pr=j['meshes'][0]['primitives'][0]
    P=acc(pr['attributes']['POSITION']).astype(float); N=acc(pr['attributes']['NORMAL']).astype(float)
    # Sumbu tubuh dari PCA bidang XZ pada bagian badan+kaki (tanpa ekor & kepala)
    sel=(P[:,1]>-0.85)&(P[:,1]<0.35)
    Q=P[sel][:,[0,2]]; c=Q.mean(0); U,S,Vt=np.linalg.svd(Q-c,full_matrices=False); ax=Vt[0]
    # arah kepala: titik tertinggi (telinga) harus berada di sisi +Z
    head=P[P[:,1]>np.percentile(P[:,1],97)][:,[0,2]].mean(0)
    if np.dot(head-c,ax)<0: ax=-ax
    ang=np.arctan2(ax[0],ax[1])   # rotasi agar ax -> +Z
    ca,sa=np.cos(-ang),np.sin(-ang)
    R=np.array([[ca,0,sa],[0,1,0],[-sa,0,ca]])
    P2=P@R.T; N2=N@R.T
    # pusatkan di atas kaki, kaki di y=0
    feet=P2[P2[:,1]<P2[:,1].min()+0.06]
    off=np.array([feet[:,0].mean(),P2[:,1].min(),feet[:,2].mean()])
    P2=P2-off
    return j,binb,acc,pr,P2,N2,R,off,np.degrees(ang)
if __name__=='__main__':
    j,binb,acc,pr,P,N,R,off,deg=normalized()
    print('rotate deg',round(deg,1),'offset',off.round(3))
    print('bbox',P.min(0).round(3),P.max(0).round(3))
    low=P[P[:,1]<0.07]
    # kluster kaki: kuadran berdasar tanda x dan z relatif pusat kaki
    from itertools import product
    for sx,sz in product([-1,1],[-1,1]):
        s=low[(np.sign(low[:,0])==sx)&(np.sign(low[:,2])==sz)]
        print('foot',('L' if sx<0 else 'R'),('front' if sz>0 else 'back'),'n',len(s),'center',s[:,[0,2]].mean(0).round(3),'xr',s[:,0].min().round(2),s[:,0].max().round(2),'zr',s[:,2].min().round(2),s[:,2].max().round(2))
