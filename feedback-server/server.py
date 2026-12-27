#!/usr/bin/env python3
"""Pexiov 应用内反馈 + 开发进度 + 匿名使用统计后端（只用标准库）。

接口与 app 端 `FeedbackClient` / `Analytics` 一一对应：
  POST /api/feedback             提交一条反馈 → {"id": "PX-XXXXXXXX"}
  GET  /api/feedback/mine        我这台设备提交过的反馈
  POST /api/feedback/delete      删除自己还没被处理的反馈（只认 device_id）
  GET  /api/feedback/roadmap     公开的开发进度（分页，可按 type 过滤）
  GET  /api/feedback/ping        健康检查
  POST /api/analytics/events     匿名使用统计批量上报（去重、限流、自动清理）
  GET  /api/analytics/ping       统计接口健康检查
  GET  /api/announcements        已启用的公告（应用启动时拉取，按更新时间倒序）

只监听 127.0.0.1，由 nginx 把 https://pexiov.cc.cd/api/feedback 反代到这里。
管理用同目录的 admin.py（走 SSH，不暴露到公网）。
"""

from __future__ import annotations

import base64
import ipaddress
import json
import os
import re
import shutil
import sqlite3
import tempfile
import threading
import time
import uuid
from contextlib import contextmanager
from datetime import datetime, timedelta, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

DB_PATH = os.environ.get("PEXIOV_FEEDBACK_DB", "/opt/pexiov-feedback/feedback.db")
HOST = os.environ.get("PEXIOV_FEEDBACK_HOST", "127.0.0.1")
PORT = int(os.environ.get("PEXIOV_FEEDBACK_PORT", "8011"))

MAX_TITLE = 80
MAX_CONTENT = 2000
MAX_EMAIL = 120
MAX_BODY = 16 * 1024
# 反馈可带最多 5 个附件（JSON base64），上限 20MB 原始字节 ≈ 27MB base64
MAX_SUBMIT_BODY = 32 * 1024 * 1024
MIN_CONTENT = 5
ATTACH_DIR = os.environ.get(
    "PEXIOV_FEEDBACK_ATTACH_DIR",
    os.path.join(os.path.dirname(DB_PATH), "attachments"),
)
MAX_ATTACHMENTS = 5
MAX_IMAGE_BYTES = 6 * 1024 * 1024
MAX_FILE_BYTES = 15 * 1024 * 1024
MAX_TOTAL_ATTACHMENT_BYTES = 20 * 1024 * 1024
MAX_DAILY_ATTACHMENT_BYTES = 1024 * 1024 * 1024  # 全站 UTC 自然日，删除反馈不退回
MIN_FREE_BYTES = 1024 * 1024 * 1024
MIME_RE = re.compile(r"[a-zA-Z0-9][a-zA-Z0-9!#$&^_.+-]*/[a-zA-Z0-9][a-zA-Z0-9!#$&^_.+-]*")
IMAGE_EXTS = {"jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif"}
ARCHIVE_EXTS = {"zip", "7z", "rar", "tar", "gz", "tgz", "bz2", "xz"}
ARCHIVE_MIMES = {
    "application/zip",
    "application/x-zip-compressed",
    "application/x-7z-compressed",
    "application/x-rar-compressed",
    "application/vnd.rar",
    "application/gzip",
    "application/x-gzip",
    "application/x-tar",
    "application/x-bzip2",
    "application/x-xz",
}

# 与 app 端 FeedbackStage 的压缩关系保持一致
STATUS_LABELS = {
    "pending": "待处理",
    "received": "已收到",
    "reviewing": "评估中",
    "planned": "已排期",
    "in_progress": "开发中",
    "done": "开发完成",
    "pending_release": "开发完成待发版",
    "released": "已发版",
    "rejected": "暂不采纳",
    "duplicate": "重复提交",
}
FEEDBACK_TYPES = ("bug", "feature")
EMAIL_RE = re.compile(r"^[^\s@]+@[^\s@]+\.[^\s@]+$")

# 每台设备的提交节奏：10 分钟内最多 6 条，一天最多 40 条
RATE_SHORT_WINDOW = 600
RATE_SHORT_LIMIT = 6
RATE_DAY_WINDOW = 86400
RATE_DAY_LIMIT = 40
IP_RATE_SHORT_LIMIT = 20
IP_RATE_DAY_LIMIT = 120

_lock = threading.Lock()
_rate: dict[str, list[float]] = {}
_last_rate_prune = 0.0

# ── 匿名使用统计 ──────────────────────────────────────────────
# 单批最多 50 条事件、单条事件最多 8 个属性；每台设备每天最多记 4000 条。
# 事件名 / 属性键只收小写字母、数字、下划线，属性值只收短字符串、整数、布尔。
MAX_ANALYTICS_EVENTS = 50
MAX_ANALYTICS_PROPS = 8
MAX_ANALYTICS_DAY_EVENTS = 4000
ANALYTICS_PAST_WINDOW = 30 * 86400  # 事件时间最多回看 30 天
ANALYTICS_FUTURE_WINDOW = 86400  # 时钟偏差最多容忍 1 天
ANALYTICS_RETENTION_DAYS = 90  # 原始事件保留天数，过期自动清理
ANALYTICS_RATE_SHORT_WINDOW = 600
ANALYTICS_RATE_SHORT_LIMIT = 30  # 10 分钟内最多 30 批
ANALYTICS_RATE_DAY_LIMIT = 300  # 一天最多 300 批
ANALYTICS_IP_RATE_SHORT_LIMIT = 60  # 同一 IP 10 分钟最多 60 批（正常家庭/校园网多设备上限）
ANALYTICS_IP_RATE_DAY_LIMIT = 1500  # 同一 IP 一天最多 1500 批
DEVICE_ID_RE = re.compile(r"^[A-Za-z0-9_-]{8,64}$")
EVENT_ID_RE = re.compile(r"^[A-Za-z0-9_-]{8,40}$")
EVENT_NAME_RE = re.compile(r"^[a-z][a-z0-9_]{0,31}$")
PROP_KEY_RE = re.compile(r"^[a-z][a-z0-9_]{0,19}$")

_arate: dict[str, list[float]] = {}
_last_prune = 0.0


def now_iso() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


class ClosingConnection(sqlite3.Connection):
    """`with connect() as conn:` 结束时不仅提交/回滚，还把连接关掉。

    sqlite3 自带的连接上下文管理器只提交不关闭；以前每次请求都漏一个连接，
    被频繁调用（比如统计上报刷量）时会把进程的文件描述符（默认上限 1024）耗光，
    之后所有请求报 unable to open database file → 502。
    """

    def __exit__(self, exc_type, exc, tb):
        try:
            return super().__exit__(exc_type, exc, tb)
        finally:
            self.close()


def connect() -> sqlite3.Connection:
    conn = sqlite3.connect(DB_PATH, timeout=8, factory=ClosingConnection)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA journal_mode=WAL")
    conn.execute("PRAGMA busy_timeout=5000")
    return conn


def safe_attach_name(raw: str) -> str:
    cleaned = "".join(ch if (ch.isalnum() or ch in "._-") else "_" for ch in str(raw or ""))
    cleaned = cleaned.strip("._-")
    return (cleaned or "attachment")[:80]


def attachment_kind(mime: str, name: str) -> str:
    m = (mime or "").lower().split(";")[0].strip()
    ext = name.rsplit(".", 1)[-1].lower() if "." in name else ""
    if m.startswith("image/") or ext in IMAGE_EXTS:
        return "image"
    if m in ARCHIVE_MIMES or ext in ARCHIVE_EXTS:
        return "archive"
    return "file"


def parse_attachments(raw: object) -> tuple[list[dict], str | None]:
    """校验并解码 attachments：返回 (附件列表, 错误文案)。列表项含 name/mime/kind/size/bytes。"""
    if raw is None:
        return [], None
    if not isinstance(raw, list):
        return [], "附件格式不对喵"
    if len(raw) > MAX_ATTACHMENTS:
        return [], f"最多只能附带 {MAX_ATTACHMENTS} 个附件喵"
    out: list[dict] = []
    total = 0
    for item in raw:
        if not isinstance(item, dict):
            return [], "附件格式不对喵"
        name = safe_attach_name(str(item.get("name") or ""))
        mime = item.get("mime", "application/octet-stream")
        if not isinstance(mime, str) or len(mime) > 100 or not MIME_RE.fullmatch(mime):
            return [], "附件 MIME 格式不对喵"
        kind = attachment_kind(mime, name)
        data = item.get("data")
        if not isinstance(data, str) or not data:
            return [], "附件是空的喵：" + name
        try:
            raw_bytes = base64.b64decode(data, validate=True)
        except Exception:
            return [], "附件内容无法解码喵：" + name
        if not raw_bytes:
            return [], "附件是空的喵：" + name
        limit = MAX_IMAGE_BYTES if kind == "image" else MAX_FILE_BYTES
        if len(raw_bytes) > limit:
            if kind == "image":
                return [], "图片太大了喵，单张最多 6MB"
            return [], "文件太大了喵，单个最多 15MB"
        total += len(raw_bytes)
        if total > MAX_TOTAL_ATTACHMENT_BYTES:
            return [], "附件加起来太大了喵（最多 20MB）"
        out.append({"name": name, "mime": mime, "kind": kind, "size": len(raw_bytes), "bytes": raw_bytes})
    return out, None


def init_db() -> None:
    os.makedirs(os.path.dirname(DB_PATH), exist_ok=True)
    os.makedirs(ATTACH_DIR, exist_ok=True)
    with connect() as conn:
        conn.executescript(
            """
            CREATE TABLE IF NOT EXISTS feedback (
                id TEXT PRIMARY KEY,
                device_id TEXT NOT NULL,
                type TEXT NOT NULL DEFAULT 'bug',
                title TEXT NOT NULL DEFAULT '',
                content TEXT NOT NULL,
                email TEXT NOT NULL DEFAULT '',
                app_version TEXT NOT NULL DEFAULT '',
                platform TEXT NOT NULL DEFAULT '',
                os_version TEXT NOT NULL DEFAULT '',
                device_model TEXT NOT NULL DEFAULT '',
                locale TEXT NOT NULL DEFAULT '',
                status TEXT NOT NULL DEFAULT 'pending',
                status_note TEXT NOT NULL DEFAULT '',
                version TEXT NOT NULL DEFAULT '',
                timeline TEXT NOT NULL DEFAULT '[]',
                attachments TEXT NOT NULL DEFAULT '[]',
                created_at TEXT NOT NULL,
                updated_at TEXT NOT NULL
            );
            CREATE INDEX IF NOT EXISTS idx_feedback_device ON feedback(device_id);
            CREATE INDEX IF NOT EXISTS idx_feedback_email ON feedback(email);
            CREATE TABLE IF NOT EXISTS attachment_usage (
                day TEXT PRIMARY KEY,
                used_bytes INTEGER NOT NULL
            );
            CREATE TABLE IF NOT EXISTS roadmap (
                id TEXT PRIMARY KEY,
                type TEXT NOT NULL DEFAULT 'feature',
                title TEXT NOT NULL,
                summary TEXT NOT NULL DEFAULT '',
                status TEXT NOT NULL DEFAULT 'planned',
                status_note TEXT NOT NULL DEFAULT '',
                version TEXT NOT NULL DEFAULT '',
                created_at TEXT NOT NULL,
                updated_at TEXT NOT NULL
            );
            CREATE TABLE IF NOT EXISTS analytics_events (
                id TEXT PRIMARY KEY,
                device_id TEXT NOT NULL,
                name TEXT NOT NULL,
                day TEXT NOT NULL,
                ts INTEGER NOT NULL,
                app_version TEXT NOT NULL DEFAULT '',
                props TEXT NOT NULL DEFAULT '{}',
                created_at TEXT NOT NULL
            );
            CREATE INDEX IF NOT EXISTS idx_analytics_day ON analytics_events(day, name);
            CREATE INDEX IF NOT EXISTS idx_analytics_device_day ON analytics_events(device_id, day);
            CREATE TABLE IF NOT EXISTS analytics_devices (
                device_id TEXT PRIMARY KEY,
                first_seen TEXT NOT NULL,
                last_seen TEXT NOT NULL,
                app_version TEXT NOT NULL DEFAULT '',
                platform TEXT NOT NULL DEFAULT '',
                os_version TEXT NOT NULL DEFAULT '',
                device_model TEXT NOT NULL DEFAULT '',
                locale TEXT NOT NULL DEFAULT ''
            );
            CREATE TABLE IF NOT EXISTS donations (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                nickname TEXT NOT NULL DEFAULT '',
                amount REAL NOT NULL DEFAULT 0,
                time TEXT NOT NULL DEFAULT '',
                remark TEXT NOT NULL DEFAULT '',
                anonymous INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL,
                updated_at TEXT NOT NULL
            );
            CREATE TABLE IF NOT EXISTS announcements (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL DEFAULT '',
                content TEXT NOT NULL DEFAULT '',
                enabled INTEGER NOT NULL DEFAULT 1,
                created_at TEXT NOT NULL,
                updated_at TEXT NOT NULL
            );
            """
        )
        columns = {row["name"] for row in conn.execute("PRAGMA table_info(feedback)").fetchall()}
        if "attachments" not in columns:
            conn.execute("ALTER TABLE feedback ADD COLUMN attachments TEXT NOT NULL DEFAULT '[]'")


def new_id(prefix: str = "PX-") -> str:
    return prefix + uuid.uuid4().hex[:8].upper()


def status_label(status: str, kind: str) -> str:
    if status == "in_progress" and kind == "bug":
        return "修复中"
    return STATUS_LABELS.get(status, status)


def feedback_public(row: sqlite3.Row) -> dict:
    try:
        timeline = json.loads(row["timeline"] or "[]")
    except Exception:
        timeline = []
    try:
        attachments = json.loads(row["attachments"] or "[]")
    except Exception:
        attachments = []
    public_attachments = [
        {
            "name": str(a.get("name") or ""),
            "mime": str(a.get("mime") or ""),
            "kind": str(a.get("kind") or ""),
            "size": int(a.get("size") or 0),
        }
        for a in attachments
        if isinstance(a, dict)
    ]
    return {
        "id": row["id"],
        "type": row["type"],
        "title": row["title"],
        "content": row["content"],
        "status": row["status"],
        "status_label": status_label(row["status"], row["type"]),
        "status_note": row["status_note"],
        "version": row["version"],
        "created_at": row["created_at"],
        "updated_at": row["updated_at"],
        "timeline": timeline,
        "attachments": public_attachments,
    }


def roadmap_public(row: sqlite3.Row) -> dict:
    return {
        "id": row["id"],
        "type": row["type"],
        "title": row["title"],
        "summary": row["summary"],
        "status": row["status"],
        "status_label": status_label(row["status"], row["type"]),
        "status_note": row["status_note"],
        "version": row["version"],
        "created_at": row["created_at"],
        "updated_at": row["updated_at"],
    }


def donation_public(row: sqlite3.Row) -> dict:
    anonymous = bool(row["anonymous"])
    amount = float(row["amount"] or 0)
    return {
        "nickname": "匿名" if anonymous else (row["nickname"] or "匿名"),
        "amount": f"¥{amount:.2f}",
        "time": row["time"] or "",
        "remark": row["remark"] or "",
    }


def announcement_public(row: sqlite3.Row) -> dict:
    return {
        "id": row["id"],
        "title": row["title"],
        "content": row["content"],
        "updated_at": row["updated_at"],
    }


class SubmitError(Exception):
    def __init__(self, status: int, message: str):
        super().__init__(message)
        self.status = status


@contextmanager
def reserve_rate(device_id: str, ip: str):
    """两个桶同时预占；校验、写盘或提交失败时只退回本次预占。"""
    global _last_rate_prune
    buckets = (
        (device_id, RATE_SHORT_LIMIT, RATE_DAY_LIMIT),
        ("ip:" + ip, IP_RATE_SHORT_LIMIT, IP_RATE_DAY_LIMIT),
    )
    with _lock:
        now = time.monotonic()
        if now - _last_rate_prune >= 3600:
            for key, stamps in list(_rate.items()):
                if now - stamps[-1] >= RATE_DAY_WINDOW:
                    del _rate[key]
            _last_rate_prune = now
        pending = {}
        for key, short_limit, day_limit in buckets:
            stamps = [t for t in _rate.get(key, ()) if now - t < RATE_DAY_WINDOW]
            if sum(now - t < RATE_SHORT_WINDOW for t in stamps) >= short_limit:
                raise SubmitError(429, "提交太频繁了喵，过几分钟再试试")
            if len(stamps) >= day_limit:
                raise SubmitError(429, "今天提交得够多啦喵，明天再来吧")
            pending[key] = stamps + [now]
        _rate.update(pending)
    try:
        yield
    except BaseException:
        with _lock:
            for key, _, _ in buckets:
                stamps = _rate.get(key, [])
                if now in stamps:
                    stamps.remove(now)
                if not stamps:
                    _rate.pop(key, None)
        raise


@contextmanager
def submission(row_id: str, attachments: list[dict]):
    """写锁覆盖检查、暂存和提交；提交失败时连已移入正式目录的文件一起清理。"""
    cleanup = None
    try:
        with connect() as conn:
            stored = []
            if attachments:
                conn.execute("BEGIN IMMEDIATE")
                total = sum(item["size"] for item in attachments)
                day = now_iso()[:10]
                conn.execute("DELETE FROM attachment_usage WHERE day < ?", (day,))
                conn.execute("INSERT OR IGNORE INTO attachment_usage VALUES (?, 0)", (day,))
                result = conn.execute(
                    "UPDATE attachment_usage SET used_bytes = used_bytes + ? WHERE day = ? AND used_bytes + ? <= ?",
                    (total, day, total, MAX_DAILY_ATTACHMENT_BYTES),
                )
                if not result.rowcount:
                    raise SubmitError(429, "今日附件额度已用完喵，请明天再试")
                if shutil.disk_usage(ATTACH_DIR).free < MIN_FREE_BYTES + total:
                    raise SubmitError(507, "附件存储空间不足喵")
                cleanup = tempfile.mkdtemp(dir=ATTACH_DIR, prefix=".upload-")
                for index, item in enumerate(attachments):
                    filename = f"{index}_{item['name']}"
                    with open(os.path.join(cleanup, filename), "xb") as fh:
                        fh.write(item["bytes"])
                    meta = {k: item[k] for k in ("name", "mime", "kind", "size")}
                    meta["stored"] = f"{row_id}/{filename}"
                    stored.append(meta)
            yield conn, stored
            if cleanup:
                folder = os.path.join(ATTACH_DIR, row_id)
                if os.path.lexists(folder):
                    raise FileExistsError(folder)
                os.rename(cleanup, folder)
                cleanup = folder
        cleanup = None
    finally:
        if cleanup:
            shutil.rmtree(cleanup, ignore_errors=True)


def check_analytics_bucket(key: str, short_limit: int, day_limit: int) -> str | None:
    """按桶统计上报节奏：10 分钟最多 short_limit 批、一天最多 day_limit 批；通过就记一次。"""
    now = time.time()
    with _lock:
        stamps = [t for t in _arate.get(key, []) if now - t < 86400]
        short = [t for t in stamps if now - t < ANALYTICS_RATE_SHORT_WINDOW]
        if len(short) >= short_limit:
            _arate[key] = stamps
            return "上报太频繁了喵"
        if len(stamps) >= day_limit:
            _arate[key] = stamps
            return "今天上报够多啦喵"
        stamps.append(now)
        _arate[key] = stamps
    return None


def check_analytics_rate(device_id: str, ip: str = "") -> str | None:
    """设备维度限流（10 分钟 30 批 / 一天 300 批）+ IP 维度兜底（10 分钟 60 批 / 一天 1500 批，防止随机设备标识刷量）。"""
    limited = check_analytics_bucket(device_id, ANALYTICS_RATE_SHORT_LIMIT, ANALYTICS_RATE_DAY_LIMIT)
    if limited:
        return limited
    if ip:
        limited = check_analytics_bucket("ip:" + ip, ANALYTICS_IP_RATE_SHORT_LIMIT, ANALYTICS_IP_RATE_DAY_LIMIT)
        if limited:
            return limited
    return None


def sanitize_props(raw: object) -> dict:
    """属性只留短字符串 / 整数 / 布尔，最多 MAX_ANALYTICS_PROPS 个；其余丢掉。"""
    if not isinstance(raw, dict):
        return {}
    out: dict[str, object] = {}
    for key, value in raw.items():
        if len(out) >= MAX_ANALYTICS_PROPS:
            break
        k = str(key)
        if not PROP_KEY_RE.match(k):
            continue
        if isinstance(value, bool):
            out[k] = value
        elif isinstance(value, int) and abs(value) < 10**9:
            out[k] = value
        elif isinstance(value, str):
            v = value.strip()[:48]
            if v:
                out[k] = v
    return out


def prune_analytics(conn: sqlite3.Connection) -> None:
    """清理超过保留期的原始事件；每小时最多执行一次。"""
    global _last_prune
    now = time.time()
    if now - _last_prune < 3600:
        return
    _last_prune = now
    cutoff = (datetime.now(timezone.utc) - timedelta(days=ANALYTICS_RETENTION_DAYS)).strftime("%Y-%m-%d")
    conn.execute("DELETE FROM analytics_events WHERE day < ?", (cutoff,))


class Handler(BaseHTTPRequestHandler):
    server_version = "PexiovFeedback/1.0"

    # ---- 基础工具 ----

    def log_message(self, fmt: str, *args) -> None:  # noqa: A003
        print("%s - %s" % (self.address_string(), fmt % args), flush=True)

    def send_json(self, code: int, payload: dict) -> None:
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Headers", "Content-Type")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        self.end_headers()
        self.wfile.write(body)

    def error(self, code: int, message: str) -> None:
        self.send_json(code, {"error": message})

    def read_json(self, max_bytes: int = MAX_BODY) -> dict | None:
        try:
            length = int(self.headers.get("Content-Length") or 0)
        except ValueError:
            return None
        if length <= 0 or length > max_bytes:
            return None
        raw = self.rfile.read(length)
        try:
            data = json.loads(raw.decode("utf-8"))
        except Exception:
            return None
        return data if isinstance(data, dict) else None

    def query(self) -> dict[str, str]:
        parsed = urlparse(self.path)
        return {k: v[-1] for k, v in parse_qs(parsed.query).items()}

    # ---- 路由 ----

    def do_OPTIONS(self) -> None:  # noqa: N802
        self.send_response(204)
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Headers", "Content-Type")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        self.end_headers()

    def do_GET(self) -> None:  # noqa: N802
        path = urlparse(self.path).path.rstrip("/")
        if path == "/api/feedback/ping":
            self.send_json(200, {"ok": True, "time": now_iso()})
            return
        if path == "/api/analytics/ping":
            self.send_json(200, {"ok": True, "time": now_iso()})
            return
        if path == "/api/feedback/mine":
            self.handle_mine()
            return
        if path == "/api/feedback/roadmap":
            self.handle_roadmap()
            return
        if path == "/api/donations":
            self.handle_donations()
            return
        if path == "/api/donations/top":
            self.handle_donations_top()
            return
        if path == "/api/announcements":
            self.handle_announcements()
            return
        self.error(404, "没有这个接口喵")

    def do_POST(self) -> None:  # noqa: N802
        path = urlparse(self.path).path.rstrip("/")
        if path == "/api/feedback":
            self.handle_submit()
            return
        if path == "/api/feedback/delete":
            self.handle_delete()
            return
        if path == "/api/analytics/events":
            self.handle_analytics_events()
            return
        self.error(404, "没有这个接口喵")

    # ---- 具体接口 ----

    def client_ip(self) -> str:
        peer = ipaddress.ip_address(self.client_address[0])
        if peer.is_loopback:
            # nginx 覆盖 X-Real-IP；不使用可由客户端追加的转发链。
            try:
                return str(ipaddress.ip_address(self.headers.get("X-Real-IP", "")))
            except ValueError:
                pass
        return str(peer)

    def handle_submit(self) -> None:
        data = self.read_json(MAX_SUBMIT_BODY)
        if data is None:
            self.error(400, "请求格式不对喵")
            return
        device_id = data.get("device_id")
        if not isinstance(device_id, str) or not DEVICE_ID_RE.fullmatch(device_id):
            self.error(400, "设备标识格式不对喵")
            return
        kind = str(data.get("type") or "bug").strip().lower()
        if kind not in FEEDBACK_TYPES:
            kind = "bug"
        title = str(data.get("title") or "").strip()[:MAX_TITLE]
        content = str(data.get("content") or "").strip()[:MAX_CONTENT]
        email = str(data.get("email") or "").strip()[:MAX_EMAIL]
        if len(content) < MIN_CONTENT:
            self.error(400, "反馈内容太短了喵，至少写 5 个字")
            return
        if email and not EMAIL_RE.match(email):
            self.error(400, "邮箱格式看起来不对喵")
            return
        fields = {
            "app_version": str(data.get("app_version") or "").strip()[:40],
            "platform": str(data.get("platform") or "").strip()[:40],
            "os_version": str(data.get("os_version") or "").strip()[:40],
            "device_model": str(data.get("device_model") or "").strip()[:80],
            "locale": str(data.get("locale") or "").strip()[:24],
        }
        row_id = new_id()
        stamp = now_iso()
        try:
            with reserve_rate(device_id, self.client_ip()):
                attachments, attach_error = parse_attachments(data.get("attachments"))
                if attach_error:
                    raise SubmitError(400, attach_error)
                with submission(row_id, attachments) as (conn, stored):
                    conn.execute(
                        """INSERT INTO feedback
                           (id, device_id, type, title, content, email, app_version, platform,
                            os_version, device_model, locale, status, attachments, created_at, updated_at)
                           VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'pending', ?, ?, ?)""",
                        (
                            row_id, device_id, kind, title, content, email,
                            fields["app_version"], fields["platform"], fields["os_version"],
                            fields["device_model"], fields["locale"],
                            json.dumps(stored, ensure_ascii=False), stamp, stamp,
                        ),
                    )
        except SubmitError as exc:
            self.error(exc.status, str(exc))
            return
        except (OSError, sqlite3.Error, UnicodeError) as exc:
            self.log_error("feedback storage failed: %s", exc)
            self.error(500, "反馈保存失败喵，请稍后再试")
            return
        print(
            f"feedback submitted: {row_id} type={kind} len={len(content)} attachments={len(stored)}",
            flush=True,
        )
        self.send_json(201, {"id": row_id})

    def handle_mine(self) -> None:
        q = self.query()
        device_id = q.get("device_id")
        try:
            limit = int(q.get("limit") or 100)
        except ValueError:
            limit = 100
        limit = max(1, min(limit, 200))
        if not isinstance(device_id, str) or not DEVICE_ID_RE.fullmatch(device_id):
            self.error(400, "设备标识格式不对喵")
            return
        with connect() as conn:
            rows = conn.execute(
                "SELECT * FROM feedback WHERE device_id = ? ORDER BY created_at DESC LIMIT ?",
                (device_id, limit),
            ).fetchall()
        self.send_json(200, {"records": [feedback_public(r) for r in rows]})

    def handle_delete(self) -> None:
        data = self.read_json()
        if data is None:
            self.error(400, "请求格式不对喵")
            return
        device_id = data.get("device_id")
        row_id = str(data.get("id") or "").strip()[:40]
        if not isinstance(device_id, str) or not DEVICE_ID_RE.fullmatch(device_id) or not row_id:
            self.error(400, "缺少反馈编号喵")
            return
        with connect() as conn:
            deleted = conn.execute(
                "DELETE FROM feedback WHERE id = ? AND device_id = ? AND status = 'pending'",
                (row_id, device_id),
            ).rowcount
            if not deleted:
                exists = conn.execute(
                    "SELECT 1 FROM feedback WHERE id = ? AND device_id = ?", (row_id, device_id),
                ).fetchone()
        if not deleted:
            if exists:
                self.error(409, "这条反馈已经在处理中了，删不掉喵")
            else:
                self.error(404, "找不到这条反馈喵")
            return
        folder = os.path.join(ATTACH_DIR, row_id)
        if os.path.isdir(folder):
            shutil.rmtree(folder, ignore_errors=True)
        print(f"feedback deleted: {row_id}", flush=True)
        self.send_json(200, {"ok": True})

    def handle_roadmap(self) -> None:
        q = self.query()
        try:
            limit = int(q.get("limit") or 10)
            offset = int(q.get("offset") or 0)
        except ValueError:
            limit, offset = 10, 0
        limit = max(1, min(limit, 50))
        offset = max(0, offset)
        kind = (q.get("type") or "").strip().lower()
        sql = "SELECT * FROM roadmap"
        args: list = []
        if kind in FEEDBACK_TYPES:
            sql += " WHERE type = ?"
            args.append(kind)
        sql += " ORDER BY updated_at DESC, created_at DESC, id DESC LIMIT ? OFFSET ?"
        args.extend([limit + 1, offset])
        with connect() as conn:
            rows = conn.execute(sql, args).fetchall()
        has_more = len(rows) > limit
        self.send_json(
            200,
            {"records": [roadmap_public(r) for r in rows[:limit]], "has_more": has_more},
        )


    # ---- 捐赠名单 ----

    def handle_donations(self) -> None:
        q = self.query()
        try:
            limit = int(q.get("limit") or 10)
            offset = int(q.get("offset") or 0)
        except ValueError:
            limit, offset = 10, 0
        limit = max(1, min(limit, 50))
        offset = max(0, offset)
        with connect() as conn:
            rows = conn.execute(
                """SELECT * FROM donations
                   ORDER BY COALESCE(NULLIF(time, ''), created_at) DESC, id DESC
                   LIMIT ? OFFSET ?""",
                (limit + 1, offset),
            ).fetchall()
        self.send_json(
            200,
            {"records": [donation_public(r) for r in rows[:limit]], "has_more": len(rows) > limit},
        )

    def handle_donations_top(self) -> None:
        q = self.query()
        try:
            limit = int(q.get("limit") or 3)
        except ValueError:
            limit = 3
        limit = max(1, min(limit, 10))
        with connect() as conn:
            rows = conn.execute(
                """SELECT * FROM donations WHERE anonymous = 0
                   ORDER BY amount DESC, id ASC LIMIT ?""",
                (limit,),
            ).fetchall()
        self.send_json(200, {"records": [donation_public(r) for r in rows]})

    # ---- 公告 ----

    def handle_announcements(self) -> None:
        with connect() as conn:
            rows = conn.execute(
                """SELECT * FROM announcements WHERE enabled = 1
                   ORDER BY updated_at DESC, created_at DESC LIMIT 20"""
            ).fetchall()
        self.send_json(200, {"records": [announcement_public(r) for r in rows]})

    # ---- 匿名使用统计 ----

    def handle_analytics_events(self) -> None:
        data = self.read_json()
        if data is None:
            self.error(400, "请求格式不对喵")
            return
        device_id = str(data.get("device_id") or "").strip()
        if not DEVICE_ID_RE.match(device_id):
            self.error(400, "缺少设备标识喵")
            return
        events = data.get("events")
        if not isinstance(events, list) or not events:
            self.error(400, "没有可记录的事件喵")
            return
        if len(events) > MAX_ANALYTICS_EVENTS:
            self.error(400, "一次最多 50 条事件喵")
            return
        limited = check_analytics_rate(device_id, self.client_ip())
        if limited:
            self.error(429, limited)
            return
        now = int(time.time())
        stamp = now_iso()
        app_version = str(data.get("app_version") or "").strip()[:40]
        platform = str(data.get("platform") or "").strip()[:40]
        os_version = str(data.get("os_version") or "").strip()[:40]
        device_model = str(data.get("device_model") or "").strip()[:80]
        locale = str(data.get("locale") or "").strip()[:24]
        today = datetime.fromtimestamp(now, timezone.utc).strftime("%Y-%m-%d")
        rows: list[tuple] = []
        seen: set[str] = set()
        for item in events:
            if not isinstance(item, dict):
                continue
            event_id = str(item.get("id") or "")
            name = str(item.get("name") or "")
            ts = item.get("t")
            if event_id in seen or not EVENT_ID_RE.match(event_id) or not EVENT_NAME_RE.match(name):
                continue
            # 时间戳只收整数；回看 30 天、容忍 1 天时钟偏差，其余丢弃
            if isinstance(ts, bool) or not isinstance(ts, int):
                continue
            if ts < now - ANALYTICS_PAST_WINDOW or ts > now + ANALYTICS_FUTURE_WINDOW:
                continue
            seen.add(event_id)
            day = datetime.fromtimestamp(ts, timezone.utc).strftime("%Y-%m-%d")
            props = sanitize_props(item.get("p"))
            rows.append(
                (
                    event_id, device_id, name, day, ts, app_version,
                    json.dumps(props, ensure_ascii=False, separators=(",", ":")), stamp,
                )
            )
        if not rows:
            self.error(400, "事件格式不对喵")
            return
        with connect() as conn:
            used_today = conn.execute(
                "SELECT COUNT(*) FROM analytics_events WHERE device_id = ? AND day = ?",
                (device_id, today),
            ).fetchone()[0]
            room = max(0, MAX_ANALYTICS_DAY_EVENTS - used_today)
            accepted = 0
            for row in rows[:room]:
                # 事件 id 由客户端生成：重试或重复上报时 INSERT OR IGNORE 幂等去重
                cur = conn.execute(
                    """INSERT OR IGNORE INTO analytics_events
                       (id, device_id, name, day, ts, app_version, props, created_at)
                       VALUES (?, ?, ?, ?, ?, ?, ?, ?)""",
                    row,
                )
                accepted += cur.rowcount
            conn.execute(
                """INSERT INTO analytics_devices
                   (device_id, first_seen, last_seen, app_version, platform, os_version, device_model, locale)
                   VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                   ON CONFLICT(device_id) DO UPDATE SET
                     last_seen = excluded.last_seen,
                     app_version = excluded.app_version,
                     platform = excluded.platform,
                     os_version = excluded.os_version,
                     device_model = excluded.device_model,
                     locale = excluded.locale""",
                (device_id, stamp, stamp, app_version, platform, os_version, device_model, locale),
            )
            prune_analytics(conn)
        self.send_json(200, {"ok": True, "accepted": accepted, "dropped": len(rows) - accepted})


def main() -> None:
    init_db()
    server = ThreadingHTTPServer((HOST, PORT), Handler)
    print(f"pexiov feedback server on {HOST}:{PORT} db={DB_PATH}", flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()
