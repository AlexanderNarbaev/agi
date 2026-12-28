#!/usr/bin/env python3
"""Exercise a packaged JVM or a Quarkus native runner against fresh, loopback-only PostgreSQL and Redis.

Uses cached Docker images only. No mounts from the host. Run from a checkout
with matrix-core/build/quarkus-app available or pass --native-runner PATH. Never point this at a live DB.
"""
import argparse
import contextlib
import json
import os
from pathlib import Path
import secrets
import socket
import subprocess
import tempfile
import time
from urllib import request, error

ROOT = Path(__file__).resolve().parents[1]
HOST = "127.0.0.1"
JAR = ROOT / "matrix-core/build/quarkus-app/quarkus-run.jar"


def docker(*args, env=None):
    return subprocess.check_output(["docker", *args], env=env, text=True, timeout=40).strip()


@contextlib.contextmanager
def services():
    password = secrets.token_urlsafe(30)
    with contextlib.ExitStack() as stack:
        subnet = os.environ.get("MATRIX_TEST_SUBNET")
        opts = ["--subnet", subnet] if subnet else []
        network = docker("network", "create", *opts, "matrix-check-" + secrets.token_hex(8))
        stack.callback(docker, "network", "rm", network)

        def start(image, port, data, *opts):
            cid = docker("run", "--pull=never", "-d", "--network", network,
                         "--memory=512m", "--cpus=1", "--tmpfs", data,
                         "-p", f"{HOST}::{port}", *opts, image,
                         env=dict(os.environ, POSTGRES_PASSWORD=password))
            stack.callback(docker, "rm", "-fv", cid)
            binding = docker("port", cid, str(port))
            host, bound = binding.rsplit(":", 1)
            if host != HOST:
                raise RuntimeError("Unexpected service exposure")
            return cid, int(bound)

        pg, pgport = start("postgres:17-alpine", 5432, "/var/lib/postgresql/data",
                           "-e", "POSTGRES_DB=matrix", "-e", "POSTGRES_USER=matrix",
                           "-e", "POSTGRES_PASSWORD")
        cache, rport = start("redis:7-alpine", 6379, "/data")
        for _ in range(60):
            try:
                with socket.create_connection((HOST, pgport), timeout=1):
                    if docker("exec", pg, "pg_isready", "-h", HOST, "-U", "matrix",
                              "-d", "matrix").endswith("accepting connections"):
                        break
            except (OSError, subprocess.CalledProcessError):
                pass
            time.sleep(0.5)
        else:
            raise RuntimeError("Disposable PostgreSQL did not start")
        if docker("exec", cache, "redis-cli", "ping") != "PONG":
            raise RuntimeError("Disposable Redis did not start")
        yield pg, pgport, rport, password


def check(output, native_runner=None):
    if native_runner is not None:
        if not native_runner.is_file() or not os.access(native_runner, os.X_OK):
            raise SystemExit("Missing executable Quarkus native runner")
    elif not JAR.is_file():
        raise SystemExit("Build :matrix-core:quarkusBuild first")
    output.mkdir(parents=True, exist_ok=False)
    rows = []
    with services() as (pg, pgport, rport, password), tempfile.TemporaryDirectory() as work:
        with socket.socket() as s:
            s.bind((HOST, 0))
            http = s.getsockname()[1]
        env = {k: os.environ[k] for k in ("PATH", "JAVA_HOME", "LANG") if k in os.environ}
        env.update(HOME=work, MATRIX_SECURITY_MODE="LOCAL_ONLY", QUARKUS_HTTP_HOST=HOST,
                   QUARKUS_HTTP_PORT=str(http), DB_HOST=HOST, DB_PORT=str(pgport),
                   DB_USER="matrix", DB_PASS=password, REDIS_URI=f"redis://{HOST}:{rport}",
                   MATRIX_KNOWLEDGE_PATH=str(Path(work) / "knowledge.sqlite"),
                   MATRIX_AUTO_TRAIN_ENABLED="false")
        client = request.build_opener(request.ProxyHandler({}))

        def get(path):
            try:
                reply = client.open(f"http://{HOST}:{http}{path}", timeout=6)
            except error.HTTPError as exc:
                reply = exc
            with reply:
                body = reply.read()
                try:
                    return reply.status, json.loads(body)
                except ValueError:
                    return reply.status, None

        def record(path, code, predicate=lambda body: True):
            status, body = get(path)
            ok = status == code and predicate(body)
            row = dict(path=path, expected=code, status=status, passed=ok)
            if path.startswith("/q/health"):
                row["checks"] = {v["name"]: v["status"] for v in (body or {}).get("checks", [])}
            rows.append(row)
            print(json.dumps(row, sort_keys=True), flush=True)

        with (output / "app.log").open("w") as log:
            if native_runner:
                command = [str(native_runner.resolve()), f"-Duser.home={work}"]
            else:
                command = ["java", "-XX:ActiveProcessorCount=2", "-Xmx1g",
                           f"-Duser.home={work}", "-jar", str(JAR)]
            proc = subprocess.Popen(command, env=env, cwd=work, stdout=log,
                                    stderr=subprocess.STDOUT)
            try:
                for _ in range(90):
                    if proc.poll() is not None:
                        raise RuntimeError("Application exited before liveness")
                    try:
                        if get("/q/health/live")[0] == 200:
                            break
                    except OSError:
                        pass
                    time.sleep(0.5)
                else:
                    raise RuntimeError("Liveness unavailable")
                def postgres(body, status):
                    return any("PostgreSQL" in c["name"] and c["status"] == status
                               for c in body["checks"])
                record("/q/health/live", 200)
                record("/q/health/ready", 200, lambda b: postgres(b, "UP"))
                record("/q/health", 200, lambda b: postgres(b, "UP"))
                record("/api/v1/explain/audit", 200, lambda b: b == [])
                record("/api/v1/explain/audit?neuronId=missing", 200, lambda b: b == [])
                record("/api/v1/explain/missing", 404)
                if native_runner:
                    # Disrupt only this fixture. The control connection stays on
                    # postgres so it can reopen matrix without restarting the app.
                    def execute(sql):
                        docker("exec", pg, "psql", "-U", "matrix", "-d", "postgres",
                               "-v", "ON_ERROR_STOP=1", "-c", sql)
                    execute("ALTER DATABASE matrix ALLOW_CONNECTIONS false")
                    try:
                        execute("SELECT pg_terminate_backend(pid) FROM pg_stat_activity "
                                "WHERE datname='matrix'")
                        record("/q/health/ready", 503, lambda b: postgres(b, "DOWN"))
                        record("/q/health/live", 200)
                    finally:
                        execute("ALTER DATABASE matrix ALLOW_CONNECTIONS true")
                    record("/q/health/ready", 200, lambda b: postgres(b, "UP"))
                    record("/api/v1/explain/audit", 200, lambda b: b == [])
                docker("stop", "-t", "4", pg)
                record("/q/health/ready", 503, lambda b: postgres(b, "DOWN"))
                record("/q/health/live", 200)
            finally:
                proc.terminate()
                try:
                    proc.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    proc.kill()
                    proc.wait()
                (output / "results.json").write_text(json.dumps(rows, indent=2, sort_keys=True) + "\n")
    if not all(r["passed"] for r in rows):
        raise SystemExit("PostgreSQL journey failed")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="New directory for the log and results")
    parser.add_argument("--native-runner", type=Path, help="Executable Quarkus image")
    args = parser.parse_args()
    check(args.output.resolve(), args.native_runner)
