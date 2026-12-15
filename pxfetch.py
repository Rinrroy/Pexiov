#!/usr/bin/env python3
"""pixiv 排行榜抓取脚本（只依赖标准库）。

用法示例：
  python3 pxfetch.py                          # 抓今日日排行第 1 页
  python3 pxfetch.py --mode weekly --pages 3  # 周排行前 3 页
  python3 pxfetch.py --mode daily --images    # 同时下载缩略图
  python3 pxfetch.py --mode daily --images --size master
  python3 pxfetch.py --no-proxy               # 直连（需要本机 DNS 干净）

代理默认读环境变量 HTTPS_PROXY，否则用 127.0.0.1:7890（FlClash 局域网端口）。
"""

from __future__ import annotations

import argparse
import json
import os
import random
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta, timezone
from pathlib import Path

BASE = "https://www.pixiv.net/ranking.php"
REFERER = "https://www.pixiv.net/"
UA = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
)
MODES = {
    "daily": "日排行",
    "weekly": "周排行",
    "monthly": "月排行",
    "rookie": "新人",
    "original": "原创",
    "male": "男性向",
    "female": "女性向",
    "ai": "AI 生成",
}
TZ = timezone(timedelta(hours=8))
TYPE_NAMES = {"0": "illust", "1": "manga", "2": "novel"}


def build_opener(proxy: str | None) -> urllib.request.OpenerDirector:
    handlers = []
    if proxy:
        handlers.append(
            urllib.request.ProxyHandler({"http": proxy, "https": proxy})
        )
    opener = urllib.request.build_opener(*handlers)
    opener.addheaders = [("User-Agent", UA), ("Referer", REFERER), ("Accept-Language", "ja,en;q=0.8")]
    return opener


def request(opener, url: str, retries: int = 3, timeout: int = 30) -> bytes:
    last = None
    for attempt in range(retries):
        try:
            with opener.open(url, timeout=timeout) as resp:
                return resp.read()
        except (urllib.error.URLError, TimeoutError, ConnectionError) as exc:
            last = exc
            time.sleep(1.5 * (attempt + 1))
    raise RuntimeError(f"请求失败 {url}: {last}")


def fetch_page(opener, mode: str, page: int) -> dict:
    query = urllib.parse.urlencode(
        {"mode": mode, "content": "illust", "p": page, "format": "json"}
    )
    raw = request(opener, f"{BASE}?{query}")
    return json.loads(raw)


def normalize(item: dict) -> dict:
    return {
        "rank": item.get("rank"),
        "illust_id": item.get("illust_id"),
        "title": item.get("title"),
        "user_name": item.get("user_name"),
        "user_id": item.get("user_id"),
        "type": TYPE_NAMES.get(str(item.get("illust_type")), item.get("illust_type")),
        "tags": item.get("tags") or [],
        "width": item.get("width"),
        "height": item.get("height"),
        "page_count": item.get("illust_page_count"),
        "view_count": item.get("view_count"),
        "bookmark_count": item.get("bookmark_count"),
        "date": item.get("date"),
        "thumb_url": item.get("url"),
    }


def image_url(item: dict, size: str) -> str | None:
    thumb = item.get("thumb_url")
    if not thumb:
        return None
    if size == "thumb":
        return thumb
    # 去掉 /c/480x960 这类裁剪段，得到 1200px 的 master 图
    parts = thumb.split("/")
    if len(parts) > 4 and parts[3] == "c" and "x" in parts[4]:
        return "/".join(parts[:3] + parts[5:])
    return thumb


def download(opener, url: str, dest: Path) -> str:
    if dest.exists() and dest.stat().st_size > 1024:
        return "skip"
    dest.parent.mkdir(parents=True, exist_ok=True)
    data = request(opener, url, retries=2)
    tmp = dest.with_suffix(dest.suffix + ".part")
    tmp.write_bytes(data)
    tmp.replace(dest)
    return "ok"


def main() -> int:
    parser = argparse.ArgumentParser(description="pixiv 排行榜抓取")
    parser.add_argument("--mode", default="daily", choices=sorted(MODES), help="榜单类型")
    parser.add_argument("--pages", type=int, default=1, help="抓取页数（每页 50 条）")
    parser.add_argument("--start-page", type=int, default=1, help="起始页")
    parser.add_argument("--out", default="data", help="输出目录")
    parser.add_argument("--images", action="store_true", help="下载图片")
    parser.add_argument("--size", default="thumb", choices=["thumb", "master"], help="图片尺寸")
    parser.add_argument("--workers", type=int, default=3, help="下载并发")
    parser.add_argument("--delay", type=float, default=0.8, help="每页请求间隔秒")
    parser.add_argument("--proxy", default=os.environ.get("HTTPS_PROXY") or "http://127.0.0.1:7890")
    parser.add_argument("--no-proxy", action="store_true", help="不走代理")
    args = parser.parse_args()

    proxy = None if args.no_proxy else args.proxy
    opener = build_opener(proxy)
    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)

    all_items: list[dict] = []
    meta: dict = {}
    for page in range(args.start_page, args.start_page + args.pages):
        payload = fetch_page(opener, args.mode, page)
        items = [normalize(x) for x in payload.get("contents", [])]
        if not meta:
            meta = {
                "mode": args.mode,
                "mode_name": MODES.get(args.mode),
                "rank_dates": payload.get("rank_dates"),
                "next_date": payload.get("next_date"),
                "prev_date": payload.get("prev_date"),
                "fetched_at": datetime.now(TZ).isoformat(timespec="seconds"),
            }
        all_items.extend(items)
        print(f"[page {page}] {len(items)} 条", file=sys.stderr)
        if args.images and items:
            wanted = []
            for it in items:
                url = image_url(it, args.size)
                if not url:
                    continue
                name = f"{it['rank']:03d}_{it['illust_id']}_p0.jpg"
                wanted.append((url, out_dir / "images" / args.mode / name))
            with ThreadPoolExecutor(max_workers=max(1, args.workers)) as pool:
                futures = [pool.submit(download, opener, u, d) for u, d in wanted]
                ok = sum(1 for f in futures if f.result() == "ok")
            print(f"[page {page}] 图片 新增 {ok} / 共 {len(wanted)}", file=sys.stderr)
        if page != args.start_page + args.pages - 1:
            time.sleep(args.delay + random.random() * 0.4)

    stamp = datetime.now(TZ).strftime("%Y%m%d")
    json_path = out_dir / f"ranking_{args.mode}_{stamp}.json"
    json_path.write_text(
        json.dumps({"meta": meta, "items": all_items}, ensure_ascii=False, indent=2),
        encoding="utf-8",
    )
    print(f"共 {len(all_items)} 条 -> {json_path}")
    for it in all_items[:5]:
        print(f"  #{it['rank']:>3} {it['title'][:36]} ({it['illust_id']})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
