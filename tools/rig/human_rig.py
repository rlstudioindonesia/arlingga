"""Rig humanoid untuk model T-pose tanpa rig (animasi digerakkan dari JS)."""
import sys, json, struct; sys.path.insert(0,'/tmp/claude-0/tools')
import numpy as np
from glb_load import load
SRC,OUT=sys.argv[1],sys.argv[2]
j,binb,acc=load(SRC); pr=j['meshes'][0]['primitives'][0]
P=acc(pr['attributes']['POSITION']).astype(float); N=acc(pr['attributes']['NORMAL']).astype(float)
UV=acc(pr['attributes']['TEXCOORD_0']).astype(np.float32); IDX=acc(pr['indices']).reshape(-1)
def ss(a,b,x): t=np.clip((x-a)/(b-a),0,1); return t*t*(3-2*t)
B=[('root',-1,(0,0,0)),('hips',0,(0,.70,-.03)),('spine',1,(0,.95,-.03)),('chest',2,(0,1.20,-.05)),('head',3,(0,1.52,-.03)),
   ('upperArmL',3,(-.24,1.375,-.08)),('foreArmL',5,(-.52,1.375,-.08)),('upperArmR',3,(.24,1.375,-.08)),('foreArmR',7,(.52,1.375,-.08)),
   ('thighL',1,(-.12,.68,-.03)),('shinL',9,(-.15,.34,-.03)),('thighR',1,(.12,.68,-.03)),('shinR',11,(.15,.34,-.03))]
NB=len(B); pos=lambda i: np.array(B[i][2],float)
x,y,z=P[:,0],P[:,1],P[:,2]; ax=np.abs(x); W=np.zeros((len(P),NB))
# tubuh
ch=ss(.95,1.15,y); hd=ss(1.47,1.56,y); sp=ss(.74,.92,y)
W[:,1]=1-sp; W[:,2]=sp*(1-ch); W[:,3]=ch*(1-hd); W[:,4]=hd
# lengan
arm=ss(.17,.27,ax)*ss(1.17,1.26,y)*(1-ss(1.52,1.60,y)); fore=ss(.42,.56,ax)
for side,(u,f) in ((-1,(5,6)),(1,(7,8))):
    m=arm*(np.sign(x)==side); W*=(1-m)[:,None]; W[:,u]+=m*(1-fore); W[:,f]+=m*fore
# kaki
leg=1-ss(.60,.74,y); shin=1-ss(.27,.41,y)
for side,(t,s) in ((-1,(9,10)),(1,(11,12))):
    m=leg*(np.sign(x)==side)*ss(.0,.03,ax)*(1-arm)
    W*=(1-m)[:,None]; W[:,t]+=m*(1-shin); W[:,s]+=m*shin
W=np.clip(W,0,None); W/=W.sum(1,keepdims=True)
top=np.argsort(-W,1)[:,:4]; WT=np.take_along_axis(W,top,1); WT/=WT.sum(1,keepdims=True)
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
aj=A(top.astype(np.uint16),5123,'VEC4',34962); aw=A(WT.astype(np.float32),5126,'VEC4',34962)
ai=A(IDX.astype(np.uint16 if IDX.max()<65536 else np.uint32),5123 if IDX.max()<65536 else 5125,'SCALAR',34963)
nodes=[{'name':'Worker','mesh':0,'skin':0}]
for i,(n,p,_) in enumerate(B):
    nd={'name':n,'translation':(pos(i)-(pos(p) if p>=0 else 0)).tolist()}
    kids=[c+1 for c,(n2,p2,_) in enumerate(B) if p2==i]
    if kids: nd['children']=kids
    nodes.append(nd)
IBM=np.array([np.block([[np.eye(3),-pos(i)[:,None]],[np.zeros((1,3)),np.ones((1,1))]]).T.reshape(-1) for i in range(NB)],np.float32)
aibm=A(IBM,5126,'MAT4')
images=[]
for im in j['images']:
    bv=j['bufferViews'][im['bufferView']]; images.append({'bufferView':view(binb[bv.get('byteOffset',0):bv.get('byteOffset',0)+bv['byteLength']]),'mimeType':im['mimeType']})
gl={'asset':{'version':'2.0','generator':'Transformath humanoid rigger'},'scene':0,'scenes':[{'nodes':[0,1]}],'nodes':nodes,
 'meshes':[{'name':'Worker','primitives':[{'attributes':{'POSITION':ap,'NORMAL':an,'TEXCOORD_0':au,'JOINTS_0':aj,'WEIGHTS_0':aw},'indices':ai,'material':0}]}],
 'skins':[{'joints':[i+1 for i in range(NB)],'inverseBindMatrices':aibm,'skeleton':1}],
 'materials':j['materials'],'textures':j['textures'],'images':images,'samplers':j.get('samplers',[{}]),'accessors':accs,'bufferViews':views,'buffers':[{'byteLength':0}]}
while len(bin_)%4: bin_.append(0)
gl['buffers'][0]['byteLength']=len(bin_)
jb=json.dumps(gl,separators=(',',':')).encode()
while len(jb)%4: jb+=b' '
out=struct.pack('<4sII',b'glTF',2,12+8+len(jb)+8+len(bin_))+struct.pack('<I4s',len(jb),b'JSON')+jb+struct.pack('<I4s',len(bin_),b'BIN\x00')+bytes(bin_)
open(OUT,'wb').write(out); print('wrote',len(out))
