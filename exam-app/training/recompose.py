"""Cuts real lines into words (CTC alignment) and joins words of one writer into new lines.
recompose.py <model.pt> <n> <out.pkl>"""
import sys,re,pickle,csv,collections,random;from train_read import *;import real_lines as real,lines as L
def align(lp,ids):
    """frame of every label: Viterbi over the CTC graph"""
    T=lp.shape[0];s=[0];[s.extend((i,0)) for i in ids];S=len(s);v=np.full(S,-1e9);bk=np.zeros((T,S),'i1');v[0]=lp[0,0];v[1]=lp[0,s[1]];s=np.array(s)
    skip=np.array([k>=2 and s[k]!=0 and s[k]!=s[k-2] for k in range(S)])
    for t in range(1,T):
        c=np.stack([v,np.r_[-1e9,v[:-1]],np.where(skip,np.r_[-1e9,-1e9,v[:-2]],-1e9)]);b=c.argmax(0);bk[t]=b;v=c[b,np.arange(S)]+lp[t,s]
    k=S-1 if v[-1]>v[-2] else S-2;sc=v[k];at=[[] for _ in ids]
    for t in range(T-1,-1,-1):
        if k%2:at[k//2].append(t)
        k-=bk[t,k]
    return [(min(a),max(a)) for a in at],sc/T
def words(m,a,l):
    with torch.no_grad():lp=m(batch([(a,l)])[0])[0,:,0].permute(1,0).log_softmax(-1).numpy()
    try:p,sc=align(lp,[L.ID[c] for c in l])
    except Exception:return [],-9
    ink=(a>70).sum(0);cuts=[0]
    for i,c in enumerate(l):
        if c==' ':
            x0=p[i-1][1]*4+2;x1=p[i+1][0]*4+2
            if x1<=x0:x1=x0+4
            seg=ink[x0:x1+1];
            if not len(seg) or seg.min()>1:cuts.append(None);continue
            z=np.where(seg==seg.min())[0];cuts.append(x0+int(z[len(z)//2]))
    cuts.append(a.shape[1]);o=[]
    for w,x0,x1 in zip(l.split(' '),cuts,cuts[1:]):
        if x0 is None or x1 is None or x1-x0<6:continue
        q=a[:,x0:x1];c=np.where(q.max(0)>70)[0]
        if len(c):o.append((q[:,max(0,c[0]-1):c[-1]+2],w))
    return o,sc
if __name__=="__main__":
    torch.set_num_threads(1);m=ReadNet();m.load_state_dict(torch.load(sys.argv[1]));m.eval();D='saqr/SAQR_Dataset/';W=collections.defaultdict(list);sc=[]
    for r in csv.DictReader(open(D+'manifest.csv',encoding='utf-8-sig')):
        if r['split']!='train':continue
        l=real.label(real.clean(r['text']))
        if not l or any(c not in L.ID for c in l):continue
        a=real.image(D+r['hw_path'])
        if a is None or a.shape[1]<len(l)*5:continue
        w,s=words(m,a,l);sc.append(s)
        if s>-.22:W[r['student_id']]+=w       # badly matching labels are left out
    print('writers',len(W),'words',sum(map(len,W.values())),'kept',np.mean(np.array(sc)>-.22),flush=True)
    R=random.Random(9);K=[k for k in W if len(W[k])>12];n=int(sys.argv[2]);out=[];syn=pickle.load(open('lines.pkl','rb'))
    syn=[(a,l) for a,l in syn[:60000]+pickle.load(open('integers.pkl','rb')) if len(l)<16 and not re.search('[ء-ي]{3}',l)];print(len(syn),'short number/formula pieces')
    while len(out)<n:
        k=R.choice(K);b=[R.choice(W[k]) for _ in range(R.choice([1,2,3,4,5,6,7,8]))];img=[];lab=[];g0=R.uniform(4,20)
        if R.random()<.45:b.insert(R.choice([0,len(b),R.randint(0,len(b))]),R.choice(syn))
        for a,l in b:
            if img:img.append(np.zeros((L.H,int(max(3,R.gauss(g0,g0*.3))+(R.randint(40,200) if R.random()<.05 else 0))),'u1'))
            y=int(R.gauss(0,1.2));M=np.float32([[R.uniform(.88,1.12),0,0],[0,1,y]]);img.append(cv2.warpAffine(a,M,(max(3,int(a.shape[1]*M[0,0])),L.H)));lab.append(l)
        a=np.hstack([np.zeros((L.H,R.randint(6,24)),'u1')]+img+[np.zeros((L.H,R.randint(6,24)),'u1')])
        if a.shape[1]<1500:out.append((a," ".join(lab)))
    pickle.dump(out,open(sys.argv[3],'wb'))
