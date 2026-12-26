"""python prepare.py <data_dir> <out_prefix> [distilled.txt] : يبني المصفوفات من تشكيلة + shakkelha + النصوص الحديثة"""
import sys, glob, random, collections, multiprocessing as mp, numpy as np, os, json
from common import *
W = 48                                  # طول النافذة بالكلمات
LONG = set("اويىآ")
def ok(tk):
    a = [(w, d) for w, d, x in tk if x]
    if len(a) < 2: return False
    n = sum(len(w) for w, _ in a); g = sum(1 for w, d in a for c, l in zip(w, d) if l or c in LONG)
    bare = sum(1 for w, d in a if not any(d) and len(w) > 1)
    return g / n > .82 and bare / len(a) < .08
def work(lines):
    out = []
    for l in lines:
        tk = tokens(norm(l))
        for i in range(0, len(tk), W):
            c = tk[i:i+W]
            if ok(c): out.append(c)
    return out
def chunks(l, n): return [l[i:i+n] for i in range(0, len(l), n)]
def rd(p): return open(p, encoding="utf-8", errors="ignore").read().split("\n")
if __name__ == "__main__":
    D, out = sys.argv[1:3]; news = rd(sys.argv[3]) if len(sys.argv) > 3 else []; random.seed(7)
    val, test = rd(D+"/val.txt"), rd(D+"/test.txt"); held = set(x.strip() for x in val+test)
    base = rd(D+"/train.txt"); extra = [x for x in rd(D+"/ex/extra_train.txt") if x.strip() not in held]
    random.shuffle(extra); extra = extra[:int(os.environ.get("EXTRA", 330000))]
    msa = [l for f in glob.glob(D+"/tk/*/texts.txt/msa/**/*.txt", recursive=True) for l in rd(f)]
    msa = list(dict.fromkeys(msa))
    with mp.Pool(4) as p:
        def run(x): return [s for r in p.imap(work, chunks(x, 2000)) for s in r]
        sets = {"base": run(base), "msa": run(msa), "extra": run(extra), "news": run(news), "val": run(val)}
    for k, v in sets.items(): print(k, len(v), "نافذة", sum(map(len, v)), "وحدة")
    train = sets["base"] + sets["msa"]*3 + sets["extra"] + sets["news"]*2
    cnt = collections.Counter(w for s in train for w, _, x in s if x)
    vocab = [w for w, c in cnt.most_common(60000) if c >= 4]; V = {w: i+2 for i, w in enumerate(vocab)}
    json.dump(vocab, open(out+".vocab.json", "w"), ensure_ascii=False); print("vocab", len(vocab))
    def pack(ss):
        n = sum(map(len, ss)); C = np.zeros((n, MAXC), np.uint8); L = np.full((n, MAXC), 255, np.uint8); I = np.ones(n, np.int32)
        off = np.zeros(len(ss)+1, np.int64); j = 0
        for q, s in enumerate(ss):
            for w, d, x in s:
                for a, c in enumerate(w): C[j, a] = CID.get(c, 1)
                if x: L[j, :len(d)] = d; I[j] = V.get(w, 1)
                j += 1
            off[q+1] = j
        return C, L, I, off
    random.shuffle(train)
    for k, ss in (("train", train), ("val", sets["val"])):
        C, L, I, off = pack(ss); np.savez(f"{out}.{k}.npz", C=C, L=L, I=I, off=off); print(k, C.shape)
