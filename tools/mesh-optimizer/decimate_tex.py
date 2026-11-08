"""Penyederhanaan mesh GLB yang menjaga jahitan UV (MeshLab quadric-with-texture)
lalu kompres tekstur ke JPEG 1024px. Pemakaian: decimate_tex.py SRC OUT TARGET_TRIS"""
import sys, io, os, json, struct, tempfile
sys.path.insert(0,'/tmp/claude-0/pyenv/lib2'); sys.path.insert(0,'/tmp/claude-0/tools')
import numpy as np, pymeshlab
from glb_load import load
from PIL import Image
def decimate(P, UV, F, target):
    tmp=tempfile.mkdtemp(); obj=os.path.join(tmp,'m.obj')
    with open(obj,'w') as f:
        f.write(''.join(f'v {a:.6f} {b:.6f} {c:.6f}\n' for a,b,c in P))
        f.write(''.join(f'vt {u:.6f} {v:.6f}\n' for u,v in UV))
        f.write(''.join(f'f {a+1}/{a+1} {b+1}/{b+1} {c+1}/{c+1}\n' for a,b,c in F))
    ms=pymeshlab.MeshSet(); ms.load_new_mesh(obj)
    ms.meshing_merge_close_vertices(threshold=pymeshlab.PercentageValue(0.001))
    ms.meshing_decimation_quadric_edge_collapse_with_texture(targetfacenum=int(target),qualitythr=0.5,
        extratcoordw=1.0,preserveboundary=os.environ.get('KEEP_BORDER','1')=='1',boundaryweight=float(os.environ.get('BORDER_W','1.0')),optimalplacement=True,preservenormal=True,planarquadric=True)
    m=ms.current_mesh(); V=m.vertex_matrix(); Fm=m.face_matrix(); W=m.wedge_tex_coord_matrix()  # (nf*3,2)
    # vertex unik per (indeks vertex, uv sudut)
    lut={}; outP=[]; outUV=[]; newF=np.zeros_like(Fm)
    for fi in range(len(Fm)):
        for c in range(3):
            vi=int(Fm[fi,c]); uv=W[fi*3+c]; k=(vi,round(float(uv[0]),6),round(float(uv[1]),6))
            if k not in lut: lut[k]=len(outP); outP.append(V[vi]); outUV.append(uv)
            newF[fi,c]=lut[k]
    return np.array(outP),np.array(outUV),newF
def smooth_normals(P,F):
    fn=np.cross(P[F[:,1]]-P[F[:,0]],P[F[:,2]]-P[F[:,0]]); N=np.zeros_like(P)
    # gabungkan normal vertex yang posisinya sama (lintas jahitan UV) agar halus
    key=np.round(P/1e-6).astype(np.int64); _,inv=np.unique(key,axis=0,return_inverse=True); inv=inv.reshape(-1)
    acc_=np.zeros((inv.max()+1,3))
    for c in range(3): np.add.at(acc_,inv[F[:,c]],fn)
    N=acc_[inv]; return N/(np.linalg.norm(N,axis=1,keepdims=True)+1e-12)
def write_glb(OUT,P,N,UV,F,src_json,src_bin,name,extra_nodes=None):
    bin_=bytearray(); views=[]; accs=[]
    def view(data,target=None):
        while len(bin_)%4: bin_.append(0)
        v={'buffer':0,'byteOffset':len(bin_),'byteLength':len(data)}
        if target: v['target']=target
        bin_.extend(data); views.append(v); return len(views)-1
    def A(arr,ct,typ,target=None,mm=False):
        arr=np.ascontiguousarray(arr); a={'bufferView':view(arr.tobytes(),target),'componentType':ct,'count':int(len(arr)),'type':typ}
        if mm: a['min']=arr.min(0).tolist(); a['max']=arr.max(0).tolist()
        accs.append(a); return len(accs)-1
    ap=A(P.astype(np.float32),5126,'VEC3',34962,True); an=A(N.astype(np.float32),5126,'VEC3',34962); au=A(UV.astype(np.float32),5126,'VEC2',34962)
    idx=F.reshape(-1); ai=A(idx.astype(np.uint16 if idx.max()<65536 else np.uint32),5123 if idx.max()<65536 else 5125,'SCALAR',34963)
    images=[]
    for im in src_json['images']:
        bv=src_json['bufferViews'][im['bufferView']]; data=src_bin[bv.get('byteOffset',0):bv.get('byteOffset',0)+bv['byteLength']]
        img=Image.open(io.BytesIO(data)); img.load()
        if max(img.size)>1024: r=1024/max(img.size); img=img.resize((round(img.size[0]*r),round(img.size[1]*r)),Image.LANCZOS)
        o=io.BytesIO(); img.convert('RGB').save(o,'JPEG',quality=84,optimize=True); images.append({'bufferView':view(o.getvalue()),'mimeType':'image/jpeg'})
    gl={'asset':{'version':'2.0','generator':'Transformath mesh optimizer (MeshLab)'},'scene':0,'scenes':[{'nodes':[0]}],
     'nodes':[{'name':name,'mesh':0}],'meshes':[{'name':name,'primitives':[{'attributes':{'POSITION':ap,'NORMAL':an,'TEXCOORD_0':au},'indices':ai,'material':0}]}],
     'materials':src_json['materials'],'textures':src_json['textures'],'images':images,'samplers':src_json.get('samplers',[{}]),'accessors':accs,'bufferViews':views,'buffers':[{'byteLength':0}]}
    while len(bin_)%4: bin_.append(0)
    gl['buffers'][0]['byteLength']=len(bin_)
    jb=json.dumps(gl,separators=(',',':')).encode()
    while len(jb)%4: jb+=b' '
    out=struct.pack('<4sII',b'glTF',2,12+8+len(jb)+8+len(bin_))+struct.pack('<I4s',len(jb),b'JSON')+jb+struct.pack('<I4s',len(bin_),b'BIN\x00')+bytes(bin_)
    open(OUT,'wb').write(out); return len(out)
if __name__=='__main__':
    SRC,OUT,T=sys.argv[1],sys.argv[2],int(sys.argv[3]); name=sys.argv[4] if len(sys.argv)>4 else 'Model'
    j,binb,acc=load(SRC); pr=j['meshes'][0]['primitives'][0]
    P=acc(pr['attributes']['POSITION']).astype(float); UV=acc(pr['attributes']['TEXCOORD_0']).astype(float); F=acc(pr['indices']).reshape(-1,3)
    P2,UV2,F2=decimate(P,UV,F,T)
    P2-=np.array([(P2[:,0].min()+P2[:,0].max())/2,P2[:,1].min(),(P2[:,2].min()+P2[:,2].max())/2])
    N2=smooth_normals(P2,F2)
    n=write_glb(OUT,P2,N2,UV2,F2,j,binb,name)
    print('tris',len(F),'->',len(F2),'verts',len(P),'->',len(P2),'bytes',n,'bbox',P2.min(0).round(3),P2.max(0).round(3))
