"""Build hub/findings.json from analysis/P3_befund_graph.md. Verdicts are copied, not re-judged."""
import json, re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
NOTES = {'T32': 'INVALID: dense labels are constant, see hub/audit/T32_T33.md',
         'T33': 'INVALID: dense labels are constant, see hub/audit/T32_T33.md',
         'T23': 'audit: replicated (paired seeds); sharp-break claim not supported (gradual curve at small a), see hub/audit/T23.md'}
ID = r'(?:[GTB]\d+[a-z]?(?:/T\d+[a-z]?)?(?:-R\d)?|W1-P\d)'


def evidence(fid):
    base = fid.split('/')[0].lower().replace('-', '')
    base = 'w1' if base.startswith('w1') else base
    files = list(ROOT.glob(f'contracts/{base}.py'))
    files += [p for p in ROOT.glob('results/*') if re.match(rf'{base}[_.]', p.name)]
    return sorted(str(p.relative_to(ROOT)) for p in files)


def parse(text):
    out = []
    for line in text.splitlines():
        cells = [c.strip() for c in line.split('|')]
        if re.fullmatch(ID, cells[0]) and len(cells) >= 4:
            out.append(dict(id=cells[0], question=cells[1], verdict=cells[2], detail=' | '.join(cells[3:])))
    for m in re.finditer(rf'^### ({ID}) \([\d-]+\): *(.+?)\n(.*?)(?=^#|\Z)', text, re.M | re.S):
        out.append(dict(id=m[1], question='', verdict=m[2].strip(), detail=' '.join(m[3].split())))
    for f in out:
        f.update(evidence=evidence(f['id']), status=NOTES.get(f['id'], 'unverified (AI-generated)'))
    return out


if __name__ == '__main__':
    found = parse((ROOT / 'analysis/P3_befund_graph.md').read_text(encoding='utf-8'))
    (ROOT / 'hub/findings.json').write_text(json.dumps(found, indent=1, ensure_ascii=False) + '\n', encoding='utf-8')
    print(len(found), 'findings;', sum(not f['evidence'] for f in found), 'without evidence files')
