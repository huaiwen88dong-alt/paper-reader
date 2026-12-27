"""Run the Java E0/E1 experiment against an isolated disposable MySQL schema.
Requires local.py, prepared corpus and ai.json. Calls the configured chat provider 50 times.
"""
import configparser
import os
from pathlib import Path
import shutil
import subprocess as sp
import uuid

ROOT = Path(__file__).resolve().parents[1]
HOME = Path(os.environ['LOCALAPPDATA']) / 'PaperReaderDev'
BIN = Path(os.environ.get('MYSQL_BIN', r'C:\Program Files\MySQL\MySQL Server 8.4\bin'))


def main():
    name = 'paper_eval_' + uuid.uuid4().hex
    client = [BIN / 'mysql', f'--defaults-file={HOME / "admin.cnf"}', '--protocol=tcp']
    sp.run([*client, '-e', f'CREATE DATABASE {name} CHARACTER SET utf8mb4'], check=True)
    credentials = configparser.ConfigParser()
    credentials.read(HOME / 'admin.cnf')
    env = dict(os.environ, RAG_EVALUATION='true', EVAL_DB_PASSWORD=credentials['client']['password'],
               EVAL_DB_URL=f'jdbc:mysql://127.0.0.1:13306/{name}?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true')
    candidates = sorted(Path('C:/Program Files/JetBrains').glob('IntelliJ IDEA */plugins/maven-plugin/lib/maven3/bin/mvn.cmd'))
    mvn = shutil.which('mvn.cmd') or (candidates[-1] if candidates else 'mvn')
    try:
        sp.run([mvn, '-B', '-ntp', '-f', 'backend/pom.xml', '-Dtest=RagEvaluationTest', 'test'], cwd=ROOT, env=env, check=True)
    finally:
        # This name was generated above; no existing application schema is ever selected.
        sp.run([*client, '-e', f'DROP DATABASE {name}'], check=True)


if __name__ == '__main__':
    main()
