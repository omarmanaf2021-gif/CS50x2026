"""Writes synthetic lines to a file. pregen.py <first seed> <count> <out.pkl> [integers]"""
import sys,pickle,time;from functools import partial;from multiprocessing import Pool;import lines as L,examtext as X
a,n,name=int(sys.argv[1]),int(sys.argv[2]),sys.argv[3];t=time.time();f=partial(L.sample,line=getattr(X,sys.argv[4])) if len(sys.argv)>4 else L.sample
with Pool(4) as p:pickle.dump(p.map(f,range(a,a+n),chunksize=100),open(name,'wb'),4)
print(n/(time.time()-t),'lines/s')
