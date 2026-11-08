import sys; sys.path.insert(0,'/tmp/claude-0/tools')
from wolf_rig import *
T=0.6  # durasi satu langkah lari (detik)
PH={'FL':0.0,'FR':0.1,'BL':0.5,'BR':0.6}
def qx(a): return np.array([np.sin(a/2),0,0,np.cos(a/2)])
def qy(a): return np.array([0,np.sin(a/2),0,np.cos(a/2)])
def qmul(a,b):
    x1,y1,z1,w1=a; x2,y2,z2,w2=b
    return np.array([w1*x2+x1*w2+y1*z2-z1*y2, w1*y2-x1*z2+y1*w2+z1*x2, w1*z2+x1*y2-y1*x2+z1*w2, w1*w2-x1*x2-y1*y2-z1*z2])
def pose(t):
    """Rotasi lokal (quaternion xyzw) tiap tulang + translasi akar pada waktu t."""
    rot={b[0]:np.array([0,0,0,1.0]) for b in B}
    w0=2*np.pi*t/T
    for k,L in LEGS.items():
        w=w0+2*np.pi*PH[k]; rec=max(0.0,np.cos(w))   # fase ayun maju (kaki diangkat)
        if L['front']:
            rot[k+'_upper']=qx(-0.50*np.sin(w))
            rot[k+'_lower']=qx(0.85*rec)
            rot[k+'_paw']=qx(-0.35*rec)
        else:
            rot[k+'_upper']=qx(-0.42*np.sin(w))
            rot[k+'_lower']=qx(0.55*rec)
            rot[k+'_paw']=qx(-0.45*rec)
    rot['hips']=qx(0.05*np.sin(w0))
    rot['chest']=qx(-0.10*np.sin(w0))
    rot['neck']=qx(0.07*np.sin(w0+1.0))
    rot['head']=qx(-0.05*np.sin(w0+1.0))
    rot['tail1']=qmul(qy(0.18*np.sin(w0)),qx(0.30+0.12*np.sin(w0+np.pi)))
    rot['tail2']=qx(0.10*np.sin(w0+0.8)); rot['tail3']=qx(0.10*np.sin(w0+1.6))
    root_t=np.array([0,0.045*np.sin(w0+0.6),0])
    return rot,root_t
def qmat(q):
    x,y,z,w=q
    return np.array([[1-2*(y*y+z*z),2*(x*y-z*w),2*(x*z+y*w)],[2*(x*y+z*w),1-2*(x*x+z*z),2*(y*z-x*w)],[2*(x*z-y*w),2*(y*z+x*w),1-2*(x*x+y*y)]])
def local_pos(bi):
    n,p,pos=B[bi]; return pos-(B[p][2] if p>=0 else 0)
def skin(t):
    rot,rt=pose(t); G=[None]*NB
    for bi,(n,p,pos) in enumerate(B):
        M=np.eye(4); M[:3,:3]=qmat(rot[n]); M[:3,3]=local_pos(bi)+(rt if p<0 else 0)
        G[bi]=M if p<0 else G[p]@M
    S=np.array([G[bi]@np.block([[np.eye(3),-B[bi][2][:,None]],[np.zeros((1,3)),np.ones((1,1))]]) for bi in range(NB)])
    Ph=np.c_[P,np.ones(len(P))]
    out=np.zeros((len(P),3))
    for k in range(4):
        Mk=S[JOINTS[:,k]]
        out+=WEIGHTS[:,k:k+1]*np.einsum('nij,nj->ni',Mk,Ph)[:,:3]
    return out
if __name__=='__main__':
    from wolf_wview import shade
    from PIL import Image
    frames=[0,0.1,0.2,0.3,0.4,0.5]
    ims=[shade(skin(f),2,1,0,title=f't={f}s') for f in frames]
    o=Image.new('RGB',(len(ims)*430,420),'black')
    for k,im in enumerate(ims): o.paste(im,(k*430,0))
    o.save('/tmp/claude-0/wolf_run.png')
    # cek peregangan: rasio panjang tepi maksimum terhadap bind pose
    E=np.vstack([I[:,[0,1]],I[:,[1,2]],I[:,[2,0]]])
    L0=np.linalg.norm(P[E[:,0]]-P[E[:,1]],axis=1)+1e-9
    for f in np.linspace(0,T,9):
        Q=skin(f); L1=np.linalg.norm(Q[E[:,0]]-Q[E[:,1]],axis=1); r=L1/L0
        print(f't={f:.3f} stretch max {r.max():.2f}  p99 {np.percentile(r,99):.2f}  min {r.min():.2f}  feet minY {Q[:,1].min():+.3f}')
