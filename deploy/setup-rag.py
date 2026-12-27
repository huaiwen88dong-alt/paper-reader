"""Download pinned local E5 and Qdrant assets outside the repository (Windows x64)."""
import concurrent.futures
import os
from pathlib import Path
import urllib.request
import zipfile
import hashlib

RUNTIME = Path(os.environ['LOCALAPPDATA']) / 'PaperReaderDev' / 'rag'
REVISION = '614241f622f53c4eeff9890bdc4f31cfecc418b3'
QDRANT_VERSION = 'v1.14.1'
HASHES = {
    'model.onnx': 'ca456c06b3a9505ddfd9131408916dd79290368331e7d76bb621f1cba6bc8665',
    'tokenizer.json': '0b44a9d7b51c3c62626640cda0e2c2f70fdacdc25bbbd68038369d14ebdf4c39',
}


def download(item):
    url, name = item
    target = RUNTIME / name
    target.parent.mkdir(parents=True, exist_ok=True)
    if target.exists():
        return target
    temporary = target.with_suffix(target.suffix + '.part')
    with urllib.request.urlopen(url, timeout=120) as response, temporary.open('wb') as output:
        while block := response.read(1024 * 1024):
            output.write(block)
    temporary.replace(target)
    print('Downloaded', name, flush=True)
    return target


def main():
    assets = [
        (f'https://huggingface.co/intfloat/multilingual-e5-small/resolve/{REVISION}/onnx/model.onnx', 'model.onnx'),
        (f'https://huggingface.co/intfloat/multilingual-e5-small/resolve/{REVISION}/tokenizer.json', 'tokenizer.json'),
        (f'https://github.com/qdrant/qdrant/releases/download/{QDRANT_VERSION}/qdrant-x86_64-pc-windows-msvc.zip', f'qdrant-{QDRANT_VERSION}.zip'),
    ]
    with concurrent.futures.ThreadPoolExecutor(3) as pool:
        list(pool.map(download, assets))
    for name, expected in HASHES.items():
        with (RUNTIME / name).open('rb') as source:
            if hashlib.file_digest(source,'sha256').hexdigest() != expected:
                raise ValueError('Asset checksum mismatch: ' + name)
    target = (RUNTIME / f'qdrant-{QDRANT_VERSION}').resolve()
    with zipfile.ZipFile(RUNTIME / f'qdrant-{QDRANT_VERSION}.zip') as archive:
        for entry in archive.infolist():
            if not (target / entry.filename).resolve().is_relative_to(target):
                raise ValueError('Unsafe archive path')
        archive.extractall(target)
    print('Local RAG runtime ready:', RUNTIME)


if __name__ == '__main__':
    main()
