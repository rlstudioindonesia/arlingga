import sys, io, json, struct; sys.path.insert(0,'/tmp/claude-0/tools')
from wolf_anim import *
from PIL import Image
OUT=sys.argv[1]
src_bv=j['bufferViews']
bin_=bytearray(); views=[]; accs=[]
def add_view(data, target=None):
    while len(bin_)%4: bin_.append(0)
    v={'buffer':0,'byteOffset':len(bin_),'byteLength':len(data)}
    if target: v['target']=target
    bin_.extend(data); views.append(v); return len(views)-1
def add_acc(arr, ctype, typ, target=None, minmax=False, normalized=False):
    arr=np.ascontiguousarray(arr)
    bv=add_view(arr.tobytes(), target)
    a={'bufferView':bv,'componentType':ctype,'count':int(arr.shape[0]),'type':typ}
    if minmax: a['min']=arr.min(0).tolist(); a['max']=arr.max(0).tolist()
    accs.append(a); return len(accs)-1
UV=acc(pr['attributes']['TEXCOORD_0']).astype(np.float32)
IDX=acc(pr['indices'])
Nn=N/np.linalg.norm(N,axis=1,keepdims=True)
a_pos=add_acc(P.astype(np.float32),5126,'VEC3',34962,True)
a_nrm=add_acc(Nn.astype(np.float32),5126,'VEC3',34962)
a_uv=add_acc(UV,5126,'VEC2',34962)
a_j=add_acc(JOINTS.astype(np.uint16),5123,'VEC4',34962)
a_w=add_acc(WEIGHTS.astype(np.float32),5126,'VEC4',34962)
a_i=add_acc(IDX.astype(np.uint32 if IDX.max()>65535 else np.uint16).reshape(-1), 5125 if IDX.max()>65535 else 5123,'SCALAR',34963)
# nodes: 0 = mesh node, 1..NB = bones
nodes=[{'name':'Wolf','mesh':0,'skin':0}]
bone_node=lambda bi: bi+1
for bi,(n,p,pos) in enumerate(B):
    nd={'name':n,'translation':local_pos(bi).tolist()}
    kids=[bone_node(c) for c,(n2,p2,_) in enumerate(B) if p2==bi]
    if kids: nd['children']=kids
    nodes.append(nd)
IBM=np.array([np.block([[np.eye(3),-B[bi][2][:,None]],[np.zeros((1,3)),np.ones((1,1))]]).T.reshape(-1) for bi in range(NB)],dtype=np.float32)
a_ibm=add_acc(IBM,5126,'MAT4')
skin={'joints':[bone_node(bi) for bi in range(NB)],'inverseBindMatrices':a_ibm,'skeleton':bone_node(0)}
# animasi
K=24; times=np.linspace(0,T,K+1).astype(np.float32)
a_t=add_acc(times[:,None],5126,'SCALAR',None,True)
samplers=[]; channels=[]
poses=[pose(float(t)) for t in times]
for bi,(n,p,pos) in enumerate(B):
    q=np.array([ps[0][n] for ps in poses],dtype=np.float32)
    if np.allclose(q,[0,0,0,1]): continue
    # jaga kesinambungan tanda quaternion
    for i in range(1,len(q)):
        if np.dot(q[i],q[i-1])<0: q[i]=-q[i]
    samplers.append({'input':a_t,'output':add_acc(q,5126,'VEC4'),'interpolation':'LINEAR'})
    channels.append({'sampler':len(samplers)-1,'target':{'node':bone_node(bi),'path':'rotation'}})
tr=np.array([local_pos(0)+ps[1] for ps in poses],dtype=np.float32)
samplers.append({'input':a_t,'output':add_acc(tr,5126,'VEC3'),'interpolation':'LINEAR'})
channels.append({'sampler':len(samplers)-1,'target':{'node':bone_node(0),'path':'translation'}})
# tekstur dikompres
images=[]
for im_i,im in enumerate(j['images']):
    bv=src_bv[im['bufferView']]; data=binb[bv.get('byteOffset',0):bv.get('byteOffset',0)+bv['byteLength']]
    img=Image.open(io.BytesIO(data)); img.load()
    alpha=img.mode in('RGBA','LA') and img.getchannel('A').getextrema()[0]<250
    if max(img.size)>1024:
        r=1024/max(img.size); img=img.resize((round(img.size[0]*r),round(img.size[1]*r)),Image.LANCZOS)
    o=io.BytesIO()
    if alpha: img.save(o,'PNG',optimize=True); mime='image/png'
    else: img.convert('RGB').save(o,'JPEG',quality=84,optimize=True); mime='image/jpeg'
    images.append({'bufferView':add_view(o.getvalue()),'mimeType':mime})
gl={'asset':{'version':'2.0','generator':'Transformath wolf rigger (auto-rig dari mesh Meshy)'},
 'scene':0,'scenes':[{'nodes':[0,bone_node(0)]}],'nodes':nodes,
 'meshes':[{'name':'Wolf','primitives':[{'attributes':{'POSITION':a_pos,'NORMAL':a_nrm,'TEXCOORD_0':a_uv,'JOINTS_0':a_j,'WEIGHTS_0':a_w},'indices':a_i,'material':0}]}],
 'skins':[skin],'animations':[{'name':'Running','samplers':samplers,'channels':channels}],
 'materials':j['materials'],'textures':j['textures'],'images':images,'samplers':j.get('samplers',[{}]),
 'accessors':accs,'bufferViews':views,'buffers':[{'byteLength':0}]}
while len(bin_)%4: bin_.append(0)
gl['buffers'][0]['byteLength']=len(bin_)
jb=json.dumps(gl,separators=(',',':')).encode()
while len(jb)%4: jb+=b' '
out=struct.pack('<4sII',b'glTF',2,12+8+len(jb)+8+len(bin_))+struct.pack('<I4s',len(jb),b'JSON')+jb+struct.pack('<I4s',len(bin_),b'BIN\x00')+bytes(bin_)
open(OUT,'wb').write(out); print('wrote',OUT,len(out),'bytes; bones',NB,'channels',len(channels))
