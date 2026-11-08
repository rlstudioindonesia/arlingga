import sys; sys.path.insert(0,'/tmp/claude-0/tools')
from wolf_norm import normalized
import numpy as np
j,binb,acc,pr,P,N,R,off,deg=normalized()
I=acc(pr['indices']).reshape(-1,3)
# ---- Kerangka (posisi global saat bind, tanpa rotasi) ----
B=[]  # (name, parent, pos)
def bone(n,p,pos): B.append((n,p,np.array(pos,float))); return len(B)-1
root=bone('root',-1,(0,0,0))
hips=bone('hips',root,(0,0.86,-0.45))
chest=bone('chest',hips,(0,0.92,0.28))
neck=bone('neck',chest,(0,1.12,0.45))
head=bone('head',neck,(0,1.42,0.62))
t1=bone('tail1',hips,(0,0.88,-0.78)); t2=bone('tail2',t1,(0,0.62,-1.05)); t3=bone('tail3',t2,(0,0.42,-1.30))
# Posisi sendi dari pengukuran irisan geometri (lihat analisis):
# kaki depan: bahu ~0.88, siku ~0.50, pergelangan ~0.17, telapak di tanah
# kaki belakang: pinggul ~0.86, lutut (stifle) ~0.56, tumit (hock) ~0.36
LEGS={
 'FL':dict(par=chest,top=(-0.15,0.88,0.30),mid=(-0.14,0.50,0.29),low=(-0.13,0.17,0.33),foot=(-0.136,0.0,0.525),front=True,side=-1),
 'FR':dict(par=chest,top=(0.17,0.88,0.24),mid=(0.17,0.50,0.21),low=(0.17,0.17,0.27),foot=(0.215,0.0,0.435),front=True,side=1),
 'BL':dict(par=hips,top=(-0.17,0.86,-0.58),mid=(-0.18,0.56,-0.45),low=(-0.19,0.36,-0.60),foot=(-0.255,0.0,-0.40),front=False,side=-1),
 'BR':dict(par=hips,top=(0.14,0.86,-0.60),mid=(0.12,0.56,-0.55),low=(0.13,0.36,-0.66),foot=(0.236,0.0,-0.52),front=False,side=1),
}
for k,L in LEGS.items():
    L['u']=bone(k+'_upper',L['par'],L['top']); L['l']=bone(k+'_lower',L['u'],L['mid']); L['p']=bone(k+'_paw',L['l'],L['low'])
NB=len(B)
def ss(a,b,x):
    t=np.clip((x-a)/(b-a),0,1); return t*t*(3-2*t)
def leg_center(L,y):
    pts=[L['foot'],L['low'],L['mid'],L['top']]
    ys=[p[1] for p in pts]; xs=[p[0] for p in pts]; zs=[p[2] for p in pts]
    return np.interp(y,ys,xs), np.interp(y,ys,zs)
W=np.zeros((len(P),NB))
x,y,z=P[:,0],P[:,1],P[:,2]
# 1) tubuh dasar: campuran hips<->chest menurut z
wc=ss(-0.25,0.15,z); W[:,hips]=1-wc; W[:,chest]=wc
# 2) leher & kepala (di atas syal)
hz=ss(0.30,0.48,z); hy=ss(1.02,1.18,y); hh=hz*hy
headw=hh*ss(1.22,1.40,y); neckw=hh-headw
W*= (1-hh)[:,None]; W[:,neck]+=neckw; W[:,head]+=headw
# 3) ekor
tail_mask=(z<-0.70)&(y>0.18)
tp=np.array([B[t1][2],B[t2][2],B[t3][2],(0,0.36,-1.42)])
def seg_proj(p,a,b):
    ab=b-a; t=np.clip(((p-a)@ab)/(ab@ab),0,1); return t, np.linalg.norm(p-(a+np.outer(t,ab)),axis=1)
idx=np.where(tail_mask)[0]; Pt=P[idx]
ts=[];ds=[]
for s in range(3):
    t,d=seg_proj(Pt,tp[s],tp[s+1]); ts.append(t); ds.append(d)
ds=np.array(ds); ts=np.array(ts); near=ds.argmin(0)
tb=[t1,t2,t3]
blend=ss(-0.70,-0.86,z[idx])   # dekat pangkal: sebagian ikut pinggul
for n,i in enumerate(idx):
    s=near[n]; t=ts[s,n]; w=np.zeros(NB)
    # campur ke ruas berikut di ujung ruas
    if s<2 and t>0.8: a=(t-0.8)/0.2*0.5; w[tb[s]]=1-a; w[tb[s+1]]=a
    elif s>0 and t<0.2: a=(0.2-t)/0.2*0.5; w[tb[s]]=1-a; w[tb[s-1]]=a
    else: w[tb[s]]=1
    W[i]=W[i]*(1-blend[n])+w*blend[n]
# 4) kaki: keanggotaan HALUS (tanpa potongan keras) agar tidak sobek saat bergerak
#    - bagian bawah: kaki terdekat dalam radius terukur (tanpa batas garis tengah)
#    - bagian atas (paha/bahu): memudar ke tubuh menurut jarak, ketinggian, sisi
#    - syal & ekor dikecualikan secara halus
scarfness=(1-ss(0.05,0.10,np.abs(x)))*ss(0.40,0.50,y)*ss(0.26,0.36,z)
tailness=ss(-0.74,-0.86,z)*(1-ss(0.06,0.14,np.abs(x)))*ss(0.20,0.30,y)
pairs={'front':['FL','FR'],'back':['BL','BR']}
dist={}
for k,L in LEGS.items():
    cx,cz=leg_center(L,np.minimum(y,L['top'][1])); dist[k]=np.hypot(x-cx,z-cz)
for grp,ks in pairs.items():
    for k in ks:
        L=LEGS[k]; other=[o for o in ks if o!=k][0]
        nearest=dist[k]<=dist[other]
        d=dist[k]; sx=L['side']
        if L['front']: (a0,a1),(b0,b1)=(0.12,0.22),(0.45,0.55); r0=0.12
        else:          (a0,a1),(b0,b1)=(0.30,0.42),(0.52,0.62); r0=0.135
        utop=0.94
        low_m=1-ss(r0,r0+0.06,d)
        up_m=(1-ss(0.15,0.30,d))*ss(-0.02,0.07,x*sx)*(1-ss(b1,utop,y))
        t=ss(b0,b1+0.06,y)                     # peralihan bawah -> atas
        m=(low_m*(1-t)+up_m*t)*nearest
        m*=1-scarfness
        if not L['front']: m*=1-tailness
        m*=1-ss(0.90,0.98,y)
        # distribusi ke tulang kaki menurut ketinggian (kontinu)
        tp=ss(a0,a1,y); tu=ss(b0,b1,y)
        wp=1-tp; wl=tp*(1-tu); wu=tp*tu
        idx=np.where(m>1e-4)[0]
        lw=np.zeros((len(idx),NB))
        lw[:,L['p']]=wp[idx]; lw[:,L['l']]=wl[idx]; lw[:,L['u']]=wu[idx]
        mm=m[idx][:,None]
        W[idx]=W[idx]*(1-mm)+lw*mm
# normalisasi & 4 pengaruh terbesar
top4=np.argsort(-W,1)[:,:4]; Wt=np.take_along_axis(W,top4,1); Wt/=Wt.sum(1,keepdims=True)
JOINTS=top4.astype(np.uint16); WEIGHTS=Wt.astype(np.float32)
if __name__=='__main__':
    print('bones',NB,[b[0] for b in B])
    dom=top4[:,0]
    for bi in range(NB): print(f'{B[bi][0]:10s} {int((dom==bi).sum()):6d}')
