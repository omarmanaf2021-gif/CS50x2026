import sys,pickle;from multiprocessing import Pool;import lines as L,time
a,n,name=int(sys.argv[1]),int(sys.argv[2]),sys.argv[3];t=time.time()
with Pool(4) as p:pickle.dump(p.map(L.sample,range(a,a+n),chunksize=100),open(name,'wb'),4)
print(n/(time.time()-t),'lines/s')
