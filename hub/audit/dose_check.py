"""How far does each T23 'dose' a actually rotate? No training, runs in seconds."""
import sys
from pathlib import Path
import torch

ROOT = Path(__file__).resolve().parents[2]
sys.path[:0] = [str(ROOT), str(ROOT / 'tools'), str(ROOT / 'experiments')]
import t23_schalter_dosis as t  # noqa: E402

torch.set_default_dtype(torch.float64)
W = [t.init_W(48, s) for s in range(430, 470)]
for a in [0, 0.01, 0.03, 0.1, 0.3, 1, 4, 24]:
    R = [t.conjugate(w, a, 48) for w in W]
    frac = sum(float((r.diagonal() ** 2).sum() / (r ** 2).sum()) for r in R) / len(R)
    Q, _ = torch.linalg.qr(torch.eye(48) + a * torch.randn(48, 48, generator=torch.Generator().manual_seed(t.Q_SEED)))
    print(f'a={a:<5} mean |Q_ii|={float(Q.diagonal().abs().mean()):.3f}  diagonal share of W={frac:.3f}')
