#!/usr/bin/env bash
# 历史脚本：在 VPS 上配置反馈管理后台 systemd 服务 + 旧 23541 TLS 反代（现已停用，管理后台经 pexiov.top/admin/ 访问）。
set -euo pipefail

TOKEN_FILE=/opt/pexiov-feedback/admin_token
if [ ! -s "$TOKEN_FILE" ]; then
  python3 -c "import secrets; print(secrets.token_hex(16))" > "$TOKEN_FILE"
  chmod 600 "$TOKEN_FILE"
  chown nobody:nogroup "$TOKEN_FILE"
fi

cat > /etc/systemd/system/pexiov-feedback-admin.service <<'EOF'
[Unit]
Description=Pexiov feedback admin web panel (127.0.0.1:8012)
After=network.target

[Service]
ExecStart=/usr/bin/python3 /opt/pexiov-feedback/admin_server.py
WorkingDirectory=/opt/pexiov-feedback
Restart=always
RestartSec=3
User=nobody
Group=nogroup
NoNewPrivileges=true
ProtectSystem=strict
ProtectHome=true
PrivateTmp=true
ReadWritePaths=/opt/pexiov-feedback

[Install]
WantedBy=multi-user.target
EOF

cat > /etc/nginx/sites-available/pexiov-feedback-admin <<'EOF'
server {
    listen 23541 ssl;
    listen [::]:23541 ssl;
    http2 on;
    server_name _;

    ssl_certificate     /opt/pexiov-feedback/tls/server.crt;
    ssl_certificate_key /opt/pexiov-feedback/tls/server.key;
    ssl_protocols TLSv1.2 TLSv1.3;

    client_max_body_size 64k;

    location / {
        proxy_pass http://127.0.0.1:8012;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_read_timeout 20s;
    }
}
EOF
ln -sf /etc/nginx/sites-available/pexiov-feedback-admin /etc/nginx/sites-enabled/pexiov-feedback-admin

systemctl daemon-reload
systemctl enable --now pexiov-feedback-admin
systemctl restart pexiov-feedback-admin
nginx -t
systemctl reload nginx
sleep 1
systemctl is-active pexiov-feedback-admin
ss -lntp | grep -E ':(8012|23541) ' | head -4
echo "admin ok"
