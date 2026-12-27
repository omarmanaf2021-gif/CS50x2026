"""Fine-tunes ReadNet on real handwriting mixed with synthetic lines.
train_mix.py <minutes> <lr> <resume.pt> <out.pt> <real share> <real.pkl,...> <synthetic.pkl,...>"""
import sys,pickle,bisect;from train_read import *
def strong(b,R):
    o=[]
    for a,l in jitter(b,R):
        h,w=a.shape
        if R.random()<.45:           # pen: thicker or thinner
            k=cv2.getStructuringElement(cv2.MORPH_ELLIPSE,(R.choice([2,3]),)*2);a=cv2.dilate(a,k) if R.random()<.65 else cv2.erode(a,np.ones((2,2),'u1'))
        if R.random()<.3:            # line placed or scaled differently in the strip
            s=R.uniform(.72,1.);n=max(20,int(h*s));q=cv2.resize(a,(max(24,int(w*s)),n),interpolation=cv2.INTER_AREA);a=np.zeros((h,q.shape[1]),'u1');y=R.randint(0,h-n);a[y:y+n]=q
        if R.random()<.15:           # a ruled line of the notebook left in the strip
            y=R.randint(24,46);a=a.copy();a[y:y+R.choice([1,2])]=np.maximum(a[y:y+1],R.randint(40,130))
        for _ in range(R.choice([0,0,0,1,2])):   # smudges and gaps
            x=R.randrange(a.shape[1]);y=R.randrange(h);a=a.copy();cv2.circle(a,(x,y),R.randint(1,3),R.choice([0,0,255]),-1)
        o.append((a,l))
    return o
class Pool:
    def __init__(s,D):s.D=sorted(D,key=lambda d:d[0].shape[1]);s.W=[d[0].shape[1] for d in s.D]
    def near(s,w,n,R,span=.03):
        i=bisect.bisect(s.W,w);r=max(n*2,int(len(s.D)*span));a=max(0,min(len(s.D)-2*r,i-r));return R.sample(s.D[a:a+2*r],min(n,2*r,len(s.D)-a))
if __name__=="__main__":
    mins,lr0,res,out,share=float(sys.argv[1]),float(sys.argv[2]),sys.argv[3],sys.argv[4],float(sys.argv[5]);torch.set_num_threads(4);R=random.Random(time.time())
    rd=lambda fs:Pool([d for f in fs.split(',') for d in pickle.load(open(f,'rb'))]);As=[rd(f) for f in sys.argv[6].split(',')];A=As[0];B=rd(sys.argv[7]);val=pickle.load(open('saqr_val.pkl','rb'))[:200]
    print([len(p.D) for p in As],'real',len(B.D),'synthetic',flush=True);m=ReadNet();m.load_state_dict(torch.load(res))
    for q in m.modules():
        if isinstance(q,nn.Dropout) or isinstance(q,nn.Dropout2d):q.p=.1
    m=m.to(memory_format=torch.channels_last);ema={k:v.clone() for k,v in m.state_dict().items()};opt=torch.optim.AdamW(m.parameters(),lr0,weight_decay=2e-2);t0=time.time();it=0;run=1.;best=9
    while (e:=time.time()-t0)<mins*60:
        lr=lr0*min(1,(it+1)/200)*(.5*(1+np.cos(np.pi*e/mins/60)))+1e-5
        for g in opt.param_groups:g['lr']=lr
        w=R.choice(R.choice(As).W) if R.random()<min(1,share*1.5) else R.choice(B.W);n=int(max(8,min(24,12000/w)))//4*4;r=round(n*share)
        b=strong([d for i,p in enumerate(As) for d in p.near(w,(r+i)//len(As),R)],R)+jitter(B.near(w,n-r,R,.005),R)
        x,y,yl,xl=batch(b);x=F.pad(x,(0,-x.shape[3]%192))   # few distinct shapes: each new one is compiled
        with torch.autocast('cpu',torch.bfloat16):o=m(x.to(memory_format=torch.channels_last))
        o=o.float()[:,:,0].permute(2,0,1).log_softmax(-1);loss=F.ctc_loss(o,y,xl.clamp(max=o.shape[0]),yl,zero_infinity=True)
        opt.zero_grad();loss.backward();nn.utils.clip_grad_norm_(m.parameters(),2.);opt.step();it+=1;run=.98*run+.02*loss.item()
        if it%4==0:
            a=min(.995,(1+it/4)/(20+it/4))
            for k_,v in m.state_dict().items():
                if v.dtype.is_floating_point:ema[k_].lerp_(v,1-a)
                else:ema[k_]=v.clone()
        if it%600==0:
            q=ReadNet();q.load_state_dict(ema);c,S=cer(q,val);print(it,f"{e:.0f}s loss={run:.3f} lr={lr:.5f} realCER={c:.4f}",flush=True)
            if c<best:best=c;torch.save(ema,out)
    q=ReadNet();q.load_state_dict(ema);c,_=cer(q,val);torch.save(ema if c<best else torch.load(out),out);print('FINAL',min(c,best),flush=True)
