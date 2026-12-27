"""Trains ReadNet, a small CTC line reader. Usage: python train_read.py <minutes> <learning rate> <resume.pt or -> <lines.pkl>... (lines come from pregen.py)"""
import torch,torch.nn as nn,torch.nn.functional as F,numpy as np,random,time,sys,os,cv2,glob
from multiprocessing import Pool
cv2.setNumThreads(0)
import lines as L
def cb(i,o,k=3,s=1,g=1,a=True):
    p=k//2 if isinstance(k,int) else tuple(q//2 for q in k);return nn.Sequential(nn.Conv2d(i,o,k,s,p,groups=g,bias=False),nn.BatchNorm2d(o),*([nn.ReLU(True)] if a else []))
class IR(nn.Module):  # inverted residual
    def __init__(s,i,o,st=(1,1),e=2,k=3):
        super().__init__();s.r=i==o and st==(1,1);s.f=nn.Sequential(cb(i,i*e,1),cb(i*e,i*e,k,st,i*e),cb(i*e,o,1,a=False))
    def forward(s,x):return x+s.f(x) if s.r else s.f(x)
class T1(nn.Module):  # wide horizontal context
    def __init__(s,c,k,dr=0):
        super().__init__();s.f=nn.Sequential(cb(c,c,(1,k),1,c),cb(c,c*2,1),nn.Conv2d(c*2,c,1,bias=False),nn.BatchNorm2d(c),nn.Dropout(dr))
    def forward(s,x):return x+s.f(x)
class ReadNet(nn.Module):
    def __init__(s,n=len(L.CH)+1,c=(16,40,88,152),d=272):
        super().__init__()
        s.f=nn.Sequential(cb(1,c[0],3,2),IR(c[0],c[0],e=1),IR(c[0],c[1],(2,2)),IR(c[1],c[1]),IR(c[1],c[1]),IR(c[1],c[2],(2,1)),IR(c[2],c[2]),IR(c[2],c[2],k=5),IR(c[2],c[2]),IR(c[2],c[3],(2,1)),IR(c[3],c[3],k=5),IR(c[3],c[3]),
            nn.Conv2d(c[3],d,(3,1),bias=False),nn.BatchNorm2d(d),nn.ReLU(True),*[T1(d,k) for k in(9,13,17,21,25,9)],nn.ReLU(True),nn.Dropout(.1),nn.Conv2d(d,n,1))
    def forward(s,x):return s.f(x)  # N,C,1,W/4
def gen(i):return L.sample(i)
def batch(b):
    w=max(a.shape[1] for a,_ in b);w=(w+15)//16*16;x=np.zeros((len(b),1,L.H,w),'f')
    for i,(a,_) in enumerate(b):x[i,0,:,:a.shape[1]]=a/255.
    y=[[L.ID[c] for c in l] for _,l in b];return torch.from_numpy(x),torch.tensor(sum(y,[])),torch.tensor([len(q) for q in y]),torch.tensor([a.shape[1]//4 for a,_ in b])
def greedy(o):
    r=[]
    for p in o.argmax(1)[:,0].numpy():r.append("".join(L.CH[k-1] for j,k in enumerate(p) if k and (j==0 or p[j-1]!=k)))
    return r
def ed(a,b):
    p=list(range(len(b)+1))
    for i,x in enumerate(a):
        c=[i+1]
        for j,y in enumerate(b):c.append(min(p[j+1]+1,c[j]+1,p[j]+(x!=y)))
        p=c
    return p[-1]
def cer(m,D):
    m.eval();e=n=0;S=[]
    with torch.no_grad():
        for k in range(0,len(D),16):
            x,*_=batch(D[k:k+16])
            for t,(_,l) in zip(greedy(m(x)),D[k:k+16]):e+=ed(l,t.strip());n+=len(l);S.append((t.strip(),l))
    m.train();return e/n,S
def jitter(b,R):
    o=[]
    for a,l in b:
        if R.random()<.5:a=cv2.resize(a,(max(24,int(a.shape[1]*R.uniform(.88,1.14))),L.H),interpolation=cv2.INTER_LINEAR)
        if R.random()<.4:a=cv2.warpAffine(a,np.float32([[1,R.uniform(-.15,.15),0],[0,R.uniform(.9,1.08),R.uniform(-2,3)]]),(a.shape[1],L.H))
        if R.random()<.3:a=np.clip(a.astype('f')*R.uniform(.7,1.3)+np.random.normal(0,R.uniform(0,14),a.shape),0,255).astype('u1')
        if R.random()<.5:   # uneven letters: a smooth random displacement
            h,w=a.shape;n=max(2,w//R.randint(14,40));g=np.random.normal(0,1,(2,4,n)).astype('f')
            d=[cv2.resize(q,(w,h),interpolation=cv2.INTER_CUBIC)*R.uniform(.5,2.4) for q in g]
            y,x=np.mgrid[0:h,0:w].astype('f');a=cv2.remap(a,x+d[0],y+d[1],cv2.INTER_LINEAR)
        if R.random()<.12:a=(cv2.dilate if R.random()<.6 else cv2.erode)(a,np.ones((2,2),'u1'))
        o.append((a,l))
    return o
if __name__=="__main__":
    import pickle
    mins=float(sys.argv[1]);lr0=float(sys.argv[2]);torch.set_num_threads(4);torch.manual_seed(1);R=random.Random(time.time())
    val=[gen(9*10**8+i) for i in range(256)];m=ReadNet()
    if sys.argv[3]!='-':m.load_state_dict(torch.load(sys.argv[3]))
    D=[]
    for f in sys.argv[4:]:D+=pickle.load(open(f,'rb'))
    D.sort(key=lambda s:s[0].shape[1]);print(len(D),'lines',sum(p.numel() for p in m.parameters()),'params',flush=True)
    m=m.to(memory_format=torch.channels_last);ema={k:v.clone() for k,v in m.state_dict().items()}
    opt=torch.optim.AdamW(m.parameters(),lr0,weight_decay=2e-3);t0=time.time();it=0;run=5.
    while (e:=time.time()-t0)<mins*60:
        lr=lr0*min(1,(it+1)/200)*(.5*(1+np.cos(np.pi*e/mins/60)))+1e-5
        for g in opt.param_groups:g['lr']=lr
        k=R.randrange(len(D)-300);b=jitter(R.sample(D[k:k+300],24),R)   # similar widths together
        x,y,yl,xl=batch(b)
        with torch.autocast('cpu',torch.bfloat16):o=m(x.to(memory_format=torch.channels_last))
        o=o.float()[:,:,0].permute(2,0,1).log_softmax(-1)
        loss=F.ctc_loss(o,y,xl.clamp(max=o.shape[0]),yl,zero_infinity=True);opt.zero_grad();loss.backward();nn.utils.clip_grad_norm_(m.parameters(),2.);opt.step()
        it+=1;run=.99*run+.01*loss.item()
        if it%5==0:
            a=min(.995,(1+it/5)/(20+it/5))
            for k_,v in m.state_dict().items():
                if v.dtype.is_floating_point:ema[k_].lerp_(v,1-a)
                else:ema[k_]=v.clone()
        if it%250==0:print(it,f"{e:.0f}s loss={run:.3f} lr={lr:.5f}",flush=True)
        if it%2000==0:
            w=ReadNet();w.load_state_dict(ema);c,S=cer(w,val);print(f'== valCER {c:.4f}',S[it//2000%256],flush=True);torch.save(ema,'read.pt')
    w=ReadNet();w.load_state_dict(ema);torch.save(ema,'read.pt');print('FINAL valCER',cer(w,val)[0],flush=True)
