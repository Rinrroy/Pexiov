#!/usr/bin/env python3
"""历史脚本：给旧 pexiov-feedback-site（23533 ssl，已停用）加 /api/pixshaft/ 反代；现在由 pexiov-site 的 /api/pixshaft/ 提供。"""

from pathlib import Path

PATH = Path("/etc/nginx/sites-available/pexiov-feedback-site")
ZONE = "$binary_remote_addr zone=pexiov_pixshaft:10m rate=60r/m;"

BLOCK = """    # PixShaft 中转（/opt/pexiov-pixshaft，systemd 服务 pexiov-pixshaft）
    location /api/pixshaft/ {
        limit_req zone=pexiov_pixshaft burst=20 nodelay;
        limit_req_status 429;
        client_max_body_size 16k;
        proxy_pass http://127.0.0.1:8014/;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_read_timeout 30s;
        proxy_send_timeout 30s;
        access_log off;
    }

"""


def main() -> None:
    text = PATH.read_text(encoding="utf-8")
    changed = False
    if "zone=pexiov_pixshaft" not in text:
        text = "limit_req_zone " + ZONE + "\n\n" + text
        changed = True
    if "location /api/pixshaft/" not in text:
        anchor = "    location / {\n"
        assert anchor in text, "anchor not found"
        text = text.replace(anchor, BLOCK + anchor, 1)
        changed = True
    if changed:
        PATH.write_text(text, encoding="utf-8")
        print("nginx patched")
    else:
        print("nginx already patched")


if __name__ == "__main__":
    main()
