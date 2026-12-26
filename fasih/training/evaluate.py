"""python evaluate.py <gt.txt> <اسم=ملف أو ckpt.pt+vocab.json أو مجلد onnx> ... : DER/WER مع أواخر الكلمات ودونها
الحروف غير المشكولة في المرجع لا تُحتسب، ويُحاذى كل نظام بالكلمات."""
import sys, json, difflib, os
from common import *
rows = [l.strip() for l in open(sys.argv[1], encoding="utf-8")]
U = str.maketrans("أإآ", "ااا")
def words(l): return [(w, d) for w, d, x in tokens(norm(l)) if x]
def score(sys_lines):
    e = [0, 0]; n = [0, 0]; we = [0, 0]; wn = 0; miss = 0
    for g, h in zip(rows, sys_lines):
        G, P = words(g), words(h); a = [w.translate(U) for w, _ in G]; b = [w.translate(U) for w, _ in P]
        for op, i, j, k, l in difflib.SequenceMatcher(None, a, b, False).get_opcodes():
            if op != "equal": miss += j - i; continue
            for (w, x), (_, y) in zip(G[i:j], P[k:l]):
                last = max((q for q, v in enumerate(x) if v), default=-1); last = len(w)-2 if len(w) > 1 and x[-2] == LID[FATHATAN] and w[-1] in "اى" else len(w)-1
                bad = [q for q, (r, z) in enumerate(zip(x, y)) if r and r != z and not (r == LID[SUKUN] and z == 0)]
                n[0] += sum(map(bool, x)); n[1] += sum(1 for q, r in enumerate(x) if r and q != last)
                e[0] += len(bad); nb = [q for q in bad if q != last]; e[1] += len(nb); we[0] += bool(bad); we[1] += bool(nb); wn += 1
    return "DER %5.2f  WER %5.2f | دون الأواخر DER %5.2f WER %5.2f | كلمات غير محاذاة %d" % (100*e[0]/n[0], 100*we[0]/wn, 100*e[1]/n[1], 100*we[1]/wn, miss)
class Torch:
    def __init__(s, ck, vocab):
        import torch, model, train_utils as tu; torch.set_num_threads(1); s.t = torch; s.tu = tu; d = torch.load(ck); s.n = model.Tashkeel(**d["cfg"]); s.n.load_state_dict(d["net"]); s.n.eval(); s.V = {w: i+2 for i, w in enumerate(json.load(open(vocab)))}
    def line(s, l):
        import numpy as np; out = []; tk = tokens(norm(re.sub("[\u064b-\u0652]", "", l)))
        for o in range(0, len(tk), 48):
            c = tk[o:o+48]; C = np.zeros((1, len(c), MAXC), np.uint8); I = np.ones((1, len(c)), np.int64)
            for q, (t, _, x) in enumerate(c):
                for a, ch in enumerate(t): C[0, q, a] = CID.get(ch, 1)
                if x: I[0, q] = s.V.get(t, 1)
            z = s.tu.collate(C, I, len(c))
            with s.t.no_grad(): y = s.n(*z[:5])[0].argmax(-1).numpy()
            f = z[2][0].numpy(); out += ["".join(ch + (LABELS[y[f[q]+k]] if x else "") for k, ch in enumerate(t)) for q, (t, _, x) in enumerate(c)]
        return " ".join(out)
if __name__ == "__main__":
    for a in sys.argv[2:]:
        name, p = a.split("=", 1)
        if ".pt+" in p: m = Torch(*p.split("+")); L = [m.line(r) for r in rows]
        elif os.path.isdir(p):
            from infer import Onnx; m = Onnx(p); L = [m(r) for r in rows]       # أول 48 وحدة من كل سطر
        else: L = open(p, encoding="utf-8").read().split("\n")
        print(f"{name:22s}", score(L), flush=True)
