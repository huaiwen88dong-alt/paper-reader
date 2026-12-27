"""Real RAG privacy, withdrawal and vector recovery tests against the local dev environment.
Creates its own users and papers; never resets existing records. Run after demo.py.
"""
import json
import secrets
import time
import uuid
from urllib import request
from demo import api, session, upload, HOME, HTTP


def denied(status, path, token, body=None, method=None):
    try:
        api(path, token, body, method)
    except RuntimeError as failure:
        assert str(failure).startswith(f'HTTP {status}:'), str(failure)
    else:
        raise AssertionError('Expected rejection: ' + path)


def ready(token, paper):
    deadline = time.monotonic() + 600
    while time.monotonic() < deadline:
        value = api('papers/' + paper + '/parse-status', token)[1]
        if value['indexStatus'] == value['parseStatus'] == 'READY':
            return
        if value['indexStatus'] == 'FAILED' or value['parseStatus'] == 'FAILED':
            raise AssertionError(value)
        time.sleep(1)
    raise TimeoutError('Indexing')


def main():
    owner = session()
    papers = json.loads((HOME / 'demo-papers-v2.json').read_text(encoding='utf-8'))
    paper = next(iter(papers.values()))
    conversation = api('papers/' + paper + '/conversation', owner, method='POST')[1]['id']
    history = 'conversations/' + conversation + '/messages'
    catalog = api('conversations', owner)[1]
    assert conversation in [c['id'] for c in catalog['items']]
    denied(400, 'conversations?page=0', owner)
    account = dict(username='rag_' + uuid.uuid4().hex[:12], password=secrets.token_urlsafe(18), displayName='集成验收')
    api('auth/register', body=account)
    student = api('auth/login', body=account)[1]['token']
    assert api('conversations', student)[1]['total'] == 0
    denied(404, history, student)
    denied(404, history, student, dict(mode='ASK', question='test', clientRequestId=uuid.uuid4().hex))
    group = api('groups', owner, dict(name='RAG权限验收'))[1]['id']
    base = 'groups/' + group
    api(base + '/members', owner, dict(username=account['username']))
    api(base + '/papers', owner, dict(paperId=paper))
    student_conversation = api('papers/' + paper + '/conversation', student, method='POST')[1]['id']
    path = 'conversations/' + student_conversation + '/messages'
    body = dict(mode='ASK', question='轮虫生物量扩增使用什么天然饵料？', clientRequestId=uuid.uuid4().hex)
    code, result = api(path, student, body)
    assert code == 201 and result['assistantMessage']['citations']
    assert api(path, student, body) == (200, result)
    denied(409, path, student, {**body, 'question': '不同的问题'})
    denied(400, path, student, {**body, 'clientRequestId':uuid.uuid4().hex, 'pageNo':999})
    api(base + '/papers/' + paper, owner, method='DELETE')
    assert api('conversations', student)[1]['items'][0]['id'] == student_conversation
    assert api(path, student)[1]['total'] == 2
    denied(404, path, student, {**body, 'clientRequestId':uuid.uuid4().hex})
    denied(404, path, owner)
    print('PASS private catalog, cross-user isolation, replay, changed-body conflict, withdrawal history', flush=True)

    # Only newly uploaded test copies are changed below.
    entry = json.loads((HOME / 'corpus/manifest.json').read_text(encoding='utf-8'))[0]
    repair = upload(student, entry)['id']
    ready(student, repair)
    req = request.Request('http://127.0.0.1:6333/collections/paper_chunks_v1/points/delete?wait=true',
                          json.dumps({'filter':{'must':[{'key':'paperId','match':{'value':repair}}]}}).encode(),
                          {'Content-Type':'application/json'}, method='POST')
    HTTP.open(req).close()
    cid = api('papers/' + repair + '/conversation', student, method='POST')[1]['id']
    message_path = 'conversations/' + cid + '/messages'
    query = dict(mode='ASK',question='轮虫生物量扩增使用什么天然饵料？',clientRequestId=uuid.uuid4().hex)
    denied(502, message_path, student, query)
    failed_history = api(message_path,student)[1]
    assert failed_history['total']==1 and failed_history['items'][0]['role']=='USER'
    assert api('papers/' + repair + '/parse-status',student)[1]['indexStatus']=='FAILED'
    api('papers/' + repair + '/index-retry',student,method='POST')
    ready(student,repair)
    assert api(message_path,student,query)[0]==201
    assert api(message_path,student)[1]['total']==2
    disposable = upload(student,entry)['id']
    ready(student,disposable)
    api('papers/'+disposable,student,method='DELETE')
    denied(404,'papers/'+disposable,student)
    req = request.Request('http://127.0.0.1:6333/collections/paper_chunks_v1/points/count',
                          json.dumps({'exact':True,'filter':{'must':[{'key':'paperId','match':{'value':disposable}}]}}).encode(),
                          {'Content-Type':'application/json'}, method='POST')
    with HTTP.open(req) as response:
        assert json.load(response)['result']['count']==0
    (HOME/'rag-verification.json').write_text(json.dumps({'paperId':paper,'conversationId':conversation,'passed':True}),encoding='utf-8')
    print('PASS missing vectors close READY, same-request recovery, original text retained, deletion cleans vectors')


if __name__ == '__main__':
    main()
