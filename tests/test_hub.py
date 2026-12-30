import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / 'hub'))
from build import parse  # noqa: E402
from search import search  # noqa: E402


def test_findings_file_is_current():
    graph = (ROOT / 'analysis/P3_befund_graph.md').read_text(encoding='utf-8')
    assert parse(graph) == json.loads((ROOT / 'hub/findings.json').read_text(encoding='utf-8'))


def test_ids_unique_and_search_finds_t23():
    data = parse((ROOT / 'analysis/P3_befund_graph.md').read_text(encoding='utf-8'))
    ids = [f['id'] for f in data]
    assert len(ids) == len(set(ids))
    assert 'T23' in [f['id'] for f in search(['kollaps', 'frischen'], data)]
