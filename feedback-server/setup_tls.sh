#!/usr/bin/env bash
# 在 VPS 上生成反馈接口用的自签 CA + 服务器证书（SAN 写死 IP），不改动 nginx 站点。
set -euo pipefail
umask 077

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
