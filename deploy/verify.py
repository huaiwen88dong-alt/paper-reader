"""Local end-to-end test. Uses a disposable MySQL 8.4 instance, never an existing DB."""
import contextlib
import json
import os
from pathlib import Path
import secrets
import socket
import subprocess as sp
import tempfile
import time
from urllib import request, error
from concurrent.futures import ThreadPoolExecutor

ROOT = Path(__file__).resolve().parents[1]
BIN = Path(os.environ.get("MYSQL_BIN", r"C:\Program Files\MySQL\MySQL Server 8.4\bin"))
JAVA = str(Path(os.environ["JAVA_HOME"]) / "bin/java") if "JAVA_HOME" in os.environ else "java"
HTTP = request.build_opener(request.ProxyHandler({}))


def port():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]


def wait_for(proc, number):
    for _ in range(240):
        if proc.poll() is not None:
            raise RuntimeError(f"startup failed: {proc.args[0]}")
        try:
            with socket.create_connection(("127.0.0.1", number), timeout=1):
                return
        except OSError:
            time.sleep(.2)
    raise TimeoutError(number)


def sql(query, schema="paper_reader", expected=None):
    result = sp.run([BIN / "mysql", *client, "-BNr", "--default-character-set=utf8mb4", schema],
                    input=query.encode(), capture_output=True)
    if expected:
        assert result.returncode and f"ERROR {expected} ".encode() in result.stderr, result.stderr
    else:
        assert not result.returncode, result.stderr
    return result.stdout.decode().strip()


@contextlib.contextmanager
def services():
    db = sp.Popen([*server, "--bind-address=127.0.0.1", "--mysqlx=OFF", "--default-time-zone=+00:00",
                   f"--port={db_port}", f"--init-file={tmp / 'init.sql'}", "--console"], stdout=log, stderr=log)
    try:
        wait_for(db, db_port)
        for _ in range(50):
            if not sp.run([BIN / "mysql", *client, "-e", "SELECT 1"], capture_output=True).returncode:
                break
            time.sleep(.2)
        if not sql("SHOW DATABASES LIKE 'paper_reader'", "mysql"):
            result = sql((ROOT / "deploy/create-local.sql").read_text(encoding="utf-8-sig"), "mysql")
            # Keep the generated development credential in memory across both starts.
            credentials["password"] = result.split("\t")[2]
        base = {k: v for k, v in os.environ.items() if not k.upper().startswith(("SPRING_", "DB_", "APP_"))}
        env = dict(base, DB_USERNAME="paper_dev", DB_PASSWORD=credentials["password"], JWT_SECRET=secret,
                   SERVER_ADDRESS="127.0.0.1", SERVER_PORT=str(api_port), PAPER_STORAGE_DIR=str(tmp / "pdf"),
                   DB_URL=f"jdbc:mysql://127.0.0.1:{db_port}/paper_reader?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true")
        app = sp.Popen([JAVA, "-jar", jar], env=env, cwd=tmp, stdout=log, stderr=log)
        try:
            wait_for(app, api_port)
            assert sql("SELECT COUNT(*) FROM flyway_schema_history WHERE success=1") == "3"
            yield
        finally:
            if app.poll() is None:
                app.terminate()
            app.wait(timeout=20)
    finally:
        if db.poll() is None:
            sp.run([BIN / "mysqladmin", *client, "shutdown"], timeout=30, check=True)
        db.wait(timeout=30)


def api(path, token=None, body=None, status=200, method=None):
    headers = {}
    if token:
        headers["Authorization"] = "Bearer " + token
    if isinstance(body, bytes):
        headers["Content-Type"] = "multipart/form-data; boundary=demo"
    elif body is not None:
        headers["Content-Type"] = "application/json"
        body = json.dumps(body).encode()
    req = request.Request(f"http://127.0.0.1:{api_port}/api/v1/{path}", body, headers, method=method)
    try:
        res = HTTP.open(req, timeout=15)
    except error.HTTPError as ex:
        res = ex
    with res:
        raw = res.read()
        assert res.status in (status if isinstance(status, tuple) else (status,)), (path, res.status, raw)
        if isinstance(status, tuple):
            return res.status
        return raw if path.endswith("/file") else json.loads(raw)["data"]


def pdf():
    stream = b"BT /F1 12 Tf 40 700 Td (Local paper) Tj ET"
    objects = [b"/Type /Catalog /Pages 2 0 R", b"/Type /Pages /Kids [3 0 R] /Count 1",
               b"/Type /Page /Parent 2 0 R /MediaBox [0 0 600 800] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R",
               b"/Type /Font /Subtype /Type1 /BaseFont /Helvetica",
               b"/Length %d >>\nstream\n%s\nendstream" % (len(stream), stream)]
    data = b"%PDF-1.4\n"
    offsets = b"0000000000 65535 f \n"
    for i, obj in enumerate(objects, 1):
        offsets += b"%010d 00000 n \n" % len(data)
        data += b"%d 0 obj\n<< " % i + obj + (b" >>" if i < 5 else b"") + b"\nendobj\n"
    return data + b"xref\n0 6\n" + offsets + b"trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n%d\n%%%%EOF\n" % len(data)


def login(name):
    return api("auth/login", body={"username": name, "password": secret})["token"]


def discussion(groups, path, owner, student, outsider):
    bob = login("bob")
    api(groups[0] + "/members", owner, {"username": "bob"}, 201)
    base = groups[0] + "/" + path
    comments, feedback = base + "/comments", base + "/feedback"
    for endpoint, limit in ((comments, 2000), (feedback, 4000)):
        api(endpoint, status=401)
        api(endpoint, outsider, status=404)
        api(endpoint, outsider, {"content": "no"}, 404)
        assert api(endpoint, student) == {"items": [], "total": 0, "page": 1, "pageSize": 20}
        for query in ("?page=0", "?pageSize=101", "?pageSize=-1"):
            api(endpoint + query, student, status=400)
        for content in ("  ", "x" * (limit + 1), None):
            api(endpoint, student, {"content": content}, 400)
    api(comments, student, {"content": "bad", "parentId": "9" * 20}, 400)
    first = api(comments, student, {"content": "评" * 2000, "authorId": "999"}, 201)
    assert first["authorName"] == "alice" and first["parentId"] is None and not first["deleted"]
    assert first["groupId"] == groups[0].split("/")[1] and first["paperId"] == path.split("/")[1]
    assert all(isinstance(first[key], str) for key in ("id", "authorId", "createdAt"))
    reply = {"content": "回复📖", "parentId": first["id"]}
    api(groups[1] + "/" + path + "/comments", bob, reply, 404)
    second = api(comments, bob, reply, 201)
    assert second["parentId"] == first["id"]
    page = api(comments + "?page=2&pageSize=1", owner)
    assert page["total"] == 2 and page["items"] == [second]
    remove = "comments/" + first["id"]
    api(remove, outsider, status=404, method="DELETE")
    api(remove, bob, status=403, method="DELETE")
    assert api(remove, student, method="DELETE") is None
    api(comments, student, reply, 404)
    rows = api(comments, student)["items"]
    assert rows[0]["deleted"] and rows[0]["content"] == "" and rows[1] == second
    assert sql("SELECT COUNT(*) FROM comments WHERE deleted_at IS NOT NULL AND content=''") == "1"
    api("comments/" + second["id"], owner, method="DELETE")
    assert api(comments, bob)["items"][1]["deleted"]
    keep = api(comments, student, {"content": "keep"}, 201)
    a = api(feedback, student, {"content": "a" * 4000}, 201)
    b = api(feedback, student, {"content": "again"}, 201)
    c = api(feedback, bob, {"content": "private"}, 201)
    assert a["displayName"] == "alice" and a["userId"] == first["authorId"]
    assert api(feedback, student)["items"] == [b, a]
    assert api(feedback, bob)["items"] == [c] and api(feedback, bob)["total"] == 1
    assert api(feedback, owner)["items"] == [c, b, a]
    assert api(feedback + "?page=2&pageSize=1", student)["items"] == [a]
    assert api(groups[1] + "/" + path + "/feedback", owner)["total"] == 0
    api(base, owner, method="DELETE")
    for endpoint in (comments, feedback):
        api(endpoint, owner, status=404)
        api(endpoint, student, {"content": "no"}, 404)
    api("comments/" + keep["id"], student, status=404, method="DELETE")
    print("PASS F08 comments, replies, pagination, logical delete, feedback privacy and withdrawal")
    return keep["id"]



def exercise():
    for name in ("mentor", "alice", "bob", "outside"):
        account = dict(username=name, displayName=name, password=secret)
        api("auth/register", body=account, status=201)
    api("auth/register", body=account, status=409)
    owner, student, outsider = map(login, ("mentor", "alice", "outside"))
    upload = (b'--demo\r\nContent-Disposition: form-data; name="title"\r\n\r\nLocal paper\r\n'
              b'--demo\r\nContent-Disposition: form-data; name="file"; filename="demo.pdf"\r\n'
              b'Content-Type: application/pdf\r\n\r\n' + pdf() + b'\r\n--demo--\r\n')
    paper = api("papers", owner, upload, 201)["id"]
    path = "papers/" + paper
    api(path, outsider, status=404)
    groups = []
    for member in ("alice", "bob"):
        group = "groups/" + api("groups", owner, {"name": "lab-" + member}, 201)["id"]
        groups.append(group)
        assert api("groups", owner)["items"][0]["myRole"] == "MENTOR"
        api(group + "/members", owner, {"username": member}, 201)
        with ThreadPoolExecutor(2) as pool:
            results = pool.map(lambda _: api(group + "/papers", owner, {"paperId": paper}, (201, 409)), range(2))
            assert sorted(results) == [201, 409]
    assert api("papers", student)["total"] == 1
    assert api(groups[0] + "/papers", student)["items"][0]["paper"]["id"] == paper
    assert api(path + "/file", student) == pdf()
    api(path + "/notes", student, {"content": "私人笔记📚"}, 201)
    assert api(path + "/notes", owner)["total"] == 0
    api(path, owner, status=409, method="DELETE")
    parent = discussion(groups, path, owner, student, outsider)
    api(path, student, status=404)
    assert api(path + "/file", login("bob")) == pdf()
    free = "papers/" + api("papers", owner, upload, 201)["id"]
    api(free, owner, method="DELETE")
    api(free, owner, status=404)
    assert len(list((tmp / "pdf").rglob("*.pdf"))) == 1
    # Each dependency alone must block deletion, even a withdrawn publication.
    for reason in ("history", "note", "conversation"):
        pid = api("papers", owner, upload, 201)["id"]
        assert pid.isdecimal()
        candidate = "papers/" + pid
        if reason == "history":
            api(groups[0] + "/papers", owner, {"paperId": pid}, 201)
            api(groups[0] + "/" + candidate + "/comments", student, {"content": "no", "parentId": parent}, 404)
            api(groups[0] + "/" + candidate, owner, method="DELETE")
        elif reason == "note":
            api(candidate + "/notes", owner, {"content": "keep"}, 201)
        else:
            sql("INSERT INTO conversations(user_id,paper_id,created_at,updated_at) "
                f"SELECT owner_id,id,UTC_TIMESTAMP(),UTC_TIMESTAMP() FROM papers WHERE id={pid}")
        api(candidate, owner, status=409, method="DELETE")
        assert api(candidate + "/file", owner) == pdf()
    sql("UPDATE papers SET parse_status='FAILED',parse_error='fixture' "
        "WHERE id IN (SELECT paper_id FROM conversations)")
    print("PASS registration, upload, groups, concurrent publication, private note, withdrawal, deletion")
    return path, groups


def check_database(path):
    sql((ROOT / "deploy/fixture.sql").read_text(encoding="utf-8-sig"))
    sql("INSERT INTO group_members VALUES (-1,-1,'STUDENT',UTC_TIMESTAMP())", expected=1452)
    sql("DELETE FROM papers WHERE id IN (SELECT paper_id FROM paper_pages)", expected=1451)
    sql("INSERT INTO messages(conversation_id,role,content,client_request_id,created_at) "
        "SELECT conversation_id,role,content,client_request_id,created_at FROM messages WHERE role='USER'", expected=1062)
    sql("INSERT INTO messages(conversation_id,role,content,reply_to_message_id,created_at) "
        "SELECT conversation_id,role,content,reply_to_message_id,created_at FROM messages WHERE role='ASSISTANT'", expected=1062)
    sql("START TRANSACTION; INSERT INTO research_groups(name,created_by,created_at) "
        "SELECT 'rollback',id,UTC_TIMESTAMP() FROM users LIMIT 1; ROLLBACK;")
    assert sql("SELECT COUNT(*) FROM research_groups") == "2"
    source = sql("SELECT message_id FROM message_citations")
    note = {"content": "citation", "sourceMessageId": source}
    api(path + "/notes", login("bob"), note, 201)
    api(path + "/notes", login("mentor"), note, 400)
    print("PASS foreign keys, message uniqueness, transaction rollback, source ownership")
    backup = sp.check_output([BIN / "mysqldump", *client, "--single-transaction", "--no-tablespaces",
                              "--set-gtid-purged=OFF", "--default-character-set=utf8mb4", "paper_reader"])
    sql("CREATE DATABASE restored CHARACTER SET utf8mb4")
    sql(backup.decode(), "restored")
    tables = sql("SHOW TABLES").splitlines()
    assert len(tables) == 14
    for table in tables:
        query = f"SELECT * FROM {table} ORDER BY 1,2"
        rows = sql(query)
        assert rows and rows == sql(query, "restored"), table
    print("PASS dump and restore of all 13 business tables and Flyway history")



if __name__ == "__main__":
    if not __debug__:
        raise RuntimeError("Do not disable test assertions")
    jar, = (ROOT / "backend/target").glob("paper-reader-backend-*.jar")
    db_port, api_port = port(), port()
    while api_port == db_port:
        api_port = port()
    credentials = {}
    password, secret = secrets.token_hex(24), secrets.token_hex(24)
    with tempfile.TemporaryDirectory() as folder, open(ROOT / "backend/target/db-test.log", "wb") as log:
        tmp = Path(folder)
        server = [BIN / "mysqld", "--no-defaults", f"--datadir={tmp / 'data'}"]
        (tmp / "init.sql").write_text(f"ALTER USER 'root'@'localhost' IDENTIFIED BY '{password}';\n")
        config = tmp / "test.cnf"
        config.write_text(f"[client]\nhost=127.0.0.1\nuser=root\nport={db_port}\npassword={password}\n")
        client = [f"--defaults-file={config}", "--protocol=tcp"]
        sp.run([*server, "--initialize-insecure", "--console"], stdout=log, stderr=log, check=True)
        with services():
            path, groups = exercise()
            check_database(path)
        with services():
            assert api(path + "/file", login("mentor")) == pdf()
            assert api(path + "/notes", login("alice"))["items"][0]["content"] == "私人笔记📚"
            assert api(groups[1] + "/members", login("bob"))["total"] == 2
            assert api(groups[1] + "/" + path + "/feedback", login("bob"))["items"][0]["content"] == "Useful"
            api(groups[0] + "/papers", login("mentor"), {"paperId": path.split("/")[1]}, 201)
            restored = groups[0] + "/" + path
            assert api(restored + "/feedback", login("alice"))["total"] == 2
            assert [r["deleted"] for r in api(restored + "/comments", login("alice"))["items"]] == [True, True, False]
            print("PASS MySQL and Java restart, Flyway history, PDF, note and membership")
