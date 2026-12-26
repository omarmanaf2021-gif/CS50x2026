"""يخزن أوزان الصوت بنصف الدقة مع Cast يُطوى عند التحميل: نصف الحجم وبالسرعة نفسها."""
import sys, numpy as np, onnx
from onnx import numpy_helper as H, helper as h, TensorProto as T
m = onnx.load(sys.argv[1]); keep = []; casts = []
for t in m.graph.initializer:
    if t.data_type == T.FLOAT and np.prod(t.dims) > 512:
        a = H.to_array(t).astype(np.float16); q = H.from_array(a, t.name + "_h"); keep.append(q); casts.append(h.make_node("Cast", [q.name], [t.name], to=T.FLOAT))
    else: keep.append(t)
nodes = casts + list(m.graph.node); del m.graph.initializer[:], m.graph.node[:]; m.graph.initializer.extend(keep); m.graph.node.extend(nodes); onnx.save(m, sys.argv[2])
