#!/usr/bin/env python3
"""VPS 上一次性配置：给 pexiov-site 的 nginx server 块加 /api/feedback 反代（幂等）。"""

from pathlib import Path

path = Path("/etc/nginx/sites-available/pexiov-site")
text = path.read_text(encoding="utf-8")
if "location /api/feedback" in text:
    print("nginx already patched")
else:
    block = (
        "    # 应用内反馈 / 开发进度 API（/opt/pexiov-feedback，systemd 服务 pexiov-feedback）\n"
        "    location /api/feedback {\n"
        "        proxy_pass http://127.0.0.1:8011;\n"
        "        proxy_http_version 1.1;\n"
        "        proxy_set_header Host $host;\n"
        "        proxy_set_header X-Real-IP $remote_addr;\n"
        "        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;\n"
        "        proxy_read_timeout 20s;\n"
        "        client_max_body_size 32k;\n"
        "    }\n\n"
    )
    anchor = "    location / {\n"
    assert anchor in text, "anchor not found"
    text = text.replace(anchor, block + anchor, 1)
    path.write_text(text, encoding="utf-8")
    print("nginx patched")
