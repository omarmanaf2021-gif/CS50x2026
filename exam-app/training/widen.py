"""Adds output classes for characters appended to lines.CH, keeping everything already learned. widen.py <in.pt> <out.pt>"""
import sys, torch
from train_read import ReadNet
old = torch.load(sys.argv[1]); new = ReadNet().state_dict()
for k in old:
    n = old[k].shape[0]
    if old[k].shape == new[k].shape: continue
    q = new[k].clone() * .1; q[:n] = old[k]
    if q.dim() == 1: q[n:] = old[k][1:].mean() - 1
    old[k] = q
torch.save(old, sys.argv[2])
