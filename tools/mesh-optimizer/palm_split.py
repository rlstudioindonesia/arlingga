import sys, os; sys.path.insert(0,'/tmp/claude-0/tools')
import numpy as np
from glb_load import load
import decimate_tex as dt
SRC,OUT=sys.argv[1],sys.argv[2]; TL,TT=int(sys.argv[3]),int(sys.argv[4])
j,binb,acc=load(SRC); pr=j['meshes'][0]['primitives'][0]
P=acc(pr['attributes']['POSITION']).astype(float); UV=acc(pr['attributes']['TEXCOORD_0']).astype(float); F=acc(pr['indices']).reshape(-1,3)
P=P-np.array([(P[:,0].min()+P[:,0].max())/2,P[:,1].min(),(P[:,2].min()+P[:,2].max())/2])
H=P[:,1].max()
# garis tengah batang
ys=np.linspace(0.08*H,0.75*H,24); cen=[]; c=P[P[:,1]<0.12*H][:,[0,2]].mean(0)
for yy in ys:
    s=P[np.abs(P[:,1]-yy)<0.02*H][:,[0,2]]; s=s[np.linalg.norm(s-c,axis=1)<0.12*H]
    if len(s)>5: c=0.5*c+0.5*s.mean(0)
    cen.append(c.copy())
cen=np.array(cen)
cent=P[F].mean(1)
cx=np.interp(cent[:,1],ys,cen[:,0]); cz=np.interp(cent[:,1],ys,cen[:,1])
r=np.hypot(cent[:,0]-cx,cent[:,2]-cz)
trunk=((r<0.065*H)&(cent[:,1]<0.74*H))|(cent[:,1]<0.07*H)
print('trunk tris',trunk.sum(),'canopy tris',(~trunk).sum())
def sub(mask):
    Fm=F[mask]; used=np.unique(Fm); remap=-np.ones(len(P),int); remap[used]=np.arange(len(used))
    return P[used],UV[used],remap[Fm]
parts=[]
os.environ['KEEP_BORDER']='0'; os.environ['BORDER_W']='60'
import importlib; importlib.reload(dt)
Pc,UVc,Fc=sub(~trunk); parts.append(dt.decimate(Pc,UVc,Fc,TL))
os.environ['KEEP_BORDER']='1'; importlib.reload(dt)
Pt,UVt,Ft=sub(trunk); parts.append(dt.decimate(Pt,UVt,Ft,TT) if len(Ft)>TT else (Pt,UVt,Ft))
PP=[];UU=[];FF=[];o=0
for (a,b,c2) in parts: PP.append(a);UU.append(b);FF.append(c2+o);o+=len(a)
P2=np.vstack(PP);UV2=np.vstack(UU);F2=np.vstack(FF)
N2=dt.smooth_normals(P2,F2)
n=dt.write_glb(OUT,P2,N2,UV2,F2,j,binb,'Palm'); print('tris',len(F2),'bytes',n)
