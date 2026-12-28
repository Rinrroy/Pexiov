#!/usr/bin/env python3
"""Pexiov 反馈管理后台（网页版）：只监听 127.0.0.1:8012，由 pexiov.top 的 /admin/ 反代出去。

鉴权：请求头 `X-Admin-Token`（或 ?token=），令牌存在同目录 admin_token 文件里。
接口与 server.py 共用同一个 SQLite 库 feedback.db。
"""

from __future__ import annotations

import json
import os
import sqlite3
import threading
import time
import urllib.parse
import urllib.request
import uuid
from datetime import date, datetime, timedelta, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

from feedback_attachments import cleanup_attachments

BASE = os.path.dirname(os.path.abspath(__file__))
DB_PATH = os.environ.get("PEXIOV_FEEDBACK_DB", os.path.join(BASE, "feedback.db"))
ATTACH_DIR = os.environ.get(
    "PEXIOV_FEEDBACK_ATTACH_DIR",
    os.path.join(os.path.dirname(DB_PATH), "attachments"),
)
TOKEN_PATH = os.environ.get("PEXIOV_ADMIN_TOKEN_FILE", os.path.join(BASE, "admin_token"))
HOST = os.environ.get("PEXIOV_ADMIN_HOST", "127.0.0.1")
PORT = int(os.environ.get("PEXIOV_ADMIN_PORT", "8012"))

STATUSES = [
    "pending", "received", "reviewing", "planned", "in_progress",
    "done", "pending_release", "released", "rejected", "duplicate",
]
KINDS = ("bug", "feature")
MAX_BODY = 64 * 1024

# PixShaft 中转（同机 127.0.0.1:8014）：/stats 是 relay 的每日计数，/v1/usage 是上游额度
RELAY_STATS_URL = os.environ.get("PEXIOV_RELAY_STATS_URL", "http://127.0.0.1:8014/stats")
RELAY_USAGE_URL = os.environ.get("PEXIOV_RELAY_USAGE_URL", "http://127.0.0.1:8014/v1/usage")
USAGE_CACHE_SECONDS = 30
SAMPLE_MIN_INTERVAL = 60

_usage_cache = {"at": 0.0, "data": None}
_usage_lock = threading.Lock()

# 简单的登录失败节流：每 IP 10 分钟内最多 20 次错误
_fails: dict[str, list[float]] = {}


def now_iso() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


class ClosingConnection(sqlite3.Connection):
    """`with connect() as conn:` 结束时把连接也关掉（sqlite3 自带的只提交不关闭，会漏文件描述符）。"""

    def __exit__(self, exc_type, exc, tb):
        try:
            return super().__exit__(exc_type, exc, tb)
        finally:
            self.close()


def connect() -> sqlite3.Connection:
    conn = sqlite3.connect(DB_PATH, timeout=8, factory=ClosingConnection)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA busy_timeout=5000")
    return conn


def ensure_announcements_table(conn: sqlite3.Connection) -> None:
    conn.execute(
        """CREATE TABLE IF NOT EXISTS announcements (
            id TEXT PRIMARY KEY,
            title TEXT NOT NULL DEFAULT '',
            content TEXT NOT NULL DEFAULT '',
            enabled INTEGER NOT NULL DEFAULT 1,
            created_at TEXT NOT NULL,
            updated_at TEXT NOT NULL
        )"""
    )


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
<meta name="theme-color" content="#1a73e8">
<title>Pexiov 控制台</title>
<style>
:root {
  color-scheme: light;
  --bg:#f8f9fa; --panel:#ffffff; --card:#ffffff; --card2:#f1f3f4; --line:#e0e3e7;
  --ink:#1f1f1f; --muted:#5f6368; --blue:#1a73e8; --pink:#c2185b; --green:#1e8e3e;
  --amber:#b06000; --danger:#d93025; --btn-bg:#1a73e8; --btn-fg:#ffffff;
  --navon-bg:#e8f0fe; --navon-fg:#1a73e8; --pill-bg:#e8f0fe; --pill-fg:#174ea6;
  --bug-bg:#fce8e6; --bug-fg:#c5221f; --grid:#e0e3e7; --chart-text:#5f6368;
  --s1:#1a73e8; --s2:#1e8e3e; --s3:#c2185b;
}
@media (prefers-color-scheme: dark) {
  :root:not([data-theme="light"]) {
    color-scheme: dark;
    --bg:#131314; --panel:#1a1a1c; --card:#1e1f21; --card2:#242528; --line:#2d2e31;
    --ink:#e8eaed; --muted:#9aa0a6; --blue:#8ab4f8; --pink:#e871a8; --green:#81c995;
    --amber:#fdd663; --danger:#f28b82; --btn-bg:#8ab4f8; --btn-fg:#0b1d3a;
    --navon-bg:#1f2a3d; --navon-fg:#8ab4f8; --pill-bg:#1f2a3d; --pill-fg:#8ab4f8;
    --bug-bg:#3a1f22; --bug-fg:#f28b82; --grid:#2d2e31; --chart-text:#9aa0a6;
    --s1:#8ab4f8; --s2:#81c995; --s3:#e871a8;
  }
}
:root[data-theme="dark"] {
  color-scheme: dark;
  --bg:#131314; --panel:#1a1a1c; --card:#1e1f21; --card2:#242528; --line:#2d2e31;
  --ink:#e8eaed; --muted:#9aa0a6; --blue:#8ab4f8; --pink:#e871a8; --green:#81c995;
  --amber:#fdd663; --danger:#f28b82; --btn-bg:#8ab4f8; --btn-fg:#0b1d3a;
  --navon-bg:#1f2a3d; --navon-fg:#8ab4f8; --pill-bg:#1f2a3d; --pill-fg:#8ab4f8;
  --bug-bg:#3a1f22; --bug-fg:#f28b82; --grid:#2d2e31; --chart-text:#9aa0a6;
  --s1:#8ab4f8; --s2:#81c995; --s3:#e871a8;
}
* { box-sizing: border-box; }
body { margin:0; font: 14px/1.55 "Google Sans", Roboto, -apple-system, "PingFang SC", "Noto Sans SC", sans-serif; background: var(--bg); color: var(--ink); }
button { font: inherit; border:0; border-radius:999px; padding:8px 16px; background: var(--btn-bg); color: var(--btn-fg); cursor:pointer; }
button:disabled { opacity:.5; cursor:default; }
button.ghost { background: transparent; color: var(--blue); border:1px solid var(--line); }
button.danger { background: var(--danger); color:#fff; }
button.sm { padding:5px 12px; font-size:13px; }
input, select, textarea { font: inherit; color: var(--ink); background: var(--card2); border:1px solid var(--line); border-radius:10px; padding:8px 10px; }
textarea { width:100%; min-height:60px; resize: vertical; }
.hidden { display:none !important; }
.muted { color: var(--muted); font-size:13px; }
.row { display:flex; gap:8px; align-items:center; flex-wrap:wrap; }
.shell { display:flex; min-height:100vh; }
.sidebar { width:224px; flex:none; border-right:1px solid var(--line); background: var(--panel); padding:14px 10px; display:flex; flex-direction:column; gap:4px; position:sticky; top:0; height:100vh; }
.brand { display:flex; align-items:center; gap:10px; padding:6px 10px 14px; font-size:17px; font-weight:600; }
.brand .flame { width:26px; height:26px; border-radius:8px; background: linear-gradient(135deg,#f9ab00,#e871a8); display:inline-block; }
.nav { display:block; width:100%; text-align:left; background:transparent; color: var(--ink); border-radius:0 22px 22px 0; padding:9px 14px; margin-left:-10px; padding-left:20px; }
.nav:hover { background: var(--card2); }
.nav.on { background: var(--navon-bg); color: var(--navon-fg); }
.side-foot { margin-top:auto; padding:10px 12px; color: var(--muted); font-size:12px; }
main { flex:1; min-width:0; }
.topbar { display:flex; align-items:center; justify-content:space-between; gap:12px; padding:12px 20px; border-bottom:1px solid var(--line); background: var(--bg); position:sticky; top:0; z-index:4; }
.crumb { font-size:15px; color: var(--ink); min-width:0; white-space:nowrap; overflow:hidden; text-overflow:ellipsis; }
.crumb b { font-weight:500; }
.wrap { padding: 18px 20px 40px; max-width: 1320px; }
.page-head { display:flex; align-items:flex-end; justify-content:space-between; gap:12px; flex-wrap:wrap; margin-bottom:14px; }
.page-head h2 { margin:0; font-size:22px; font-weight:500; }
.page-head h2 .sep { color: var(--muted); font-weight:400; margin:0 4px; }
.grid { display:grid; grid-template-columns: 1.3fr 1fr; gap:12px; align-items:stretch; }
@media (max-width: 900px) {
  .grid { grid-template-columns: 1fr; }
  .sidebar { display:none; }
  .topbar { padding:10px 12px; gap:6px; }
  .crumb { font-size:13px; }
  .crumb .prefix { display:none; }
  .topbar button.sm { padding:4px 10px; font-size:12px; }
  .wrap { padding: 14px 14px 92px; }
}
.card { background: var(--card); border:1px solid var(--line); border-radius:16px; padding:16px; min-width:0; }
.card-head { display:flex; align-items:center; justify-content:space-between; gap:8px; margin-bottom:8px; }
.card-head h3 { margin:0; font-size:14px; font-weight:500; }
.legend { display:flex; flex-direction:column; gap:10px; flex:none; width:104px; }
.legend .li { display:flex; flex-direction:column; gap:1px; }
.legend .lk { display:flex; align-items:center; gap:6px; color: var(--muted); font-size:12px; }
.legend .dot { width:8px; height:8px; border-radius:50%; display:inline-block; }
.legend .lv { font-size:20px; font-weight:500; }
.trend { display:flex; gap:10px; align-items:center; }
.trend > div:first-child { flex:1; min-width:0; }
.big-num { font-size:44px; font-weight:400; line-height:1.1; margin:6px 0 2px; }
.live { display:inline-flex; align-items:center; gap:6px; color: var(--green); font-size:12px; }
.live i { width:7px; height:7px; border-radius:50%; background: var(--green); display:inline-block; }
.rt-bars { display:flex; align-items:flex-end; gap:2px; height:46px; margin:12px 0 4px; }
.rt-bar { flex:1; background: var(--blue); opacity:.85; border-radius:2px 2px 0 0; min-height:2px; }
.vrow { display:grid; grid-template-columns: 84px 1fr auto; gap:8px; align-items:center; padding:5px 0; font-size:13px; }
.vbar { height:8px; border-radius:4px; background: var(--card2); overflow:hidden; display:block; }
.vbar i { display:block; height:100%; background: var(--blue); border-radius:4px; }
.erow { display:flex; justify-content:space-between; gap:10px; padding:7px 0; border-bottom:1px solid var(--line); }
.erow:last-child { border-bottom:0; }
.ename { font-size:14px; }
.ecode { font: 12px/1.4 ui-monospace, "SF Mono", Menlo, Consolas, monospace; color: var(--muted); }
.enum { color: var(--muted); font-size:13px; white-space:nowrap; }
.pgroup { margin-bottom:12px; }
.pgroup:last-child { margin-bottom:0; }
.pname { font-size:13px; margin-bottom:4px; }
.prow { display:flex; justify-content:space-between; gap:10px; padding:3px 0; font-size:13px; color: var(--ink); }
.prow .pk { color: var(--muted); }
#login { max-width: 420px; margin: 70px auto; padding: 0 16px; }
.login-card { background: var(--card); border:1px solid var(--line); border-radius:18px; padding:20px; }
.login-card input { flex:1; }
.pill { display:inline-block; padding:2px 10px; border-radius:999px; font-size:12px; background: var(--pill-bg); color: var(--pill-fg); }
.tag-bug { background: var(--bug-bg); color: var(--bug-fg); }
.title { font-weight:600; margin: 6px 0; }
pre.body { white-space: pre-wrap; margin: 6px 0; font-family: inherit; }
#feedbackView .card, #roadmapView .card, #donationsView .card, #announcementsView .card { margin-bottom:12px; }
#announcementsView .grid2 input, #announcementsView textarea { min-width:0; }
#donationsView .grid2 input { min-width:0; }
#pixshaftView .card { margin-bottom:12px; }
#pixshaftView .grid { margin-bottom:12px; }
#pixshaftView .grid .card { margin-bottom:0; }
.sample-row { display:flex; gap:12px; align-items:baseline; flex-wrap:wrap; padding:5px 0; border-bottom:1px solid var(--line); font-size:13px; }
.sample-row:last-child { border-bottom:0; }
.grid2 { display:grid; grid-template-columns: 1fr 1fr; gap:8px; }
@media (max-width: 600px) { .grid2 { grid-template-columns: 1fr; } }
.bottomnav { display:none; position:fixed; left:0; right:0; bottom:0; z-index:6; background: var(--panel); border-top:1px solid var(--line); padding:6px 8px calc(6px + env(safe-area-inset-bottom)); gap:4px; }
.bottomnav button { flex:1; background:transparent; color: var(--muted); border-radius:12px; padding:8px 4px; font-size:13px; }
.bottomnav button.on { background: var(--navon-bg); color: var(--navon-fg); }
@media (max-width: 900px) { .bottomnav { display:flex; } }
@media (min-width: 901px) { .bottomnav { display:none !important; } }
/* 手机端趋势卡：图例横排一行放图下方（必须写在基础规则之后，否则被覆盖） */
@media (max-width: 900px) {
  .trend { flex-direction: column-reverse; align-items: stretch; gap:6px; }
  .legend { flex-direction: row; width:auto; justify-content: space-between; gap:8px; padding: 0 4px; }
  .legend .li { flex:1; min-width:0; }
  .legend .lv { font-size:18px; line-height:1.2; }
}
</style>
</head>
<body>
<section id="login" class="login-card hidden">
  <div class="title">输入管理令牌</div>
  <div class="muted" style="margin-bottom:8px">经 pexiov.top 的 Cloudflare 验证进入时不用输令牌；旧端口直连才需 admin_token。</div>
  <div class="row"><input id="tokenInput" type="password" placeholder="admin token" autocomplete="off"><button onclick="login()">进入</button></div>
  <div id="loginErr" class="muted" style="color:var(--danger);margin-top:6px"></div>
</section>

<div id="app" class="shell hidden">
  <aside class="sidebar">
    <div class="brand"><span class="flame"></span>Pexiov</div>
    <button class="nav on" id="tabAnalytics" onclick="switchTab('analytics')">Analytics 概览</button>
    <button class="nav" id="tabFeedback" onclick="switchTab('feedback')">反馈</button>
    <button class="nav" id="tabRoadmap" onclick="switchTab('roadmap')">开发进度</button>
    <button class="nav" id="tabDonations" onclick="switchTab('donations')">捐赠名单</button>
    <button class="nav" id="tabAnnouncements" onclick="switchTab('announcements')">公告</button>
    <button class="nav" id="tabPixshaft" onclick="switchTab('pixshaft')">PixShaft 监控</button>
    <div class="side-foot">本地自建统计 · 无第三方 SDK</div>
  </aside>
  <main>
    <header class="topbar">
      <div class="crumb"><span class="prefix">Pexiov 控制台 / </span><b id="crumbName">Analytics 概览</b></div>
      <div class="row">
        <button class="ghost sm" id="themeBtn" onclick="toggleTheme()">主题</button>
        <button class="ghost sm" onclick="reload()">刷新</button>
        <button class="ghost sm" onclick="logout()">退出</button>
      </div>
    </header>
    <div class="wrap">
      <section id="analyticsView">
        <div class="page-head">
          <div>
            <h2>Analytics <span class="sep">|</span> 概览</h2>
            <div class="muted" id="anRangeText"></div>
          </div>
          <div class="row" id="anRange">
            <button class="ghost sm" data-days="7" onclick="setAnalyticsDays(7)">7 天</button>
            <button class="ghost sm" data-days="14" onclick="setAnalyticsDays(14)">14 天</button>
            <button class="ghost sm" data-days="30" onclick="setAnalyticsDays(30)">30 天</button>
            <button class="ghost sm" data-days="90" onclick="setAnalyticsDays(90)">90 天</button>
          </div>
        </div>
        <div class="grid">
          <div class="card">
            <div class="card-head"><h3>用户活动随时间的变化趋势</h3><span class="muted">活跃设备</span></div>
            <div class="trend">
              <div id="anTrendChart"></div>
              <div id="anTrendLegend" class="legend"></div>
            </div>
          </div>
          <div class="card">
            <div class="card-head"><h3>过去 30 分钟的活跃用户数</h3><span class="live"><i></i>实时</span></div>
            <div id="anRealtime"></div>
          </div>
          <div class="card">
            <div class="card-head"><h3>按应用版本划分的活跃用户</h3><span class="muted" id="anVersionTotal"></span></div>
            <div id="anVersions"></div>
          </div>
          <div class="card">
            <div class="card-head"><h3>事件计数</h3><span class="muted" id="anEventTotal"></span></div>
            <div id="anEvents"></div>
          </div>
          <div class="card">
            <div class="card-head"><h3>属性分布</h3><span class="muted">按事件分类</span></div>
            <div id="anProps"></div>
          </div>
          <div class="card">
            <div class="card-head"><h3>设备与系统</h3><span class="muted" id="anDeviceTotal"></span></div>
            <div id="anDevices"></div>
          </div>
        </div>
      </section>

      <section id="feedbackView" class="hidden">
        <div class="page-head">
          <div><h2>反馈</h2><div class="muted" id="feedbackCount"></div></div>
          <div class="row">
            <select id="statusFilter" onchange="loadFeedback()"><option value="">全部状态</option></select>
          </div>
        </div>
        <div id="feedbackList"></div>
      </section>

      <section id="roadmapView" class="hidden">
        <div class="page-head"><div><h2>开发进度</h2><div class="muted">公开给用户看的条目</div></div></div>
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

      <section id="donationsView" class="hidden">
        <div class="page-head">
          <div><h2>捐赠名单</h2><div class="muted">公开在应用「捐赠支持」页的支持名单 · 匿名不进累计前三</div></div>
        </div>
        <div class="card">
          <div class="title">新增一条</div>
          <div class="grid2">
            <input id="dnNickname" placeholder="昵称（公开显示）">
            <input id="dnAmount" type="number" step="0.01" min="0" placeholder="金额，如 25">
            <input id="dnTime" placeholder="日期，如 2026-12-24（可空=今天）">
            <input id="dnRemark" placeholder="备注（可空，公开显示）">
          </div>
          <label class="row" style="margin-top:8px"><input type="checkbox" id="dnAnonymous" style="width:auto"> 匿名（榜单只显示「匿名」，不进累计前三）</label>
          <div class="row" style="margin-top:8px"><button onclick="addDonation()">添加</button></div>
        </div>
        <div class="card">
          <div class="title">批量上传</div>
          <div class="muted" style="margin-bottom:6px">每行一条，逗号 / Tab 分隔：<code>昵称,金额,日期,备注</code>；昵称写「匿名」即匿名，日期可空。</div>
          <textarea id="dnBulk" placeholder="Tiny,25,2026-12-24,加油&#10;阿黠,28.88,2026-12-23,"></textarea>
          <div class="row" style="margin-top:8px"><button onclick="importDonations()">上传</button><span class="muted" id="dnBulkMsg"></span></div>
        </div>
        <div id="donationsList"></div>
      </section>

      <section id="announcementsView" class="hidden">
        <div class="page-head">
          <div><h2>公告</h2><div class="muted">弹窗发给所有用户 · 同一条公告确认后不再弹出；要再次提醒请新建一条</div></div>
        </div>
        <div class="card">
          <div class="title">新建公告</div>
          <div class="grid2">
            <input id="anTitle" placeholder="公告标题（必填）">
          </div>
          <textarea id="anContent" placeholder="公告正文（可换行）" style="margin-top:8px;min-height:120px"></textarea>
          <label class="row" style="margin-top:8px"><input type="checkbox" id="anEnabled" style="width:auto" checked> 启用（关闭后客户端不再下发这条）</label>
          <div class="row" style="margin-top:8px"><button onclick="addAnnouncement()">发布公告</button><span class="muted" id="anMsg"></span></div>
        </div>
        <div id="announcementsList"></div>
      </section>

      <section id="pixshaftView" class="hidden">
        <div class="page-head">
          <div><h2>PixShaft 监控</h2><div class="muted">上游额度 · 中转计数 · 凭据直连异常检测</div></div>
        </div>
        <div id="pixshaftBody"></div>
      </section>
    </div>
  </main>
</div>

<nav class="bottomnav" id="bottomnav">
  <button class="on" id="bnAnalytics" onclick="switchTab('analytics')">概览</button>
  <button id="bnFeedback" onclick="switchTab('feedback')">反馈</button>
  <button id="bnRoadmap" onclick="switchTab('roadmap')">开发进度</button>
  <button id="bnDonations" onclick="switchTab('donations')">捐赠</button>
  <button id="bnAnnouncements" onclick="switchTab('announcements')">公告</button>
  <button id="bnPixshaft" onclick="switchTab('pixshaft')">API</button>
</nav>

<script>
const STATUS = [
  ['pending','待处理'], ['received','已收到'], ['reviewing','评估中'], ['planned','已排期'],
  ['in_progress','开发中/修复中'], ['done','开发完成'], ['pending_release','开发完成待发版'],
  ['released','已发版'], ['rejected','暂不采纳'], ['duplicate','重复提交']
];
const EVENT_LABELS = {
  app_open: '打开应用',
  search: '搜索',
  detail_view: '查看作品详情',
  bookmark_add: '添加星标',
  bookmark_remove: '移除星标',
  download: '下载作品',
  feedback_submit: '提交反馈'
};
const PROP_LABELS = {
  kind: '类型', type: '搜索方式', sort: '排序', range: '时间范围', count: '数量'
};
const VALUE_LABELS = {
  kind: { illust: '插画', manga: '漫画', ugoira: '动图', novel: '小说', user: '画师' },
  type: { tag: '标签', mixed: '混合', keyword: '关键词' },
  sort: { '0': '热门', '1': '最新', '2': '最早' },
  range: { '0': '全部时间', '1': '最近一周', '2': '最近一月', '3': '最近一年' }
};
function eventLabel(name) { return EVENT_LABELS[name] || name; }
function propLabel(key) { return PROP_LABELS[key] || key; }
function valueLabel(key, value) {
  const map = VALUE_LABELS[key];
  return (map && map[String(value)] !== undefined) ? map[String(value)] : String(value);
}

let token = localStorage.getItem('pexiov_admin_token') || '';
let tab = 'analytics';
let analyticsDays = 30;

// 后台可能挂在子路径下（如 https://pexiov.top/admin/），接口一律走相对路径。
const API_BASE = (() => {
  let p = location.pathname;
  if (!p.endsWith('/')) p += '/';
  return p;
})();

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
  const headers = Object.assign(token ? { 'X-Admin-Token': token } : {}, opts.body ? { 'Content-Type': 'application/json' } : {});
  const res = await fetch(API_BASE + path.replace(/^\//, ''), { method: opts.method || 'GET', headers, body: opts.body ? JSON.stringify(opts.body) : undefined, cache: 'no-store' });
  if (res.status === 401) { showLogin('令牌不对或已失效'); throw new Error('unauthorized'); }
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.error || ('HTTP ' + res.status));
  return data;
}

// ── 主题：跟随系统，可手动切浅色 / 深色 ─────────────────────────────
function systemDark() {
  return window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches;
}
function effectiveDark() {
  const t = localStorage.getItem('pexiov_admin_theme') || 'auto';
  if (t === 'light') return false;
  if (t === 'dark') return true;
  return systemDark();
}
function applyTheme() {
  const t = localStorage.getItem('pexiov_admin_theme') || 'auto';
  if (t === 'auto') document.documentElement.removeAttribute('data-theme');
  else document.documentElement.setAttribute('data-theme', t);
  const btn = document.getElementById('themeBtn');
  if (btn) btn.textContent = effectiveDark() ? '☀ 浅色' : '🌙 深色';
}
function toggleTheme() {
  localStorage.setItem('pexiov_admin_theme', effectiveDark() ? 'light' : 'dark');
  applyTheme();
  if (tab === 'analytics') loadAnalytics();
}
if (window.matchMedia) {
  window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => {
    if ((localStorage.getItem('pexiov_admin_theme') || 'auto') === 'auto') {
      applyTheme();
      if (tab === 'analytics') loadAnalytics();
    }
  });
}
applyTheme();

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
  document.getElementById('app').classList.add('hidden');
  document.getElementById('bottomnav').classList.add('hidden');
  document.getElementById('loginErr').textContent = msg || '';
}

function login() {
  token = document.getElementById('tokenInput').value.trim();
  localStorage.setItem('pexiov_admin_token', token);
  api('/api/ping').then(() => {
    document.getElementById('login').classList.add('hidden');
    document.getElementById('app').classList.remove('hidden');
    document.getElementById('bottomnav').classList.remove('hidden');
    reload();
  }).catch(() => {});
}

function logout() {
  token = ''; localStorage.removeItem('pexiov_admin_token'); showLogin('');
}

const TAB_NAMES = { analytics: 'Analytics 概览', feedback: '反馈', roadmap: '开发进度', donations: '捐赠名单', announcements: '公告', pixshaft: 'PixShaft 监控' };

function switchTab(t) {
  tab = t;
  document.getElementById('tabAnalytics').className = 'nav' + (t === 'analytics' ? ' on' : '');
  document.getElementById('tabFeedback').className = 'nav' + (t === 'feedback' ? ' on' : '');
  document.getElementById('tabRoadmap').className = 'nav' + (t === 'roadmap' ? ' on' : '');
  document.getElementById('tabDonations').className = 'nav' + (t === 'donations' ? ' on' : '');
  document.getElementById('tabAnnouncements').className = 'nav' + (t === 'announcements' ? ' on' : '');
  document.getElementById('tabPixshaft').className = 'nav' + (t === 'pixshaft' ? ' on' : '');
  document.getElementById('bnAnalytics').className = t === 'analytics' ? 'on' : '';
  document.getElementById('bnFeedback').className = t === 'feedback' ? 'on' : '';
  document.getElementById('bnRoadmap').className = t === 'roadmap' ? 'on' : '';
  document.getElementById('bnDonations').className = t === 'donations' ? 'on' : '';
  document.getElementById('bnAnnouncements').className = t === 'announcements' ? 'on' : '';
  document.getElementById('bnPixshaft').className = t === 'pixshaft' ? 'on' : '';
  document.getElementById('analyticsView').classList.toggle('hidden', t !== 'analytics');
  document.getElementById('feedbackView').classList.toggle('hidden', t !== 'feedback');
  document.getElementById('roadmapView').classList.toggle('hidden', t !== 'roadmap');
  document.getElementById('donationsView').classList.toggle('hidden', t !== 'donations');
  document.getElementById('announcementsView').classList.toggle('hidden', t !== 'announcements');
  document.getElementById('pixshaftView').classList.toggle('hidden', t !== 'pixshaft');
  document.getElementById('crumbName').textContent = TAB_NAMES[t] || '';
  reload();
}

function reload() {
  if (tab === 'feedback') loadFeedback();
  else if (tab === 'analytics') loadAnalytics();
  else if (tab === 'pixshaft') loadPixshaft();
  else if (tab === 'donations') loadDonations();
  else if (tab === 'announcements') loadAnnouncements();
  else loadRoadmap();
}

// ── 统计概览（仿 Firebase Analytics Dashboard）──────────────────────

function setAnalyticsDays(d) {
  analyticsDays = d;
  loadAnalytics();
}

function niceStep(max) {
  if (max <= 4) return 1;
  const raw = max / 4;
  const pow = Math.pow(10, Math.floor(Math.log10(raw)));
  const unit = raw / pow;
  const nice = unit <= 1 ? 1 : unit <= 2 ? 2 : unit <= 5 ? 5 : 10;
  return Math.max(1, nice * pow);
}

function cssVar(name, fallback) {
  const v = getComputedStyle(document.documentElement).getPropertyValue(name).trim();
  return v || fallback;
}

function trendSvg(series) {
  const W = 640, H = 200, L = 34, R = 10, T = 12, B = 26;
  const gridColor = cssVar('--grid', '#e0e3e7');
  const textColor = cssVar('--chart-text', '#5f6368');
  const n = series[0].values.length;
  const maxV = Math.max(1, ...series.flatMap((s) => s.values.map((p) => p.v)));
  const step = niceStep(maxV);
  const top = Math.ceil(maxV / step) * step;
  const X = (i) => L + (W - L - R) * (n <= 1 ? 0.5 : i / (n - 1));
  const Y = (v) => T + (H - T - B) * (1 - v / top);
  let out = '';
  for (let v = 0; v <= top + 0.001; v += step) {
    const yy = Y(v).toFixed(1);
    out += `<line x1="${L}" y1="${yy}" x2="${W - R}" y2="${yy}" stroke="${gridColor}" stroke-width="1"/>`;
    out += `<text x="${L - 8}" y="${(Y(v) + 4).toFixed(1)}" fill="${textColor}" font-size="11" text-anchor="end">${Math.round(v)}</text>`;
  }
  const ticks = Math.min(n, 5);
  for (let t = 0; t < ticks; t++) {
    const i = Math.round(t * (n - 1) / Math.max(1, ticks - 1));
    const d = series[0].values[i].day.slice(5);
    const anchor = i === 0 ? 'start' : (i === n - 1 ? 'end' : 'middle');
    out += `<text x="${X(i).toFixed(1)}" y="${H - 8}" fill="${textColor}" font-size="11" text-anchor="${anchor}">${d}</text>`;
  }
  for (const s of series) {
    const pts = s.values.map((p, i) => `${X(i).toFixed(1)},${Y(p.v).toFixed(1)}`).join(' ');
    out += `<polyline fill="none" stroke="${s.color}" stroke-width="2" stroke-linejoin="round" stroke-linecap="round" points="${pts}"/>`;
    const last = s.values[n - 1];
    out += `<circle cx="${X(n - 1).toFixed(1)}" cy="${Y(last.v).toFixed(1)}" r="3.5" fill="${s.color}"><title>${last.day} · ${s.label} ${last.v}</title></circle>`;
  }
  return `<svg viewBox="0 0 ${W} ${H}" style="width:100%;height:auto;display:block">${out}</svg>`;
}

function renderAnalytics(data) {
  [7, 14, 30, 90].forEach((d) => {
    const b = document.querySelector('#anRange button[data-days="' + d + '"]');
    if (b) b.className = d === analyticsDays ? 'sm' : 'ghost sm';
  });
  const first = data.series.length ? data.series[0].day : '';
  const last = data.series.length ? data.series[data.series.length - 1].day : '';
  document.getElementById('anRangeText').textContent =
    '过去 ' + data.range_days + ' 天 · ' + first + ' 至 ' + last +
    (data.last_event_at ? ' · 最近上报 ' + data.last_event_at.replace('T', ' ').replace('Z', '') + ' UTC' : ' · 还没有收到事件');

  // 趋势：1 天 / 7 天 / 30 天滚动活跃设备
  const rolling = data.rolling || [];
  const series = [
    { key: 'mau', label: '30 天活跃', color: cssVar('--s3', '#e871a8'), values: rolling.map((r) => ({ day: r.day, v: r.mau })) },
    { key: 'wau', label: '7 天活跃', color: cssVar('--s2', '#81c995'), values: rolling.map((r) => ({ day: r.day, v: r.wau })) },
    { key: 'dau', label: '1 天活跃', color: cssVar('--s1', '#8ab4f8'), values: rolling.map((r) => ({ day: r.day, v: r.dau })) }
  ];
  document.getElementById('anTrendChart').innerHTML = rolling.length ? trendSvg(series) : '<div class="muted">暂无数据</div>';
  const legend = document.getElementById('anTrendLegend');
  legend.innerHTML = '';
  series.forEach((s) => {
    const lastV = s.values.length ? s.values[s.values.length - 1].v : 0;
    legend.append(el('div', { class: 'li' },
      el('div', { class: 'lk' }, el('span', { class: 'dot', style: 'background:' + s.color }), el('span', { text: s.label })),
      el('div', { class: 'lv', text: String(lastV) })));
  });

  // 实时：过去 30 分钟
  const rt = data.realtime || { active_30m: 0, minutes: [] };
  const rtMax = Math.max(1, ...rt.minutes.map((m) => m.users));
  const rtBox = document.getElementById('anRealtime');
  rtBox.innerHTML = '';
  rtBox.append(el('div', { class: 'big-num', text: String(rt.active_30m) }));
  rtBox.append(el('div', { class: 'muted', text: '过去 30 分钟有事件的设备数' }));
  const bars = el('div', { class: 'rt-bars' });
  rt.minutes.forEach((m) => {
    bars.append(el('span', { class: 'rt-bar', style: 'height:' + Math.round((m.users / rtMax) * 44) + 'px', title: m.minute + ' · ' + m.users + ' 台' }));
  });
  rtBox.append(bars);
  rtBox.append(el('div', { class: 'muted', text: '每分钟活跃设备数' }));

  // 按版本
  const versions = data.versions || [];
  const totalDevices = Math.max(1, data.totals.devices);
  document.getElementById('anVersionTotal').textContent = data.totals.devices + ' 台设备';
  const vBox = document.getElementById('anVersions');
  vBox.innerHTML = '';
  if (!versions.length) vBox.append(el('div', { class: 'muted', text: '暂无数据' }));
  const vMax = Math.max(1, ...versions.map((v) => v.devices));
  versions.forEach((v) => {
    const share = Math.round((v.devices / totalDevices) * 100);
    vBox.append(el('div', { class: 'vrow' },
      el('span', { text: v.version ? 'v' + v.version : '未知版本' }),
      el('span', { class: 'vbar' }, el('i', { style: 'width:' + Math.round((v.devices / vMax) * 100) + '%' })),
      el('span', { class: 'muted', text: v.devices + ' 台 · ' + share + '%' })));
  });

  // 事件计数
  const events = data.top_events || [];
  document.getElementById('anEventTotal').textContent = data.totals.events + ' 次事件';
  const eBox = document.getElementById('anEvents');
  eBox.innerHTML = '';
  if (!events.length) eBox.append(el('div', { class: 'muted', text: '暂无数据' }));
  events.forEach((e) => {
    eBox.append(el('div', { class: 'erow' },
      el('div', {}, el('div', { class: 'ename', text: eventLabel(e.name) }), el('div', { class: 'ecode', text: e.name })),
      el('div', { class: 'enum', text: e.count + ' 次 · ' + e.devices + ' 台设备' })));
  });

  // 属性分布
  const props = data.props || [];
  const pBox = document.getElementById('anProps');
  pBox.innerHTML = '';
  if (!props.length) pBox.append(el('div', { class: 'muted', text: '暂无带属性的事件' }));
  props.forEach((g) => {
    const box = el('div', { class: 'pgroup' },
      el('div', { class: 'pname' }, el('span', { text: eventLabel(g.name) }), el('span', { class: 'ecode', text: ' ' + g.name })));
    g.values.forEach((v) => {
      box.append(el('div', { class: 'prow' },
        el('span', {}, el('span', { class: 'pk', text: propLabel(v.key) + '：' }), el('span', { text: valueLabel(v.key, v.value) + '（' + v.key + '=' + v.value + '）' })),
        el('span', { class: 'muted', text: v.count + ' 次' })));
    });
    pBox.append(box);
  });

  // 设备与系统
  const devices = data.devices || [];
  document.getElementById('anDeviceTotal').textContent = (data.device_count || 0) + ' 台设备上报过';
  const dBox = document.getElementById('anDevices');
  dBox.innerHTML = '';
  if (!devices.length) dBox.append(el('div', { class: 'muted', text: '暂无数据' }));
  const dMax = Math.max(1, ...devices.map((d) => d.devices));
  devices.forEach((d) => {
    dBox.append(el('div', { class: 'vrow' },
      el('span', { text: d.model || '未知机型' }),
      el('span', { class: 'vbar' }, el('i', { style: 'width:' + Math.round((d.devices / dMax) * 100) + '%' })),
      el('span', { class: 'muted', text: d.devices + ' 台' })));
  });
}

async function loadAnalytics() {
  try {
    const data = await api('/api/analytics/overview?days=' + analyticsDays);
    renderAnalytics(data);
  } catch (e) {}
}

// ── PixShaft 监控 ───────────────────────────────────────────────────

function fmtSampleTs(ts) {
  const d = new Date(ts * 1000);
  const p = (n) => String(n).padStart(2, '0');
  return p(d.getMonth() + 1) + '-' + p(d.getDate()) + ' ' + p(d.getHours()) + ':' + p(d.getMinutes());
}

async function loadPixshaft() {
  const box = document.getElementById('pixshaftBody');
  try {
    const d = await api('/api/pixshaft/overview');
    box.innerHTML = '';
    const u = d.usage || {};
    const r = d.relay || {};
    const badge = d.level === 'warn' ? '异常' : (d.level === 'ok' ? '正常' : '未知');
    const monitor = el('div', { class: 'card' },
      el('div', { class: 'card-head' }, el('h3', { text: '凭据直连监测' }), el('span', { class: 'pill' + (d.level === 'warn' ? ' tag-bug' : ''), text: badge })),
      el('div', { class: 'big-num', text: d.per_device == null ? '—' : d.per_device + ' 次/台' }),
      el('div', { text: d.message }),
      el('div', { class: 'muted', text: '今日上游用量增量 ' + (d.today_used_delta == null ? '—' : d.today_used_delta) + ' · 活跃设备 ' + (d.dau == null ? '—' : d.dau) + ' · 旧版中转 data ' + (r.data == null ? '—' : r.data) })
    );
    const quota = el('div', { class: 'card' },
      el('div', { class: 'card-head' }, el('h3', { text: '上游数据额度' })),
      el('div', { class: 'big-num', text: (u.remaining == null ? '—' : u.remaining) + ' / ' + (u.quota == null ? '—' : u.quota) }),
      el('div', { class: 'muted', text: '已用 ' + (u.used == null ? '—' : u.used) + ' · 分钟 ' + (u.minute_used == null ? '—' : u.minute_used) + '/' + (u.minute_limit == null ? '—' : u.minute_limit) + ' · 并发 ' + (u.inflight == null ? '—' : u.inflight) + '/' + (u.concurrency_limit == null ? '—' : u.concurrency_limit) + ' · 周期 ' + (u.period || '—') }),
      d.usage_error ? el('div', { class: 'muted', text: '拉取失败：' + d.usage_error }) : null
    );
    const topGrid = el('div', { class: 'grid' });
    topGrid.append(monitor, quota);
    box.append(topGrid);

    const relayCard = el('div', { class: 'card' },
      el('div', { class: 'card-head' }, el('h3', { text: '中转计数（UTC ' + (r.day || '—') + '）' })),
      el('div', { text: '数据 ' + (r.data == null ? '—' : r.data) + ' · 缓存命中 ' + (r.cache == null ? '—' : r.cache) + ' · 借号 ' + (r.borrow == null ? '—' : r.borrow) + ' · 借号重试 ' + (r.borrow_retry == null ? '—' : r.borrow_retry) + ' · 5xx ' + (r.errors == null ? '—' : r.errors) }),
      el('div', { class: 'muted', text: '新版客户端直连后，这里只剩旧版流量与监控请求' }),
      d.relay_error ? el('div', { class: 'muted', text: '拉取失败：' + d.relay_error }) : null
    );
    const samplesCard = el('div', { class: 'card' }, el('div', { class: 'card-head' }, el('h3', { text: '最近样本' })));
    if (d.samples && d.samples.length) {
      d.samples.slice(-12).reverse().forEach((sp) => {
        samplesCard.append(el('div', { class: 'sample-row' },
          el('span', { class: 'muted', text: fmtSampleTs(sp.ts) }),
          el('span', { text: '上游已用 ' + sp.used }),
          el('span', { class: 'muted', text: '中转 data ' + sp.relay_data + ' · cache ' + sp.relay_cache + ' · borrow ' + sp.relay_borrow })
        ));
      });
    } else {
      samplesCard.append(el('div', { class: 'muted', text: '还没有样本' }));
    }
    const bottomGrid = el('div', { class: 'grid' });
    bottomGrid.append(relayCard, samplesCard);
    box.append(bottomGrid);
  } catch (e) {
    box.textContent = '加载失败：' + e.message;
  }
}

// ── 反馈 ────────────────────────────────────────────────────────────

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
      const card = el('div', { class: 'card' },
        el('div', { class: 'row' },
          el('span', { class: 'pill' + (r.type === 'bug' ? ' tag-bug' : ''), text: r.type === 'bug' ? 'Bug 反馈' : '功能建议' }),
          el('strong', { text: r.id }),
          el('span', { class: 'muted', text: r.created_at.replace('T', ' ').replace('Z', '') }),
          el('span', { class: 'muted', text: (r.app_version ? 'v' + r.app_version : '') + (r.device_model ? ' · ' + r.device_model : '') }),
          el('span', { class: 'muted', text: r.email || '' })
        ),
        r.title ? el('div', { class: 'title', text: r.title }) : null,
        el('pre', { class: 'body', text: r.content })
      );
      const atts = Array.isArray(r.attachments) ? r.attachments : [];
      if (atts.length) {
        const attRow = el('div', { class: 'row', style: 'margin-top:8px' });
        atts.forEach((a, idx) => {
          const kindLabel = a.kind === 'image' ? '图片' : (a.kind === 'archive' ? '压缩包' : '文件');
          const sizeLabel = a.size >= 1024 * 1024 ? (a.size / 1024 / 1024).toFixed(1) + 'MB' : Math.ceil(a.size / 1024) + 'KB';
          attRow.append(el('button', {
            text: '⬇ ' + kindLabel + ' · ' + a.name + ' · ' + sizeLabel,
            onclick: async () => {
              try {
                const res = await fetch(API_BASE + '/api/feedback/attachment?id=' + encodeURIComponent(r.id) + '&index=' + idx, {
                  headers: token ? { 'X-Admin-Token': token } : {}, cache: 'no-store'
                });
                if (res.status === 401) { showLogin('令牌不对或已失效'); return; }
                if (!res.ok) throw new Error('下载失败');
                const blob = await res.blob();
                const url = URL.createObjectURL(blob);
                const link = document.createElement('a');
                link.href = url; link.download = a.name || 'attachment'; link.click();
                URL.revokeObjectURL(url);
              } catch (e) { alert(e.message); }
            }
          }));
        });
        card.append(attRow);
      }
      card.append(el('div', { class: 'row', style: 'margin-top:8px' }, st, note, ver, save, del));
      list.append(card);
    });
  } catch (e) {}
}

// ── 开发进度 ────────────────────────────────────────────────────────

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

// ── 捐赠名单 ────────────────────────────────────────────────────────

async function loadDonations() {
  try {
    const data = await api('/api/donations');
    const list = document.getElementById('donationsList');
    list.innerHTML = '';
    if (!data.records.length) { list.append(el('div', { class: 'card muted', text: '还没有捐赠记录，能公开的名单是空的' })); return; }
    data.records.forEach((r) => {
      const nick = el('input', { value: r.nickname || '', placeholder: '昵称', style: 'flex:1;min-width:120px' });
      const amount = el('input', { value: String(r.amount), type: 'number', step: '0.01', min: '0', placeholder: '金额', style: 'width:100px' });
      const time = el('input', { value: r.time || '', placeholder: '日期', style: 'width:120px' });
      const remark = el('input', { value: r.remark || '', placeholder: '备注', style: 'flex:1;min-width:140px' });
      const anon = el('input', { type: 'checkbox', style: 'width:auto' });
      anon.checked = !!r.anonymous;
      const save = el('button', { text: '保存', onclick: async () => {
        try {
          await api('/api/donations/save', { method: 'POST', body: { id: r.id, nickname: nick.value, amount: parseFloat(amount.value) || 0, time: time.value, remark: remark.value, anonymous: anon.checked } });
          save.textContent = '已保存'; setTimeout(() => save.textContent = '保存', 1200); loadDonations();
        } catch (e) { alert(e.message); }
      }});
      const del = el('button', { class: 'danger', text: '删除', onclick: async () => {
        if (!confirm('删除 #' + r.id + '（' + (r.nickname || '匿名') + ' ' + r.amount + '）？')) return;
        try { await api('/api/donations/delete', { method: 'POST', body: { id: r.id } }); loadDonations(); } catch (e) { alert(e.message); }
      }});
      list.append(el('div', { class: 'card' },
        el('div', { class: 'row' }, el('strong', { text: '#' + r.id }), el('span', { class: 'muted', text: r.created_at.replace('T', ' ').replace('Z', '') })),
        el('div', { class: 'row', style: 'margin-top:8px' }, nick, amount, time),
        el('div', { class: 'row', style: 'margin-top:8px' }, remark),
        el('label', { class: 'row', style: 'margin-top:8px' }, anon, el('span', { class: 'muted', text: '匿名（不进累计前三）' })),
        el('div', { class: 'row', style: 'margin-top:8px' }, save, del)
      ));
    });
  } catch (e) { }
}

async function addDonation() {
  const amount = parseFloat(document.getElementById('dnAmount').value);
  if (!(amount > 0)) { alert('金额要大于 0'); return; }
  try {
    await api('/api/donations/save', { method: 'POST', body: {
      nickname: document.getElementById('dnNickname').value.trim(),
      amount,
      time: document.getElementById('dnTime').value.trim(),
      remark: document.getElementById('dnRemark').value.trim(),
      anonymous: document.getElementById('dnAnonymous').checked,
    } });
    ['dnNickname','dnAmount','dnTime','dnRemark'].forEach((id) => { document.getElementById(id).value = ''; });
    document.getElementById('dnAnonymous').checked = false;
    loadDonations();
  } catch (e) { alert(e.message); }
}

async function importDonations() {
  const raw = document.getElementById('dnBulk').value.trim();
  const msg = document.getElementById('dnBulkMsg');
  if (!raw) { msg.textContent = '先粘贴几行'; return; }
  const rows = raw.split(/\r?\n/).map((line) => line.trim()).filter(Boolean).map((line) => {
    const parts = (line.indexOf('\t') >= 0 ? line.split('\t') : line.split(/[,，]/)).map((x) => x.trim());
    const amount = parseFloat(parts[1]);
    const nickname = parts[0] || '';
    return { nickname, amount, time: parts[2] || '', remark: parts[3] || '', anonymous: nickname === '匿名' || nickname.toLowerCase() === 'anonymous' };
  }).filter((r) => r.amount > 0);
  if (!rows.length) { msg.textContent = '没有能识别的行（每行：昵称,金额,日期,备注）'; return; }
  try {
    const res = await api('/api/donations/import', { method: 'POST', body: { rows } });
    msg.textContent = '已上传 ' + res.added + ' 条';
    document.getElementById('dnBulk').value = '';
    loadDonations();
  } catch (e) { alert(e.message); }
}

// ── 公告 ────────────────────────────────────────────────────────────

async function loadAnnouncements() {
  try {
    const data = await api('/api/announcements');
    const list = document.getElementById('announcementsList');
    list.innerHTML = '';
    if (!data.records.length) { list.append(el('div', { class: 'card muted', text: '还没有公告' })); return; }
    data.records.forEach((r) => {
      const title = el('input', { value: r.title || '', placeholder: '公告标题', style: 'flex:1;min-width:120px' });
      const content = el('textarea', { placeholder: '公告正文（可换行）', style: 'margin-top:8px;min-height:110px' });
      content.value = r.content || '';
      const enabled = el('input', { type: 'checkbox', style: 'width:auto' });
      enabled.checked = !!r.enabled;
      const meta = el('span', { class: 'muted', text: (r.enabled ? '启用中' : '已停用') + ' · 更新于 ' + String(r.updated_at || '').replace('T', ' ').replace('Z', '') });
      const save = el('button', { text: '保存', onclick: async () => {
        try {
          await api('/api/announcements/save', { method: 'POST', body: { id: r.id, title: title.value, content: content.value, enabled: enabled.checked } });
          save.textContent = '已保存'; setTimeout(() => save.textContent = '保存', 1200); loadAnnouncements();
        } catch (e) { alert(e.message); }
      }});
      const del = el('button', { class: 'danger', text: '删除', onclick: async () => {
        if (!confirm('删除公告 ' + r.id + '（' + (r.title || '无标题') + '）？')) return;
        try { await api('/api/announcements/delete', { method: 'POST', body: { id: r.id } }); loadAnnouncements(); } catch (e) { alert(e.message); }
      }});
      list.append(el('div', { class: 'card' },
        el('div', { class: 'row' }, el('strong', { text: r.id }), meta),
        el('div', { class: 'row', style: 'margin-top:8px' }, title),
        el('div', { style: 'margin-top:8px' }, content),
        el('label', { class: 'row', style: 'margin-top:8px' }, enabled, el('span', { class: 'muted', text: '启用（开启后客户端下次启动会弹窗）' })),
        el('div', { class: 'row', style: 'margin-top:8px' }, save, del)
      ));
    });
  } catch (e) { }
}

async function addAnnouncement() {
  const msg = document.getElementById('anMsg');
  const title = document.getElementById('anTitle').value.trim();
  const content = document.getElementById('anContent').value.trim();
  if (!title) { msg.textContent = '标题不能为空'; return; }
  if (!content) { msg.textContent = '正文不能为空'; return; }
  msg.textContent = '';
  try {
    const res = await api('/api/announcements/save', { method: 'POST', body: { title, content, enabled: document.getElementById('anEnabled').checked } });
    document.getElementById('anTitle').value = '';
    document.getElementById('anContent').value = '';
    document.getElementById('anEnabled').checked = true;
    msg.textContent = '已发布 ' + res.id;
    loadAnnouncements();
  } catch (e) { msg.textContent = e.message; }
}

fillSelects();
// 先探一下：经 Cloudflare Access 进来时后端直接放行，不用再输令牌；直连旧端口才回退到令牌登录。
api('/api/ping').then(() => {
  document.getElementById('app').classList.remove('hidden');
  document.getElementById('bottomnav').classList.remove('hidden');
  reload();
}).catch(() => { if (!token) showLogin(''); });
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

    def client_ip(self) -> str:
        """登录失败节流按真实来访者算：经 nginx / Cloudflare 隧道时 client_address 都是 127.0.0.1。"""
        for name in ("CF-Connecting-IP", "X-Real-IP", "X-Forwarded-For"):
            value = self.headers.get(name)
            if value:
                return value.split(",")[0].strip()
        return self.client_address[0]

    def access_verified(self) -> bool:
        """经 Cloudflare Access 进来的请求：边缘已验证身份并注入这两个头。"""
        email = (self.headers.get("Cf-Access-Authenticated-User-Email") or "").strip()
        assertion = (self.headers.get("Cf-Access-Jwt-Assertion") or "").strip()
        return bool(email) and bool(assertion)

    def authorized(self) -> bool:
        # pexiov.top/admin/ 前面有 Cloudflare Access 挡着，不再叠一层令牌；
        # 直连旧端口（23541）时 nginx 会剥掉上面两个头，仍按 X-Admin-Token 校验。
        if self.access_verified():
            return True
        expected = read_token()
        if not expected:
            return False
        given = self.headers.get("X-Admin-Token") or ""
        if not given:
            q = urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query)
            given = (q.get("token") or [""])[-1]
        if given == expected:
            return True
        ip = self.client_ip()
        now = time.time()
        with _lock:
            fails = [t for t in _fails.get(ip, []) if now - t < 600]
            fails.append(now)
            _fails[ip] = fails
        return False

    def too_many_fails(self) -> bool:
        ip = self.client_ip()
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
        if path == "/api/feedback/attachment":
            if not self.authorized():
                self.error(401, "令牌不对")
                return
            self.handle_attachment_download(parsed.query)
            return
        if path == "/api/roadmap":
            if not self.authorized():
                self.error(401, "令牌不对")
                return
            self.handle_roadmap_list()
            return
        if path == "/api/donations":
            if not self.authorized():
                self.error(401, "令牌不对")
                return
            self.handle_donations_list()
            return
        if path == "/api/announcements":
            if not self.authorized():
                self.error(401, "令牌不对")
                return
            self.handle_announcements_list()
            return
        if path == "/api/analytics/overview":
            if not self.authorized():
                self.error(401, "令牌不对")
                return
            self.handle_analytics_overview(parsed.query)
            return
        if path == "/api/pixshaft/overview":
            if not self.authorized():
                self.error(401, "令牌不对")
                return
            self.handle_pixshaft_overview()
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
        if path == "/api/donations/save":
            self.handle_donations_save(data)
            return
        if path == "/api/donations/delete":
            self.handle_donations_delete(data)
            return
        if path == "/api/donations/import":
            self.handle_donations_import(data)
            return
        if path == "/api/announcements/save":
            self.handle_announcements_save(data)
            return
        if path == "/api/announcements/delete":
            self.handle_announcements_delete(data)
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
            try:
                atts = json.loads(item.get("attachments") or "[]")
            except Exception:
                atts = []
            # 存储路径不外露给前端，下载走 /api/feedback/attachment
            item["attachments"] = [
                {
                    "name": str(a.get("name") or ""),
                    "mime": str(a.get("mime") or ""),
                    "kind": str(a.get("kind") or ""),
                    "size": int(a.get("size") or 0),
                }
                for a in atts
                if isinstance(a, dict)
            ]
            records.append(item)
        self.send_json(200, {"records": records})

    def handle_attachment_download(self, query: str) -> None:
        q = urllib.parse.parse_qs(query)
        row_id = (q.get("id") or [""])[-1].strip()
        try:
            index = int((q.get("index") or ["-1"])[-1])
        except ValueError:
            index = -1
        if not row_id or index < 0:
            self.error(400, "缺少附件参数")
            return
        with connect() as conn:
            row = conn.execute("SELECT attachments FROM feedback WHERE id = ?", (row_id,)).fetchone()
        if row is None:
            self.error(404, "找不到这条反馈")
            return
        try:
            atts = json.loads(row["attachments"] or "[]")
        except Exception:
            atts = []
        if index >= len(atts) or not isinstance(atts[index], dict):
            self.error(404, "找不到这个附件")
            return
        item = atts[index]
        stored = str(item.get("stored") or "")
        root = os.path.realpath(ATTACH_DIR)
        target = os.path.realpath(os.path.join(root, stored)) if stored else ""
        if not target or not target.startswith(root + os.sep) or not os.path.isfile(target):
            self.error(404, "附件文件已丢失")
            return
        try:
            with open(target, "rb") as fh:
                body = fh.read()
        except OSError:
            self.error(500, "读取附件失败")
            return
        name = str(item.get("name") or "attachment")
        self.send_response(200)
        self.send_header("Content-Type", "application/octet-stream")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Content-Disposition", "attachment; filename*=UTF-8''" + urllib.parse.quote(name))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def handle_feedback_update(self, data: dict) -> None:
        row_id = str(data.get("id") or "").strip()
        status = str(data.get("status") or "").strip()
        if status not in STATUSES:
            self.error(400, "状态不合法")
            return
        note = str(data.get("note") or "")[:1000]
        version = str(data.get("version") or "").strip()[:40]
        with connect() as conn:
            conn.execute("BEGIN IMMEDIATE")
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
        cleanup_attachments(ATTACH_DIR, row_id)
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

    def handle_donations_list(self) -> None:
        with connect() as conn:
            rows = conn.execute(
                "SELECT * FROM donations ORDER BY COALESCE(NULLIF(time, ''), created_at) DESC, id DESC"
            ).fetchall()
        self.send_json(200, {"records": [dict(r) for r in rows]})

    def handle_donations_save(self, data: dict) -> None:
        row_id = data.get("id")
        nickname = str(data.get("nickname") or "").strip()[:60]
        try:
            amount = float(data.get("amount") or 0)
        except (TypeError, ValueError):
            amount = 0.0
        if not (amount > 0):
            self.error(400, "金额要大于 0")
            return
        time_text = str(data.get("time") or "").strip()[:20] or datetime.now().strftime("%Y-%m-%d")
        remark = str(data.get("remark") or "").strip()[:200]
        anonymous = 1 if data.get("anonymous") or nickname == "匿名" else 0
        stamp = now_iso()
        with connect() as conn:
            if row_id:
                cur = conn.execute(
                    """UPDATE donations SET nickname = ?, amount = ?, time = ?, remark = ?, anonymous = ?, updated_at = ?
                       WHERE id = ?""",
                    (nickname, amount, time_text, remark, anonymous, stamp, int(row_id)),
                )
                if cur.rowcount == 0:
                    self.error(404, "找不到这条捐赠")
                    return
                self.send_json(200, {"ok": True, "id": int(row_id)})
            else:
                cur = conn.execute(
                    """INSERT INTO donations (nickname, amount, time, remark, anonymous, created_at, updated_at)
                       VALUES (?, ?, ?, ?, ?, ?, ?)""",
                    (nickname, amount, time_text, remark, anonymous, stamp, stamp),
                )
                self.send_json(200, {"ok": True, "id": cur.lastrowid})

    def handle_donations_delete(self, data: dict) -> None:
        try:
            row_id = int(data.get("id"))
        except (TypeError, ValueError):
            self.error(400, "缺少 id")
            return
        with connect() as conn:
            cur = conn.execute("DELETE FROM donations WHERE id = ?", (row_id,))
        if cur.rowcount == 0:
            self.error(404, "找不到这条捐赠")
            return
        self.send_json(200, {"ok": True})

    def handle_donations_import(self, data: dict) -> None:
        rows = data.get("rows")
        if not isinstance(rows, list):
            self.error(400, "请求格式不对")
            return
        stamp = now_iso()
        today = datetime.now().strftime("%Y-%m-%d")
        inserted = 0
        with connect() as conn:
            for row in rows[:500]:
                if not isinstance(row, dict):
                    continue
                try:
                    amount = float(row.get("amount") or 0)
                except (TypeError, ValueError):
                    continue
                if not (amount > 0):
                    continue
                nickname = str(row.get("nickname") or "").strip()[:60]
                anonymous = 1 if row.get("anonymous") or nickname == "匿名" else 0
                conn.execute(
                    """INSERT INTO donations (nickname, amount, time, remark, anonymous, created_at, updated_at)
                       VALUES (?, ?, ?, ?, ?, ?, ?)""",
                    (
                        nickname,
                        amount,
                        str(row.get("time") or "").strip()[:20] or today,
                        str(row.get("remark") or "").strip()[:200],
                        anonymous,
                        stamp,
                        stamp,
                    ),
                )
                inserted += 1
        self.send_json(200, {"ok": True, "added": inserted})

    def handle_announcements_list(self) -> None:
        with connect() as conn:
            ensure_announcements_table(conn)
            rows = conn.execute(
                "SELECT * FROM announcements ORDER BY updated_at DESC, created_at DESC"
            ).fetchall()
        self.send_json(200, {"records": [dict(r) for r in rows]})

    def handle_announcements_save(self, data: dict) -> None:
        row_id = str(data.get("id") or "").strip()[:32]
        title = str(data.get("title") or "").strip()[:80]
        content = str(data.get("content") or "").strip()[:2000]
        enabled = 1 if data.get("enabled") else 0
        if not title:
            self.error(400, "标题不能为空")
            return
        if not content:
            self.error(400, "正文不能为空")
            return
        stamp = now_iso()
        with connect() as conn:
            ensure_announcements_table(conn)
            if row_id:
                cur = conn.execute(
                    "UPDATE announcements SET title = ?, content = ?, enabled = ?, updated_at = ? WHERE id = ?",
                    (title, content, enabled, stamp, row_id),
                )
                if cur.rowcount == 0:
                    self.error(404, "找不到这条公告")
                    return
                self.send_json(200, {"ok": True, "id": row_id})
            else:
                new_id = "AN-" + uuid.uuid4().hex[:8].upper()
                conn.execute(
                    "INSERT INTO announcements (id, title, content, enabled, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?)",
                    (new_id, title, content, enabled, stamp, stamp),
                )
                self.send_json(200, {"ok": True, "id": new_id})

    def handle_announcements_delete(self, data: dict) -> None:
        row_id = str(data.get("id") or "").strip()
        if not row_id:
            self.error(400, "缺少 id")
            return
        with connect() as conn:
            ensure_announcements_table(conn)
            cur = conn.execute("DELETE FROM announcements WHERE id = ?", (row_id,))
        if cur.rowcount == 0:
            self.error(404, "找不到这条公告")
            return
        self.send_json(200, {"ok": True})

    def handle_pixshaft_overview(self) -> None:
        try:
            self.send_json(200, _pixshaft_overview())
        except Exception as exc:  # noqa: BLE001
            self.error(500, f"pixshaft overview failed: {exc}"[:200])

    def handle_analytics_overview(self, query: str) -> None:
        q = urllib.parse.parse_qs(query)
        try:
            days = int((q.get("days") or ["7"])[-1])
        except ValueError:
            days = 7
        days = max(1, min(days, 90))
        today = datetime.now(timezone.utc).date()
        today_str = today.strftime("%Y-%m-%d")
        start_str = (today - timedelta(days=days - 1)).strftime("%Y-%m-%d")
        with connect() as conn:
            event_rows = conn.execute(
                """SELECT day, COUNT(*) AS events, COUNT(DISTINCT device_id) AS dau
                   FROM analytics_events WHERE day >= ? AND day <= ? GROUP BY day""",
                (start_str, today_str),
            ).fetchall()
            new_rows = conn.execute(
                """SELECT substr(first_seen, 1, 10) AS day, COUNT(*) AS n
                   FROM analytics_devices WHERE substr(first_seen, 1, 10) >= ? GROUP BY day""",
                (start_str,),
            ).fetchall()
            top_rows = conn.execute(
                """SELECT name, COUNT(*) AS n, COUNT(DISTINCT device_id) AS devices
                   FROM analytics_events WHERE day >= ? AND day <= ?
                   GROUP BY name ORDER BY n DESC LIMIT 15""",
                (start_str, today_str),
            ).fetchall()
            version_rows = conn.execute(
                """SELECT app_version, COUNT(DISTINCT device_id) AS devices, COUNT(*) AS events
                   FROM analytics_events WHERE day >= ? AND day <= ?
                   GROUP BY app_version ORDER BY devices DESC, events DESC LIMIT 12""",
                (start_str, today_str),
            ).fetchall()
            prop_rows = conn.execute(
                """SELECT e.name AS name, je.key AS key, CAST(je.value AS TEXT) AS value, COUNT(*) AS n
                   FROM analytics_events e, json_each(e.props) je
                   WHERE e.day >= ? AND e.day <= ?
                   GROUP BY e.name, je.key, je.value
                   ORDER BY n DESC LIMIT 400""",
                (start_str, today_str),
            ).fetchall()
            totals = conn.execute(
                """SELECT COUNT(*) AS events, COUNT(DISTINCT device_id) AS devices
                   FROM analytics_events WHERE day >= ? AND day <= ?""",
                (start_str, today_str),
            ).fetchone()
            last = conn.execute("SELECT MAX(created_at) AS t FROM analytics_events").fetchone()
            # 滚动活跃（1 天 / 7 天 / 30 天）要往前多取 29 天
            lookback_str = (today - timedelta(days=days - 1 + 29)).strftime("%Y-%m-%d")
            active_rows = conn.execute(
                """SELECT day, device_id FROM analytics_events
                   WHERE day >= ? AND day <= ? GROUP BY day, device_id""",
                (lookback_str, today_str),
            ).fetchall()
            now_ts = int(time.time())
            rt_rows = conn.execute(
                "SELECT device_id, ts FROM analytics_events WHERE ts >= ?",
                (now_ts - 30 * 60,),
            ).fetchall()
            device_rows = conn.execute(
                """SELECT device_model, COUNT(*) AS devices FROM analytics_devices
                   GROUP BY device_model ORDER BY devices DESC LIMIT 8"""
            ).fetchall()
            device_count = conn.execute("SELECT COUNT(*) AS n FROM analytics_devices").fetchone()["n"]
        day_devices: dict[str, set[str]] = {}
        for r in active_rows:
            day_devices.setdefault(r["day"], set()).add(r["device_id"])

        def union_devices(day: date, back: int) -> int:
            seen: set[str] = set()
            for k in range(back):
                seen |= day_devices.get((day - timedelta(days=k)).strftime("%Y-%m-%d"), set())
            return len(seen)

        rolling = []
        for i in range(days):
            d = today - timedelta(days=days - 1 - i)
            rolling.append(
                {
                    "day": d.strftime("%Y-%m-%d"),
                    "dau": union_devices(d, 1),
                    "wau": union_devices(d, 7),
                    "mau": union_devices(d, 30),
                }
            )
        # 过去 30 分钟：总活跃设备 + 每分钟活跃设备
        rt_buckets: dict[int, set[str]] = {}
        rt_active: set[str] = set()
        for r in rt_rows:
            rt_active.add(r["device_id"])
            rt_buckets.setdefault(int(r["ts"]) // 60, set()).add(r["device_id"])
        base_min = now_ts // 60
        rt_minutes = []
        for i in range(29, -1, -1):
            m = base_min - i
            rt_minutes.append(
                {
                    "minute": datetime.fromtimestamp(m * 60, timezone.utc).strftime("%H:%M"),
                    "users": len(rt_buckets.get(m, ())),
                }
            )
        realtime = {"active_30m": len(rt_active), "minutes": rt_minutes}
        by_day = {r["day"]: r for r in event_rows}
        new_by_day = {r["day"]: r["n"] for r in new_rows}
        series = []
        for i in range(days):
            d = (today - timedelta(days=days - 1 - i)).strftime("%Y-%m-%d")
            row = by_day.get(d)
            series.append(
                {
                    "day": d,
                    "dau": int(row["dau"]) if row else 0,
                    "events": int(row["events"]) if row else 0,
                    "new_devices": int(new_by_day.get(d, 0)),
                }
            )
        grouped: dict[str, list[dict]] = {}
        for r in prop_rows:
            grouped.setdefault(r["name"], []).append(
                {"key": r["key"], "value": r["value"], "count": int(r["n"])}
            )
        props = []
        for name, values in grouped.items():
            values.sort(key=lambda v: -v["count"])
            props.append({"name": name, "values": values[:12]})
        props.sort(key=lambda g: -sum(v["count"] for v in g["values"]))
        today_row = series[-1]
        self.send_json(
            200,
            {
                "range_days": days,
                "today": {
                    "day": today_str,
                    "dau": today_row["dau"],
                    "events": today_row["events"],
                    "new_devices": today_row["new_devices"],
                },
                "totals": {"events": int(totals["events"]), "devices": int(totals["devices"])},
                "series": series,
                "rolling": rolling,
                "realtime": realtime,
                "devices": [
                    {"model": r["device_model"], "devices": int(r["devices"])} for r in device_rows
                ],
                "device_count": int(device_count),
                "top_events": [
                    {"name": r["name"], "count": int(r["n"]), "devices": int(r["devices"])}
                    for r in top_rows
                ],
                "versions": [
                    {"version": r["app_version"], "devices": int(r["devices"]), "events": int(r["events"])}
                    for r in version_rows
                ],
                "props": props,
                "last_event_at": last["t"] if last else None,
            },
        )


def _fetch_json(url: str, timeout: float):
    req = urllib.request.Request(url, headers={"Accept": "application/json"})
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return json.loads(resp.read().decode("utf-8"))


def _pixshaft_overview() -> dict:
    """拉 relay 计数与上游额度，存样本并算出「对不上的调用」——可能有人在直接使用凭据。"""
    now = int(time.time())
    relay = None
    relay_error = None
    try:
        relay = _fetch_json(RELAY_STATS_URL, 3)
    except Exception as exc:  # noqa: BLE001
        relay_error = str(exc)[:120]
    with _usage_lock:
        cached = _usage_cache["data"]
        fresh = cached is not None and now - _usage_cache["at"] < USAGE_CACHE_SECONDS
    usage = cached if fresh else None
    usage_error = None
    if usage is None:
        try:
            usage = _fetch_json(RELAY_USAGE_URL, 20)
            with _usage_lock:
                _usage_cache["at"] = now
                _usage_cache["data"] = usage
        except Exception as exc:  # noqa: BLE001
            usage_error = str(exc)[:120]
            usage = cached

    day = datetime.now(timezone.utc).strftime("%Y-%m-%d")
    with connect() as conn:
        conn.execute(
            """CREATE TABLE IF NOT EXISTS pixshaft_usage_samples (
                   ts INTEGER PRIMARY KEY, day TEXT, used INTEGER, remaining INTEGER, quota INTEGER,
                   relay_data INTEGER, relay_borrow INTEGER, relay_cache INTEGER)"""
        )
        last = conn.execute("SELECT * FROM pixshaft_usage_samples ORDER BY ts DESC LIMIT 1").fetchone()
        if usage is not None and usage.get("used") is not None:
            if last is None or now - int(last["ts"]) >= SAMPLE_MIN_INTERVAL:
                conn.execute(
                    "INSERT OR REPLACE INTO pixshaft_usage_samples VALUES (?,?,?,?,?,?,?,?)",
                    (
                        now, day, int(usage.get("used") or 0), int(usage.get("remaining") or 0),
                        int(usage.get("quota") or 0),
                        int((relay or {}).get("data") or 0), int((relay or {}).get("borrow") or 0),
                        int((relay or {}).get("cache") or 0),
                    ),
                )
        rows = conn.execute(
            "SELECT * FROM pixshaft_usage_samples WHERE ts >= ? ORDER BY ts ASC", (now - 86400,)
        ).fetchall()
        today_rows = conn.execute(
            "SELECT * FROM pixshaft_usage_samples WHERE day = ? ORDER BY ts ASC", (day,)
        ).fetchall()

    def gap_between(a, b):
        if a is None or b is None:
            return None
        du = int(b["used"]) - int(a["used"])
        dr = int(b["relay_data"]) - int(a["relay_data"])
        return du - dr

    gap_24h = gap_between(rows[0], rows[-1]) if len(rows) >= 2 else None
    gap_today = gap_between(today_rows[0], today_rows[-1]) if len(today_rows) >= 2 else None
    today_delta = (
        int(today_rows[-1]["used"]) - int(today_rows[0]["used"]) if len(today_rows) >= 2 else None
    )
    # 新版客户端直连 open.pixshaft.com，中转计数不再是全部流量；
    # 改用「今天上游用量增量 ÷ 今天活跃设备数」做异常判断。
    with connect() as conn:
        try:
            dau_row = conn.execute(
                "SELECT COUNT(DISTINCT device_id) AS n FROM analytics_events WHERE day = ?", (day,)
            ).fetchone()
            dau = int(dau_row["n"]) if dau_row else 0
        except sqlite3.Error:
            dau = 0
    per_device = round(today_delta / dau, 1) if (today_delta is not None and dau > 0) else None
    level = "unknown"
    message = "暂无足够样本"
    if usage is None:
        message = "拿不到上游额度（relay 或上游没响应）"
    elif today_delta is None:
        message = "今天还没攒到两条样本，稍后再看"
    elif dau == 0:
        message = f"今天上游用了 {today_delta} 次，但还没有活跃设备统计（analytics 为空）"
    elif per_device is not None and per_device > 120:
        level = "warn"
        message = f"今天上游用了 {today_delta} 次，活跃设备 {dau} 台，人均 {per_device} 次，明显偏高，可能有人在滥用凭据"
    else:
        level = "ok"
        message = f"今天上游用了 {today_delta} 次，活跃设备 {dau} 台，人均 {per_device} 次，未见异常"
    return {
        "ok": True,
        "day": day,
        "usage": usage,
        "usage_error": usage_error,
        "relay": relay,
        "relay_error": relay_error,
        "today_used_delta": today_delta,
        "dau": dau,
        "per_device": per_device,
        "gap_today": gap_today,
        "gap_24h": gap_24h,
        "level": level,
        "message": message,
        "samples": [
            {
                "ts": int(r["ts"]), "used": int(r["used"]), "relay_data": int(r["relay_data"]),
                "relay_borrow": int(r["relay_borrow"]), "relay_cache": int(r["relay_cache"]),
            }
            for r in rows[-120:]
        ],
    }


_lock = __import__("threading").Lock()


def main() -> None:
    server = ThreadingHTTPServer((HOST, PORT), Handler)
    print(f"pexiov feedback admin on {HOST}:{PORT} db={DB_PATH}", flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()
