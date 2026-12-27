"""Start the persistent Windows development environment. Ctrl+C stops both services."""
import argparse
import json
import os
from pathlib import Path
import secrets
import shutil
import socket
import subprocess as sp
import time
from urllib import request, error

ROOT = Path(__file__).resolve().parents[1]
HOME = Path(os.environ["LOCALAPPDATA"]) / "PaperReaderDev"
BIN = Path(os.environ.get("MYSQL_BIN", r"C:\Program Files\MySQL\MySQL Server 8.4\bin"))
DB_PORT = 13306
API_PORT = 8080
IDE = sorted(Path("C:/Program Files/JetBrains").glob("IntelliJ IDEA */plugins/maven-plugin/lib/maven3/bin/mvn.cmd"))
SERVER = [BIN / "mysqld", "--no-defaults", f"--datadir={HOME / 'data'}"]
CLIENT = [f"--defaults-file={HOME / 'admin.cnf'}", "--protocol=tcp"]


def build():
    mvn = shutil.which("mvn.cmd") or (IDE[-1] if IDE else None)
    if not mvn:
        raise RuntimeError("Install Maven or use IDEA Maven")
    sp.run([mvn, "-B", "-ntp",
            "-f", "backend/pom.xml", "clean", "package"], cwd=ROOT, check=True)


def initialize(log):
    config = HOME / "admin.cnf"
    if (HOME / "data").exists():
        if not config.is_file():
            raise RuntimeError("Missing local credentials. Restore admin.cnf from your private backup.")
        return
    password = secrets.token_hex(32)
    config.write_text(f"[client]\nuser=root\nhost=127.0.0.1\nport={DB_PORT}\npassword={password}\n")
    (HOME / "init.sql").write_text(f"ALTER USER 'root'@'localhost' IDENTIFIED BY '{password}';\n")
    sp.run([*SERVER, "--initialize-insecure", "--console"], check=True, stdout=log, stderr=log)


def connect(db):
    for _ in range(120):
        if db.poll() is not None:
            raise RuntimeError("MySQL stopped. See PaperReaderDev/mysql.log")
        result = sp.run([BIN / "mysql", *CLIENT, "-BNr", "-e", "SELECT @@datadir"], capture_output=True)
        if not result.returncode:
            return
        time.sleep(.25)
    raise TimeoutError("MySQL startup")


def start_app(java, jar, log):
    config = HOME / "app.json"
    if not config.exists():
        output = sp.check_output([BIN / "mysql", *CLIENT, "-BNr"],
                                 input=(ROOT / "deploy/create-local.sql").read_bytes())
        config.write_text(json.dumps({"DB_PASSWORD": output.decode().split("\t")[2],
                                      "JWT_SECRET": secrets.token_hex(32)}))
    env = {k: v for k, v in os.environ.items() if not k.upper().startswith(("SPRING_", "DB_", "APP_"))}
    env.update(json.loads(config.read_text()), DB_USERNAME="paper_dev", SERVER_ADDRESS="127.0.0.1",
               SERVER_PORT=str(API_PORT), PAPER_STORAGE_DIR=str(HOME / "pdf"),
               DB_URL=f"jdbc:mysql://127.0.0.1:{DB_PORT}/paper_reader?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true")
    ai = HOME / "ai.json"
    if ai.exists():
        env.update(json.loads(ai.read_text(encoding="utf-8")))
        env.update(AI_ENABLED="true", AI_EMBEDDING_MODEL_PATH=(HOME / "rag/model.onnx").as_uri(),
                   AI_TOKENIZER_PATH=(HOME / "rag/tokenizer.json").as_uri())
    shutil.copyfile(jar, HOME / "backend.jar")
    return sp.Popen([java, "-jar", "backend.jar"], env=env, cwd=HOME, stdout=log, stderr=log,
                    creationflags=sp.CREATE_NEW_PROCESS_GROUP)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="stop after startup verification")
    parser.add_argument("--build", action="store_true", help="clean, test and repackage before startup")
    args = parser.parse_args()
    if "JAVA_HOME" not in os.environ and IDE:
        os.environ["JAVA_HOME"] = str(IDE[-1].parents[5] / "jbr")
    java = str(Path(os.environ["JAVA_HOME"]) / "bin/java") if "JAVA_HOME" in os.environ else "java"
    if args.build or not list((ROOT / "backend/target").glob("paper-reader-backend-*.jar")):
        build()
    jar, = (ROOT / "backend/target").glob("paper-reader-backend-*.jar")
    rag_enabled = (HOME / "ai.json").exists()
    for number in ((DB_PORT, API_PORT, 6333, 6334) if rag_enabled else (DB_PORT, API_PORT)):
        with socket.socket() as s:
            s.bind(("127.0.0.1", number))
    HOME.mkdir(exist_ok=True)
    with (HOME / "mysql.log").open("ab") as log, (HOME / "backend.log").open("ab") as app_log, (HOME / "qdrant.log").open("ab") as vector_log:
        initialize(log)
        vector = None
        if rag_enabled:
            runtime = HOME / "rag"
            binary = next((runtime / "qdrant-v1.14.1").rglob("qdrant.exe"), None)
            if binary is None or not (runtime / "model.onnx").exists():
                raise RuntimeError("Run python deploy/setup-rag.py before enabling AI")
            vector_env = dict(os.environ, QDRANT__SERVICE__HOST="127.0.0.1", QDRANT__TELEMETRY_DISABLED="true",
                              QDRANT__STORAGE__STORAGE_PATH=str(runtime / "storage-v1.14.1"))
            vector = sp.Popen([binary], cwd=runtime, env=vector_env, stdout=vector_log, stderr=vector_log,
                              creationflags=sp.CREATE_NO_WINDOW)
        init = HOME / "init.sql"
        db = sp.Popen([*SERVER, "--bind-address=127.0.0.1", "--mysqlx=OFF", "--default-time-zone=+00:00",
                       f"--port={DB_PORT}", "--console", *([f"--init-file={init}"] if init.exists() else [])],
                      stdout=log, stderr=log, creationflags=sp.CREATE_NEW_PROCESS_GROUP)
        app = None
        try:
            connect(db)
            init.unlink(missing_ok=True)
            app = start_app(java, jar, app_log)
            http = request.build_opener(request.ProxyHandler({}))
            for _ in range(600):
                if app.poll() is not None:
                    raise RuntimeError("Java stopped. See PaperReaderDev/backend.log")
                try:
                    http.open(f"http://127.0.0.1:{API_PORT}/api/v1/users/me", timeout=2).close()
                except error.HTTPError as ex:
                    if ex.code == 401:
                        break
                    raise
                except error.URLError:
                    time.sleep(.25)
            else:
                raise TimeoutError("Java startup")
            sp.run([BIN / "mysql", *CLIENT, "paper_reader", "-e",
                    "SELECT version, success FROM flyway_schema_history ORDER BY installed_rank"], check=True)
            print(f"Ready: http://127.0.0.1:{API_PORT}/api/v1  MySQL: {DB_PORT}  Ctrl+C to stop", flush=True)
            if not args.check:
                while app.poll() is None and db.poll() is None:
                    time.sleep(1)
                raise RuntimeError("Service stopped unexpectedly. Check PaperReaderDev logs.")
        except KeyboardInterrupt:
            print("Stopping local services")
        finally:
            if app and app.poll() is None:
                app.terminate()
                app.wait(timeout=20)
            if db.poll() is None:
                sp.run([BIN / "mysqladmin", *CLIENT, "shutdown"], check=True, timeout=40)
                db.wait(timeout=30)
            if vector and vector.poll() is None:
                vector.terminate()
                vector.wait(timeout=20)


if __name__ == "__main__":
    main()
