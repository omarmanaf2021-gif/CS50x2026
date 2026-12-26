"""تجميع الجمل في مصفوفات متراصة."""
import numpy as np, torch
def collate(C, I, n, L=None):
    """(B,n,14) -> تسلسل متراص بأطوال مضبوطة على مضاعفات ثابتة"""
    B = len(C); W = -(-n // 8) * 8; k = (C != 0).sum(-1); st = 1 + np.concatenate([np.zeros((B, 1), int), np.cumsum(k + 1, 1)[:, :-1]], 1)
    T = -(-int((st[:, -1] + k[:, -1]).max() + 1) // 32) * 32
    c = np.zeros((B, T), np.int64); i = np.zeros((B, T), np.int64); y = np.full((B, T), 255, np.int64)
    b, q, a = np.nonzero(C); p = st[b, q] + a; c[b, p] = C[b, q, a]; i[b, p] = q
    if L is not None: y[b, p] = L[b, q, a]
    w = np.zeros((B, W), np.int64); f = w.copy(); l = w.copy(); w[:, :n] = I; f[:, :n] = st; l[:, :n] = st + k - 1
    return [torch.from_numpy(z) for z in (c, w, f, l, i, y)]
