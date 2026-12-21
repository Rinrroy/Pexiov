#!/usr/bin/env bash
# 在 VPS 上生成反馈接口用的自签 CA + 服务器证书（SAN 写死 IP），并挂上 nginx TLS 反代。
set -euo pipefail

DIR=/opt/pexiov-feedback/tls
mkdir -p "$DIR"
cd "$DIR"

if [ ! -f ca.crt ]; then
  openssl genrsa -out ca.key 4096 2>/dev/null
  openssl req -x509 -new -key ca.key -sha256 -days 3650 \
    -subj "/CN=Pexiov Feedback CA" \
    -addext "basicConstraints=critical,CA:TRUE" \
    -addext "keyUsage=critical,keyCertSign,cRLSign" \
    -out ca.crt
fi

if [ ! -f server.crt ]; then
  openssl genrsa -out server.key 2048 2>/dev/null
  openssl req -new -key server.key -subj "/CN=Pexiov Feedback" -out server.csr
  cat > server.ext <<'EOF'
basicConstraints=CA:FALSE
keyUsage=critical,digitalSignature,keyEncipherment
extendedKeyUsage=serverAuth
subjectAltName=IP:103.236.70.241,IP:127.0.0.1
EOF
  openssl x509 -req -in server.csr -CA ca.crt -CAkey ca.key -CAcreateserial \
    -out server.crt -days 3650 -sha256 -extfile server.ext 2>/dev/null
fi

chmod 600 ca.key server.key
chmod 644 ca.crt server.crt
openssl x509 -in server.crt -noout -subject -issuer -dates -ext subjectAltName

cat > /etc/nginx/sites-available/pexiov-feedback-site <<'EOF'
server {
    listen 23533 ssl;
    listen [::]:23533 ssl;
    http2 on;
    server_name _;

    ssl_certificate     /opt/pexiov-feedback/tls/server.crt;
    ssl_certificate_key /opt/pexiov-feedback/tls/server.key;
    ssl_protocols TLSv1.2 TLSv1.3;

    client_max_body_size 32k;

    location /api/feedback {
        proxy_pass http://127.0.0.1:8011;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_read_timeout 20s;
    }

    location / {
        return 404;
    }
}
EOF
ln -sf /etc/nginx/sites-available/pexiov-feedback-site /etc/nginx/sites-enabled/pexiov-feedback-site
nginx -t
systemctl reload nginx
echo "tls ok"
