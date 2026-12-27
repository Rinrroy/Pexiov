#!/usr/bin/env python3
"""Pexiov → PixShaft 中转服务（VPS 内网 127.0.0.1:8014，nginx 23533 /api/pixshaft/ 反代）。

安全约束：
  * 开发者凭据只从环境变量读取（systemd EnvironmentFile，root 600），不落日志、不回传客户端；
  * 客户端发来的 Basic 认证头一律丢弃，换成服务端真实凭据；Bearer（借号令牌）原样转发；
  * 数据接口（open.pixshaft.com）令牌由服务端 client_credentials 换取并缓存，不出本进程；
  * 只放行白名单路径；请求体 / 查询串长度受限；日志不含查询串、请求头与请求体。
"""

from __future__ import annotations

import base64
import http.client
import json
import os
import re
import signal
import ssl
import sys
import threading
import time
from collections import OrderedDict
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlsplit

LISTEN_HOST = os.environ.get("PIXSHAFT_RELAY_HOST", "127.0.0.1")
LISTEN_PORT = int(os.environ.get("PIXSHAFT_RELAY_PORT", "8014"))
BORROW_BASE = os.environ.get("PIXSHAFT_BORROW_UPSTREAM", "https://pixshaft.com").rstrip("/")
DATA_BASE = os.environ.get("PIXSHAFT_DATA_UPSTREAM", "https://open.pixshaft.com").rstrip("/")
CLIENT_ID = os.environ.get("PIXSHAFT_CLIENT_ID", "").strip()
CLIENT_SECRET = os.environ.get("PIXSHAFT_CLIENT_SECRET", "").strip()

MAX_BODY = 16 * 1024
MAX_TOPIC_BODY = 8 * 1024
MAX_QUERY = 1024
MAX_RESPONSE = 4 * 1024 * 1024
UPSTREAM_TIMEOUT = 25
SHUTDOWN_TIMEOUT = 30
DATA_PER_MINUTE = int(os.environ.get("PIXSHAFT_DATA_PER_MINUTE", "10"))
DATA_BURST = int(os.environ.get("PIXSHAFT_DATA_BURST", "10"))
DATA_CONCURRENCY = 2
DATA_CACHE_TTL = 60.0
DATA_CACHE_MAX = 256
STATE_DIR = os.environ.get("PIXSHAFT_STATE_DIR") or (os.environ.get("STATE_DIRECTORY", "").split(":")[0] if os.environ.get("STATE_DIRECTORY") else "")
STATS_PATH = os.path.join(STATE_DIR, "stats.json") if STATE_DIR else ""

USER_AGENT = "PexiovRelay/1.0"
REAL_BASIC = (
    "Basic " + base64.b64encode(f"{CLIENT_ID}:{CLIENT_SECRET}".encode("utf-8")).decode("ascii")
    if CLIENT_ID and CLIENT_SECRET
    else ""
)

RANKING_NAMES = frozenset(
    {
        "bookmarks",
        "views",
        "ai",
        "wallpapers",
        "recent",
        "site",
        "prime-tags",
        "prime-works",
        "trending-works",
        "trending-artists",
        "yearly",
        "monthly",
        "by-tag",
        "tags",
        "manga-series",
        "novel-series",
        "artists",
        "consistent-artists",
        "conversion-works",
        "single-works",
        "gallery-works",
    }
)
DATA_GET = frozenset(
    {
        "/v1/rankings",
        "/v1/usage",
        "/v1/search/works",
        "/v1/search/artists",
        "/v1/corpus/works",
        "/v1/corpus/topic-authors",
    }
)
DATA_POST = frozenset({"/v1/corpus/topic-updates"})
BORROW_RE = re.compile(r"^/v1/(?:borrow|account)/[a-z0-9/_-]{1,64}$")

SSL_CONTEXT = ssl.create_default_context()


def log_line(message: str) -> None:
    print(message, flush=True)


def mask_ip(raw: str) -> str:
    if ":" in raw:
        parts = raw.split(":")
        return ":".join(parts[:-1] + ["x"]) if len(parts) > 1 else "x"
    parts = raw.split(".")
    return ".".join(parts[:-1] + ["x"]) if len(parts) == 4 else "x"


class UpstreamPool:
    """按 host 复用上游 HTTPS 连接（keep-alive），省掉每次请求的 TCP/TLS 握手。

    实测 VPS→Cloudflare(AMS) 建连约 0.5s、TLS 0.7–1.8s，复用后这部分全省。
    空闲连接被对端关掉时（RemoteDisconnected 等）换新连接重试一次。
    """

    def __init__(self, max_idle: int = 6):
        self._lock = threading.Lock()
        self._idle: dict[str, list] = {}
        self._max_idle = max_idle

    @staticmethod
    def _key(scheme: str, host: str, port: int) -> str:
        return f"{scheme}://{host}:{port}"

    def _new(self, scheme: str, host: str, port: int):
        if scheme == "https":
            return http.client.HTTPSConnection(host, port, timeout=UPSTREAM_TIMEOUT, context=SSL_CONTEXT)
        return http.client.HTTPConnection(host, port, timeout=UPSTREAM_TIMEOUT)

    def acquire(self, scheme: str, host: str, port: int, force_new: bool = False):
        key = self._key(scheme, host, port)
        if not force_new:
            with self._lock:
                bucket = self._idle.get(key)
                if bucket:
                    return bucket.pop(), key, True
        return self._new(scheme, host, port), key, False

    def release(self, key: str, conn) -> None:
        with self._lock:
            bucket = self._idle.setdefault(key, [])
            if len(bucket) < self._max_idle:
                bucket.append(conn)
                return
        conn.close()


UPSTREAM_POOL = UpstreamPool()

BORROW_RETRY_MAX = float(os.environ.get("PIXSHAFT_BORROW_RETRY_MAX", "4"))
BORROW_RETRY_DEFAULT = float(os.environ.get("PIXSHAFT_BORROW_RETRY_DEFAULT", "1.2"))


def borrow_retry_wait(resp_headers: dict) -> float | None:
    """借号 429 的短重试等待秒数；上游要求等太久（额度真用完）就不重试，直接透传。"""
    raw = ""
    for name, value in resp_headers.items():
        if name.lower() == "retry-after":
            raw = str(value).strip()
            break
    wait = BORROW_RETRY_DEFAULT
    if raw:
        try:
            wait = float(raw)
        except ValueError:
            wait = BORROW_RETRY_DEFAULT
    if wait > BORROW_RETRY_MAX:
        return None
    return max(0.6, min(wait, BORROW_RETRY_MAX))


def upstream_call(base: str, method: str, path_query: str, headers: dict, body: bytes | None):
    """向 PixShaft 上游发一次请求，返回 (status, 过滤后的响应头, body)。"""
    parsed = urlsplit(base)
    if parsed.scheme not in ("http", "https") or not parsed.hostname:
        raise ValueError("bad upstream base")
    port = parsed.port or (443 if parsed.scheme == "https" else 80)
    last_exc: Exception | None = None
    force_new = False
    for _ in range(2):
        conn, key, reused = UPSTREAM_POOL.acquire(parsed.scheme, parsed.hostname, port, force_new)
        try:
            conn.timeout = UPSTREAM_TIMEOUT
            if conn.sock is not None:
                conn.sock.settimeout(UPSTREAM_TIMEOUT)
            conn.request(method, path_query, body=body, headers=headers)
            resp = conn.getresponse()
            data = resp.read(MAX_RESPONSE + 1)
            if len(data) > MAX_RESPONSE:
                raise ValueError("upstream response too large")
            kept = {}
            for name, value in resp.getheaders():
                lower = name.lower()
                if lower in ("content-type", "retry-after", "x-request-id") or lower.startswith(
                    ("x-quota", "x-ratelimit")
                ):
                    kept[name] = value
            if resp.will_close:
                conn.close()
            else:
                UPSTREAM_POOL.release(key, conn)
            return resp.status, kept, data
        except (http.client.RemoteDisconnected, http.client.BadStatusLine, ConnectionError,
                ssl.SSLError, OSError) as exc:
            conn.close()
            last_exc = exc
            # 只有复用的空闲连接失效才值得换新连接重试；新连接失败直接抛出
            if not reused:
                raise
            force_new = True
    raise last_exc if last_exc else RuntimeError("upstream call failed")


class TokenBucket:
    """全局令牌桶：限制对数据上游的请求频率，超出时短暂排队后返回 429。"""

    def __init__(self, capacity: int, per_minute: int):
        self.capacity = float(max(1, capacity))
        self.rate = max(1, per_minute) / 60.0
        self.lock = threading.Lock()
        self.tokens = self.capacity
        self.updated = time.monotonic()

    def _refill(self) -> None:
        now = time.monotonic()
        elapsed = max(0.0, now - self.updated)
        self.tokens = min(self.capacity, self.tokens + elapsed * self.rate)
        self.updated = now

    def acquire(self, max_wait: float = 2.0) -> bool:
        deadline = time.monotonic() + max_wait
        while True:
            with self.lock:
                self._refill()
                if self.tokens >= 1.0:
                    self.tokens -= 1.0
                    return True
                wait = (1.0 - self.tokens) / self.rate
            if time.monotonic() + wait > deadline:
                return False
            time.sleep(min(wait, 0.25))

    def retry_after(self) -> int:
        with self.lock:
            self._refill()
            if self.tokens >= 1.0:
                return 0
            return max(1, int((1.0 - self.tokens) / self.rate + 0.999))


class ResponseCache:
    """短时缓存数据接口的成功 GET 响应，减少共享额度的消耗。"""

    def __init__(self, ttl: float, max_entries: int):
        self.ttl = ttl
        self.max_entries = max_entries
        self.lock = threading.Lock()
        self.items: "OrderedDict[str, tuple]" = OrderedDict()

    def get(self, key: str):
        now = time.monotonic()
        with self.lock:
            hit = self.items.get(key)
            if hit is None:
                return None
            expires, status, headers, body = hit
            if expires <= now:
                self.items.pop(key, None)
                return None
            self.items.move_to_end(key)
            return status, headers, body

    def put(self, key: str, status: int, headers: dict, body: bytes) -> None:
        with self.lock:
            self.items[key] = (time.monotonic() + self.ttl, status, headers, body)
            self.items.move_to_end(key)
            while len(self.items) > self.max_entries:
                self.items.popitem(last=False)


class TokenManager:
    """open.pixshaft.com 的 OAuth 令牌：进程内缓存，过期前刷新，并发单飞。"""

    def __init__(self, base: str):
        self.basic = REAL_BASIC
        self.base = base
        self.lock = threading.Lock()
        self.token = ""
        self.expires_at = 0.0

    def get(self, force: bool = False) -> str:
        with self.lock:
            now = time.time()
            if not force and self.token and now < self.expires_at - 60.0:
                return self.token
            status, _, body = upstream_call(
                self.base,
                "POST",
                "/oauth/token",
                {
                    "Authorization": self.basic,
                    "Content-Type": "application/x-www-form-urlencoded",
                    "Accept": "application/json",
                    "User-Agent": USER_AGENT,
                },
                b"grant_type=client_credentials",
            )
            if status != 200:
                raise RuntimeError(f"token endpoint HTTP {status}")
            payload = json.loads(body.decode("utf-8"))
            token = str(payload.get("access_token") or "")
            if not token:
                raise RuntimeError("token endpoint returned no access_token")
            ttl = int(payload.get("expires_in") or 3600)
            self.token = token
            self.expires_at = now + max(60, ttl)
            return token


class RelayStats:
    """按 UTC 日累计的请求计数，落盘到 STATE_DIR/stats.json（重启不丢），供管理后台监控用量。"""

    FIELDS = ("data", "cache", "borrow", "borrow_retry", "errors")

    def __init__(self):
        self.lock = threading.Lock()
        self.since = time.time()
        self.day = time.strftime("%Y-%m-%d", time.gmtime())
        self.counts = {k: 0 for k in self.FIELDS}
        self.revision = 0
        self.saved_revision = 0
        self._load()

    def _load(self) -> None:
        if not STATS_PATH:
            return
        try:
            with open(STATS_PATH, encoding="utf-8") as f:
                raw = json.load(f)
            if raw.get("day") == self.day:
                for k in self.FIELDS:
                    self.counts[k] = int(raw.get(k) or 0)
        except (OSError, ValueError, TypeError):
            pass

    def flush(self) -> None:
        # 仅由服务循环及其退出路径调用，磁盘 IO 不占用计数锁。
        with self.lock:
            if not STATS_PATH or self.saved_revision == self.revision:
                return
            snapshot = {"day": self.day, **self.counts}
            revision = self.revision
        try:
            os.makedirs(STATE_DIR, exist_ok=True)
            tmp = STATS_PATH + ".tmp"
            with open(tmp, "w", encoding="utf-8") as f:
                json.dump(snapshot, f)
            os.replace(tmp, STATS_PATH)
        except OSError:
            return
        with self.lock:
            self.saved_revision = revision

    def _roll(self) -> None:
        today = time.strftime("%Y-%m-%d", time.gmtime())
        if today != self.day:
            self.day = today
            self.counts = {k: 0 for k in self.FIELDS}

    def bump(self, field: str, n: int = 1) -> None:
        if field not in self.FIELDS:
            return
        with self.lock:
            self._roll()
            self.counts[field] += n
            self.revision += 1

    def snapshot(self) -> dict:
        with self.lock:
            self._roll()
            out = {"day": self.day, "since": int(self.since), **self.counts}
        return out


class RelayServer(ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = True

    def __init__(self, address, handler):
        super().__init__(address, handler)
        self.gate = TokenBucket(DATA_BURST, DATA_PER_MINUTE)
        self.semaphore = threading.BoundedSemaphore(DATA_CONCURRENCY)
        self.cache = ResponseCache(DATA_CACHE_TTL, DATA_CACHE_MAX)
        self.tokens = TokenManager(DATA_BASE)
        self.stats = RelayStats()
        self.next_flush = time.monotonic() + 1.0
        self.stopping = False
        self.active = set()
        self.drained = threading.Condition()

    def verify_request(self, request, client_address):
        # 在创建工作线程前登记，避免关停时漏掉尚未开始执行的请求。
        if self.stopping:
            return False
        with self.drained:
            self.active.add(request)
        return True

    def shutdown_request(self, request):
        try:
            super().shutdown_request(request)
        finally:
            with self.drained:
                self.active.discard(request)
                if not self.active:
                    self.drained.notify_all()

    def drain(self, timeout):
        with self.drained:
            if not self.drained.wait_for(lambda: not self.active, timeout):
                log_line(f"relay shutdown timed out: {len(self.active)} active requests")

    def service_actions(self):
        now = time.monotonic()
        if now >= self.next_flush:
            self.stats.flush()
            self.next_flush = now + 1.0


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    server_version = "PexiovRelay/1.0"
    sys_version = ""

    # 默认实现会把整条请求行（含查询串）写进日志，这里关掉，统一走 _finish 里的一行摘要。
    def log_message(self, fmt, *args):
        return

    def do_GET(self):
        self._handle("GET")

    def do_POST(self):
        self._handle("POST")

    def do_PUT(self):
        self._send_json(405, {"error": "method_not_allowed"})

    def do_DELETE(self):
        self._send_json(405, {"error": "method_not_allowed"})

    def do_PATCH(self):
        self._send_json(405, {"error": "method_not_allowed"})

    def do_HEAD(self):
        self._send_json(405, {"error": "method_not_allowed"})

    # ---- 基础收发 ----

    def _send_json(self, status: int, payload: dict, extra: dict | None = None):
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        headers = {"Content-Type": "application/json; charset=utf-8"}
        if extra:
            headers.update(extra)
        self._respond(status, headers, body)

    def _respond(self, status: int, headers: dict, body: bytes):
        self.close_connection = True
        try:
            self.send_response(status)
            for name, value in headers.items():
                if name.lower() in ("content-length", "connection", "server", "date"):
                    continue
                self.send_header(name, value)
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Connection", "close")
            self.send_header("Cache-Control", "no-store")
            self.send_header("X-Content-Type-Options", "nosniff")
            self.end_headers()
            if body and self.command != "HEAD":
                self.wfile.write(body)
        except (BrokenPipeError, ConnectionResetError):
            pass
        self._log_result(status)

    def _log_result(self, status: int) -> None:
        started = getattr(self, "_started", time.monotonic())
        path = getattr(self, "_log_path", "-")
        upstream = getattr(self, "_log_upstream", "-")
        elapsed = int((time.monotonic() - started) * 1000)
        ip = mask_ip(self.client_address[0] if self.client_address else "x")
        log_line(
            f"{time.strftime('%Y-%m-%dT%H:%M:%SZ', time.gmtime())} "
            f"{getattr(self, '_log_method', '-')} {path} {status} {elapsed}ms {upstream} ip={ip}"
        )
        stats = getattr(getattr(self, "server", None), "stats", None)
        if stats is not None:
            if upstream in ("data", "data-retry"):
                stats.bump("data")
            elif upstream == "cache":
                stats.bump("cache")
            elif upstream == "borrow-retry":
                stats.bump("borrow")
                stats.bump("borrow_retry")
            elif upstream == "borrow":
                stats.bump("borrow")
            if status >= 500:
                stats.bump("errors")

    def _read_body(self, limit: int) -> bytes:
        raw_len = self.headers.get("Content-Length")
        if raw_len is None:
            return b""
        try:
            length = int(raw_len)
        except ValueError:
            raise BadRequest("invalid_content_length")
        if length < 0:
            raise BadRequest("invalid_content_length")
        if length > limit:
            raise TooLarge()
        return self.rfile.read(length) if length else b""

    # ---- 入口 ----

    def _handle(self, method: str):
        self._started = time.monotonic()
        self._log_method = method
        self._log_path = "-"
        self._log_upstream = "-"

        try:
            split = urlsplit(self.path)
            path = split.path
            query = split.query
            self._log_path = path

            if method == "GET" and path == "/healthz":
                self._send_json(200, {"ok": True})
                return

            if method == "GET" and path == "/stats":
                # 只给同机管理后台看：直连 127.0.0.1 且不带 nginx 加的 X-Real-IP
                local = self.client_address[0] in ("127.0.0.1", "::1") and "X-Real-IP" not in self.headers
                if not local:
                    self._send_json(404, {"error": "not_found"})
                    return
                payload = self.server.stats.snapshot()
                payload["ok"] = True
                self._send_json(200, payload)
                return

            if len(path) > 200 or len(query) > MAX_QUERY:
                self._send_json(414, {"error": "uri_too_long"})
                return
            if any(ord(ch) < 0x21 or ord(ch) > 0x7E for ch in path + query):
                self._send_json(400, {"error": "invalid_characters"})
                return

            if BORROW_RE.match(path) and method in ("GET", "POST"):
                body = self._read_body(MAX_BODY)
                self._proxy_borrow(method, path, query, body)
                return

            if self._is_data_route(method, path):
                body = b""
                if method == "POST":
                    body = self._read_body(MAX_BODY)
                    self._check_topic_body(path, body)
                self._proxy_data(method, path, query, body)
                return

            self._send_json(404, {"error": "not_found"})
        except BadRequest as exc:
            self._send_json(400, {"error": str(exc)})
        except TooLarge:
            self._send_json(413, {"error": "body_too_large"})
        except Exception as exc:  # 不把堆栈或上游细节回给客户端
            log_line(f"relay error: {type(exc).__name__}: {exc}"[:200])
            self._send_json(502, {"error": "bad_gateway"})

    @staticmethod
    def _is_data_route(method: str, path: str) -> bool:
        if method == "GET" and path in DATA_GET:
            return True
        if method == "POST" and path in DATA_POST:
            return True
        if method == "GET" and path.startswith("/v1/rankings/"):
            return path[len("/v1/rankings/") :] in RANKING_NAMES
        return False

    @staticmethod
    def _check_topic_body(path: str, body: bytes) -> None:
        if len(body) > MAX_TOPIC_BODY:
            raise TooLarge()
        try:
            payload = json.loads(body.decode("utf-8"))
        except Exception:
            raise BadRequest("invalid_json")
        if not isinstance(payload, dict):
            raise BadRequest("invalid_json")
        tags = payload.get("tags")
        if not isinstance(tags, list) or not tags:
            raise BadRequest("invalid_query")
        if len(tags) > 12:
            raise BadRequest("invalid_query")

    # ---- 借号上游（pixshaft.com） ----

    def _proxy_borrow(self, method: str, path: str, query: str, body: bytes):
        headers = {
            "Accept": "application/json",
            "User-Agent": USER_AGENT,
        }
        content_type = self.headers.get("Content-Type")
        if content_type:
            headers["Content-Type"] = content_type
        for name in ("X-Borrow-Source", "X-Borrow-App", "Idempotency-Key"):
            value = self.headers.get(name)
            if value:
                headers[name] = value

        incoming_auth = self.headers.get("Authorization", "")
        if path == "/v1/borrow/token" or incoming_auth.startswith("Basic "):
            # 客户端只带占位凭据；真实凭据由服务端注入，绝不透传客户端 Basic。
            headers["Authorization"] = REAL_BASIC
        elif incoming_auth.startswith("Bearer "):
            headers["Authorization"] = incoming_auth

        self._log_upstream = "borrow"
        status, resp_headers, resp_body = upstream_call(
            BORROW_BASE, method, path + ("?" + query if query else ""), headers, body or None
        )
        # 借号池偶发 429（上游共享号池限流）：短等一次再试，仍 429 就原样透传。
        if status == 429 and method == "POST":
            wait = borrow_retry_wait(resp_headers)
            if wait is not None:
                time.sleep(wait)
                self._log_upstream = "borrow-retry"
                status, resp_headers, resp_body = upstream_call(
                    BORROW_BASE, method, path + ("?" + query if query else ""), headers, body or None
                )
        self._forward_upstream(status, resp_headers, resp_body)

    # ---- 数据上游（open.pixshaft.com） ----

    def _proxy_data(self, method: str, path: str, query: str, body: bytes):
        cache_key = path + ("?" + query if query else "")
        if method == "GET":
            cached = self.server.cache.get(cache_key)
            if cached is not None:
                status, resp_headers, resp_body = cached
                headers = dict(resp_headers)
                headers["X-Relay-Cache"] = "hit"
                self._log_upstream = "cache"
                self._respond(status, headers, resp_body)
                return

        if not self.server.gate.acquire(2.0):
            wait = self.server.gate.retry_after()
            self._send_json(429, {"error": "rate_limited"}, {"Retry-After": str(max(1, wait))})
            return

        if not self.server.semaphore.acquire(timeout=6.0):
            self._send_json(429, {"error": "busy"}, {"Retry-After": "2"})
            return
        try:
            self._log_upstream = "data"
            resp = self._call_data(method, cache_key, body)
        finally:
            self.server.semaphore.release()

        status, resp_headers, resp_body = resp
        if status == 401:
            # 令牌可能刚过期：强制刷新后再试一次
            try:
                self.server.tokens.get(force=True)
            except Exception:
                self._send_json(502, {"error": "upstream_auth_unavailable"})
                return
            self._log_upstream = "data-retry"
            status, resp_headers, resp_body = self._call_data(method, cache_key, body)

        content_type = ""
        for name, value in resp_headers.items():
            if name.lower() == "content-type":
                content_type = value.lower()
        if content_type and "json" not in content_type:
            # 上游异常页（HTML 等）不透传给客户端
            self._send_json(502, {"error": "bad_gateway"})
            return

        if method == "GET" and status == 200:
            self.server.cache.put(cache_key, status, resp_headers, resp_body)

        self._forward_upstream(status, resp_headers, resp_body)

    def _call_data(self, method: str, path_query: str, body: bytes):
        try:
            token = self.server.tokens.get()
        except Exception:
            raise
        headers = {
            "Accept": "application/json",
            "Authorization": f"Bearer {token}",
            "User-Agent": USER_AGENT,
        }
        if method == "POST":
            headers["Content-Type"] = "application/json"
        return upstream_call(DATA_BASE, method, path_query, headers, body or None)

    def _forward_upstream(self, status: int, resp_headers: dict, resp_body: bytes) -> None:
        headers = {}
        for name, value in resp_headers.items():
            lower = name.lower()
            if lower in ("content-type", "retry-after", "x-request-id") or lower.startswith(
                ("x-quota", "x-ratelimit")
            ):
                headers[name] = value
        if "Content-Type" not in headers and "content-type" not in {
            k.lower() for k in headers
        }:
            headers["Content-Type"] = "application/json; charset=utf-8"
        self._respond(status, headers, resp_body)


class BadRequest(Exception):
    pass


class TooLarge(Exception):
    pass


def main() -> int:
    if not CLIENT_ID or not CLIENT_SECRET:
        log_line("missing PIXSHAFT_CLIENT_ID / PIXSHAFT_CLIENT_SECRET in environment")
        return 1
    server = RelayServer((LISTEN_HOST, LISTEN_PORT), Handler)
    log_line(f"pexiov-pixshaft relay listening on {LISTEN_HOST}:{LISTEN_PORT}")

    def stop(signum, frame):
        server.stopping = True

    signal.signal(signal.SIGTERM, stop)
    signal.signal(signal.SIGINT, stop)
    server.timeout = 0.5
    try:
        while not server.stopping:
            server.handle_request()
            server.service_actions()
    finally:
        server.server_close()
        server.drain(SHUTDOWN_TIMEOUT)
        server.stats.flush()
    return 0


if __name__ == "__main__":
    sys.exit(main())
