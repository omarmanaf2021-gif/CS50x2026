"""python distill.py <catt_repo> <catt.pt> <in.txt> <out.txt> [دقائق] : يشكّل نصا حديثا بنموذج CATT (Apache-2.0) ليتعلم منه نموذجنا.
تنفيذ مكافئ لشبكة CATT-EO بانتباه مُسرَّع و bfloat16."""
import sys, re, math, time, torch, torch.nn.functional as F
sys.path.insert(0, sys.argv[1]); sys.modules["xer"] = type(sys)("xer")   # أداة قياس في CATT لا نحتاجها
import bw2ar; from tashkeel_tokenizer import TashkeelTokenizer
torch.set_num_threads(4); tk = TashkeelTokenizer(); W = torch.load(sys.argv[2], weights_only=True, map_location="cpu"); g = lambda k: W["transformer."+k]
AR = [chr(c) for c in range(0x621, 0x64B)]; A2I = {}
for a in AR + [" "]:
    b = bw2ar.transliterate_text(a, "ar2bw") if a != " " else " "
    if b in tk.letters_map: A2I[a] = tk.letters_map[b]
M = {"a": "\u064e", "u": "\u064f", "i": "\u0650", "o": "\u0652", "F": "\u064b", "N": "\u064c", "K": "\u064d", "~": "\u0651"}
OUT = ["".join(M.get(c, "") for c in tk.tags.get(t, t)) if not t.startswith("<") or t in tk.tags else "" for t in tk.tashkeel_list]
pos = torch.arange(1024).float()[:, None]; i2 = torch.arange(0, 512, 2).float(); PE = torch.zeros(1024, 512); PE[:, 0::2] = torch.sin(pos/(10000**(i2/512))); PE[:, 1::2] = torch.cos(pos/(10000**(i2/512)))
@torch.no_grad()
def net(x):
    B, T = x.shape; m = (x != tk.letters_map["<PAD>"])[:, None, None, :]; h = F.embedding(x, g("encoder.emb.tok_emb.weight")) + PE[:T]
    with torch.autocast("cpu", torch.bfloat16):
        for l in range(6):
            p = f"encoder.layers.{l}."; q, k, v = [F.linear(h, g(p+f"attention.w_{n}.weight")).view(B, T, 16, 32).transpose(1, 2) for n in "qkv"]
            a = F.scaled_dot_product_attention(q, k, v, attn_mask=m).transpose(1, 2).reshape(B, T, 512)
            h = F.layer_norm((h + F.linear(a, g(p+"attention.w_concat.weight"))).float(), (512,), g(p+"norm1.gamma"), g(p+"norm1.beta"), 1e-12)
            f = F.linear(F.relu(F.linear(h, g(p+"ffn.linear1.weight"), g(p+"ffn.linear1.bias"))), g(p+"ffn.linear2.weight"), g(p+"ffn.linear2.bias"))
            h = F.layer_norm((h + f).float(), (512,), g(p+"norm2.gamma"), g(p+"norm2.beta"), 1e-12)
        return F.linear(h, g("decoder.weight"), g("decoder.bias")).float().argmax(-1)
def clean(l): return " ".join("".join(c if c in A2I else " " for c in re.sub("[\u064b-\u0652\u0640]", "", l)).split())
def label(lines):
    """يعيد كل سطر مشكولا مع إبقاء علامات الترقيم والأرقام"""
    c = [clean(l)[:1000] for l in lines]; T = -(-max(map(len, c))//32)*32; x = torch.full((len(c), T), tk.letters_map["<PAD>"])
    for r, s in enumerate(c): x[r, :len(s)] = torch.tensor([A2I[a] for a in s])
    y = net(x).tolist(); out = []
    for l, s, t in zip(lines, c, y):
        d = [OUT[t[q]] for q, a in enumerate(s) if a != " "]; r = ""; n = 0
        for a in re.sub("[\u064b-\u0652\u0640]", "", l):
            r += a
            if a in A2I and a != " ":
                if n < len(d): r += d[n]
                n += 1
        out.append(r)
    return out
if __name__ == "__main__":
    L = [l.strip() for l in open(sys.argv[3], encoding="utf-8")]; mins = float(sys.argv[5]) if len(sys.argv) > 5 else 1e9; t0 = time.time(); w = 0; res = {}
    size = 4096                                                  # كتل مرتبة بالطول لتقليل الحشو
    for s in range(0, len(L), size):
        ix = sorted((i for i in range(s, min(s+size, len(L))) if clean(L[i])), key=lambda i: len(L[i])); j = 0
        while j < len(ix):
            n = max(1, 12000 // (len(L[ix[min(j+20, len(ix)-1)]])+32)); b = ix[j:j+n]; j += n
            for i, r in zip(b, label([L[i] for i in b])): res[i] = r; w += len(r.split())
        with open(sys.argv[4], "w", encoding="utf-8") as f: f.write("\n".join(res.get(i, L[i]) for i in range(min(s+size, len(L)))))
        print(f"{w} كلمة {w/(time.time()-t0):.0f}/ث", flush=True)
        if (time.time()-t0)/60 > mins: break
