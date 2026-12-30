"""Has this been tried? Usage: python hub/search.py WORD [WORD ...]"""
import json, sys
from pathlib import Path


def search(words, findings):
    scored = []
    for f in findings:
        text = ' '.join([f['id'], f['question'], f['verdict'], f['detail']]).lower()
        hits = sum(w.lower() in text for w in words)
        if hits:
            scored.append((hits, f))
    return [f for _, f in sorted(scored, key=lambda x: -x[0])]


if __name__ == '__main__':
    data = json.loads(Path(__file__).with_name('findings.json').read_text(encoding='utf-8'))
    res = search(sys.argv[1:], data)
    for f in res[:10]:
        print(f"{f['id']}: {f['verdict']}\n  {f['question'] or f['detail'][:200]}\n  status: {f['status']}\n  files: {', '.join(f['evidence'][:3]) or '-'}")
    if not res:
        print('no match (this does not mean it was never tried)')
