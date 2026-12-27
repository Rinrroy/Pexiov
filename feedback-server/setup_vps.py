#!/usr/bin/env python3
"""为域名站点或独立 TLS 站点安装反馈反代，保留已有业务路由。"""

import argparse
from pathlib import Path

ZONES = """limit_req_zone $binary_remote_addr zone=pexiov_feedback_rate:10m rate=2r/s;
limit_conn_zone $binary_remote_addr zone=pexiov_feedback_ip:10m;
limit_conn_zone $server_addr zone=pexiov_feedback_host:1m;
"""
LIMITS = """        limit_req zone=pexiov_feedback_rate burst=10 nodelay;
        limit_conn pexiov_feedback_ip 3;
        limit_conn pexiov_feedback_host 12;
        limit_req_status 429;
        limit_conn_status 429;
"""
PROXY = """        proxy_pass http://127.0.0.1:8011;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_read_timeout 60s;
"""
TLS_SITE = """server {
    listen 23533 ssl;
    listen [::]:23533 ssl;
    http2 on;
    server_name _;
    ssl_certificate     /opt/pexiov-feedback/tls/server.crt;
    ssl_certificate_key /opt/pexiov-feedback/tls/server.key;
    ssl_protocols TLSv1.2 TLSv1.3;

    location / {
        return 404;
    }
}
"""


def configure(text, tls):
    anchor = "    location / {\n"
    if text.count(anchor) != 1:
        raise ValueError("无法唯一定位默认路由，请手动合并配置")
    routes = ["feedback"]
    if tls:
        routes.extend(["analytics", "announcements", "donations"])
    for route in routes:
        header = f"    location /api/{route} {{\n"
        if header not in text:
            if f"/api/{route}" in text:
                raise ValueError(f"已有自定义 {route} 路由，请手动合并配置")
            size = "        client_max_body_size 32m;\n" if route == "feedback" else ""
            text = text.replace(anchor, header + size + PROXY + "    }\n\n" + anchor)
        if route == "feedback":
            if text.count(header) != 1:
                raise ValueError("反馈路由不唯一")
            if header + LIMITS not in text:
                text = text.replace(header, header + LIMITS)
    return text


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--tls", action="store_true", help="配置独立的 23533 TLS 站点")
    args = parser.parse_args()
    name = "pexiov-feedback-site" if args.tls else "pexiov-site"
    path = Path("/etc/nginx/sites-available") / name
    old = TLS_SITE if args.tls and not path.exists() else path.read_text(encoding="utf-8")
    updated = configure(old, args.tls)
    zones = Path("/etc/nginx/conf.d/pexiov-feedback-limits.conf")
    if zones.exists() and zones.read_text(encoding="utf-8") != ZONES:
        raise ValueError(f"请先核对自定义限流配置：{zones}")
    if not zones.exists():
        zones.write_text(ZONES, encoding="utf-8")
    if updated != old:
        path.write_text(updated, encoding="utf-8")
    print(f"已配置 {name}，请执行 nginx -t 后再重载")


if __name__ == "__main__":
    main()
