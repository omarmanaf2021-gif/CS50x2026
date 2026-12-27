"""read.pt -> readnet.onnx, readnet.txt (its characters) and words.txt (known words, most frequent first)"""
import sys,torch,re,os;from train_read import *;import examtext as X
out=sys.argv[2];m=ReadNet()
if os.path.exists(sys.argv[1]):m.load_state_dict(torch.load(sys.argv[1]))
m.eval();torch.onnx.export(m,torch.zeros(1,1,48,512),out+'/readnet.onnx',input_names=['line'],output_names=['logits'],dynamic_axes={'line':{3:'w'},'logits':{3:'t'}},opset_version=13,dynamo=False)
open(out+'/readnet.txt','w').write("".join(L.CH))
ex=re.findall(r'[ء-ي]+'," ".join(X.ALL+X.ORD+X.SUBJ+X.ASK+X.STEM+X.END+X.NAME+X.UNIT))
w=list(dict.fromkeys([x for x in ex if len(x)>1]+[x for x in L.top_n_list('ar',60000) if 1<len(x)<14 and all(c in L.AL for c in x)]))
w+=[x for x in L.top_n_list('en',12000) if x.isascii() and x.isalpha() and len(x)>3]
open(out+'/words.txt','w').write("\n".join(w));print(len(w))
