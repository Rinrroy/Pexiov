# Pexiov 应用内反馈 + 匿名使用统计后端

`server.py` 是只用 Python 标准库写的反馈 / 开发进度 / 匿名使用统计接口，部署在 VPS 上，
app 端 `FeedbackClient.kt` 走 `https://pexiov.top/api/feedback`，
`Analytics.kt` 走 `https://pexiov.top/api/analytics/events`（Cloudflare 隧道 → 本机 8000 的 `pexiov-site` → 127.0.0.1:8011）。
VPS 同时保留旧版使用的 IP 端口（23533/23541）与新版 `pexiov.top` 入口，两者都转发到本机 8011/8014/8012。

## 接口

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/feedback` | 提交一条反馈，返回 `{"id": "PX-XXXXXXXX"}`；可带 `attachments`（图片 / 压缩包 / 任意文件，JSON base64，最多 5 个、合计 20MB） |
| GET | `/api/feedback/mine?device_id=&limit=` | 仅这台设备提交过的反馈；邮箱仅用于联系 |
| POST | `/api/feedback/delete` | 删除自己还没被处理的反馈（只认 `device_id`） |
| GET | `/api/feedback/roadmap?limit=&offset=&type=` | 公开的开发进度（分页，`type=bug\|feature`） |
| GET | `/api/feedback/ping` | 健康检查 |
| POST | `/api/analytics/events` | 批量上报匿名统计事件，返回 `{"ok":true,"accepted":n,"dropped":m}` |
| GET | `/api/analytics/ping` | 统计接口健康检查 |
| GET | `/api/announcements` | 已启用的应用公告（客户端启动时拉取，按更新时间倒序） |

`type` 取值 `bug` / `feature`；状态：`pending` `received` `reviewing` `planned`
`in_progress` `done` `pending_release` `released` `rejected` `duplicate`。

## 匿名使用统计

- 请求体：`{device_id, app_version, platform, os_version, device_model, locale, events:[{id, name, t, p}]}`，
  单批最多 50 条；`id` 由客户端生成（16 位十六进制），服务端 `INSERT OR IGNORE` 幂等去重。
- 事件名 `^[a-z][a-z0-9_]{0,31}$`，属性最多 8 个、键 `^[a-z][a-z0-9_]{0,19}$`、值只收 ≤48 字字符串 / 整数 / 布尔；
  时间戳只收整数，回看 30 天、容忍 1 天时钟偏差。不合规的事件直接丢掉，不整批拒收。
- 限流：每台设备 10 分钟最多 30 批、一天最多 300 批、一天最多 4000 条事件；原始事件保留 90 天自动清理。
- 不记搜索词、账号、作品 / 作者 id；`device_id` 与反馈共用（`feedback_device_id` 随机 UUID）。
- 表：`analytics_events`（原始事件）、`analytics_devices`（首次 / 最近上报与版本信息）。

## 部署（VPS /opt/pexiov-feedback）

- `server.py`：监听 `127.0.0.1:8011`，SQLite 数据库 `feedback.db`，由 systemd 服务
  `pexiov-feedback.service` 以 `nobody` 身份运行（`ReadWritePaths=/opt/pexiov-feedback`）。
- 反馈提交按设备和来源 IP 分别限流，10 分钟 / 24 小时上限分别为 6 / 40 次、20 / 120 次。全站附件按 UTC 自然日累计最多 1 GiB，删除不返还配额；上传后须保留至少 1 GiB 可用空间。设备 UUID 是查询依据，不能替代账号认证。
- 反馈附件存 `/opt/pexiov-feedback/attachments/<反馈编号>/<序号>_<安全文件名>`（可用 `PEXIOV_FEEDBACK_ATTACH_DIR` 改），
  元数据写在 `feedback.attachments` 列；`/api/feedback/mine` 返回公开元数据 `attachments:[{name,mime,kind,size}]`。
  管理后台列表可直接下载附件（`GET /api/feedback/attachment?id=PX-XXXXXXXX&index=0`，需令牌），`admin.py show` 打印附件路径。
- 新版客户端走 `pexiov.top`（系统 CA，无需自签）。旧版（≤1.6.137）直连 `https://103.236.70.241:23533` 的自签证书，因此 `pexiov-feedback-site`（23533 ssl）与 `pexiov-feedback-admin`（23541 ssl）**继续保留**，两条入口同时服务；限流 zone 统一由 `conf.d/pexiov-limits.conf` 定义。等旧版用户基本升级后再考虑下线。
- API 路由统一挂在 `pexiov-site`（只监听 `127.0.0.1:8000`，由 Cloudflare 隧道接入）：`/api/feedback`、`/api/analytics`、`/api/announcements`、`/api/donations` → `127.0.0.1:8011`，`/api/pixshaft/` → `127.0.0.1:8014`，`/admin/` → `127.0.0.1:8012`。限流按 `CF-Connecting-IP` 取客户端真实 IP。
- 确认 nginx 的 `http` 块在 `sites-enabled` 之前包含 `conf.d/*.conf`。反馈反代须覆盖 `X-Real-IP` 为 `$pexiov_client_ip`（取自 `CF-Connecting-IP`），每 IP 每秒 2 次（突发 10 次）、并发 3 个，每个监听地址并发 12 个。若脚本提示存在自定义路由，按 `setup_vps.py` 的 `ZONES`、`LIMITS` 和 `PROXY` 手动合并，勿覆盖其他路由。
- 更新服务代码后重启 `pexiov-feedback` 和 `pexiov-feedback-admin`，执行 `nginx -t && systemctl reload nginx`，核对反馈和统计的 `/ping` 及公告、捐赠接口。

> 现在统一走 `pexiov.top` 的 Cloudflare 隧道，VPS 公网只暴露 SSH。

## 网页管理后台

- `admin_server.py`：只监听 `127.0.0.1:8012`，systemd 服务 `pexiov-feedback-admin`。
- **推荐地址：`https://pexiov.top/admin/`** —— 走 pexiov.top 的 Cloudflare 隧道 → nginx `pexiov-site`
  的 `location /admin/` 反代到 8012，证书由 Cloudflare 签发，浏览器不再提示不安全。
  （nginx 里 `location = /admin` 配了 `absolute_redirect off`，只回相对 301 `/admin/`，否则会带上内部端口 8000。）
- 管理后台推荐 `https://pexiov.top/admin/`；旧版兼容的 `https://103.236.70.241:23541/`（自签）暂时保留。
- 经 `pexiov.top/admin/`（Cloudflare Access 已验证身份、边缘注入 `Cf-Access-Authenticated-User-Email` / `Cf-Access-Jwt-Assertion`）时后端直接放行，**不再需要令牌**，页面打开即用。
- 令牌在 VPS 的 `/opt/pexiov-feedback/admin_token`（请求头 `X-Admin-Token`），仅旧端口 23541 直连时还需要；n站该端口会剥掉 `Cf-Access-*` 头防伪造。
  登录失败节流按 `CF-Connecting-IP` / `X-Real-IP` / `X-Forwarded-For` 取真实来访 IP（经反代时 `client_address` 全是 127.0.0.1）。
- 页面特性：浅色 / 深色跟随系统并可在顶栏手动切换（`localStorage.pexiov_admin_theme`）；桌面左侧栏、手机底部
  三标签导航（概览 / 反馈 / 开发进度）；接口用相对路径，能挂在子路径下。
- 能做：按状态筛选反馈、改状态 / 回复 / 版本并保存、删除反馈；新增 / 编辑 / 删除开发进度条目；
  「Analytics 概览」页仿 Firebase 控制台仪表盘：滚动活跃趋势（1 / 7 / 30 天活跃设备折线图）、过去 30 分钟实时活跃、
  按版本活跃用户、事件计数（事件名与属性值翻译成中文，附原始 code）、属性分布、设备与系统，可切 7 / 14 / 30 / 90 天。

## 命令行管理（SSH 上跑）

```sh
cd /opt/pexiov-feedback
python3 admin.py list                      # 最近反馈
python3 admin.py list --status pending     # 只看待处理的
python3 admin.py show PX-XXXXXXXX          # 一条详情（含设备、邮箱、时间线）
python3 admin.py set PX-XXXXXXXX --status reviewing
python3 admin.py set PX-XXXXXXXX --status pending_release --version 1.6.121 --note "下个版本修好喵"
python3 admin.py delete PX-XXXXXXXX        # 硬删除
python3 admin.py promote PX-XXXXXXXX --summary "公开摘要"   # 转成开发进度条目
python3 admin.py roadmap list
python3 admin.py roadmap add --type feature --title "…" --summary "…" --status planned
python3 admin.py roadmap set RM-XXXXXXXX --status released --version 1.6.121
python3 admin.py roadmap delete RM-XXXXXXXX
```

`device_id` 是 app 首次提交时生成的随机 UUID（存 `app_settings` 的 `feedback_device_id`），
不关联账号；邮箱可空，留空时这条反馈只认设备。
