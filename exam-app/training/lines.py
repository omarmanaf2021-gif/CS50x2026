"""Synthetic handwritten lines for ReadNet: image 48 px high, label in visual (left-to-right) order."""
import cv2,numpy as np,random,glob,os,re
from PIL import Image,ImageDraw,ImageFont
from fontTools.ttLib import TTFont
from bidi.algorithm import get_display
from wordfreq import top_n_list
import examtext as X
HERE=os.path.dirname(os.path.abspath(__file__));H=48
AL="ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي"
CH=list(" "+AL+"0123456789٠١٢٣٤٥٦٧٨٩ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz()[].,،:؛؟?!-+=×÷/%<>√²³°\"'…✓✗ـ|◯")
ID={c:i+1 for i,c in enumerate(CH)}
isar=lambda w:any('\u0600'<=c<='\u06ff' for c in w)
W2=[w for w in top_n_list('ar',40000) if 1<len(w)<12 and all(c in AL for c in w)];WE=[w for w in top_n_list('en',3000) if w.isascii() and w.isalpha()]
W2=W2[:3000]*3+W2
FW={'aref-ruqaa':10,'aref-ruqaa-ink':4,'playpen-sans-arabic':9,'lateef':6,'gulzar':4,'vibes':4,'katibeh':3,'marhey':3,'mirza':3,'harmattan':4,'scheherazade-new':3,'noto-naskh-arabic':4,'amiri':4,'ruwudu':3,'alkalami':2,'noto-nastaliq-urdu':1.5,'markazi-text':2,'zain':2,'almarai':1.5,'tajawal':1.5,'baloo-bhaijaan-2':1.5,'lemonada':1.5,'el-messiri':1,'mada':1.5,'cairo':1,'readex-pro':1,'noto-sans-arabic':2,'changa':.7,'rakkas':.7,'reem-kufi':.5,'lalezar':.5,'jomhuria':.4,'alexandria':.5,'badeen-display':.3}
AF=[];
for k,w in FW.items():
    fs=glob.glob(f"{HERE}/fonts/{k}-arabic-[47]00-normal.ttf");AF+=[(f,w/len(fs)) for f in fs]
LF=[f for k in('caveat','patrick-hand','kalam','playpen-sans-arabic','gochi-hand','handlee','architects-daughter','indie-flower','shantell-sans','neucha','gveret-levin') for f in glob.glob(f"{HERE}/fonts/{k}-latin-400-normal.ttf")]
CM={};FC={}
def cmap(p):
    if p not in CM:CM[p]=set(TTFont(p,lazy=True).getBestCmap())
    return CM[p]
def font(p,s):
    if (p,s) not in FC:FC[p,s]=ImageFont.truetype(p,s,layout_engine=ImageFont.Layout.RAQM)
    return FC[p,s]
def raster(t,p,s,rtl):
    f=font(p,s);b=f.getbbox(t,direction='rtl' if rtl else 'ltr');w,h=b[2]-b[0]+8,int(s*2.6)
    if w<9:return None
    im=Image.new('L',(w,h));ImageDraw.Draw(im).text((4-b[0],h*.62),t,fill=255,font=f,anchor='ls',direction='rtl' if rtl else 'ltr');return np.array(im)
def join_dots(a,R):
    """Fast handwriting turns two dots into a dash and three into a small hat."""
    n,l,st,c=cv2.connectedComponentsWithStats((a>110).astype('u1'));A=st[1:,4]
    if n<3:return a
    big=A.max();d=[i+1 for i in range(n-1) if A[i]<min(big*.12,170) and st[i+1,2]<16 and st[i+1,3]<16];used=set()
    for i in d:
        if i in used:continue
        g=[j for j in d if j not in used and abs(c[j][0]-c[i][0])<2.6*max(4,st[i,2]) and abs(c[j][1]-c[i][1])<2.2*max(4,st[i,3])]
        if len(g)<2:continue
        g=sorted(g,key=lambda j:c[j][0])[:3];used|=set(g);th=max(2,int(st[i,3]*R.uniform(.45,.9)))
        for j in g:a[l==j]=0
        cv2.polylines(a,[np.int32([c[j] for j in g])],False,255,th,cv2.LINE_AA)
    return a
def bend(a,R,k):
    h,w=a.shape;g=lambda s:cv2.resize((np.random.rand(3,max(2,w//int(26*s)+2)).astype('f')-.5)*2,(w,h),interpolation=cv2.INTER_CUBIC)
    y,x=np.mgrid[0:h,0:w].astype('f');sh=R.uniform(-.28,.22);return cv2.remap(a,x+g(1)*k*4.5+(y-h*.62)*sh,y+g(1.3)*k*4,cv2.INTER_LINEAR)
def mark(c,s,R):
    a=np.zeros((int(s*2.6),int(s*.8)+8),'u1');b=int(a.shape[0]*.62);j=lambda x,y:(int(4+x*s*.7+R.gauss(0,1)),int(b-y*s*.6+R.gauss(0,1)));t=R.choice([2,2,3])
    cv2.polylines(a,[np.int32([j(0,.4),j(.35,0),j(1,1.1)])] if c=='✓' else [np.int32([j(0,0),j(1,1)]),np.int32([j(0,1),j(1,0)])],False,255,t,cv2.LINE_AA);return a
def shape(c,s,R):
    """A bar of an absolute value, or the empty circle a comparison sign goes into."""
    h=int(s*2.6);b=int(h*.62);t=R.choice([2,2,3])
    if c=='|':
        a=np.zeros((h,14),'u1');cv2.line(a,(7+R.randint(-2,2),b-int(s*R.uniform(.62,.95))),(7+R.randint(-2,2),b+int(s*R.uniform(0,.28))),255,t,cv2.LINE_AA);return a
    r=s*R.uniform(.24,.46);a=np.zeros((h,int(2*r)+12),'u1');cv2.ellipse(a,(a.shape[1]//2,int(b-s*R.uniform(.2,.34))),(int(r),int(r*R.uniform(.8,1.1))),R.uniform(-20,20),R.uniform(-30,30),R.uniform(330,375),255,t,cv2.LINE_AA);return a
SUP={'²':'2','³':'3'}
def visual(w):return get_display(w,base_dir='R')
class Hand:
    def __init__(s,R):
        while 1:
            s.a=R.choices(AF,[w for _,w in AF])[0][0];s.l=R.choice(LF);break
        s.R=R;s.s=R.randint(34,44);s.k=R.uniform(.15,1);s.dot=R.random()<.45;s.th=R.choice([-1,0,0,0,1,1,2]);s.east=R.random()<.16;s.dy=R.uniform(.3,2.2)
    def word(s,w,rtl):
        """(mask, visual label)"""
        R=s.R;parts=[];lab=''
        v=visual(w) if rtl else w
        if s.east and rtl:v=v.translate(str.maketrans('0123456789','٠١٢٣٤٥٦٧٨٩'))
        # runs that share a font, in visual order
        for r in re.findall(r"[ء-يـً-ْ]+|[٠-٩]+|[✓✗]|[²³]|…|[|]|◯|[^ء-يـً-ْ٠-٩✓✗²³…|◯]+",v):
            if r=='…':
                n=R.randint(5,26);g=R.randint(5,9);a=np.zeros((int(s.s*2.6),n*g+8),'u1');b=int(a.shape[0]*.62)
                if R.random()<.8:
                    for i in range(n):cv2.circle(a,(int(4+i*g+R.gauss(0,.7)),int(b+R.gauss(0,.9))),R.choice([1,1,2]),255,-1)
                else:cv2.line(a,(4,b),(n*g,b+R.randint(-2,2)),255,2)
            elif r in '✓✗':a=mark(r,s.s,R)
            elif r in '|◯':a=shape(r,s.s,R)
            elif r in SUP:
                a=raster(SUP[r],s.l,int(s.s*.6),False)
                if a is not None:u=np.zeros((int(s.s*2.6),a.shape[1]),'u1');o=int(u.shape[0]*.62-s.s*.42-a.shape[0]*.62);u[o:o+a.shape[0]]=a;a=u
            else:
                ar='\u0600'<=r[0]<='\u06ff';p=s.a if ar else s.l
                if ar and r[0] in AL+'ـ':
                    t=r[::-1]
                    if R.random()<.05 and len(t)>2:
                        i=R.randint(1,len(t)-1);t=t[:i]+R.choice("ًُِّّْ")+t[i:]
                    a=raster(t,p,int(s.s*s.scale()),True)
                    if a is not None and s.dot and a.shape[0]:a=join_dots(a,R)
                else:
                    t=r
                    if any(ord(c) not in cmap(p) for c in t if c!=' '):
                        p=next((q for q in R.sample(LF,len(LF))+[f"{HERE}/fonts/noto-sans-arabic-latin-400-normal.ttf",f"{HERE}/fonts/cairo-latin-400-normal.ttf",f"{HERE}/fonts/amiri-latin-400-normal.ttf"] if all(ord(c) in cmap(q) for c in t if c!=' ')),None) if not ar else f"{HERE}/fonts/noto-naskh-arabic-arabic-400-normal.ttf"
                        if p is None:return None,''
                    a=raster(t,p,int(s.s*R.uniform(.88,1.05)),False)
            if a is None:return None,''
            hh=int(s.s*2.6);
            if a.shape[0]!=hh:
                u=np.zeros((hh,a.shape[1]),'u1');o=int(hh*.62)-int(a.shape[0]*.62);y0=max(0,o);sy=max(0,-o);n=min(hh-y0,a.shape[0]-sy);u[y0:y0+n]=a[sy:sy+n];a=u
            parts.append(a[:,2:-2]);lab+=r
        a=np.hstack(parts)
        a=cv2.copyMakeBorder(a,0,0,10,10,cv2.BORDER_CONSTANT);a=bend(a,R,s.k)
        h,w_=a.shape;M=cv2.getRotationMatrix2D((w_/2,h*.6),R.gauss(0,2.4*s.k),R.uniform(.9,1.1));a=cv2.warpAffine(a,M,(w_,h))
        c=np.where(a.max(0)>60)[0]
        if len(c)<1:return None,''
        return a[:,max(0,c[0]-1):c[-1]+2],lab
    def scale(s):
        # equalise fonts whose letters are drawn much smaller or larger than their size
        if s.a not in SC:
            f=font(s.a,40);b=f.getbbox("سلعة");SC[s.a]=min(1.9,max(.6,30/max(8,b[3]-b[1])))
        return SC[s.a]*s.R.uniform(.92,1.08)
SC={}
def sample(seed,line=None):
    R=random.Random(seed);np.random.seed(seed%(2**31))
    while 1:
        t,rtl=(line or X.line)(R,W2,WE);h=Hand(R);ws=[]
        for w in t:
            if w is None:ws.append(None);continue
            if isinstance(w,tuple):
                for i,u in enumerate(w[1].split()):ws.append(('L',)+h.word(u,False))
            else:ws.append(('R' if rtl else 'L',)+h.word(w,rtl and True))
        if any(w is not None and (w[1] is None) for w in ws):continue
        if rtl:  # words go right to left, formulas stay left to right inside
            o=[];i=0
            while i<len(ws):
                j=i
                while j<len(ws) and ws[j] is not None and ws[j][0]=='L':j+=1
                if j>i:o+=ws[i:j][::-1];i=j
                else:o.append(ws[i]);i+=1
            ws=o[::-1]
        sp=R.uniform(.22,.6)*h.s;hh=int(h.s*2.6);img=[];lab='';pend=0
        for w in ws:
            if w is None:pend=R.randint(60,220);continue
            if lab:img.append(np.zeros((hh,int(max(5,R.gauss(sp,sp*.25))+pend)),'u1'));lab+=' ';pend=0
            tight=0;img.append(np.roll(w[1],int(R.gauss(0,h.dy)),0));lab+=w[2]
        a=np.hstack(img);lab=lab.replace('ـ','ـ')
        if all(c in ID for c in lab) and len(lab)<110:break
    a=cv2.copyMakeBorder(a,14,14,R.randint(8,60),R.randint(8,60),cv2.BORDER_CONSTANT)
    if h.th>0:a=cv2.dilate(a,cv2.getStructuringElement(cv2.MORPH_ELLIPSE,(h.th+1,h.th+1)))
    elif h.th<0:a=cv2.addWeighted(a,.5,cv2.erode(a,np.ones((2,2))),.5,0)
    H0,W0=a.shape;x=np.arange(W0,dtype='f');sl=R.gauss(0,.012);cu=R.gauss(0,4);yy=(x-W0/2)*sl+np.sin(x/W0*3.14*R.uniform(.5,2))*cu  # line drifts
    gx,gy=np.meshgrid(x,np.arange(H0,dtype='f'));a=cv2.remap(a,gx,gy+yy[None],cv2.INTER_LINEAR)
    r=np.where(a.max(1)>60)[0];m=int(R.uniform(0,.22)*(r[-1]-r[0]))+2;y0=r[0]-m;y1=r[-1]+int(R.uniform(0,.22)*(r[-1]-r[0]))+2
    pg=np.zeros((y1-y0,W0),'f');s0=max(0,y0);s1=min(H0,y1);pg[s0-y0:s1-y0]=a[s0:s1]
    ink=pg/255*R.uniform(.55,1)
    if R.random()<.6:ink*=.72+.4*cv2.resize(np.random.rand(3,max(2,W0//40)).astype('f'),(W0,y1-y0),interpolation=cv2.INTER_CUBIC)
    bg=np.zeros_like(ink)
    if R.random()<.6:  # notebook rules
        g=int(h.s*R.uniform(1.2,2));o=R.randint(0,g);v=R.uniform(.06,.38)
        for y in range(o,y1-y0,g):cv2.line(bg,(0,y),(W0,int(y+sl*W0*R.uniform(-1,1))),v,R.choice([1,1,2]),cv2.LINE_AA)
    if R.random()<.3:  # tails of the neighbouring lines
        q=np.roll(a,R.randint(60,W0-1),1);e=R.randint(4,12);n=pg.shape[0];src=q[r[-1]-e:r[-1]+1] if R.random()<.5 else q[r[0]:r[0]+e+1];src=src.astype('f')/255*R.uniform(.5,1);d=slice(0,len(src)) if R.random()<.5 else slice(n-len(src),n)
        if len(src)<=n:bg[d]=np.maximum(bg[d],src)
    ink=np.maximum(ink,bg);f=H/ink.shape[0];w=int(np.clip(W0*f*R.uniform(.85,1.18),24,1100))
    ink=cv2.resize(ink,(w,H),interpolation=cv2.INTER_AREA);
    if R.random()<.5:ink=cv2.GaussianBlur(ink,(0,0),R.uniform(.3,1.0))
    ink+=np.random.normal(0,R.uniform(0,.06),ink.shape);mx=np.percentile(ink,99.5);ink=ink/max(mx,.2) if R.random()<.9 else ink
    return (np.clip(ink,0,1)*255).astype('u1'),lab
if __name__=='__main__':
    import time;t=time.time();v=[]
    for i in range(200):sample(i)
    print(200/(time.time()-t),'lines/s',len(CH),'classes')
    for i in range(16):
        a,l=sample(1000+i);a=np.pad(a,((3,3),(0,1104-a.shape[1])));v.append(a);print(l)
    cv2.imwrite('view.png',255-np.vstack(v))
