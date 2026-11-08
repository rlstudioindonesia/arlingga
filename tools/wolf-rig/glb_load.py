import json, struct
import numpy as np
CT={5126:np.float32,5123:np.uint16,5125:np.uint32,5121:np.uint8}
NC={'SCALAR':1,'VEC2':2,'VEC3':3,'VEC4':4,'MAT4':16}
def load(f):
    b=open(f,'rb').read(); off=12; ch=[]
    while off<len(b):
        ln,t=struct.unpack('<I4s',b[off:off+8]); ch.append(b[off+8:off+8+ln]); off+=8+ln
    j=json.loads(ch[0]); binb=ch[1]
    def acc(i):
        a=j['accessors'][i]; bv=j['bufferViews'][a['bufferView']]
        o=bv.get('byteOffset',0)+a.get('byteOffset',0); n=a['count']*NC[a['type']]
        return np.frombuffer(binb,dtype=CT[a['componentType']],count=n,offset=o).reshape(a['count'],NC[a['type']])
    return j,binb,acc
