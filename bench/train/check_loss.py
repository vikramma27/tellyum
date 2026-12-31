"""Does the fast loss of TinyASR's guide say the same on this card in fp16 as the plain one in float32? check_loss.py <support folder of the guide>
Both are given the same made-up sounds. Only for NVIDIA cards."""
import sys, types, torch
sys.path[:0] = [sys.argv[1], sys.argv[1] + '/tdt']
from pruned_tdt import pruned_tdt_joint_loss
from tdt_loss import tdt_joint_loss, numba_tdt
assert numba_tdt() is not None, 'The fast kernel does not load'
torch.manual_seed(1); d = 'cuda:0'; B, T, U, C, V, D = 4, 90, 18, 128, 500, [0, 1, 2, 3, 4]; L = lambda a, b: torch.nn.Linear(a, b).to(d)
j = types.SimpleNamespace(encoder_proj=L(C, C), decoder_proj=L(C, C), output_linear=L(C, V), duration_linear=L(C, 5)); e, h = torch.randn(B, T, C, device=d) * 3, torch.randn(B, U + 1, C, device=d) * 3
y = torch.randint(3, V, (B, U), device=d); tl, ul = torch.tensor([90, 80, 70, 60], device=d), torch.tensor([18, 15, 12, 9], device=d); ok = torch.rand(B, V, device=d) < .4; edge = torch.stack([torch.zeros_like(tl), torch.zeros_like(tl), ul, tl], 1)
def both(kind):
    P = [p for m in (j.encoder_proj, j.decoder_proj, j.output_linear, j.duration_linear) for p in m.parameters()]; out = []
    for f in (lambda: tdt_joint_loss(j, e, tl, h, y, ul, ok, 0, D, .05), lambda: pruned_tdt_joint_loss(j, e, tl, h, y, ul, ok, 0, D, torch.zeros(B, U, T + 1, device=d), torch.zeros(B, U + 1, T, device=d), edge, .05, U + 1)):
        for p in P: p.grad = None
        with torch.autocast('cuda', dtype=torch.float16, enabled=kind == 'fp16'): x = f()
        x.backward(); g = torch.cat([p.grad.flatten().float() for p in P]); out.append((x.item(), g)); print(f'  {kind}: loss {x.item():.3f}, gradient {g.norm().item():.3f}, finite {bool(torch.isfinite(g).all())}')
    return out
r = both('float32') + both('fp16'); a, g = r[0]
for n, (b, k) in zip(('fast, float32', 'plain, fp16', 'fast, fp16'), r[1:]): x = abs(b - a) / abs(a), ((k - g).norm() / g.norm()).item(); print(f'{n}: loss off by {100 * x[0]:.3f} %, gradient by {100 * x[1]:.2f} %'); assert x[0] < .01 and x[1] < .05, 'They do not agree'
print('The losses agree')
