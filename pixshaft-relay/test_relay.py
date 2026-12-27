#!/usr/bin/env python3
"""本地假上游验证 relay.py 的路由、认证替换、缓存与限流。"""
import base64
import http.client
import json
import os
import subprocess
import sys
import tempfile
import threading
import time
from concurrent.futures import ThreadPoolExecutor
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

BORROW_PORT = 18081
DATA_PORT = 18082
RELAY_PORT = 18014
REAL_BASIC = "Basic " + base64.b64encode(b"test-id:test-secret").decode()

seen = {"borrow": [], "data": [], "token": 0}
lock = threading.Lock()
last_started = threading.Event()
last_release = threading.Event()


class BorrowUpstream(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *a):
        pass

    def do_POST(self):
        length = int(self.headers.get("Content-Length") or 0)
        body = self.rfile.read(length) if length else b""
        with lock:
            seen["borrow"].append(
                {"path": self.path, "auth": self.headers.get("Authorization"), "body": body}
            )
        if self.path == "/v1/account/nana7mi" and len(seen["borrow"]) and seen.get("nana7mi_hits", 0) == 0:
            seen["nana7mi_hits"] = 1
            payload = json.dumps({"error": "rate_limited"}).encode()
            self.send_response(429)
            self.send_header("Content-Type", "application/json")
            self.send_header("Retry-After", "1")
            self.send_header("Content-Length", str(len(payload)))
            self.end_headers()
            self.wfile.write(payload)
            return
        if self.path == "/v1/account/nana7mi/quota" and seen.get("quota_hits", 0) == 0:
            seen["quota_hits"] = 1
            payload = json.dumps({"error": "rate_limited"}).encode()
            self.send_response(429)
            self.send_header("Content-Type", "application/json")
            self.send_header("Retry-After", "60")
            self.send_header("Content-Length", str(len(payload)))
            self.end_headers()
            self.wfile.write(payload)
            return
        if body == b'{"last":true}':
            last_started.set()
            last_release.wait(timeout=5)
        payload = json.dumps({"ok": "borrow", "path": self.path}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)


class DataUpstream(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *a):
        pass

    def _reply(self, status, payload, extra=None):
        data = json.dumps(payload).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        for k, v in (extra or {}).items():
            self.send_header(k, v)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_POST(self):
        length = int(self.headers.get("Content-Length") or 0)
        body = self.rfile.read(length) if length else b""
        if self.path == "/oauth/token":
            with lock:
                seen["token"] += 1
            if self.headers.get("Authorization") != REAL_BASIC:
                self._reply(401, {"error": "invalid_client"})
                return
            self._reply(200, {"access_token": "tok-1", "expires_in": 3600, "token_type": "Bearer"})
            return
        with lock:
            seen["data"].append(
                {
                    "path": self.path,
                    "auth": self.headers.get("Authorization"),
                    "ct": self.headers.get("Content-Type"),
                    "body": body,
                }
            )
        self._reply(200, {"items": [], "echo": json.loads(body or b"{}")})

    def do_GET(self):
        with lock:
            seen["data"].append({"path": self.path, "auth": self.headers.get("Authorization")})
        if self.path.startswith("/v1/rankings/bookmarks"):
            self._reply(200, {"items": [1, 2]}, {"X-Quota-Remaining": "19999"})
        elif self.path.startswith("/v1/rankings/unknown"):
            self._reply(404, {"error": "invalid_query"})
        else:
            self._reply(200, {"items": [], "path": self.path})


def start(server):
    t = threading.Thread(target=server.serve_forever, kwargs={"poll_interval": 0.1}, daemon=True)
    t.start()


def call(method, path, headers=None, body=None):
    conn = http.client.HTTPConnection("127.0.0.1", RELAY_PORT, timeout=15)
    try:
        conn.request(method, path, body=body, headers=headers or {})
        resp = conn.getresponse()
        data = resp.read()
        return resp.status, dict(resp.getheaders()), data
    finally:
        conn.close()


def main():
    borrow = ThreadingHTTPServer(("127.0.0.1", BORROW_PORT), BorrowUpstream)
    data = ThreadingHTTPServer(("127.0.0.1", DATA_PORT), DataUpstream)
    start(borrow)
    start(data)

    state = tempfile.TemporaryDirectory()
    env = dict(os.environ)
    env.update(
        {
            "PIXSHAFT_RELAY_PORT": str(RELAY_PORT),
            "PIXSHAFT_STATE_DIR": state.name,
            "PIXSHAFT_BORROW_UPSTREAM": f"http://127.0.0.1:{BORROW_PORT}",
            "PIXSHAFT_DATA_UPSTREAM": f"http://127.0.0.1:{DATA_PORT}",
            "PIXSHAFT_CLIENT_ID": "test-id",
            "PIXSHAFT_CLIENT_SECRET": "test-secret",
            "PIXSHAFT_DATA_PER_MINUTE": "10",
            "PIXSHAFT_DATA_BURST": "10",
        }
    )
    proc = subprocess.Popen(
        [sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), "relay.py")],
        env=env,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
    )
    time.sleep(0.8)
    failures = []

    def check(name, cond, detail=""):
        print(("PASS " if cond else "FAIL ") + name + (" " + detail if detail and not cond else ""))
        if not cond:
            failures.append(name)

    try:
        status, _, body = call("GET", "/healthz")
        check("healthz", status == 200 and json.loads(body)["ok"] is True)

        # 客户端 Basic（占位）被替换为服务端真实凭据
        dummy = "Basic " + base64.b64encode(b"pexiov-relay:pexiov-relay").decode()
        status, _, _ = call(
            "POST",
            "/v1/borrow/token",
            {"Authorization": dummy, "Content-Type": "application/json", "X-Borrow-Source": "pexiov"},
            b"{}",
        )
        check("borrow token status", status == 200)
        last = seen["borrow"][-1]
        check("borrow basic replaced", last["auth"] == REAL_BASIC, str(last))
        check("borrow header forwarded", last["path"] == "/v1/borrow/token")

        # Bearer 原样转发
        status, _, _ = call(
            "POST", "/v1/borrow/session", {"Authorization": "Bearer partner-abc"}, b"{}"
        )
        check("borrow bearer passthrough", status == 200 and seen["borrow"][-1]["auth"] == "Bearer partner-abc")

        # 借号 429 短重试一次（Retry-After: 1）→ 第二次成功
        before = len(seen["borrow"])
        status, _, _ = call("POST", "/v1/account/nana7mi", {"Authorization": "Bearer partner-abc"}, b"{}")
        check("borrow 429 retried once", status == 200 and len(seen["borrow"]) == before + 2,
              f"status={status} hits={len(seen['borrow']) - before}")
        # Retry-After 太长（60s）不重试，原样透传 429
        before = len(seen["borrow"])
        status, headers, _ = call("POST", "/v1/account/nana7mi/quota", {"Authorization": "Bearer partner-abc"}, b"{}")
        check("borrow 429 long wait passthrough",
              status == 429 and len(seen["borrow"]) == before + 1 and headers.get("Retry-After") == "60",
              f"status={status} hits={len(seen['borrow']) - before} ra={headers.get('Retry-After')}")

        # 数据接口：服务端换令牌
        status, headers, body = call("GET", "/v1/rankings/bookmarks?limit=2")
        check("data ranking status", status == 200 and json.loads(body)["items"] == [1, 2])
        check("data bearer", seen["data"][-1]["auth"] == "Bearer tok-1", str(seen["data"][-1]))
        check("quota header passthrough", headers.get("X-Quota-Remaining") == "19999", str(headers))
        before = len(seen["data"])
        status, headers, _ = call("GET", "/v1/rankings/bookmarks?limit=2")
        check("data cache hit", status == 200 and headers.get("X-Relay-Cache") == "hit" and len(seen["data"]) == before)

        # 白名单
        status, _, _ = call("GET", "/v1/rankings/unknown")
        check("unknown ranking 404", status == 404)
        status, _, _ = call("GET", "/oauth/token")
        check("oauth token path blocked", status == 404)
        status, _, _ = call("GET", "/v1/rankings/bookmarks/../../oauth/token")
        check("traversal blocked", status == 404)

        # topic-updates JSON 校验与转发
        status, _, _ = call("POST", "/v1/corpus/topic-updates", {"Content-Type": "application/json"}, b"{bad")
        check("invalid json 400", status == 400)
        status, _, _ = call("POST", "/v1/corpus/topic-updates", {"Content-Type": "application/json"}, b"[]")
        check("non-object json 400", status == 400)
        body = json.dumps({"tags": ["a", "b"], "limit": 5}).encode()
        status, _, _ = call("POST", "/v1/corpus/topic-updates", {"Content-Type": "application/json"}, body)
        check("topic updates forwarded", status == 200 and seen["data"][-1]["path"] == "/v1/corpus/topic-updates")

        # 过大请求体
        big = b"x" * (16 * 1024 + 10)
        status, _, _ = call("POST", "/v1/borrow/session", {"Content-Type": "application/json"}, big)
        check("oversize 413", status == 413)

        # 限流：前面已用掉若干令牌，再打到 429
        got429 = False
        retry_after = None
        for i in range(12):
            status, headers, _ = call("GET", f"/v1/search/works?q=test{i}")
            if status == 429:
                got429 = True
                retry_after = headers.get("Retry-After")
                break
        check("data rate limited 429", got429 and retry_after is not None, f"retry_after={retry_after}")

        # /stats 只给本机直连看；带 nginx 的 X-Real-IP 一律 404
        status, _, body = call("GET", "/stats")
        stats = json.loads(body) if status == 200 else {}
        check("stats local ok", status == 200 and stats.get("ok") is True and stats.get("data", 0) >= 1, str(stats)[:160])
        check("stats counts borrow", stats.get("borrow", 0) >= 1, str(stats)[:160])
        status, _, _ = call("GET", "/stats", {"X-Real-IP": "1.2.3.4"})
        check("stats via nginx blocked", status == 404)

        # 上游已接收最后一条请求但还没响应时关停，等监听循环退出后再放行。
        with ThreadPoolExecutor(1) as pool:
            last = pool.submit(call, "POST", "/v1/borrow/session", {}, b'{"last":true}')
            try:
                check("last request started", last_started.wait(timeout=3))
                proc.terminate()
                try:
                    proc.wait(timeout=0.7)
                    check("wait for active request", False)
                except subprocess.TimeoutExpired:
                    pass
            finally:
                last_release.set()
            check("finish active request", last.result(timeout=3)[0] == 200)
    finally:
        if not last_started.is_set():
            proc.terminate()
        try:
            out = proc.communicate(timeout=3)[0].decode()
        except subprocess.TimeoutExpired:
            proc.kill()
            out = proc.communicate()[0].decode()
        borrow.shutdown()
        data.shutdown()
        try:
            with open(os.path.join(state.name, "stats.json"), encoding="utf-8") as f:
                saved = json.load(f)
        except (OSError, ValueError):
            saved = {}
        state.cleanup()
        print("--- relay log sample ---")
        print("\n".join(out.splitlines()[:6]))
        print("secret in log:", "test-secret" in out or REAL_BASIC in out)
        if "test-secret" in out or REAL_BASIC in out:
            failures.append("secret leaked to log")

    check("flush stats on shutdown", bool(stats) and all(saved.get(k) == stats.get(k) for k in ("data", "cache")))
    check("flush last request", proc.returncode == 0 and saved.get("borrow") == stats.get("borrow", 0) + 1)
    print("FAILURES:", failures)
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
