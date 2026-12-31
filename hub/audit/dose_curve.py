"""Dose curve for T23 at small a (seeds 430..469, paired with diag_test.py arms a0 and a1).

Fixed BEFORE the first run. With P0 = 0.575 (a=0) and P1 = 0.100 (a=1):
  GRADUAL : at least one of a in {0.03, 0.06, 0.1, 0.17, 0.3} has P in [0.219, 0.456] (middle half of the drop)
  SHARP   : no dose falls in that band
Expectation (guess): GRADUAL, with most of the loss between a=0.03 and a=0.3.
A dose is not a physical unit; the diagonal share of W is reported next to it.
Written by an AI (Claude); not reviewed by a domain expert.
"""
import csv
from pathlib import Path
import torch
import diag_test as d

DOSES = [0.03, 0.06, 0.1, 0.17, 0.3]
base_init = d.init


def init(arm, seed):
    W, Uw, b = base_init('a0', seed)
    return d.t.conjugate(W, float(arm), d.H), Uw, b


if __name__ == '__main__':
    d.init = init
    dest = Path(__file__).with_name('dose_curve_results.csv')
    dest.write_text('a,seed,acc\n')
    for a in DOSES:                      # written per dose so a timeout loses nothing
        res = d.main(arms=[str(a)])[str(a)]
        share = sum(float((w.diagonal() ** 2).sum() / (w ** 2).sum())
                    for w in (init(str(a), s)[0] for s in d.SEEDS)) / len(d.SEEDS)
        print(f'      diagonal share {share:.3f}', flush=True)
        with dest.open('a', newline='') as fh:
            csv.writer(fh).writerows((a, s, round(v, 6)) for s, v in res.items())
