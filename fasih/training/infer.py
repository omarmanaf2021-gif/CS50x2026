"""تشكيل نصوص بنموذج ONNX أو بنقطة حفظ، للتقييم ولتوليد ملف مطابقة Kotlin."""
import json, sys, numpy as np, onnxruntime as ort
from common import *
class Onnx:
    def __init__(s, d, threads=2):
        o = ort.SessionOptions(); o.intra_op_num_threads = threads
        s.m = ort.InferenceSession(d+"/tashkeel.onnx", o); s.V = {w: i+2 for i, w in enumerate(open(d+"/vocab.txt").read().split("\n"))}
    def __call__(s, line):
        tk = tokens(norm(re.sub(f"[{_M()}]", "", line)))[:48]
        if not tk: return line
        W = -(-len(tk)//8)*8; T = -(-(sum(len(w)+1 for w, _, _ in tk)+1)//32)*32
        c, i = np.zeros((2, 1, T), np.int64); w, f, l = np.zeros((3, 1, W), np.int64); p = 1
        for q, (t, _, x) in enumerate(tk):
            f[0, q] = p; l[0, q] = p+len(t)-1; w[0, q] = s.V.get(t, 1) if x else 1
            for ch in t: c[0, p] = CID.get(ch, 1); i[0, p] = q; p += 1
            p += 1
        y = s.m.run(None, dict(c=c, w=w, f=f, l=l, i=i))[0][0].argmax(-1); r = []
        return " ".join("".join(ch + (LABELS[y[f[0, q]+k]] if x else "") for k, ch in enumerate(t)) for q, (t, _, x) in enumerate(tk))
def _M(): return "".join(sorted(MARKS))
if __name__ == "__main__":
    n = Onnx(sys.argv[1])
    for a in sys.stdin: a = a.strip(); print(re.sub(f"[{_M()}]", "", a) + "\t" + n(a))
