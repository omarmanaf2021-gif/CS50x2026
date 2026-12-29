"""Synthetic notebook-page generator. Classes: 0 desk, 1 paper(+rules), 2 writing, 3 drawing."""
import cv2,numpy as np,glob,random,os,pickle
from PIL import Image,ImageDraw,ImageFont
FD=os.path.join(os.path.dirname(os.path.abspath(__file__)),'fonts')
AR=glob.glob(FD+'/*-arabic-400*.ttf');LA=[f for f in glob.glob(FD+'/*-latin-400*.ttf') if any(k in f for k in('caveat','patrick','kalam','playpen'))]
W_AR="السؤال الأول الثاني الثالث اختر الإجابة الصحيحة ضع علامة أمام العبارة أكمل الفراغ علل لما يأتي عرف قارن بين احسب درجات الزمن ساعة الصف الاسم المادة اختبار الخلية النبات الماء الهواء الطاقة القوة المثلث المستطيل مساحة محيط الجملة الفعل الفاعل إعراب التاريخ دولة عاصمة نهر جبل معركة رسم الشكل المقابل وضح اذكر ثلاثة من أهم أسباب نتائج وحدة قياس العدد حيث أن إذا كان فإن هي هو على إلى في مع كل يساوي مجموع زوايا".split()
W_LA="the exam choose correct answer true false time marks question she goes school every day write about read name grade unit complete with words city H2O CO2 F=ma 3x+5 = 20 12 48 125 x 1/2 ( ) .... + - y sun water".split()
RW=os.path.join(os.path.dirname(os.path.abspath(__file__)),'realwords.pkl');RW=pickle.load(open(RW,'rb')) if os.path.exists(RW) else []   # real handwritten words, optional, a pickled list of masks
C={}
def font(p,s):
    if (p,s) not in C: C[p,s]=ImageFont.truetype(p,s,layout_engine=ImageFont.Layout.RAQM)
    return C[p,s]
def text_mask(m,x,y,s,ar,R,thick,real=False):
    """draws one jittered word, returns width"""
    if real and ar and R.random()<.9:
        a=R.choice(RW);k=s*R.uniform(1.15,1.5)/48;a=cv2.resize(a,None,fx=k,fy=k,interpolation=cv2.INTER_AREA);hh,ww=a.shape;yy=int(y-hh/2);xx=int(x-ww);H,W=m.shape
        if thick>1:a=cv2.dilate(a,np.ones((2,2)))
        if yy<0 or xx<0 or yy+hh>=H or xx+ww>=W:return ww
        m[yy:yy+hh,xx:xx+ww]=np.maximum(m[yy:yy+hh,xx:xx+ww],a);return ww
    w=R.choice(W_AR if ar else W_LA)
    if ar and R.random()<.12: w=R.choice(["(   )","1-","2-","3-","أ-","ب-","........","؟","(10)","."])
    f=font(R.choice(AR) if ar else R.choice(LA),s);b=f.getbbox(w);ww,hh=b[2]-b[0]+12,b[3]-b[1]+12
    if ww<13 or hh<13:return 8
    im=Image.new('L',(ww,hh));ImageDraw.Draw(im).text((6-b[0],6-b[1]),w,fill=255,font=f);a=np.array(im)
    if thick>0:a=cv2.dilate(a,np.ones((2,2)),iterations=thick)
    M=cv2.getRotationMatrix2D((ww/2,hh/2),R.uniform(-5,5),R.uniform(.85,1.12));M[0,1]+=R.uniform(-.15,.15);a=cv2.warpAffine(a,M,(ww,hh))
    yy=int(y-hh/2);xx=int(x-ww if ar else x);H,W=m.shape
    if yy<0 or xx<0 or yy+hh>=H or xx+ww>=W:return ww
    m[yy:yy+hh,xx:xx+ww]=np.maximum(m[yy:yy+hh,xx:xx+ww],a);return ww
def wob(m,p,t,R,closed=False):
    p=np.float32(p);out=[]
    n=len(p)
    for i in range(n if closed else n-1):
        a,b=p[i],p[(i+1)%n];k=max(2,int(np.linalg.norm(b-a)/14))
        for j in range(k):out.append(a+(b-a)*j/k+np.float32([R.gauss(0,.8),R.gauss(0,.8)]))
    out.append(p[0] if closed else p[-1]);cv2.polylines(m,[np.int32(np.round(out))],False,255,t,cv2.LINE_AA)
def drawing(m,x,y,w,h,R):
    t=R.choice([1,2,2,3]);k=R.randrange(9);c=(x+w/2,y+h/2)
    ell=lambda cx,cy,rx,ry:wob(m,[(cx+rx*np.cos(a),cy+ry*np.sin(a)) for a in np.linspace(0,2*np.pi,30)],t,R)
    if k==0:wob(m,[(x+R.uniform(0,w),y),(x,y+h),(x+w,y+h*R.uniform(.7,1))],t,R,True)
    elif k==1:ell(*c,w/2,h/2);wob(m,[c,(x+w,c[1])],t,R)
    elif k==2:wob(m,[(x,y),(x+w,y),(x+w,y+h),(x,y+h)],t,R,True);R.random()<.5 and wob(m,[(x,y),(x+w,y+h)],t,R)
    elif k==3:
        wob(m,[(x+w*.1,y),(x+w*.1,y+h)],t,R);wob(m,[(x,y+h*.9),(x+w,y+h*.9)],t,R)
        X=np.linspace(0,1,25);wob(m,[(x+w*(.1+.85*q),y+h*(.85-.7*(q**R.choice([.5,1,2]) if k else q))) for q in X],t,R)
    elif k==4:
        for i in range(R.randint(2,4)):ell(*c,w/2*(i+1)/4,h/2*(i+1)/4)
    elif k==5:  # circuit
        wob(m,[(x,y),(x+w,y),(x+w,y+h),(x,y+h)],t,R,True)
        for f in(.3,.65):ell(x+w*f,y,w*.07,w*.07)
        for i in range(5):wob(m,[(x+w*(.3+.07*i),y+h+(-1)**i*8),(x+w*(.37+.07*i),y+h-(-1)**i*8)],t,R)
    elif k==6:  # cube
        d=w*.25;wob(m,[(x,y+d),(x+w-d,y+d),(x+w-d,y+h),(x,y+h)],t,R,True);wob(m,[(x,y+d),(x+d,y),(x+w,y),(x+w,y+h-d),(x+w-d,y+h)],t,R);wob(m,[(x+w-d,y+d),(x+w,y)],t,R)
    elif k==7:  # blob organism/cell
        a=np.linspace(0,2*np.pi,24,endpoint=False);r=[R.uniform(.75,1) for _ in a];wob(m,[(c[0]+w/2*q*np.cos(b),c[1]+h/2*q*np.sin(b)) for q,b in zip(r,a)],t,R,True);ell(*c,w*.13,h*.13)
    else:
        for _ in range(R.randint(3,6)):
            a=(x+R.uniform(0,w),y+R.uniform(0,h));b=(x+R.uniform(0,w),y+R.uniform(0,h));cv2.arrowedLine(m,tuple(map(int,a)),tuple(map(int,b)),255,t,cv2.LINE_AA)
        ell(*c,w*.3,h*.3)
    for _ in range(R.randint(0,4)):text_mask(m,x+R.uniform(.2,.9)*w,y+R.uniform(.1,.9)*h,R.randint(16,24),R.random()<.5,R,0)
def noise(h,w,s,R):return cv2.resize(np.random.RandomState(R.randrange(1<<30)).rand(max(2,h//s),max(2,w//s)).astype('f'),(w,h),interpolation=cv2.INTER_CUBIC)
def desk(H,W,R):
    c=np.float32([R.randint(15,235)]*3)+np.float32([R.uniform(-45,45) for _ in range(3)]);o=np.zeros((H,W,3),'f')+c
    o+=((noise(H,W,R.choice([4,20,90]),R)-.5)*R.uniform(5,70))[...,None]
    if R.random()<.4:o+=((cv2.resize(noise(H,max(8,W//40),6,R),(W,H))-.5)*60)[...,None]
    for _ in range(R.randint(0,4)):
        p=np.int32([[R.randint(-100,W+100),R.randint(-100,H+100)] for _ in range(4)]);cv2.fillConvexPoly(o,cv2.convexHull(p),[R.randint(0,255) for _ in range(3)])
    return o
def page(R,H=896,W=672):
    ph,pw=1240,900;ts=R.randint(24,46);gap=int(ts*R.uniform(1.25,1.9));txt=np.zeros((ph,pw),'u1');drw=np.zeros((ph,pw),'u1')
    c=R.randint(205,255);pap=np.zeros((ph,pw,3),'f')+np.float32([c-R.randint(0,30),c-R.randint(0,10),c])
    pap+=((noise(ph,pw,3,R)-.5)*R.uniform(0,10))[...,None];k=R.random();rc=[R.choice([(215,170,120),(200,190,170),(190,150,230),(170,170,170),(190,200,130),(120,120,120)]),(120,120,225)]
    sl=R.uniform(-.015,.015);g=gap if R.random()<.6 else R.randint(26,60);rt=R.choice([1,1,2])
    if k<.75:
        for y in range(R.randint(20,90),ph+40,g):cv2.line(pap,(0,y),(pw,int(y+sl*pw)),rc[0],rt,cv2.LINE_AA)
        if k<.15:
            for x in range(R.randint(0,30),pw,g):cv2.line(pap,(x,0),(x,ph),rc[0],rt,cv2.LINE_AA)
        if R.random()<.5:
            for q in R.choice([(80,),(820,),(812,820),(60,68)]):cv2.line(pap,(q,0),(q+R.randint(-6,6),ph),rc[1],rt,cv2.LINE_AA)
    ar=R.random()<.78;y=R.randint(40,110);end=ph-R.randint(40,700) if R.random()<.5 else ph-50;th=R.choice([0,0,1,1,2]);real=bool(RW) and R.random()<.65
    while y<end:
        if R.random()<.07 and y<ph-330:
            dw,dh=R.randint(120,380),R.randint(100,270);dx=R.randint(50,pw-dw-50);drawing(drw,dx,y,dw,dh,R);y+=dh+gap;continue
        n=R.choice([1,3,5,7,9,12]);x=pw-R.randint(35,110) if ar else R.randint(35,110);s0=R.uniform(-.03,.03);x0=x
        for _ in range(n):
            a=ar if R.random()<.93 else not ar;ww=text_mask(txt,x,y+s0*(x-x0)+R.gauss(0,2),max(16,ts+R.randint(-3,3)) if a or not ar else ts-4,ar and a,R,th,real) if a or not ar else 0
            x+=(-1 if ar else 1)*(ww+R.randint(6,24)+(R.randint(50,150) if R.random()<.08 else 0))
            if x<120 or x>pw-120:break
        y+=int(gap*R.uniform(.9,1.15))
    if R.random()<.12:  # hand-drawn table = writing
        ty=R.randint(100,800);wob(txt,[(80,ty),(820,ty),(820,ty+300),(80,ty+300)],2,R,True)
        for i in(1,2):wob(txt,[(80,ty+100*i),(820,ty+100*i)],2,R);wob(txt,[(80+245*i,ty),(80+245*i,ty+300)],2,R)
    drw[txt>0]=0;base=R.choice([(140,50,25),(60,35,20),(35,35,35),(110,70,50),(40,40,190),(95,95,95)])
    faint=R.uniform(.35,.8) if R.random()<.3 else 1
    for m in(txt,drw):
        col=np.float32(R.choice([base,base,base,(40,40,200),(40,40,40),(60,120,30)]));A=(m.astype('f')/255*faint*R.uniform(.6,1)*(.75+.25*noise(ph,pw,8,R)))[...,None];pap=pap*(1-A)+col*A
    if R.random()<.35:  # show-through / smudges
        gst=cv2.GaussianBlur(cv2.flip(txt,1),(0,0),2).astype('f')/255;pap-=gst[...,None]*R.uniform(8,28)
    lab=np.ones((ph,pw),'u1');lab[txt>70]=2;lab[drw>70]=3
    full=R.random()<.25;j=lambda a,b:R.uniform(a,b)
    if full:q=[[-j(0,60),-j(0,60)],[W+j(0,60),-j(0,60)],[W+j(0,60),H+j(0,60)],[-j(0,60),H+j(0,60)]]
    else:q=[[j(.01,.16)*W,j(.01,.14)*H],[W-j(.01,.16)*W,j(.01,.14)*H],[W-j(.01,.16)*W,H-j(.01,.14)*H],[j(.01,.16)*W,H-j(.01,.14)*H]]
    M=cv2.getPerspectiveTransform(np.float32([[0,0],[pw,0],[pw,ph],[0,ph]]),np.float32(q))
    im=cv2.warpPerspective(pap,M,(W,H),flags=cv2.INTER_AREA);l=cv2.warpPerspective(lab,M,(W,H),flags=cv2.INTER_NEAREST);bg=desk(H,W,R);im=np.where(l[...,None]>0,im,bg)
    yy,xx=np.mgrid[0:H,0:W].astype('f');a=R.uniform(0,6.28);gr=(np.cos(a)*xx/W+np.sin(a)*yy/H);gr=(gr-gr.min())/(np.ptp(gr));im*=(1-R.uniform(0,.6)*gr)[...,None]
    if R.random()<.45:  # hard-ish shadow
        s=np.zeros((H,W),'f');cv2.fillConvexPoly(s,cv2.convexHull(np.int32([[R.randint(-200,W+200),R.randint(-200,H+200)] for _ in range(5)])),1);im*=(1-R.uniform(.1,.5)*cv2.GaussianBlur(s,(0,0),R.uniform(3,40)))[...,None]
    im*=np.float32([R.uniform(.8,1.1),1,R.uniform(.85,1.15)])*R.uniform(.7,1.1);im=cv2.GaussianBlur(im,(0,0),R.uniform(.2,1.1));im+=np.random.RandomState(R.randrange(1<<30)).normal(0,R.uniform(0,9),(H,W,3))
    im=np.clip(im,0,255).astype('u1')
    if R.random()<.5:im=cv2.imdecode(cv2.imencode('.jpg',im,[1,R.randint(35,90)])[1],1)
    return im,l
if __name__=="__main__":
    import time;t=time.time();v=[]
    for i in range(6):
        im,l=page(random.Random(i));v.append(np.vstack([im,np.uint8([[0,0,0],[230,230,230],[200,60,20],[0,0,230]])[l]]))
    print((time.time()-t)/6);cv2.imwrite('view.jpg',cv2.resize(np.hstack(v),None,fx=.45,fy=.45,interpolation=cv2.INTER_AREA))
