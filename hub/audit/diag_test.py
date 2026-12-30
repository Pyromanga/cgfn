"""Audit of T23: is the 'switch' explained by diagonal dominance of W?

Predictions, committed BEFORE the first run (seeds 430..469, paired: same seeds in all arms):
  R  replication : P(a0) - P(a1) >= 0.30
  D1 permutation : W' = P W P^T (other basis, diagonal kept).  H_diag: |P(perm) - P(a0)| <= 0.15
                   H_basis (the specific basis matters): P(perm) - P(a1) <= 0.15
  D2 diag only   : off-diagonal of W set to 0 at init.          H_diag: P(diag) >= P(a0) - 0.15
'learned' = test accuracy >= 0.9. Model, task and training are imported from the T23 experiment;
only the loop over seeds is vectorised (summed per-seed loss + elementwise Adam).
Written by an AI (Claude); not reviewed by a domain expert.
"""
import csv, json, sys, time
from pathlib import Path
import torch

ROOT = Path(__file__).resolve().parents[2]
sys.path[:0] = [str(ROOT), str(ROOT / 'tools'), str(ROOT / 'experiments')]
import t23_schalter_dosis as t  # noqa: E402

torch.set_default_dtype(torch.float64)
H, S_IN, SEEDS = 48, 2.2, list(range(430, 470))
ARMS = ['a0', 'a1', 'perm', 'diag']


def init(arm, seed):
    gen = torch.Generator().manual_seed(seed)
    W = t.init_W(H, seed)
    if arm == 'a1':
        W = t.conjugate(W, 1, H)
    elif arm == 'perm':
        p = torch.randperm(H, generator=torch.Generator().manual_seed(t.Q_SEED))
        W = W[p][:, p]
    elif arm == 'diag':
        W = torch.diag(torch.diagonal(W))
    Uw = t.make_Uw(dict(s=S_IN), H, gen)
    b = 0.1 * torch.randn(H, generator=gen)
    return W, Uw, b


def rollout(W, b, Uw, x):                      # x: (S, B, T, 2)
    z = torch.zeros(x.shape[0], x.shape[1], H)
    Wt, Ut, b = W.transpose(1, 2), Uw.transpose(1, 2), b[:, None, :]
    for step in range(t.T_SEQ):
        u = torch.bmm(x[:, :, step], Ut)
        for _ in range(t.SUBSTEPS):
            k1 = -z / t.TAU + torch.bmm(torch.tanh(z + b), Wt) + u
            zm = z + 0.5 * t.DT * k1
            k2 = -zm / t.TAU + torch.bmm(torch.tanh(zm + b), Wt) + u
            z = z + t.DT * k2
    return z


def run(arm, seeds, data, test):
    W0, Uw, b = (torch.stack(v) for v in zip(*(init(arm, s) for s in seeds)))
    n = len(seeds)
    W = W0.clone().requires_grad_(True)
    hw = torch.zeros(n, 2, H, requires_grad=True)
    hb = torch.zeros(n, 2, requires_grad=True)
    opt = torch.optim.Adam([W, hw, hb], lr=t.LR)
    for x, y in data:
        logits = torch.bmm(rollout(W, b, Uw, x), hw.transpose(1, 2)) + hb[:, None, :]
        loss = torch.nn.functional.cross_entropy(logits.reshape(-1, 2), y.reshape(-1),
                                                 reduction='sum') / t.BATCH
        opt.zero_grad()
        loss.backward()
        opt.step()
    xT, yT = test
    with torch.no_grad():
        z = rollout(W, b, Uw, xT.expand(n, -1, -1, -1))
        logits = torch.bmm(z, hw.transpose(1, 2)) + hb[:, None, :]
        return (logits.argmax(2) == yT).double().mean(1).tolist()


def main(seeds=SEEDS, arms=ARMS):
    gens = [torch.Generator().manual_seed(1000 + s) for s in seeds]
    steps = [[t.make_task(t.BATCH, g) for g in gens] for _ in range(t.STEPS)]
    data = [tuple(torch.stack(v) for v in zip(*st)) for st in steps]
    test = t.make_task(1024, torch.Generator().manual_seed(t.TEST_SEED))
    out = {}
    for arm in arms:
        t0 = time.time()
        out[arm] = dict(zip(seeds, run(arm, seeds, data, test)))
        p = sum(a >= 0.9 for a in out[arm].values()) / len(seeds)
        print(f'{arm:5s} P_learned={p:.3f}  ({time.time() - t0:.0f}s)', flush=True)
    return out


if __name__ == '__main__':
    out = main()
    dest = Path(__file__).with_name('diag_test_results.csv')
    with dest.open('w', newline='') as fh:
        w = csv.writer(fh)
        w.writerow(['arm', 'seed', 'acc'])
        w.writerows((a, s, round(v, 6)) for a, r in out.items() for s, v in r.items())
