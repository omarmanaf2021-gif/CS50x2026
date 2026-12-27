"""SAQR (CC BY 4.0, doi 10.5281/zenodo.21800019) line scans -> ReadNet samples: saqr_{train,val,test}.pkl"""
import csv,cv2,numpy as np,pickle,re,sys,collections
import lines as L
W={w for w in L.top_n_list('ar',60000)}
def clean(t):
    t=re.sub(r'[ًٌٍَُِّْٰـ_|*~«»“”]','',t);t=t.replace('ی','ي').replace('ک','ك').replace('گ','ك').replace(',','،').replace('..','.')
    t=re.sub(r'(?<!\S)٧(?!\S)','لا',t);o=[]
    for w in t.split():
        if o and re.fullmatch('[ء-ي]+',o[-1]+w) and (o[-1] not in W or w not in W or len(w)==1 and w!='و') and o[-1]+w in W:o[-1]+=w
        else:o.append(w)
    return " ".join(o)
def image(f):
    a=cv2.imread(f);a=a.min(2);a=cv2.copyMakeBorder(a,4,4,4,4,cv2.BORDER_CONSTANT,value=255)
    bg=float(np.median(a));m=((bg-a.astype('f'))>28).astype('u1')
    n,cc,st,_=cv2.connectedComponentsWithStats(m,connectivity=8)
    for i in range(1,n):                       # specks, and frame lines left by the cropping
        x,y,w,h,s=st[i]
        if s<9 or (w<7 and h>a.shape[0]*.75) or (h<7 and w>a.shape[1]*.3):m[cc==i]=0
    ys,xs=np.where(m)
    if len(ys)<150:return None
    r=np.sort(ys);t=r[int(len(r)*.004)]-2;b=r[int((len(r)-1)*.996)]+3;x0=max(0,xs.min()-12);x1=xs.max()+13
    k=cv2.dilate(m,np.ones((5,5),'u1'));g=np.clip((bg-6-a.astype('f')),0,255)*k;t=max(0,t);g=g[t:b,x0:x1];s=L.H/g.shape[0]
    if s<1:g=cv2.blur(g,(max(1,int(1/s)),)*2)
    g=cv2.resize(g,(min(1600,max(24,int(g.shape[1]*s))),L.H),interpolation=cv2.INTER_LINEAR)
    return np.clip(g/max(30,np.quantile(g,.985))*255,0,255).astype('u1')
def label(t):
    ws=t.split();o=[];i=0;ltr=lambda w:bool(re.fullmatch(r'[A-Za-z0-9.,+=/-]*[A-Za-z][A-Za-z0-9.,+=/-]*',w))
    while i<len(ws):
        j=i
        while j<len(ws) and ltr(ws[j]):j+=1
        if j>i:o+=ws[i:j][::-1];i=j
        else:o.append(L.visual(ws[i]));i+=1
    return " ".join(o[::-1])
if __name__=="__main__":
    D='saqr/SAQR_Dataset/';O=collections.defaultdict(list);bad=collections.Counter();T=collections.defaultdict(set);Z=collections.defaultdict(set)
    for r in csv.DictReader(open(D+'manifest.csv',encoding='utf-8-sig')):
        t=clean(r['text']);l=label(t);T[r['split']].add(t);Z[r['split']].add(r['student_id'])
        if not l or any(c not in L.ID for c in l):bad.update(c for c in l if c not in L.ID);continue
        a=image(D+r['hw_path'])
        if a is None or a.shape[1]<len(l)*5:bad['img']+=1;continue
        O[r['split']].append((a,l))
    for k,v in O.items():pickle.dump(v,open(f'saqr_{k}.pkl','wb'));print(k,len(v))
    print(bad.most_common(20));print('writers shared train/test',len(Z['train']&Z['test']),len(Z['test']),'texts shared',len(T['train']&T['test']),len(T['test']))
