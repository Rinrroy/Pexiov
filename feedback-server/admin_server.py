#!/usr/bin/env python3
"""Pexiov 反馈管理后台（网页版）：只监听 127.0.0.1:8012，由 nginx 在 23541 端口用 TLS 反代出去。

鉴权：请求头 `X-Admin-Token`（或 ?token=），令牌存在同目录 admin_token 文件里。
接口与 server.py 共用同一个 SQLite 库 feedback.db。
"""

from __future__ import annotations

import json
import os
import sqlite3
import time
import urllib.parse
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

BASE = os.path.dirname(os.path.abspath(__file__))
DB_PATH = os.environ.get("PEXIOV_FEEDBACK_DB", os.path.join(BASE, "feedback.db"))
TOKEN_PATH = os.environ.get("PEXIOV_ADMIN_TOKEN_FILE", os.path.join(BASE, "admin_token"))
HOST = os.environ.get("PEXIOV_ADMIN_HOST", "127.0.0.1")
PORT = int(os.environ.get("PEXIOV_ADMIN_PORT", "8012"))

STATUSES = [
    "pending", "received", "reviewing", "planned", "in_progress",
    "done", "pending_release", "released", "rejected", "duplicate",
]
KINDS = ("bug", "feature")
MAX_BODY = 64 * 1024

# 简单的登录失败节流：每 IP 10 分钟内最多 20 次错误
_fails: dict[str, list[float]] = {}


def now_iso() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def connect() -> sqlite3.Connection:
    conn = sqlite3.connect(DB_PATH, timeout=8)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA busy_timeout=5000")
    return conn


def read_token() -> str:
    try:
        return open(TOKEN_PATH, encoding="utf-8").read().strip()
    except OSError:
        return ""


PAGE = r"""<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Pexiov 反馈后台</title>
<style>
:root { color-scheme: light dark; --bg:#f5f6f8; --card:#fff; --ink:#1c1c1e; --muted:#6b7280; --line:#e5e7eb; --accent:#3482ff; --danger:#e5484d; }
@media (prefers-color-scheme: dark) { :root { --bg:#111214; --card:#1c1d21; --ink:#f2f2f4; --muted:#9aa0a6; --line:#2c2e33; } }
* { box-sizing: border-box; }
body { margin:0; font: 15px/1.5 -apple-system, "PingFang SC", "Noto Sans SC", sans-serif; background: var(--bg); color: var(--ink); }
header { position: sticky; top:0; z-index:5; display:flex; gap:10px; align-items:center; padding:12px 16px; background: var(--bg); border-bottom:1px solid var(--line); flex-wrap: wrap; }
header h1 { font-size:17px; margin:0; flex:1; }
button { font: inherit; border:0; border-radius:10px; padding:8px 14px; background: var(--accent); color:#fff; cursor:pointer; }
button.ghost { background: transparent; color: var(--ink); border:1px solid var(--line); }
button.danger { background: var(--danger); }
button:disabled { opacity:.5; cursor: default; }
main { max-width: 920px; margin: 0 auto; padding: 16px; }
input, select, textarea { font: inherit; color: var(--ink); background: var(--card); border:1px solid var(--line); border-radius:10px; padding:8px 10px; }
textarea { width:100%; min-height:60px; resize: vertical; }
.card { background: var(--card); border:1px solid var(--line); border-radius:16px; padding:14px; margin-bottom:12px; }
.row { display:flex; gap:8px; align-items:center; flex-wrap:wrap; }
.muted { color: var(--muted); font-size:13px; }
.pill { display:inline-block; padding:2px 10px; border-radius:999px; font-size:12px; background: #eef2ff; color:#3730a3; }
@media (prefers-color-scheme: dark) { .pill { background:#2a2f4a; color:#c7d2fe; } }
.tag-bug { background:#fee2e2; color:#991b1b; }
@media (prefers-color-scheme: dark) { .tag-bug { background:#4a2323; color:#fecaca; } }
#login { max-width: 420px; margin: 60px auto; }
#login input { flex:1; }
.hidden { display:none; }
.tabs button { background: transparent; color: var(--muted); border:1px solid var(--line); }
.tabs button.on { background: var(--accent); color:#fff; border-color: var(--accent); }
.grid2 { display:grid; grid-template-columns: 1fr 1fr; gap:8px; }
@media (max-width: 600px) { .grid2 { grid-template-columns: 1fr; } }
.title { font-weight: 600; margin: 6px 0; }
pre.body { white-space: pre-wrap; margin: 6px 0; }
</style>
</head>
<body>
<header>
  <h1>Pexiov 反馈后台</h1>
  <div class="tabs row">
    <button id="tabFeedback" class="on" onclick="switchTab('feedback')">反馈</button>
    <button id="tabRoadmap" onclick="switchTab('roadmap')">开发进度</button>
  </div>
  <button class="ghost" onclick="reload()">刷新</button>
  <button class="ghost" onclick="logout()">退出</button>
</header>
<main>
  <section id="login" class="card hidden">
    <div class="title">输入管理令牌</div>
    <div class="muted" style="margin-bottom:8px">令牌保存在 VPS 的 /opt/pexiov-feedback/admin_token。</div>
    <div class="row"><input id="tokenInput" type="password" placeholder="admin token" autocomplete="off"><button onclick="login()">进入</button></div>
    <div id="loginErr" class="muted" style="color:var(--danger);margin-top:6px"></div>
  </section>

  <section id="feedbackView" class="hidden">
    <div class="row" style="margin-bottom:10px">
      <select id="statusFilter" onchange="loadFeedback()">
        <option value="">全部状态</option>
      </select>
      <span id="feedbackCount" class="muted"></span>
    </div>
    <div id="feedbackList"></div>
  </section>

  <section id="roadmapView" class="hidden">
    <div class="card">
      <div class="title">新增开发进度条目</div>
      <div class="grid2">
        <select id="rmType"><option value="feature">新功能 feature</option><option value="bug">Bug 修复 bug</option></select>
        <select id="rmStatus"></select>
        <input id="rmTitle" placeholder="标题（必填）">
        <input id="rmVersion" placeholder="版本号，如 1.6.121（可空）">
      </div>
      <textarea id="rmSummary" placeholder="公开摘要（可空）"></textarea>
      <input id="rmNote" placeholder="官方回复 / 状态说明（可空）" style="width:100%;margin-top:8px">
      <div class="row" style="margin-top:8px"><button onclick="addRoadmap()">添加</button></div>
    </div>
    <div id="roadmapList"></div>
  </section>
</main>
<script>
const STATUS = [
  ['pending','待处理'], ['received','已收到'], ['reviewing','评估中'], ['planned','已排期'],
  ['in_progress','开发中/修复中'], ['done','开发完成'], ['pending_release','开发完成待发版'],
  ['released','已发版'], ['rejected','暂不采纳'], ['duplicate','重复提交']
];
let token = localStorage.getItem('pexiov_admin_token') || '';
let tab = 'feedback';

function el(tag, attrs, ...kids) {
  const n = document.createElement(tag);
  if (attrs) for (const k in attrs) {
    if (k === 'class') n.className = attrs[k];
    else if (k.startsWith('on')) n.addEventListener(k.slice(2), attrs[k]);
    else if (k === 'text') n.textContent = attrs[k];
    else n.setAttribute(k, attrs[k]);
  }
  for (const kid of kids) if (kid != null) n.append(kid);
  return n;
}

async function api(path, opts) {
  opts = opts || {};
  const headers = Object.assign({ 'X-Admin-Token': token }, opts.body ? { 'Content-Type': 'application/json' } : {});
  const res = await fetch(path, { method: opts.method || 'GET', headers, body: opts.body ? JSON.stringify(opts.body) : undefined });
  if (res.status === 401) { showLogin('令牌不对或已失效'); throw new Error('unauthorized'); }
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.error || ('HTTP ' + res.status));
  return data;
}

function fillSelects() {
  const sf = document.getElementById('statusFilter');
  if (!sf.options.length || sf.options.length === 1) {
    STATUS.forEach(([v, l]) => sf.append(el('option', { value: v, text: l })));
  }
  const rs = document.getElementById('rmStatus');
  if (!rs.options.length) STATUS.forEach(([v, l]) => rs.append(el('option', { value: v, text: l })));
  rs.value = 'planned';
}

function showLogin(msg) {
  document.getElementById('login').classList.remove('hidden');
  document.getElementById('feedbackView').classList.add('hidden');
  document.getElementById('roadmapView').classList.add('hidden');
  document.getElementById('loginErr').textContent = msg || '';
}

function login() {
  token = document.getElementById('tokenInput').value.trim();
  localStorage.setItem('pexiov_admin_token', token);
  api('/api/ping').then(() => { document.getElementById('login').classList.add('hidden'); reload(); }).catch(() => {});
}

function logout() {
  token = ''; localStorage.removeItem('pexiov_admin_token'); showLogin('');
}

function switchTab(t) {
  tab = t;
  document.getElementById('tabFeedback').className = t === 'feedback' ? 'on' : '';
  document.getElementById('tabRoadmap').className = t === 'roadmap' ? 'on' : '';
  document.getElementById('feedbackView').classList.toggle('hidden', t !== 'feedback');
  document.getElementById('roadmapView').classList.toggle('hidden', t !== 'roadmap');
  reload();
}

function reload() {
  if (!token) { showLogin(''); return; }
  if (tab === 'feedback') loadFeedback(); else loadRoadmap();
}

function statusSelect(value) {
  const s = el('select');
  STATUS.forEach(([v, l]) => s.append(el('option', { value: v, text: l })));
  s.value = value;
  return s;
}

async function loadFeedback() {
  try {
    const status = document.getElementById('statusFilter').value;
    const data = await api('/api/feedback' + (status ? '?status=' + encodeURIComponent(status) : ''));
    const list = document.getElementById('feedbackList');
    list.innerHTML = '';
    document.getElementById('feedbackCount').textContent = '共 ' + data.records.length + ' 条';
    if (!data.records.length) { list.append(el('div', { class: 'card muted', text: '暂无反馈' })); return; }
    data.records.forEach((r) => {
      const st = statusSelect(r.status);
      const note = el('input', { value: r.status_note || '', placeholder: '官方回复 / 状态说明', style: 'flex:1;min-width:180px' });
      const ver = el('input', { value: r.version || '', placeholder: '版本号', style: 'width:110px' });
      const save = el('button', { text: '保存', onclick: async () => {
        save.disabled = true;
        try { await api('/api/feedback/update', { method: 'POST', body: { id: r.id, status: st.value, note: note.value, version: ver.value } }); save.textContent = '已保存'; setTimeout(() => save.textContent = '保存', 1200); }
        catch (e) { alert(e.message); } finally { save.disabled = false; }
      }});
      const del = el('button', { class: 'danger', text: '删除', onclick: async () => {
        if (!confirm('删除 ' + r.id + '？')) return;
        try { await api('/api/feedback/delete', { method: 'POST', body: { id: r.id } }); loadFeedback(); } catch (e) { alert(e.message); }
      }});
      list.append(el('div', { class: 'card' },
        el('div', { class: 'row' },
          el('span', { class: 'pill' + (r.type === 'bug' ? ' tag-bug' : ''), text: r.type === 'bug' ? 'Bug 反馈' : '功能建议' }),
          el('strong', { text: r.id }),
          el('span', { class: 'muted', text: r.created_at.replace('T', ' ').replace('Z', '') }),
          el('span', { class: 'muted', text: (r.app_version ? 'v' + r.app_version : '') + (r.device_model ? ' · ' + r.device_model : '') }),
          el('span', { class: 'muted', text: r.email || '' })
        ),
        r.title ? el('div', { class: 'title', text: r.title }) : null,
        el('pre', { class: 'body', text: r.content }),
        el('div', { class: 'row', style: 'margin-top:8px' }, st, note, ver, save, del)
      ));
    });
  } catch (e) {}
}

async function loadRoadmap() {
  try {
    const data = await api('/api/roadmap');
    const list = document.getElementById('roadmapList');
    list.innerHTML = '';
    if (!data.records.length) { list.append(el('div', { class: 'card muted', text: '暂无开发进度条目' })); return; }
    data.records.forEach((r) => {
      const type = el('select'); [['feature','新功能'],['bug','Bug 修复']].forEach(([v,l]) => type.append(el('option', { value: v, text: l }))); type.value = r.type;
      const st = statusSelect(r.status);
      const title = el('input', { value: r.title, placeholder: '标题', style: 'flex:1;min-width:160px' });
      const ver = el('input', { value: r.version || '', placeholder: '版本号', style: 'width:110px' });
      const summary = el('textarea', { placeholder: '公开摘要' }); summary.value = r.summary || '';
      const note = el('input', { value: r.status_note || '', placeholder: '官方回复 / 状态说明', style: 'width:100%;margin-top:8px' });
      const save = el('button', { text: '保存', onclick: async () => {
        try { await api('/api/roadmap/save', { method: 'POST', body: { id: r.id, type: type.value, title: title.value, summary: summary.value, status: st.value, status_note: note.value, version: ver.value } }); save.textContent = '已保存'; setTimeout(() => save.textContent = '保存', 1200); }
        catch (e) { alert(e.message); }
      }});
      const del = el('button', { class: 'danger', text: '删除', onclick: async () => {
        if (!confirm('删除 ' + r.id + '？')) return;
        try { await api('/api/roadmap/delete', { method: 'POST', body: { id: r.id } }); loadRoadmap(); } catch (e) { alert(e.message); }
      }});
      list.append(el('div', { class: 'card' },
        el('div', { class: 'row' }, el('strong', { text: r.id }), el('span', { class: 'muted', text: r.updated_at.replace('T', ' ').replace('Z', '') })),
        el('div', { class: 'row', style: 'margin-top:8px' }, type, st, title, ver),
        el('div', { style: 'margin-top:8px' }, summary),
        note,
        el('div', { class: 'row', style: 'margin-top:8px' }, save, del)
      ));
    });
  } catch (e) {}
}

async function addRoadmap() {
  const body = {
    type: document.getElementById('rmType').value,
    status: document.getElementById('rmStatus').value,
    title: document.getElementById('rmTitle').value.trim(),
    summary: document.getElementById('rmSummary').value.trim(),
    status_note: document.getElementById('rmNote').value.trim(),
    version: document.getElementById('rmVersion').value.trim(),
  };
  if (!body.title) { alert('标题不能为空'); return; }
  try {
    await api('/api/roadmap/save', { method: 'POST', body });
    document.getElementById('rmTitle').value = ''; document.getElementById('rmSummary').value = '';
    document.getElementById('rmNote').value = ''; document.getElementById('rmVersion').value = '';
    loadRoadmap();
  } catch (e) { alert(e.message); }
}

fillSelects();
if (token) { api('/api/ping').then(() => reload()).catch(() => {}); } else { showLogin(''); }
</script>
</body>
</html>
"""


class Handler(BaseHTTPRequestHandler):
    server_version = "PexiovFeedbackAdmin/1.0"

    def log_message(self, fmt: str, *args) -> None:  # noqa: A003
        print("%s - %s" % (self.address_string(), fmt % args), flush=True)

    def send_json(self, code: int, payload: dict) -> None:
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def error(self, code: int, message: str) -> None:
        self.send_json(code, {"error": message})

    def read_json(self) -> dict | None:
        try:
            length = int(self.headers.get("Content-Length") or 0)
        except ValueError:
            return None
        if length <= 0 or length > MAX_BODY:
            return None
        try:
            data = json.loads(self.rfile.read(length).decode("utf-8"))
        except Exception:
            return None
        return data if isinstance(data, dict) else None

    def authorized(self) -> bool:
        expected = read_token()
        if not expected:
            return False
        given = self.headers.get("X-Admin-Token") or ""
        if not given:
            q = urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query)
            given = (q.get("token") or [""])[-1]
        if given == expected:
            return True
        ip = self.client_address[0]
        now = time.time()
        with _lock:
            fails = [t for t in _fails.get(ip, []) if now - t < 600]
            fails.append(now)
            _fails[ip] = fails
        return False

    def too_many_fails(self) -> bool:
        ip = self.client_address[0]
        now = time.time()
        with _lock:
            fails = [t for t in _fails.get(ip, []) if now - t < 600]
            _fails[ip] = fails
            return len(fails) >= 20

    def do_GET(self) -> None:  # noqa: N802
        parsed = urllib.parse.urlparse(self.path)
        path = parsed.path.rstrip("/") or "/"
        if path == "/":
            body = PAGE.encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(body)
            return
        if path == "/api/ping":
            if not self.authorized():
                self.error(401, "令牌不对")
                return
            self.send_json(200, {"ok": True, "time": now_iso()})
            return
        if path == "/api/feedback":
            if not self.authorized():
                self.error(401, "令牌不对")
                return
            self.handle_feedback_list(parsed.query)
            return
        if path == "/api/roadmap":
            if not self.authorized():
                self.error(401, "令牌不对")
                return
            self.handle_roadmap_list()
            return
        self.error(404, "not found")

    def do_POST(self) -> None:  # noqa: N802
        path = urllib.parse.urlparse(self.path).path.rstrip("/")
        if self.too_many_fails():
            self.error(429, "错误次数太多，过几分钟再试")
            return
        if not self.authorized():
            self.error(401, "令牌不对")
            return
        data = self.read_json()
        if data is None:
            self.error(400, "请求格式不对")
            return
        if path == "/api/feedback/update":
            self.handle_feedback_update(data)
            return
        if path == "/api/feedback/delete":
            self.handle_feedback_delete(data)
            return
        if path == "/api/roadmap/save":
            self.handle_roadmap_save(data)
            return
        if path == "/api/roadmap/delete":
            self.handle_roadmap_delete(data)
            return
        self.error(404, "not found")

    # ---- 处理函数 ----

    def handle_feedback_list(self, query: str) -> None:
        q = urllib.parse.parse_qs(query)
        status = (q.get("status") or [""])[-1].strip()
        limit = (q.get("limit") or ["200"])[-1]
        try:
            limit_n = max(1, min(int(limit), 500))
        except ValueError:
            limit_n = 200
        sql = "SELECT * FROM feedback"
        args: list = []
        if status in STATUSES:
            sql += " WHERE status = ?"
            args.append(status)
        sql += " ORDER BY created_at DESC LIMIT ?"
        args.append(limit_n)
        with connect() as conn:
            rows = conn.execute(sql, args).fetchall()
        records = []
        for r in rows:
            item = dict(r)
            try:
                item["timeline"] = json.loads(item.get("timeline") or "[]")
            except Exception:
                item["timeline"] = []
            records.append(item)
        self.send_json(200, {"records": records})

    def handle_feedback_update(self, data: dict) -> None:
        row_id = str(data.get("id") or "").strip()
        status = str(data.get("status") or "").strip()
        if status not in STATUSES:
            self.error(400, "状态不合法")
            return
        note = str(data.get("note") or "")[:1000]
        version = str(data.get("version") or "").strip()[:40]
        with connect() as conn:
            row = conn.execute("SELECT * FROM feedback WHERE id = ?", (row_id,)).fetchone()
            if row is None:
                self.error(404, "找不到这条反馈")
                return
            try:
                timeline = json.loads(row["timeline"] or "[]")
            except Exception:
                timeline = []
            timeline.append({"status": status, "note": note, "version": version, "at": now_iso()})
            conn.execute(
                "UPDATE feedback SET status = ?, status_note = ?, version = ?, timeline = ?, updated_at = ? WHERE id = ?",
                (status, note, version, json.dumps(timeline, ensure_ascii=False), now_iso(), row_id),
            )
        self.send_json(200, {"ok": True})

    def handle_feedback_delete(self, data: dict) -> None:
        row_id = str(data.get("id") or "").strip()
        with connect() as conn:
            cur = conn.execute("DELETE FROM feedback WHERE id = ?", (row_id,))
        if cur.rowcount == 0:
            self.error(404, "找不到这条反馈")
            return
        self.send_json(200, {"ok": True})

    def handle_roadmap_list(self) -> None:
        with connect() as conn:
            rows = conn.execute("SELECT * FROM roadmap ORDER BY updated_at DESC").fetchall()
        self.send_json(200, {"records": [dict(r) for r in rows]})

    def handle_roadmap_save(self, data: dict) -> None:
        row_id = str(data.get("id") or "").strip()
        kind = str(data.get("type") or "feature").strip()
        if kind not in KINDS:
            kind = "feature"
        status = str(data.get("status") or "planned").strip()
        if status not in STATUSES:
            self.error(400, "状态不合法")
            return
        title = str(data.get("title") or "").strip()[:200]
        summary = str(data.get("summary") or "").strip()[:4000]
        note = str(data.get("status_note") or "").strip()[:1000]
        version = str(data.get("version") or "").strip()[:40]
        if not title:
            self.error(400, "标题不能为空")
            return
        stamp = now_iso()
        with connect() as conn:
            if row_id:
                row = conn.execute("SELECT * FROM roadmap WHERE id = ?", (row_id,)).fetchone()
                if row is None:
                    self.error(404, "找不到这条开发进度")
                    return
                conn.execute(
                    """UPDATE roadmap SET type = ?, title = ?, summary = ?, status = ?, status_note = ?, version = ?, updated_at = ?
                       WHERE id = ?""",
                    (kind, title, summary, status, note, version, stamp, row_id),
                )
                self.send_json(200, {"ok": True, "id": row_id})
            else:
                rid = "RM-" + os.urandom(4).hex().upper()
                conn.execute(
                    """INSERT INTO roadmap (id, type, title, summary, status, status_note, version, created_at, updated_at)
                       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                    (rid, kind, title, summary, status, note, version, stamp, stamp),
                )
                self.send_json(200, {"ok": True, "id": rid})

    def handle_roadmap_delete(self, data: dict) -> None:
        row_id = str(data.get("id") or "").strip()
        with connect() as conn:
            cur = conn.execute("DELETE FROM roadmap WHERE id = ?", (row_id,))
        if cur.rowcount == 0:
            self.error(404, "找不到这条开发进度")
            return
        self.send_json(200, {"ok": True})


_lock = __import__("threading").Lock()


def main() -> None:
    server = ThreadingHTTPServer((HOST, PORT), Handler)
    print(f"pexiov feedback admin on {HOST}:{PORT} db={DB_PATH}", flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()
