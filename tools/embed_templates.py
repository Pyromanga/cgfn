#!/usr/bin/env python3
"""Spiegelt die Beispiel-Flows (examples/games/*.json) in die eingebauten Vorlagen (Templates.kt).

Quelle der Wahrheit sind die JSON-Dateien. Jede Datei ersetzt den eingebetteten Block mit demselben Flow-Namen,
aber nur, wenn sich der Inhalt wirklich unterscheidet.

    python3 tools/embed_templates.py          # aendern
    python3 tools/embed_templates.py --check  # nur pruefen (Exit-Code 1, wenn nicht synchron)
"""
import glob, json, re, sys, os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
KT = os.path.join(ROOT, "app/src/main/java/dev/flowtap/data/Templates.kt")

def flow_name(d):
    return (d.get("flow") or d).get("name")

def main():
    check = "--check" in sys.argv
    src = open(KT, encoding="utf-8").read()
    examples = {}
    for p in sorted(glob.glob(os.path.join(ROOT, "examples/games/*.json"))):
        d = json.load(open(p, encoding="utf-8"))
        examples[flow_name(d)] = (p, d)
    parts = re.split(r'(""")', src)
    idx = [i for i, x in enumerate(parts) if x == '"""']
    changed = []
    for a, b in zip(idx[0::2], idx[1::2]):
        body = parts[a + 1]
        try:
            cur = json.loads(body)
        except ValueError:
            continue
        name = flow_name(cur)
        if name in examples and examples[name][1] != cur:
            parts[a + 1] = json.dumps(examples[name][1], ensure_ascii=False)
            changed.append(name)
    if check:
        print("Nicht synchron: " + ", ".join(changed) if changed else "Alle Vorlagen synchron")
        sys.exit(1 if changed else 0)
    if changed:
        open(KT, "w", encoding="utf-8").write("".join(parts))
    print("Aktualisiert: " + ", ".join(changed) if changed else "Nichts zu tun")

if __name__ == "__main__":
    main()
