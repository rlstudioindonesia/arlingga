"""Rig sayap untuk model burung tanpa rig + animasi kepak (Flap)."""
import sys, json, struct, io; sys.path.insert(0,'/tmp/claude-0/tools')
import numpy as np
from glb_load import load
SRC,OUT=sys.argv[1],sys.argv[2]
j,binb,acc=load(SRC); pr=j['meshes'][0]['primitives'][0]
P=acc(pr['attributes']['POSITION']).astype(float); N=acc(pr['attributes']['NORMAL']).astype(float)
UV=acc(pr['attributes']['TEXCOORD_0']).astype(np.float32); IDX=acc(pr['indices']).reshape(-1)
def ss(a,b,x): t=np.clip((x-a)/(b-a),0,1); return t*t*(3-2*t)
B=[('root',-1,(0,0,0)),('body',0,(0,.55,0)),
   ('wingL1',1,(-.30,.55,.15)),('wingL2',2,(-.62,.62,.14)),
   ('wingR1',1,(.30,.55,.15)),('wingR2',4,(.62,.62,.14))]
NB=len(B); pos=lambda i: np.array(B[i][2],float)
x,y,z=P[:,0],P[:,1],P[:,2]; ax=np.abs(x)
W=np.zeros((len(P),NB)); W[:,1]=1
wing=ss(.25,.35,ax)*ss(.30,.40,y)*(1-ss(.30,.40,z))*ss(-.05,.04,z)
tip=ss(.54,.68,ax)
for side,(b1,b2) in ((-1,(2,3)),(1,(4,5))):
    m=(np.sign(x)==side)*wing
    W[:,1]-=m; W[:,b1]+=m*(1-tip); W[:,b2]+=m*tip
W=np.clip(W,0,None); W/=W.sum(1,keepdims=True)
top=np.argsort(-W,1)[:,:4]; WT=np.take_along_axis(W,top,1); WT/=WT.sum(1,keepdims=True)
J4=top.astype(np.uint16); W4=WT.astype(np.float32)
T=.42
def qz(a): return np.array([0,0,np.sin(a/2),np.cos(a/2)],np.float32)
def pose(t):
    w=2*np.pi*t/T; a=.85*np.sin(w); a2=.45*np.sin(w-.7)
    r={b[0]:np.array([0,0,0,1],np.float32) for b in B}
    r['wingL1']=qz(-a); r['wingL2']=qz(-a2); r['wingR1']=qz(a); r['wingR2']=qz(a2)
    return r, np.array([0,.035*np.sin(w+np.pi/2),0],np.float32)
# ---- tulis GLB ----
bin_=bytearray(); views=[]; accs=[]
def view(d,t=None):
    while len(bin_)%4: bin_.append(0)
    v={'buffer':0,'byteOffset':len(bin_),'byteLength':len(d)}
    if t: v['target']=t
    bin_.extend(d); views.append(v); return len(views)-1
def A(a,ct,typ,t=None,mm=False):
    a=np.ascontiguousarray(a); r={'bufferView':view(a.tobytes(),t),'componentType':ct,'count':int(len(a)),'type':typ}
    if mm: r['min']=a.min(0).tolist(); r['max']=a.max(0).tolist()
    accs.append(r); return len(accs)-1
ap=A(P.astype(np.float32),5126,'VEC3',34962,True); an=A(N.astype(np.float32),5126,'VEC3',34962); au=A(UV,5126,'VEC2',34962)
aj=A(J4,5123,'VEC4',34962); aw=A(W4,5126,'VEC4',34962)
ai=A(IDX.astype(np.uint16 if IDX.max()<65536 else np.uint32),5123 if IDX.max()<65536 else 5125,'SCALAR',34963)
nodes=[{'name':'Bird','mesh':0,'skin':0}]
for i,(n,p,_) in enumerate(B):
    nd={'name':n,'translation':(pos(i)-(pos(p) if p>=0 else 0)).tolist()}
    kids=[c+1 for c,(n2,p2,_) in enumerate(B) if p2==i]
    if kids: nd['children']=kids
    nodes.append(nd)
IBM=np.array([np.block([[np.eye(3),-pos(i)[:,None]],[np.zeros((1,3)),np.ones((1,1))]]).T.reshape(-1) for i in range(NB)],np.float32)
aibm=A(IBM,5126,'MAT4')
K=20; ts=np.linspace(0,T,K+1).astype(np.float32); at=A(ts[:,None],5126,'SCALAR',None,True)
poses=[pose(float(t)) for t in ts]; samplers=[]; channels=[]
for i,(n,_,_) in enumerate(B):
    q=np.array([pp[0][n] for pp in poses],np.float32)
    if np.allclose(q,[0,0,0,1]): continue
    samplers.append({'input':at,'output':A(q,5126,'VEC4'),'interpolation':'LINEAR'}); channels.append({'sampler':len(samplers)-1,'target':{'node':i+1,'path':'rotation'}})
tr=np.array([pos(1)+pp[1] for pp in poses],np.float32)
samplers.append({'input':at,'output':A(tr,5126,'VEC3'),'interpolation':'LINEAR'}); channels.append({'sampler':len(samplers)-1,'target':{'node':2,'path':'translation'}})
images=[]
for im in j['images']:
    bv=j['bufferViews'][im['bufferView']]; images.append({'bufferView':view(binb[bv.get('byteOffset',0):bv.get('byteOffset',0)+bv['byteLength']]),'mimeType':im['mimeType']})
gl={'asset':{'version':'2.0','generator':'Transformath bird rigger'},'scene':0,'scenes':[{'nodes':[0,1]}],'nodes':nodes,
 'meshes':[{'name':'Bird','primitives':[{'attributes':{'POSITION':ap,'NORMAL':an,'TEXCOORD_0':au,'JOINTS_0':aj,'WEIGHTS_0':aw},'indices':ai,'material':0}]}],
 'skins':[{'joints':[i+1 for i in range(NB)],'inverseBindMatrices':aibm,'skeleton':1}],
 'animations':[{'name':'Flap','samplers':samplers,'channels':channels}],
 'materials':j['materials'],'textures':j['textures'],'images':images,'samplers':j.get('samplers',[{}]),'accessors':accs,'bufferViews':views,'buffers':[{'byteLength':0}]}
while len(bin_)%4: bin_.append(0)
gl['buffers'][0]['byteLength']=len(bin_)
jb=json.dumps(gl,separators=(',',':')).encode()
while len(jb)%4: jb+=b' '
out=struct.pack('<4sII',b'glTF',2,12+8+len(jb)+8+len(bin_))+struct.pack('<I4s',len(jb),b'JSON')+jb+struct.pack('<I4s',len(bin_),b'BIN\x00')+bytes(bin_)
open(OUT,'wb').write(out); print('wrote',len(out),'bytes; wing verts',int((W[:,2:].sum(1)>.5).sum()))
