"""ترميز مشترك بين التدريب والتقييم؛ ونسخته المطابقة في Kotlin: TashkeelCodec.kt"""
import re, unicodedata
FATHATAN, DAMMATAN, KASRATAN, FATHA, DAMMA, KASRA, SHADDA, SUKUN = (chr(c) for c in range(0x64B, 0x653))
MARKS = set(chr(c) for c in range(0x64B, 0x653))
LETTERS = [chr(c) for c in range(0x621, 0x63B)] + [chr(c) for c in range(0x641, 0x64B)] + ["ٱ"]
PUNCT = list(".,،؛:;؟?!()[]«»\"'-–…/0")            # '0' = أي عدد
CHARS = ["<pad>", "<unk>"] + LETTERS + PUNCT
CID = {c: i for i, c in enumerate(CHARS)}
LETSET = set(LETTERS)
VOW = ["", FATHA, DAMMA, KASRA, SUKUN, FATHATAN, DAMMATAN, KASRATAN]
LABELS = VOW + [SHADDA] + [SHADDA + v for v in (FATHA, DAMMA, KASRA, FATHATAN, DAMMATAN, KASRATAN)]
LID = {l: i for i, l in enumerate(LABELS)}
MAXC = 14          # أقصى حروف للكلمة، وما زاد يُقسَّم
_L = "".join(LETTERS); _M = "".join(sorted(MARKS))
TOK = re.compile(f"[{_L}][{_L}{_M}]*|[0-9٠-٩]+|[^\\s]")

def norm(t):
    t = t.replace("\u0640", "").replace("\u0670", "")
    # توحيد موضع تنوين الفتح: قبل الألف
    return re.sub("([اى])" + FATHATAN, lambda m: FATHATAN + m.group(1), t)

def split_word(w):
    """كلمة مشكولة -> (حروف، أرقام التشكيل)"""
    ls, ds, cur = [], [], ""
    for c in w:
        if c in MARKS: cur += c
        else:
            if ls: ds.append(cur)
            ls.append(c); cur = ""
    ds.append(cur)
    out = []
    for d in ds:
        sh = SHADDA in d
        v = [c for c in d if c != SHADDA]
        v = v[-1] if v else ""
        k = (SHADDA if sh else "") + v
        out.append(LID.get(k, LID[SHADDA] if sh else 0))
    return "".join(ls), out

def tokens(line):
    """سطر -> [(نص بلا تشكيل، تشكيل، كلمة عربية؟)]"""
    r = []
    for m in TOK.finditer(line):
        t = m.group()
        if t[0] in LETSET:
            w, d = split_word(t)
            for i in range(0, len(w), MAXC): r.append((w[i:i+MAXC], d[i:i+MAXC], True))
        elif t[0].isdigit(): r.append(("0", [0], False))
        elif t in MARKS: continue
        else: r.append((t, [0], False))
    return r
