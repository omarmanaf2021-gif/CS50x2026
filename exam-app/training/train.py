"""Trains InkNet (desk / paper / writing / drawing) on endless synthetic notebook photos. Usage: python train.py <minutes> [resume.pt] [learning rate]"""
import torch,torch.nn as nn,torch.nn.functional as F,numpy as np,random,time,sys,os,cv2
sys.path.insert(0,os.path.dirname(__file__));from synth import page
from multiprocessing import Pool
H,W=896,672
cv2.setNumThreads(0)
def ds(i,o,s=1):return nn.Sequential(nn.Conv2d(i,i,3,s,1,groups=i,bias=False),nn.BatchNorm2d(i),nn.ReLU(True),nn.Conv2d(i,o,1,bias=False),nn.BatchNorm2d(o),nn.ReLU(True))
class InkNet(nn.Module):
    def __init__(s,c=(24,40,64,96,128,160),n=4):
        super().__init__();s.stem=nn.Sequential(nn.Conv2d(3,c[0],4,2,1,bias=False),nn.BatchNorm2d(c[0]),nn.ReLU(True))
        s.enc=nn.ModuleList(nn.Sequential(ds(c[i],c[i+1],2),ds(c[i+1],c[i+1])) for i in range(4))
        s.mid=nn.Sequential(ds(c[4],c[4]),ds(c[4],c[4]),ds(c[4],c[4]))
        s.dec=nn.ModuleList(ds(c[i+1]+c[i],c[i]) for i in range(3,-1,-1));s.out=nn.Sequential(nn.ConvTranspose2d(c[0],12,2,2,bias=False),nn.BatchNorm2d(12),nn.ReLU(True),nn.Conv2d(12,n,3,1,1))
    def forward(s,x):
        f=[s.stem(x)]
        for e in s.enc:f.append(e(f[-1]))
        x=s.mid(f.pop())
        for d in s.dec:x=d(torch.cat([F.interpolate(x,scale_factor=2,mode='nearest'),f.pop()],1))
        return s.out(x)
def gen(i):return page(random.Random(i),H,W)
def tens(b):return torch.from_numpy(np.stack([a for a,_ in b])).permute(0,3,1,2).float()/255-.5,torch.from_numpy(np.stack([l for _,l in b])).long()
def iou(m,D):
    m.eval();I=torch.zeros(4);U=torch.zeros(4)
    with torch.no_grad():
        for k in range(0,len(D),4):
            x,y=tens(D[k:k+4]);p=m(x).argmax(1)
            for c in range(4):I[c]+=((p==c)&(y==c)).sum();U[c]+=((p==c)|(y==c)).sum()
    m.train();return (I/U).tolist()
if __name__=="__main__":
    mins=float(sys.argv[1]);torch.set_num_threads(3);torch.manual_seed(0)
    with Pool(4) as p:val=p.map(gen,range(10**6,10**6+32),chunksize=4)
    m=InkNet()
    if len(sys.argv)>2:m.load_state_dict(torch.load(sys.argv[2]))
    LR=float(sys.argv[3]) if len(sys.argv)>3 else 3e-3;m=m.to(memory_format=torch.channels_last);print(sum(p.numel() for p in m.parameters()),'params',flush=True)
    opt=torch.optim.AdamW(m.parameters(),3e-3,weight_decay=1e-4);w=torch.tensor([1.,1.,3.,6.]);t0=time.time();it=0;run=0
    pool=Pool(1);src=pool.imap(gen,range(10**6*5),chunksize=1);buf=[next(src) for _ in range(60)]
    while (e:=time.time()-t0)<mins*60:
        for g in opt.param_groups:g['lr']=LR*(min(1,it/50))*(.5*(1+np.cos(np.pi*min(1,e/mins/60))))+1e-5
        while True:   # replay buffer: fresh pages as fast as workers deliver
            try:buf.append(src.next(timeout=.001))
            except Exception:break
            if len(buf)>600:buf.pop(0)
        b=random.sample(buf,3)
        x,y=tens(b);o=m(x.to(memory_format=torch.channels_last));pr=o.softmax(1);oh=F.one_hot(y,4).permute(0,3,1,2).float()
        dice=1-(2*(pr*oh).sum((0,2,3))+1)/((pr+oh).sum((0,2,3))+1);loss=F.cross_entropy(o,y,w)+dice.mean()
        opt.zero_grad();loss.backward();nn.utils.clip_grad_norm_(m.parameters(),1.);opt.step();run=.98*run+.02*loss.item();it+=1
        if it%50==0:print(it,f"{e:.0f}s loss={run:.3f} buf={len(buf)}",flush=True)
        if it%400==0:print('valIoU',[f"{v:.3f}" for v in iou(m,val)],flush=True);torch.save(m.state_dict(),'ink.pt')
    pool.terminate();print('FINAL valIoU desk/paper/writing/drawing',[f"{v:.3f}" for v in iou(m,val)]);torch.save(m.state_dict(),'ink.pt')
    m.eval();torch.onnx.export(m,torch.zeros(1,3,H,W),'inknet.onnx',input_names=['image'],output_names=['logits'],opset_version=13,dynamo=False)
