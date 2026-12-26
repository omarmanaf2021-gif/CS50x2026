import torch, torch.nn as nn, torch.nn.functional as F
class Conv(nn.Module):
    """التفاف ببوابة ومسار متبقٍّ، بصيغة نافذة + طبقة خطية (أسرع كثيرا على المعالج)"""
    def __init__(s, d, k=3):
        super().__init__(); s.n = nn.LayerNorm(d); s.k = k//2; s.c = nn.Linear(k*d, 2*d); s.o = nn.Linear(d, d)
    def forward(s, x):
        p = F.pad(s.n(x), (0, 0, s.k, s.k)); n = x.shape[1]
        a, b = s.c(torch.cat([p[:, i:i+n] for i in range(2*s.k+1)], -1)).chunk(2, -1)
        return x + s.o(a * torch.sigmoid(b))
def take(x, i): return torch.gather(x, 1, i.unsqueeze(-1).expand(-1, -1, x.shape[-1]))
class Tashkeel(nn.Module):
    """حروف ← التفاف ← متجه لكل كلمة ← BiLSTM على الجملة (الإعراب) ← التفاف ← تشكيل كل حرف
    c:(B,T) حروف الجملة متراصة يفصل بينها 0 وأولها 0 | w:(B,W) رقم الكلمة | f,l:(B,W) موضع أول/آخر حرف | i:(B,T) رقم كلمة كل حرف"""
    def __init__(s, nchar, nword, nlab, dc=192, dw=160, h=320, layers=2, drop=.1):
        super().__init__(); s.cfg = dict(nchar=nchar, nword=nword, nlab=nlab, dc=dc, dw=dw, h=h, layers=layers)
        s.ce = nn.Embedding(nchar, dc); s.we = nn.Embedding(nword, dw); s.enc = nn.ModuleList([Conv(dc, 5), Conv(dc, 5), Conv(dc, 5)])
        s.inp = nn.Linear(2*dc+dw, 2*h); s.rnn = nn.ModuleList([nn.LSTM(2*h, h, batch_first=True, bidirectional=True) for _ in range(layers)])
        s.ln = nn.ModuleList([nn.LayerNorm(2*h) for _ in range(layers)])
        s.ctx = nn.Linear(2*h, dc); s.gate = nn.Linear(2*h, dc); s.dec = nn.ModuleList([Conv(dc, 5), Conv(dc, 5), Conv(dc, 3)])
        s.on = nn.LayerNorm(dc); s.out = nn.Linear(dc, nlab); s.dp = nn.Dropout(drop)
    def forward(s, c, w, f, l, i):
        x = s.ce(c)
        for m in s.enc: x = m(x)
        v = s.dp(s.inp(torch.cat([take(x, f), take(x, l), s.we(w)], -1)))
        for r, n in zip(s.rnn, s.ln): v = v + s.dp(r(n(v))[0])
        x = x * (1 + torch.tanh(take(s.gate(v), i))) + take(s.ctx(v), i)
        for m in s.dec: x = m(x)
        return s.out(s.on(x))
