"""Copy verified demo papers to a private local directory; never rename the originals."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('source', type=Path)
    args = parser.parse_args()
    root = Path(__file__).resolve().parent
    target = Path(os.environ['LOCALAPPDATA']) / 'PaperReaderDev' / 'corpus'
    target.mkdir(parents=True, exist_ok=True)
    entries = json.loads((root / 'corpus.json').read_text(encoding='utf-8'))
    for entry in entries:
        matches = list(args.source.rglob(entry['source']))
        if len(matches) != 1:
            raise ValueError(f"Expected exactly one source: {entry['source']}")
        name = re.sub(r'[<>:"/\\|?*\x00-\x1f]', ' - ', f"{entry['author']}_{entry['year']}_{entry['title']}.pdf")
        destination = target / name
        digest = hashlib.sha256(matches[0].read_bytes()).hexdigest()
        if destination.exists() and hashlib.sha256(destination.read_bytes()).hexdigest() != digest:
            raise ValueError('Existing destination has different contents')
        shutil.copy2(matches[0], destination)
        assert hashlib.sha256(destination.read_bytes()).hexdigest() == digest
        entry.update(filename=name, sha256=digest)
    (target / 'manifest.json').write_text(json.dumps(entries,ensure_ascii=False,indent=2),encoding='utf-8')
    print(f'Prepared {len(entries)} verified copies: {target}')


if __name__ == '__main__':
    main()
