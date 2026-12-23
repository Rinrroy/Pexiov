# pexiov-pixshaft-relay

Pexiov 的 PixShaft 中转服务：开发者凭据只放在 VPS 上，客户端不持有。

- 地址：`https://103.236.70.241:23533/api/pixshaft/`（与反馈接口同一张自签 CA，客户端已信任）
- 进程：`relay.py`，仅监听 `127.0.0.1:8014`，由 nginx 23533 的 `/api/pixshaft/` 反代
- 凭据：`/opt/pexiov-pixshaft/env`（root 600，systemd `EnvironmentFile` 注入，进程用户 `nobody` 读不到文件）
  ```
  PIXSHAFT_CLIENT_ID=...
  PIXSHAFT_CLIENT_SECRET=...
  ```
- 服务：`pexiov-pixshaft.service`（`User=nobody` + `ProtectSystem=strict` 等加固）

## 放行的接口

| 客户端路径（/api/pixshaft 之后） | 上游 | 认证 |
| --- | --- | --- |
| `POST /v1/borrow/token`、`POST /v1/borrow/session`、`POST /v1/borrow/logout` | `https://pixshaft.com` | 客户端 Basic 一律丢弃，换成服务端真实 Basic |
| `GET/POST /v1/account/online`、`/v1/account/nana7mi/quota`、`/v1/account/nana7mi/invalid` | `https://pixshaft.com` | Basic 同上；Bearer（借号令牌）原样转发 |
| `GET /v1/rankings`、`GET /v1/rankings/<21 个榜单>`、`GET /v1/usage`、`GET /v1/search/works`、`GET /v1/search/artists`、`GET /v1/corpus/works`、`GET /v1/corpus/topic-authors`、`POST /v1/corpus/topic-updates` | `https://open.pixshaft.com` | 服务端 `client_credentials` 令牌（进程内缓存，不离开 VPS） |

其余路径（`/oauth/token`、未知榜单、任意拼接）一律 404。`GET /healthz` 返回 `{"ok":true}`。

## 限流与缓存

- 数据接口：全局令牌桶 10 次/分（与上游一致，超出时最多排队 2 秒后返回 429 + Retry-After）、上游并发闸门 2、成功 GET 响应缓存 60 秒。
- nginx：每 IP 60 次/分（burst 20），超出 429。
- 上游 429 的 `Retry-After`、`X-Quota-Remaining` 等会透传给客户端。

## 安全约定

- 日志只有「时间 方法 路径 状态 耗时 上游 掩码 IP」，没有查询串、请求头、请求体与凭据。
- 客户端传来的 `Authorization: Basic ...` 永远不会到达上游；`Bearer`（借号令牌）才转发。
- 数据令牌、OAuth 刷新都在服务端；响应只透传 `Content-Type`、`Retry-After`、`X-Request-Id`、`X-Quota-*`、`X-RateLimit-*`。
- 请求体上限 16 KB（`topic-updates` 8 KB），查询串 1 KB，路径白名单 + ASCII 校验。

## 部署

```sh
# 1. 上传三个文件到 /opt/pexiov-pixshaft
scp -P 23529 relay.py pexiov-pixshaft.service setup_nginx.py root@103.236.70.241:/opt/pexiov-pixshaft/
# 2. 写 env（root 600），systemd 注入
ssh -p 23529 root@103.236.70.241 'umask 077; printf "PIXSHAFT_CLIENT_ID=...\nPIXSHAFT_CLIENT_SECRET=...\n" > /opt/pexiov-pixshaft/env'
# 3. 服务
ssh -p 23529 root@103.236.70.241 'cp /opt/pexiov-pixshaft/pexiov-pixshaft.service /etc/systemd/system/ && systemctl daemon-reload && systemctl enable --now pexiov-pixshaft'
# 4. nginx
ssh -p 23529 root@103.236.70.241 'python3 /opt/pexiov-pixshaft/setup_nginx.py && nginx -t && systemctl reload nginx'
```

## 客户端用法

- 借号库：`PixShaftBorrowConfig.baseUrl = https://103.236.70.241:23533/api/pixshaft/`，`clientId/clientSecret` 填任意非空占位（真实凭据由中转注入）。
- 数据接口：`GET https://103.236.70.241:23533/api/pixshaft/v1/rankings/bookmarks?limit=20` 等，无需任何认证头。

## 监控

- `GET /stats`（仅本机直连可看，经 nginx 带 `X-Real-IP` 的一律 404）：返回按 UTC 日累计的 `data / cache / borrow / borrow_retry / errors` 计数，落盘在 `/var/lib/pexiov-pixshaft/stats.json`（systemd `StateDirectory=pexiov-pixshaft`）。
- 管理后台「PixShaft 监控」tab（`/api/pixshaft/overview`）会定时拉 `/stats` 与 `/v1/usage`，比较「上游 used 增量」和「中转 data 计数」的差值——对不上就可能有人在直接使用凭据。
- 新版客户端借号接口已直连 `pixshaft.com`（凭据随包内嵌），中转的借号路由只留给旧版本。
