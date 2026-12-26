#!/usr/bin/env python3
"""Prueft die Metin-Schild-Erkennung (MetinDetector.kt) an Screenshots am PC.

Gleicher Algorithmus wie in der App: Bild auf 1288 px Breite, "Rotheit" = R - max(G,B) - 20 (>= 0),
Template-Matching (TM_CCOEFF_NORMED) mit der halbierten Vorlage, Fenster ohne genug rote Schrift werden verworfen,
oberste 10 % und unterste 12 % des Bildes zaehlen nicht (HUD, Chat).

    python3 tools/check_metin_label.py ORDNER_MIT_SCREENSHOTS [--min 0.82]

Ausgabe je Bild: bester Wert, Position (Pixel im Originalbild) und ob ein Metin erkannt wuerde.
Benoetigt: opencv-python, numpy. Eigene Screenshots bitte nicht ins Repo einchecken.
"""
import glob, os, sys
import cv2
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
TPL = os.path.join(HERE, "..", "app/src/main/assets/templates/metin_label.png")
WIDTH = 1288

def redness(bgr):
    b, g, r = [c.astype(np.float32) for c in cv2.split(bgr)]
    return np.clip(r - np.maximum(g, b) - 20, 0, 255)

def find(img, tpl_half, min_score=0.82):
    h0, w0 = img.shape[:2]
    sm = cv2.resize(img, (WIDTH, int(h0 * WIDTH / w0)), interpolation=cv2.INTER_AREA)
    red = redness(sm)
    H = red.shape[0]
    red[: int(0.10 * H)] = 0
    red[int(0.88 * H):] = 0
    res = cv2.matchTemplate(red, tpl_half, cv2.TM_CCOEFF_NORMED)
    energy = cv2.matchTemplate(red, np.ones_like(tpl_half), cv2.TM_CCORR)
    res[energy < 0.35 * tpl_half.mean() * tpl_half.size] = -1
    y, x = np.unravel_index(res.argmax(), res.shape)
    sc = w0 / WIDTH
    return float(res.max()), (int(x * sc), int(y * sc)), float(res.max()) >= min_score

def main():
    if len(sys.argv) < 2:
        print(__doc__); sys.exit(2)
    min_score = float(sys.argv[sys.argv.index("--min") + 1]) if "--min" in sys.argv else 0.82
    t = cv2.imread(TPL, 0)
    tpl_half = cv2.resize(t, (56, 12), interpolation=cv2.INTER_AREA).astype(np.float32)
    files = sorted(sum((glob.glob(os.path.join(sys.argv[1], e)) for e in ("*.jpg", "*.jpeg", "*.png")), []))
    for f in files:
        img = cv2.imread(f)
        if img is None:
            continue
        s, pos, ok = find(img, tpl_half, min_score)
        print(f"{os.path.basename(f):40s} {s:5.2f} {pos!s:14s} {'METIN' if ok else '-'}")

if __name__ == "__main__":
    main()
