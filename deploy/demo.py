"""Import the verified local corpus and exercise real RAG. Requires deploy/local.py running."""
import json
import argparse
import os
from pathlib import Path
import secrets
import time
import uuid
from urllib import request, error

HOME = Path(os.environ['LOCALAPPDATA']) / 'PaperReaderDev'
BASE = 'http://127.0.0.1:8080/api/v1/'
HTTP = request.build_opener(request.ProxyHandler({}))


def api(path, token=None, body=None, method=None, content_type='application/json'):
    headers = {'Content-Type': content_type}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    if body is not None and not isinstance(body, bytes):
        body = json.dumps(body).encode()
    req = request.Request(BASE + path, body, headers, method=method)
    try:
        with HTTP.open(req, timeout=180) as response:
            return response.status, json.load(response)['data']
    except error.HTTPError as failure:
        data = json.load(failure)
        raise RuntimeError(f"HTTP {failure.code}: {data.get('message')}") from None


def session():
    file = HOME / 'demo-account-v2.json'
    if file.exists():
        account = json.loads(file.read_text())
    else:
        account = dict(username='paper_demo2', password=secrets.token_urlsafe(18), displayName='论文阅读演示')
        api('auth/register', body=account)
        file.write_text(json.dumps(account), encoding='utf-8')
    return api('auth/login', body=account)[1]['token']


def upload(token, entry):
    boundary = uuid.uuid4().hex
    body = bytearray()
    for key, value in dict(title=entry['title'], authors=entry['authors'], keywords='DOI: ' + entry['doi']).items():
        body.extend(f'--{boundary}\r\nContent-Disposition: form-data; name="{key}"\r\n\r\n{value}\r\n'.encode())
    body.extend(f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{entry["filename"]}"\r\nContent-Type: application/pdf\r\n\r\n'.encode())
    body.extend((HOME / 'corpus' / entry['filename']).read_bytes())
    body.extend(f'\r\n--{boundary}--\r\n'.encode())
    return api('papers', token, bytes(body), content_type='multipart/form-data; boundary=' + boundary)[1]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check-persisted', action='store_true', help='check saved papers/history without calling the model')
    args = parser.parse_args()
    token = session()
    entries = json.loads((HOME / 'corpus/manifest.json').read_text(encoding='utf-8'))
    file = HOME / 'demo-papers-v2.json'
    papers = json.loads(file.read_text()) if file.exists() else {}
    for entry in entries:
        if entry['doi'] not in papers:
            paper = upload(token, entry)
            papers[entry['doi']] = paper['id']
            file.write_text(json.dumps(papers), encoding='utf-8')
            print('Uploaded:', entry['author'], paper['id'], flush=True)
    deadline = time.monotonic() + 1800
    pending = set(papers.values())
    retried = set()
    while pending and time.monotonic() < deadline:
        for pid in list(pending):
            status = api('papers/' + pid + '/parse-status', token)[1]
            if status['parseStatus'] == 'FAILED' or status['indexStatus'] == 'FAILED':
                if pid in retried:
                    raise RuntimeError(f'Paper {pid}: {status}')
                stage = 'parse' if status['parseStatus'] == 'FAILED' else 'index'
                api('papers/' + pid + '/' + stage + '-retry', token, method='POST')
                retried.add(pid)
                print('Retry:', pid, stage, flush=True)
                continue
            if status['parseStatus'] == status['indexStatus'] == 'READY':
                pending.remove(pid)
                print('READY:', pid, status['pageCount'], 'pages', flush=True)
        if pending:
            time.sleep(2)
    if pending:
        raise TimeoutError('Indexing did not finish')
    pid = papers[entries[0]['doi']]
    conversation = api('papers/' + pid + '/conversation', token, method='POST')[1]['id']
    path = 'conversations/' + conversation + '/messages'
    if args.check_persisted:
        assert api(path, token)[1]['total'] >= 8
        assert conversation in [c['id'] for c in api('conversations', token)[1]['items']]
        print('PASS persisted READY papers, conversation catalog and messages after restart')
        return
    evidence = []
    for mode, question in [('ASK', '作者提出的轮虫培养系统如何兼顾动物饲料生产和环境治理？'),
                           ('ASK', '这种方案的种苗培育与生物量扩增分别如何组织？'), ('OVERVIEW', None),
                           ('ASK', '论文有没有报告用这个方案治疗人类糖尿病的随机对照临床试验结果？')]:
        body = dict(clientRequestId='demo-v3-' + str(len(evidence)), mode=mode)
        if question:
            body['question'] = question
        start = time.monotonic()
        status, result = api(path, token, body)
        assert status in (200, 201)
        repeated_status, repeated = api(path, token, body)
        assert repeated_status == 200 and result == repeated
        answer = result['assistantMessage']
        if mode == 'OVERVIEW' or len(evidence) < 2:
            assert answer['citations'], 'Expected verifiable citations for the supported question'
        assert all(1 <= c['pageNo'] <= 6 and c['excerpt'].strip() for c in answer['citations'])
        evidence.append(dict(mode=mode, question=question, seconds=round(time.monotonic()-start,2), result=result))
        (HOME / 'rag-smoke.json').write_text(json.dumps(evidence,ensure_ascii=False,indent=2),encoding='utf-8')
        print('PASS', mode, answer['evidenceStatus'], 'citations:', len(answer['citations']), flush=True)
    history = api(path, token)[1]
    assert history['total'] >= 8
    (HOME / 'rag-smoke.json').write_text(json.dumps(evidence,ensure_ascii=False,indent=2),encoding='utf-8')
    print('PASS real RAG, conversation history and idempotent replay')


if __name__ == '__main__':
    main()
