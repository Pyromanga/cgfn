"""Heal-Lab: synthetische Bildschirme + Stoerungen, um die Selbstheilung zu messen.
Spiegelt die Kotlin-Logik (Vision.findRobust). Aufruf: python3 heal_lab.py [--save-examples DIR]"""
import cv2, numpy as np, sys, os, random

W, H = 1080, 2340
FONT = cv2.FONT_HERSHEY_SIMPLEX

def scene(seed, buttons, bg_hue=0):
    rng = np.random.RandomState(seed)
    y = np.linspace(0, 1, H)[:, None, None]
    base = np.array([60 + bg_hue, 40, 90], np.float32)
    img = (base * (0.6 + 0.6 * y) + rng.randn(H, W, 3) * 6).clip(0, 255).astype(np.uint8)
    for _ in range(40):  # Deko-Rauschen: Kreise/Rechtecke
        c = tuple(int(v) for v in rng.randint(30, 200, 3))
        p = (int(rng.randint(0, W)), int(rng.randint(0, H)))
        if rng.rand() < .5: cv2.circle(img, p, int(rng.randint(10, 80)), c, -1)
        else: cv2.rectangle(img, p, (p[0] + int(rng.randint(20, 160)), p[1] + int(rng.randint(20, 160))), c, -1)
    for b in buttons: draw_button(img, **b)
    return img

def draw_button(img, x, y, w, h, text, color=(60, 180, 90), icon=False, scale=1.0):
    x, y, w, h = int(x), int(y), int(w * scale), int(h * scale)
    cv2.rectangle(img, (x, y), (x + w, y + h), color, -1)
    cv2.rectangle(img, (x, y), (x + w, y + h), (255, 255, 255), 4)
    if icon: cv2.circle(img, (x + h // 2, y + h // 2), h // 4, (255, 255, 255), -1)
    fs = 1.6 * scale
    (tw, th), _ = cv2.getTextSize(text, FONT, fs, 4)
    cv2.putText(img, text, (x + (w - tw) // 2 + (h // 4 if icon else 0), y + (h + th) // 2), FONT, fs, (255, 255, 255), 4, cv2.LINE_AA)

LOGIN = dict(x=300, y=1500, w=480, h=150, text="Login")

# ---------- Heilungsleiter (muss mit Vision.kt uebereinstimmen) ----------
def ncc(area, tpl):
    r = cv2.matchTemplate(area, tpl, cv2.TM_CCOEFF_NORMED)
    _, mx, _, loc = cv2.minMaxLoc(r)
    return (0.0 if np.isnan(mx) else mx), loc, r

def gray(i): return cv2.cvtColor(i, cv2.COLOR_BGR2GRAY)
def edges(i):
    g = cv2.GaussianBlur(gray(i), (3, 3), 0)
    return cv2.Canny(g, 60, 160)

def peak_margin(r, loc, tw, th):
    """Abstand zum zweitbesten Treffer ausserhalb der Nachbarschaft: Eindeutigkeit"""
    r2 = r.copy()
    x0, y0 = max(0, loc[0] - tw // 2), max(0, loc[1] - th // 2)
    r2[y0:loc[1] + th // 2 + 1, x0:loc[0] + tw // 2 + 1] = -1
    return r.max() - r2.max()

def find_raw(frame, tpl, region, thr, heal=True):
    """-> (method, score, cx, cy) oder None"""
    th, tw = tpl.shape[:2]
    def sub(reg):
        x, y, w, h = reg
        x0, y0 = int(x * W), int(y * H); x1, y1 = int((x + w) * W), int((y + h) * H)
        return x0, y0, frame[y0:y1, x0:x1]
    x0, y0, area = sub(region)
    if area.shape[0] >= th and area.shape[1] >= tw:
        s, loc, _ = ncc(gray(area), gray(tpl))
        if s >= thr: return ("normal", s, x0 + loc[0] + tw / 2, y0 + loc[1] + th / 2)
    if not heal: return None
    fx0, fy0, full = sub((0, 0, 1, 1))
    G, T = gray(full), gray(tpl)
    # 1) ganzer Bildschirm
    if region != (0, 0, 1, 1):
        s, loc, r = ncc(G, T)
        if s >= thr and peak_margin(r, loc, tw, th) > .08:
            return ("region", s, loc[0] + tw / 2, loc[1] + th / 2)
    # 2) Skalierung (andere Aufloesung / UI-Groesse / Animation)
    best = None
    for sc in (0.7, 0.75, 0.8, 0.85, 0.9, 0.95, 1.05, 1.1, 1.15, 1.2, 1.25, 1.3, 1.4):
        t2 = cv2.resize(T, None, fx=sc, fy=sc, interpolation=cv2.INTER_AREA if sc < 1 else cv2.INTER_CUBIC)
        if t2.shape[0] >= G.shape[0] or t2.shape[1] >= G.shape[1]: continue
        s, loc, r = ncc(G, t2)
        if best is None or s > best[1]:
            best = ("scale %.2f" % sc, s, loc[0] + t2.shape[1] / 2, loc[1] + t2.shape[0] / 2, peak_margin(r, loc, t2.shape[1], t2.shape[0]))
    if best and best[1] >= thr - 0.10 and best[4] > .08: return best[:4]
    # 3) Kanten (Farbwechsel / Theme / Helligkeit)
    E, TE = edges(full), edges(tpl)
    best = None
    for sc in (1.0,):
        t2 = cv2.resize(TE, None, fx=sc, fy=sc, interpolation=cv2.INTER_AREA if sc < 1 else cv2.INTER_CUBIC)
        s, loc, r = ncc(E, t2)
        if best is None or s > best[1]:
            best = ("kanten %.2f" % sc, s, loc[0] + t2.shape[1] / 2, loc[1] + t2.shape[0] / 2, peak_margin(r, loc, t2.shape[1], t2.shape[0]))
    if best and best[1] >= 0.85 and best[4] > .12: return best[:4]
    return None

def verify(frame, tpl, res, inset=0.18):
    """Innenansicht vergleichen: gleicher Rahmen, anderer Text -> faellt durch."""
    if res is None or res[0] == "normal": return res
    th, tw = tpl.shape[:2]
    sc = float(res[0].split()[1]) if res[0].startswith("scale") else 1.0
    w, h = int(tw * sc), int(th * sc)
    x0, y0 = int(res[2] - w / 2), int(res[3] - h / 2)
    if x0 < 0 or y0 < 0 or x0 + w > frame.shape[1] or y0 + h > frame.shape[0]: return None
    win = cv2.resize(frame[y0:y0 + h, x0:x0 + w], (tw, th), interpolation=cv2.INTER_AREA)
    ix, iy = int(tw * inset), int(th * inset)
    a = cv2.Canny(cv2.GaussianBlur(gray(win), (3, 3), 0), 60, 160)[iy:th - iy, ix:tw - ix]
    b = cv2.Canny(cv2.GaussianBlur(gray(tpl), (3, 3), 0), 60, 160)[iy:th - iy, ix:tw - ix]
    a = cv2.dilate(a, np.ones((5, 5), np.uint8)); b = cv2.dilate(b, np.ones((5, 5), np.uint8))
    inter = np.logical_and(a > 0, b > 0).sum(); union = np.logical_or(a > 0, b > 0).sum()
    iou = inter / max(1, union)
    return res if iou >= VERIFY else None

VERIFY = 0.6

def find(frame, tpl, region, thr, heal=True):
    return verify(frame, tpl, find_raw(frame, tpl, region, thr, heal))

# ---------- Szenarien ----------
def perturb(name, rng):
    b = dict(LOGIN); other = [dict(x=100, y=300, w=300, h=120, text="Shop", color=(200, 120, 40)),
                              dict(x=620, y=300, w=300, h=120, text="Quest", color=(60, 60, 200), icon=True)]
    seed = 7; kw = {}
    if name == "unveraendert": pass
    elif name == "verschoben": b.update(x=120, y=1100)
    elif name == "groesser 1.2": b.update(scale=1.2)
    elif name == "kleiner 0.85": b.update(scale=0.85)
    elif name == "andere Farbe": b.update(color=(200, 90, 60))
    elif name == "dunkles Theme": b.update(color=(40, 40, 40))
    elif name == "Hintergrund neu": seed, kw = 99, dict(bg_hue=60)
    elif name == "verschoben+groesser": b.update(x=200, y=900, scale=1.15)
    elif name == "Text 'Log in'": b.update(text="Log in")
    elif name == "Button fehlt": b = None
    elif name == "anderer Button": b = dict(x=300, y=1500, w=480, h=150, text="Abbrechen", color=(60, 60, 200))
    img = scene(seed, ([b] if b else []) + other, **kw)
    if name in ("JPEG+Unschaerfe",): pass
    return img

SCEN = ["unveraendert", "verschoben", "groesser 1.2", "kleiner 0.85", "andere Farbe", "dunkles Theme",
        "Hintergrund neu", "verschoben+groesser", "Text 'Log in'", "Button fehlt", "anderer Button"]
MUST_FIND = set(SCEN) - {"Button fehlt", "anderer Button", "Text 'Log in'"}   # Text-Aenderung ist Bonus, kein Muss

def main():
    base = scene(7, [LOGIN, dict(x=100, y=300, w=300, h=120, text="Shop", color=(200, 120, 40)),
                     dict(x=620, y=300, w=300, h=120, text="Quest", color=(60, 60, 200), icon=True)])
    tpl = base[LOGIN["y"] - 10:LOGIN["y"] + LOGIN["h"] + 10, LOGIN["x"] - 10:LOGIN["x"] + LOGIN["w"] + 10].copy()
    region = (0.2, 0.55, 0.6, 0.2)
    ok = bad = 0
    print(f"{'Szenario':24}{'ohne Heilung':>16}{'mit Heilung':>28}")
    for s in SCEN:
        img = perturb(s, None)
        a = find(img, tpl, region, 0.85, heal=False)
        b = find(img, tpl, region, 0.85, heal=True)
        fmt = lambda r: "-" if r is None else f"{r[0]} {r[1]:.2f}"
        # Treffer pruefen: bei vorhandenem Button liegt die Mitte nahe der echten Mitte
        good = None
        if s in MUST_FIND or s == "Text 'Log in'":
            exp = {"verschoben": (120 + 240, 1100 + 75), "verschoben+groesser": (200 + 276, 900 + 86), "groesser 1.2": (300 + 288, 1500 + 90),
                   "kleiner 0.85": (300 + 204, 1500 + 64)}.get(s, (300 + 240, 1500 + 75))
            good = b is not None and abs(b[2] - exp[0]) < 60 and abs(b[3] - exp[1]) < 60
        else:
            good = b is None   # darf nichts finden
        mark = "OK " if good else ("-  " if s == "Text 'Log in'" else "FEHLER")
        if good: ok += 1
        elif s != "Text 'Log in'": bad += 1
        print(f"{s:24}{fmt(a):>16}{fmt(b):>28}  {mark}")
    print(f"\nrichtig: {ok}, falsch: {bad}")
    if "--save-examples" in sys.argv:
        d = sys.argv[sys.argv.index("--save-examples") + 1]; os.makedirs(d, exist_ok=True)
        cv2.imwrite(f"{d}/login_template.png", tpl)
        for s in SCEN: cv2.imwrite(f"{d}/screen_{s.replace(' ', '_').replace(chr(39), '').replace('+', '_')}.png", perturb(s, None))
    return bad


def stress(n=60):
    """Zufallstest: Button taucht an neuer Stelle / Groesse / Farbe auf (muss gefunden werden)
    oder es erscheint ein ANDERER Button mit anderem Text (darf nicht getroffen werden)."""
    rng = random.Random(1)
    base = scene(7, [LOGIN]); tpl = base[LOGIN["y"] - 10:LOGIN["y"] + LOGIN["h"] + 10, LOGIN["x"] - 10:LOGIN["x"] + LOGIN["w"] + 10].copy()
    region = (0.2, 0.55, 0.6, 0.2)
    tp = fn = fp = tn = 0; methods = {}
    for i in range(n):
        positive = i % 2 == 0
        sc = rng.choice([0.8, 0.9, 1.0, 1.0, 1.1, 1.25])
        x = rng.randint(40, int(W - 480 * sc - 40)); y = rng.randint(400, int(H - 150 * sc - 40))
        col = rng.choice([(60, 180, 90), (200, 90, 60), (40, 40, 40), (90, 90, 220)])
        txt = "Login" if positive else rng.choice(["Abbrechen", "Spielen", "Weiter", "Shop", "Logout"])
        img = scene(rng.randint(0, 9999), [dict(x=x, y=y, w=480, h=150, text=txt, color=col, scale=sc)], bg_hue=rng.choice([0, 30, 60]))
        r = find(img, tpl, region, 0.85)
        if positive:
            ex, ey = x + 240 * sc, y + 75 * sc
            if r and abs(r[2] - ex) < 70 and abs(r[3] - ey) < 70: tp += 1; methods[r[0].split()[0]] = methods.get(r[0].split()[0], 0) + 1
            else: fn += 1
        else:
            if r: fp += 1
            else: tn += 1
    print(f"Stress ({n}): gefunden {tp}, verpasst {fn}, falsch getroffen {fp}, korrekt abgelehnt {tn}   Methoden: {methods}")
    return fp

if __name__ == "__main__":
    bad = main()
    if "--stress" in sys.argv:
        bad += stress(int(sys.argv[sys.argv.index("--stress") + 1]))   # falsche Treffer zaehlen als Fehler
    sys.exit(1 if bad else 0)
