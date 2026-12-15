"""Export Movetoy to ONNX (fp32 + int8) for Slopeam, check it against PyTorch, render a test clip.

One ONNX graph = one Euler step's velocity with classifier-free guidance baked in:
  inputs  x [1,3,16,32,32] float, t [1] float, tokens [1,L] int64, cfg_scale [1] float
  output  v [1,3,16,32,32] float
The app runs the sampling loop itself.
"""
import json, os, sys
import numpy as np
import torch, torch.nn as nn
from huggingface_hub import hf_hub_download, snapshot_download

out = sys.argv[1] if len(sys.argv) > 1 else "pack"
os.makedirs(out, exist_ok=True)
sys.path.insert(0, snapshot_download("Kompaktion/Movetoy", allow_patterns=["tiny_video/*"]))
from tiny_video import model as M

net, ckpt = M.load_checkpoint(hf_hub_download("Kompaktion/Movetoy", "movetoy.pt"), "cpu")
cfg = net.cfg
print("config:", ckpt["config"])

class ManualRMS(nn.Module):  # nn.RMSNorm has no ONNX export at opset 17
    def __init__(self, src):
        super().__init__(); self.weight = src.weight; self.eps = src.eps or torch.finfo(torch.float32).eps
    def forward(self, x):
        y = x * torch.rsqrt(x.pow(2).mean(-1, keepdim=True) + self.eps)
        return y * self.weight if self.weight is not None else y

for mod in list(net.modules()):
    for name, child in list(mod.named_children()):
        if isinstance(child, nn.RMSNorm):
            setattr(mod, name, ManualRMS(child))

pad, null = M.specials(cfg.text)

class Step(nn.Module):
    def __init__(self, m): super().__init__(); self.m = m
    def forward(self, x, t, tokens, cfg_scale):
        nt = torch.full_like(tokens, pad); nt[:, 0] = null
        v = self.m(torch.cat([x, x]), torch.cat([t, t]), torch.cat([tokens, nt]))
        vc, vu = v.chunk(2)
        return vu + cfg_scale * (vc - vu)

step = Step(net)
torch.backends.mha.set_fastpath_enabled(False)  # fused encoder kernel has no ONNX export
tok = M.tokenizer_for(cfg)
tokens = tok(["a red circle and a blue circle merge into a purple circle"])
x = torch.randn(1, 3, cfg.frames, cfg.size, cfg.size, generator=torch.Generator().manual_seed(0))
t = torch.tensor([0.7]); s = torch.tensor([3.0])

fp32 = f"{out}/movetoy-step.onnx"
with torch.no_grad():
    ref = step(x, t, tokens, s)
    torch.onnx.export(step, (x, t, tokens, s), fp32, input_names=["x", "t", "tokens", "cfg_scale"],
                      output_names=["v"], dynamic_axes={"tokens": {1: "L"}}, opset_version=17, dynamo=False)

from onnxruntime.quantization import quantize_dynamic, QuantType
import onnxruntime as ort
int8 = f"{out}/movetoy-step-int8.onnx"
# Only MatMul/Gemm: ConvInteger has no kernel in ONNX Runtime Mobile.
quantize_dynamic(fp32, int8, weight_type=QuantType.QInt8, op_types_to_quantize=["MatMul", "Gemm"])

feeds = {"x": x.numpy(), "t": t.numpy(), "tokens": tokens.numpy(), "cfg_scale": s.numpy()}
for path in (fp32, int8):
    v = ort.InferenceSession(path).run(None, feeds)[0]
    print(path, f"{os.path.getsize(path)/1e6:.1f} MB", "max|diff| vs torch:", float(np.abs(v - ref.numpy()).max()))

def ort_sample(path, prompt, steps, cfg_scale=3.0, shift=2.0, seed=0):
    sess = ort.InferenceSession(path)
    ids = tok([prompt]).numpy()
    rng = np.random.default_rng(seed)
    xx = rng.standard_normal((1, 3, cfg.frames, cfg.size, cfg.size)).astype(np.float32)
    u = np.linspace(1, 0, steps + 1)
    ts = (shift * u / (1 + (shift - 1) * u)).astype(np.float32)
    for i in range(steps):
        v = sess.run(None, {"x": xx, "t": ts[i:i+1], "tokens": ids, "cfg_scale": np.array([cfg_scale], np.float32)})[0]
        xx = xx + (ts[i + 1] - ts[i]) * v
    return ((np.clip(xx, -1, 1) + 1) * 127.5).round().astype(np.uint8)[0].transpose(1, 2, 3, 0)

import imageio
for steps in (4, 24):
    frames = ort_sample(int8, "a red circle and a blue circle merge into a purple circle", steps)
    big = [np.kron(f, np.ones((6, 6, 1), np.uint8)) for f in frames]
    imageio.mimsave(f"{out}/test-int8-{steps}steps.mp4", big, fps=8)

meta = dict(name="movetoy", version=2, frames=cfg.frames, size=cfg.size, text=cfg.text,
            max_tokens=cfg.max_tokens, pad=pad, null=null, bos=258, sep=259, hash_offset=260, hash_buckets=16384,
            max_bytes=256, shift=2.0, cfg_scale=3.0, fps=8, files={"int8": os.path.basename(int8)})
json.dump(meta, open(f"{out}/movetoy.json", "w"), indent=2)
print(json.dumps(meta, indent=2))
