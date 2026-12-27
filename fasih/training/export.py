"""python export.py <ckpt.pt> <vocab.json> <assets_dir> : ONNX بأوزان int8 مع مقارنة بالأصل"""
import sys, json, os, tempfile, numpy as np, torch, onnx
from onnxruntime.quantization import quantize_dynamic, QuantType
from model import Tashkeel
def align(p):
    """raw_data غير مُحاذاة في الذاكرة، فتُسقط ONNX Runtime على هواتف ARM ذات 32 بت (SIGBUS)؛ الحقول المنمّطة مُحاذاة دائما."""
    from onnx import numpy_helper as nh, TensorProto as T
    m = onnx.load(p); F = {T.FLOAT: "float_data", T.INT64: "int64_data", T.INT32: "int32_data"}
    for t in [*m.graph.initializer, *(a.t for n in m.graph.node for a in n.attribute if a.HasField("t"))]:
        if t.HasField("raw_data") and t.data_type in F:
            v = nh.to_array(t).ravel().tolist(); t.ClearField("raw_data"); getattr(t, F[t.data_type]).extend(v)
    onnx.save(m, p)
if len(sys.argv) == 2: align(sys.argv[1]); sys.exit()
ck, vocab, out = sys.argv[1:4]; s = torch.load(ck); n = Tashkeel(**s["cfg"]); n.load_state_dict(s["net"]); n.eval()
B, T, W = 2, 64, 16; g = lambda h, *k: torch.randint(0, h, k)
ex = (g(50, B, T), g(100, B, W), g(T, B, W), g(T, B, W), g(W, B, T)); d = {0: "b", 1: "t"}; e = {0: "b", 1: "n"}
tmp = tempfile.mkdtemp() + "/f.onnx"
torch.onnx.export(n, ex, tmp, input_names=list("cwfli"), output_names=["y"], dynamic_axes=dict(c=d, i=d, w=e, f=e, l=e), opset_version=17, dynamo=False)
quantize_dynamic(tmp, f"{out}/tashkeel.onnx", weight_type=QuantType.QInt8, per_channel=True, op_types_to_quantize=["MatMul", "LSTM", "Gather", "Gemm"])
align(f"{out}/tashkeel.onnx")
open(f"{out}/vocab.txt", "w").write("\n".join(json.load(open(vocab)))); print(os.path.getsize(tmp)>>10, "->", os.path.getsize(f"{out}/tashkeel.onnx")>>10, "KB")
