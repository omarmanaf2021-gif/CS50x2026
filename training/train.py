"""python train.py <data_prefix> <out.pt> <minutes>  — تدريب بميزانية زمنية على المعالج"""
import sys, time, math, json, os, numpy as np, torch, torch.nn.functional as F
from common import CHARS, LABELS; from model import Tashkeel; from train_utils import collate
pre, out, mins = sys.argv[1], sys.argv[2], float(sys.argv[3]); torch.set_num_threads(int(os.environ.get("T", 4))); torch.manual_seed(1); rng = np.random.default_rng(1)
BF = os.environ.get("BF16", "1") == "1"; TOK = int(os.environ.get("TOK", 3072)); LR = float(os.environ.get("LR", 2e-3))
ld = lambda k: {a: v for a, v in np.load(f"{pre}.{k}.npz").items()}
tr, va = ld("train"), ld("val"); nw = len(json.load(open(pre+".vocab.json"))) + 2
net = Tashkeel(len(CHARS), nw, len(LABELS)); print("معاملات", sum(p.numel() for p in net.parameters()), flush=True)
if len(sys.argv) > 4: net.load_state_dict(torch.load(sys.argv[4])["net"])
def batches(D, shuffle):
    ln = np.diff(D["off"]); g = []; wd = -(-ln // 8) * 8
    for n in np.unique(ln):
        i = np.flatnonzero(ln == n); i = rng.permutation(i) if shuffle else i; b = TOK // int(-(-n // 8) * 8)
        g += [(i[j:j+b], int(n)) for j in range(0, len(i), b)]
    if shuffle: g = [g[i] for i in rng.permutation(len(g))]
    for i, n in g:
        idx = D["off"][i][:, None] + np.arange(n)
        yield collate(D["C"][idx], D["I"][idx], n, D["L"][idx])
def evaluate(model, lim=None):
    model.eval(); e = n = we = wn = 0
    with torch.no_grad(), torch.autocast("cpu", torch.bfloat16, enabled=BF):
        for k, (c, w, f, l, ix, y) in enumerate(batches(va, False)):
            if lim and k % lim: continue
            p = model(c, w, f, l, ix).argmax(-1); m = y != 255; bad = (p != y) & m
            e += bad.sum().item(); n += m.sum().item(); z = torch.zeros(w.shape, dtype=torch.long); we += (z.scatter_add(1, ix, bad.long()) > 0).sum().item(); wn += (z.scatter_add(1, ix, m.long()) > 0).sum().item()
    model.train(); return 100*e/n, 100*we/wn
emb = [p for k, p in net.named_parameters() if k.startswith("we")]; rest = [p for k, p in net.named_parameters() if not k.startswith("we")]
opt = torch.optim.AdamW([{"params": rest, "weight_decay": .01}, {"params": emb, "weight_decay": 0}], lr=LR, betas=(.9, .98), fused=True); ema = {k: v.clone() for k, v in net.state_dict().items()}
t0 = time.time(); step = tot = 0; ls = 0; nxt = 5
while True:
    done = False
    for c, w, f, l, ix, y in batches(tr, True):
        fr = (time.time() - t0) / 60 / mins
        if fr >= 1: done = True; break
        lr = LR * min(1, (step+1)/400) * (.02 + .98 * .5 * (1 + math.cos(math.pi * fr)))
        for g in opt.param_groups: g["lr"] = lr
        w = torch.where((torch.rand(w.shape) < .08) & (w > 0), 1, w)      # إسقاط بعض الكلمات المعروفة لتقوية التعميم
        with torch.autocast("cpu", torch.bfloat16, enabled=BF): o = net(c, w, f, l, ix)
        loss = F.cross_entropy(o.float().reshape(-1, len(LABELS)), y.reshape(-1), ignore_index=255, label_smoothing=.02)
        opt.zero_grad(set_to_none=True); loss.backward(); torch.nn.utils.clip_grad_norm_(net.parameters(), 1.); opt.step()
        step += 1; tot += (w > 0).sum().item(); ls += loss.item()
        if step % 10 == 0:
            a = 1 - (1 - min(.999, (1+step)/(10+step))) ** 1 if step < 500 else .99
            for k, v in net.state_dict().items(): ema[k].lerp_(v, 1-a)
        if step % 100 == 0: print(f"{(time.time()-t0)/60:.1f}د خطوة {step} خسارة {ls/100:.4f} سرعة {tot/(time.time()-t0):.0f} كلمة/ث كلمات {tot/1e6:.1f}م", flush=True); ls = 0
        if (time.time()-t0)/60 > nxt:
            nxt += 10; torch.save({"net": ema, "cfg": net.cfg}, out); print("تحقق DER/WER", evaluate(net, 4), flush=True)
    if done: break
net.load_state_dict(ema); torch.save({"net": ema, "cfg": net.cfg}, out); print("النهائي DER/WER", evaluate(net), "كلمات", tot, flush=True)
