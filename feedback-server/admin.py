#!/usr/bin/env python3
"""Pexiov 反馈管理（SSH 上跑，不开公网口）。

示例：
  python3 admin.py list                      查看最近反馈
  python3 admin.py list --status pending     只看待处理的
  python3 admin.py show PX-3F9A2C1B          看一条详情（含设备与邮箱）
  python3 admin.py set PX-3F9A2C1B --status reviewing
  python3 admin.py set PX-3F9A2C1B --status pending_release --version 1.6.121 --note "下个版本修好"
  python3 admin.py delete PX-3F9A2C1B        硬删除一条反馈
  python3 admin.py roadmap list
  python3 admin.py roadmap add --type feature --title "夜间模式" --summary "..." --status planned
  python3 admin.py roadmap set RM-XXXXXXXX --status released --version 1.6.121
  python3 admin.py roadmap delete RM-XXXXXXXX
  python3 admin.py promote PX-3F9A2C1B --summary "公开摘要"   # 把一条反馈转成开发进度条目
  python3 admin.py donations list             捐赠名单
  python3 admin.py donations add --nickname Tiny --amount 25 --time 2026-12-23 --remark "加油"
  python3 admin.py donations set 1 --amount 30 --anonymous 1
  python3 admin.py donations delete 1
"""

from __future__ import annotations

import argparse
import json
import os
import shutil
import sqlite3
import sys
import uuid
from contextlib import closing, contextmanager
from datetime import datetime, timezone
from typing import Iterator

DB_PATH = os.environ.get("PEXIOV_FEEDBACK_DB", "/opt/pexiov-feedback/feedback.db")
ATTACH_DIR = os.environ.get(
    "PEXIOV_FEEDBACK_ATTACH_DIR",
    os.path.join(os.path.dirname(DB_PATH), "attachments"),
)

STATUSES = [
    "pending", "received", "reviewing", "planned", "in_progress",
    "done", "pending_release", "released", "rejected", "duplicate",
]
STATUS_LABELS = {
    "pending": "待处理", "received": "已收到", "reviewing": "评估中", "planned": "已排期",
    "in_progress": "开发中", "done": "开发完成", "pending_release": "开发完成待发版",
    "released": "已发版", "rejected": "暂不采纳", "duplicate": "重复提交",
}
KINDS = ("bug", "feature")


def now_iso() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


@contextmanager
def connect() -> Iterator[sqlite3.Connection]:
    with closing(sqlite3.connect(DB_PATH, timeout=8)) as conn, conn:
        conn.row_factory = sqlite3.Row
        yield conn


def new_id(prefix: str) -> str:
    return prefix + uuid.uuid4().hex[:8].upper()


def die(msg: str) -> None:
    print(msg, file=sys.stderr)
    sys.exit(1)


def print_feedback_row(r: sqlite3.Row) -> None:
    label = STATUS_LABELS.get(r["status"], r["status"])
    if r["status"] == "in_progress" and r["type"] == "bug":
        label = "修复中"
    print(
        f'{r["id"]}  [{r["type"]}]  {label}  {r["created_at"]}  '
        f'{r["device_model"] or "-"}  {r["app_version"] or "-"}  {r["email"] or "-"}'
    )
    print(f'    标题: {r["title"] or "（无）"}')
    print(f'    内容: {r["content"]}')
    if r["status_note"]:
        print(f'    回复: {r["status_note"]}')
    if r["version"]:
        print(f'    版本: {r["version"]}')


def cmd_list(args: argparse.Namespace) -> None:
    sql = "SELECT * FROM feedback"
    params: list = []
    if args.status:
        if args.status not in STATUSES:
            die("状态只能是：" + " / ".join(STATUSES))
        sql += " WHERE status = ?"
        params.append(args.status)
    sql += " ORDER BY created_at DESC LIMIT ?"
    params.append(args.limit)
    with connect() as conn:
        rows = conn.execute(sql, params).fetchall()
    if not rows:
        print("（没有反馈）")
        return
    for r in rows:
        print_feedback_row(r)
        print()


def cmd_show(args: argparse.Namespace) -> None:
    with connect() as conn:
        row = conn.execute("SELECT * FROM feedback WHERE id = ?", (args.id,)).fetchone()
        columns = {item[1] for item in conn.execute("PRAGMA table_info(feedback)").fetchall()}
    if row is None:
        die("找不到这条反馈")
    print_feedback_row(row)
    if "attachments" in columns:
        try:
            attachments = json.loads(row["attachments"] or "[]")
        except Exception:
            attachments = []
        if attachments:
            print("    附件:")
            for index, item in enumerate(attachments):
                print(
                    f'      [{index}] {item.get("name") or "attachment"} '
                    f'({item.get("kind") or "file"}, {item.get("size") or 0} bytes) '
                    f'→ {item.get("stored") or ""}'
                )
    print(f'    设备: {row["device_id"]}  {row["platform"]} {row["os_version"]}  {row["locale"]}')
    print(f'    更新: {row["updated_at"]}')
    try:
        timeline = json.loads(row["timeline"] or "[]")
    except Exception:
        timeline = []
    for entry in timeline:
        print(f'    经过: {entry.get("at")}  {entry.get("status")}  {entry.get("version") or ""}  {entry.get("note") or ""}')


def cmd_set(args: argparse.Namespace) -> None:
    if args.status and args.status not in STATUSES:
        die("状态只能是：" + " / ".join(STATUSES))
    with connect() as conn:
        conn.execute("BEGIN IMMEDIATE")
        row = conn.execute("SELECT * FROM feedback WHERE id = ?", (args.id,)).fetchone()
        if row is None:
            die("找不到这条反馈")
        status = args.status or row["status"]
        note = args.note if args.note is not None else row["status_note"]
        version = args.version if args.version is not None else row["version"]
        timeline = json.loads(row["timeline"] or "[]")
        timeline.append({"status": status, "note": note, "version": version, "at": now_iso()})
        conn.execute(
            "UPDATE feedback SET status = ?, status_note = ?, version = ?, timeline = ?, updated_at = ? WHERE id = ?",
            (status, note, version, json.dumps(timeline, ensure_ascii=False), now_iso(), args.id),
        )
    print(f"已更新 {args.id} → {status} {('· ' + note) if note else ''}")


def cmd_delete(args: argparse.Namespace) -> None:
    with connect() as conn:
        cur = conn.execute("DELETE FROM feedback WHERE id = ?", (args.id,))
    if cur.rowcount == 0:
        die("找不到这条反馈")
    folder = os.path.join(ATTACH_DIR, args.id)
    if os.path.isdir(folder):
        shutil.rmtree(folder)
    print(f"已删除 {args.id}")


def cmd_promote(args: argparse.Namespace) -> None:
    with connect() as conn:
        row = conn.execute("SELECT * FROM feedback WHERE id = ?", (args.id,)).fetchone()
        if row is None:
            die("找不到这条反馈")
        title = args.title or row["title"] or row["content"][:24]
        summary = args.summary or row["content"]
        kind = args.type or row["type"]
        status = args.status or "planned"
        if status not in STATUSES:
            die("状态只能是：" + " / ".join(STATUSES))
        stamp = now_iso()
        rid = new_id("RM-")
        conn.execute(
            """INSERT INTO roadmap (id, type, title, summary, status, status_note, version, created_at, updated_at)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""",
            (rid, kind, title, summary, status, args.note or "", args.version or "", stamp, stamp),
        )
    print(f"已从 {args.id} 生成开发进度 {rid}（{kind} · {status}）")


def cmd_roadmap_list(args: argparse.Namespace) -> None:
    with connect() as conn:
        rows = conn.execute("SELECT * FROM roadmap ORDER BY updated_at DESC").fetchall()
    if not rows:
        print("（没有开发进度条目）")
        return
    for r in rows:
        print(f'{r["id"]}  [{r["type"]}]  {STATUS_LABELS.get(r["status"], r["status"])}  {r["updated_at"]}  v{r["version"] or "-"}')
        print(f'    {r["title"]}  —  {r["summary"]}')
        if r["status_note"]:
            print(f'    回复: {r["status_note"]}')


def cmd_roadmap_add(args: argparse.Namespace) -> None:
    if args.type not in KINDS:
        die("类型只能是 bug / feature")
    if args.status not in STATUSES:
        die("状态只能是：" + " / ".join(STATUSES))
    stamp = now_iso()
    rid = new_id("RM-")
    with connect() as conn:
        conn.execute(
            """INSERT INTO roadmap (id, type, title, summary, status, status_note, version, created_at, updated_at)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""",
            (rid, args.type, args.title, args.summary or "", args.status, args.note or "", args.version or "", stamp, stamp),
        )
    print(f"已添加开发进度 {rid}")


def cmd_roadmap_set(args: argparse.Namespace) -> None:
    with connect() as conn:
        row = conn.execute("SELECT * FROM roadmap WHERE id = ?", (args.id,)).fetchone()
        if row is None:
            die("找不到这条开发进度")
        status = args.status or row["status"]
        if status not in STATUSES:
            die("状态只能是：" + " / ".join(STATUSES))
        conn.execute(
            """UPDATE roadmap SET type = ?, title = ?, summary = ?, status = ?, status_note = ?, version = ?, updated_at = ?
               WHERE id = ?""",
            (
                args.type or row["type"],
                args.title if args.title is not None else row["title"],
                args.summary if args.summary is not None else row["summary"],
                status,
                args.note if args.note is not None else row["status_note"],
                args.version if args.version is not None else row["version"],
                now_iso(),
                args.id,
            ),
        )
    print(f"已更新 {args.id}")


def cmd_roadmap_delete(args: argparse.Namespace) -> None:
    with connect() as conn:
        cur = conn.execute("DELETE FROM roadmap WHERE id = ?", (args.id,))
    if cur.rowcount == 0:
        die("找不到这条开发进度")
    print(f"已删除 {args.id}")


def cmd_donations_list(args: argparse.Namespace) -> None:
    with connect() as conn:
        rows = conn.execute(
            "SELECT * FROM donations ORDER BY COALESCE(NULLIF(time, ''), created_at) DESC, id DESC LIMIT ?",
            (args.limit,),
        ).fetchall()
    for r in rows:
        anon = " [匿名]" if r["anonymous"] else ""
        print(f"#{r['id']}  ¥{r['amount']:.2f}  {r['nickname']}{anon}  {r['time']}  {r['remark']}")
    if not rows:
        print("还没有捐赠记录")


def cmd_donations_add(args: argparse.Namespace) -> None:
    stamp = now_iso()
    time_text = args.time or datetime.now().strftime("%Y-%m-%d")
    with connect() as conn:
        cur = conn.execute(
            """INSERT INTO donations (nickname, amount, time, remark, anonymous, created_at, updated_at)
               VALUES (?, ?, ?, ?, ?, ?, ?)""",
            (args.nickname or "", float(args.amount), time_text, args.remark or "", 1 if args.anonymous else 0, stamp, stamp),
        )
        row_id = cur.lastrowid
    print(f"已添加捐赠 #{row_id}")


def cmd_donations_set(args: argparse.Namespace) -> None:
    with connect() as conn:
        row = conn.execute("SELECT * FROM donations WHERE id = ?", (args.id,)).fetchone()
        if row is None:
            die("找不到这条捐赠")
        conn.execute(
            """UPDATE donations SET nickname = ?, amount = ?, time = ?, remark = ?, anonymous = ?, updated_at = ?
               WHERE id = ?""",
            (
                args.nickname if args.nickname is not None else row["nickname"],
                float(args.amount) if args.amount is not None else row["amount"],
                args.time if args.time is not None else row["time"],
                args.remark if args.remark is not None else row["remark"],
                (1 if args.anonymous else 0) if args.anonymous is not None else row["anonymous"],
                now_iso(),
                args.id,
            ),
        )
    print(f"已更新捐赠 #{args.id}")


def cmd_donations_delete(args: argparse.Namespace) -> None:
    with connect() as conn:
        cur = conn.execute("DELETE FROM donations WHERE id = ?", (args.id,))
    if cur.rowcount == 0:
        die("找不到这条捐赠")
    print(f"已删除捐赠 #{args.id}")


def main() -> None:
    if not os.path.exists(DB_PATH):
        die(f"数据库不存在：{DB_PATH}（先启动 server.py 建库）")
    parser = argparse.ArgumentParser(description="Pexiov 反馈管理")
    sub = parser.add_subparsers(dest="cmd", required=True)

    p = sub.add_parser("list", help="列出反馈")
    p.add_argument("--status", help="按状态过滤")
    p.add_argument("--limit", type=int, default=20)
    p.set_defaults(func=cmd_list)

    p = sub.add_parser("show", help="查看一条反馈")
    p.add_argument("id")
    p.set_defaults(func=cmd_show)

    p = sub.add_parser("set", help="更新一条反馈的状态/回复/版本")
    p.add_argument("id")
    p.add_argument("--status")
    p.add_argument("--note")
    p.add_argument("--version")
    p.set_defaults(func=cmd_set)

    p = sub.add_parser("delete", help="删除一条反馈")
    p.add_argument("id")
    p.set_defaults(func=cmd_delete)

    p = sub.add_parser("promote", help="把反馈转成开发进度条目")
    p.add_argument("id")
    p.add_argument("--title")
    p.add_argument("--summary")
    p.add_argument("--type")
    p.add_argument("--status")
    p.add_argument("--note")
    p.add_argument("--version")
    p.set_defaults(func=cmd_promote)

    rm = sub.add_parser("roadmap", help="开发进度管理")
    rsub = rm.add_subparsers(dest="rcmd", required=True)
    p = rsub.add_parser("list")
    p.set_defaults(func=cmd_roadmap_list)
    p = rsub.add_parser("add")
    p.add_argument("--type", default="feature")
    p.add_argument("--title", required=True)
    p.add_argument("--summary")
    p.add_argument("--status", default="planned")
    p.add_argument("--note")
    p.add_argument("--version")
    p.set_defaults(func=cmd_roadmap_add)
    p = rsub.add_parser("set")
    p.add_argument("id")
    p.add_argument("--type")
    p.add_argument("--title")
    p.add_argument("--summary")
    p.add_argument("--status")
    p.add_argument("--note")
    p.add_argument("--version")
    p.set_defaults(func=cmd_roadmap_set)
    p = rsub.add_parser("delete")
    p.add_argument("id")
    p.set_defaults(func=cmd_roadmap_delete)

    dn = sub.add_parser("donations", help="捐赠名单管理")
    dsub = dn.add_subparsers(dest="dcmd", required=True)
    p = dsub.add_parser("list")
    p.add_argument("--limit", type=int, default=30)
    p.set_defaults(func=cmd_donations_list)
    p = dsub.add_parser("add")
    p.add_argument("--nickname", default="")
    p.add_argument("--amount", type=float, required=True)
    p.add_argument("--time")
    p.add_argument("--remark")
    p.add_argument("--anonymous", action="store_true")
    p.set_defaults(func=cmd_donations_add)
    p = dsub.add_parser("set")
    p.add_argument("id", type=int)
    p.add_argument("--nickname")
    p.add_argument("--amount", type=float)
    p.add_argument("--time")
    p.add_argument("--remark")
    p.add_argument("--anonymous", action=argparse.BooleanOptionalAction)
    p.set_defaults(func=cmd_donations_set)
    p = dsub.add_parser("delete")
    p.add_argument("id", type=int)
    p.set_defaults(func=cmd_donations_delete)

    args = parser.parse_args()
    args.func(args)


if __name__ == "__main__":
    main()
