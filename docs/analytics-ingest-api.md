# Pexiov 三端接入匿名使用统计指南

> 读者：Pexiov 的 iOS / HarmonyOS NEXT / Windows 移植端维护者，以及帮他们写代码的 AI。
> 目标：把各端的使用事件上报到 Pexiov 的统计后端，管理后台「Analytics 概览」里就能按端、按版本看到数据。
> 先看 §0 一分钟接入、§4 事件清单、§5 硬性规则；要写代码时再看 §2、§3、§7。

---

## 0. 一分钟接入

| 项 | 值 |
| --- | --- |
| 上报地址 | `POST https://103.236.70.241:23533/api/analytics/events` |
| 健康检查 | `GET https://103.236.70.241:23533/api/analytics/ping` → `{"ok":true,"time":"…"}` |
| 认证 | **不需要**。不要发 `Authorization`、`X-API-Key` 之类的头 |
| TLS | 与反馈接口同一张自签 CA（`feedback-server/ca.crt`，Android 端在 `app/src/main/res/raw/pexiov_feedback_ca.crt`）；必须信任它，**禁止**全局关证书校验 |
| Content-Type | `application/json; charset=utf-8` |
| 请求体上限 | 16 KB；UTF-8 |
| 说明 | 统计接口只挂在 VPS 的 `23533` 端口，`pexiov.top` 上目前只反代了 `/api/feedback`，**不要**往 `pexiov.top/api/analytics` 发（会 404） |

最小示例（能跑通说明网络和 CA 没问题）：

```bash
curl -sS --cacert ca.crt \
  -H "Content-Type: application/json" \
  -d '{"device_id":"demo-device-0001","app_version":"0.1.3","platform":"Windows",
       "events":[{"id":"a1b2c3d4e5f60001","name":"app_open","t":1766500000}]}' \
  "https://103.236.70.241:23533/api/analytics/events"
# → {"ok": true, "accepted": 1, "dropped": 0}
```

### 给 AI 的硬性规则（先照做，再看细节）

1. 只往 `https://103.236.70.241:23533/api/analytics/events` 发，别的不发。
2. 代码里不出现任何密钥 / `Authorization`；这个接口不需要登录态。
3. 只记事件名和分类属性；**不记搜索词、账号、作品 / 作者 id、邮箱、令牌**。
4. 设备标识用本地随机 UUID，**不用** ANDROID_ID、IDFA、设备序列号等硬件标识。
5. 必须有「匿名使用统计」开关：关掉后停止记录、清空待发送队列，并不再发起请求。
6. 攒批上报，**不要**每点一下发一次；不轮询。

---

## 1. 请求体

```json
{
  "device_id": "3f1c9a0e-6a4b-4a0e-9d0e-1b2c3d4e5f60",
  "app_version": "0.1.3",
  "platform": "Windows",
  "os_version": "11 23H2",
  "device_model": "x64 PC",
  "locale": "zh-CN",
  "events": [
    { "id": "a1b2c3d4e5f60001", "name": "app_open", "t": 1766500000 },
    { "id": "a1b2c3d4e5f60002", "name": "search", "t": 1766500012,
      "p": { "kind": "illust", "type": "tag", "sort": 0, "range": 0 } }
  ]
}
```

| 字段 | 必填 | 规则 |
| --- | --- | --- |
| `device_id` | 是 | 8–64 位，只允许 `A-Z a-z 0-9 _ -`。本地随机 UUID 去掉横线也行；首次生成后持久化，卸载重装会变 |
| `events` | 是 | 1–50 条；超过 50 条整批 400 |
| `app_version` | 建议 | 端自己的版本号，如 `0.1.3`；后台「按应用版本划分的活跃用户」按它分组 |
| `platform` | 建议 | `iOS` / `HarmonyOS` / `Windows`（Android 端是 `Android`）；设备表按它区分端 |
| `os_version` `device_model` `locale` | 可选 | 只用于「设备与系统」卡片展示，各截 40 / 80 / 24 字 |

### 事件对象

| 字段 | 必填 | 规则 |
| --- | --- | --- |
| `id` | 是 | 8–40 位 `A-Z a-z 0-9 _ -`。**客户端生成**，建议 16 位十六进制随机串；重试时保持不变，服务端靠它幂等去重 |
| `name` | 是 | `^[a-z][a-z0-9_]{0,31}$`，全小写，见 §4 |
| `t` | 是 | **Unix 秒**（不是毫秒），整数。只收最近 30 天内、且不超过未来 1 天的；超窗丢弃 |
| `p` | 否 | 属性对象，最多 8 个；键 `^[a-z][a-z0-9_]{0,19}$`；值只收 ≤48 字字符串、整数（绝对值 < 10⁹）或布尔；其他类型 / 超长 / 超数量直接丢该属性 |

> `t` 传毫秒会被当成超窗丢弃，整批都丢弃时会返回 `400 事件格式不对喵`。

---

## 2. 服务端规则与响应

**成功** `200`：

```json
{"ok": true, "accepted": 1, "dropped": 0}
```

- `accepted` 是新写入的条数；`dropped` 是被幂等去重或当天配额挡掉的条数。
- 同一批里重复 `id` 只算第一条；重复上报同一批返回 `accepted: 0`，这是正常的，**不要当失败重试**。

**失败**：

| 状态 | 文案 | 原因 |
| --- | --- | --- |
| 400 | `缺少设备标识喵` | `device_id` 缺失或不匹配 `^[A-Za-z0-9_-]{8,64}$` |
| 400 | `一次最多 50 条事件喵` | 单批超过 50 条 |
| 400 | `没有可记录的事件喵` | `events` 为空或不是数组 |
| 400 | `事件格式不对喵` | 整批没有一条合规（名字非法、`t` 非整数 / 超窗等） |
| 429 | `上报太频繁了喵` / `今天上报够多啦喵` | 限流，见下 |

- 单条不合规只丢那一条，不整批拒收；只有整批都不合规才 400。
- 限流按设备算：**10 分钟最多 30 批、一天最多 300 批、一天最多 4000 条事件**。
- 原始事件保留 **90 天**，之后自动清理；`day` 按 UTC 归日。
- 遇到 429 就停一阵（至少等到下一分钟），别立即重试。

---

## 3. 上报策略（照 Android 端的节奏就行）

Android 端 `app/src/main/java/com/nexio/pixiv/data/Analytics.kt` 的做法：

| 项 | 值 |
| --- | --- |
| 本地队列 | 落盘（最多 200 条，超出丢最旧的） |
| 触发 | 攒够 **20 条** 或距上次 **20 秒** 发一批；`app_open` 用 `immediate` 立刻发 |
| 每批 | 最多 **50 条** |
| 失败 | 60 秒后再试（不丢队列，下次接着发） |
| 开关 | 关闭时 `clear()`：清空内存和落盘队列、取消定时任务 |

> 每次启动只发一次 `app_open`；不要每次切页都发。

---

## 4. 事件清单与属性约定

事件名、属性名、取值都**沿用 Android 端**，后台的中文翻译和统计卡片才对得上。新增事件请先看 §8。

| 事件名 | 何时记 | 属性 |
| --- | --- | --- |
| `app_open` | 启动初始化完成（每次启动一次） | 无 |
| `search` | 发起一次搜索 | `kind`: `illust` / `novel` / `user`；`type`: `tag`（纯 #标签）/ `mixed`（关键词+标签）/ `keyword`；`sort`: `0` 热门 / `1` 最新 / `2` 最早；`range`: `0` 全部 / `1` 一周 / `2` 一月 / `3` 一年 |
| `detail_view` | 打开作品详情页 | `kind`: `illust` / `manga` / `ugoira` |
| `bookmark_add` | 加星标（本地或账号） | 无 |
| `bookmark_remove` | 移除星标 | 无 |
| `download` | 加入下载队列且确有新增页 | `count`: 新增页数（整数） |
| `feedback_submit` | 应用内反馈提交成功 | `kind`: `bug` / `feature` |

- 后台对上面这些名字有中文标签（打开应用 / 搜索 / 查看作品详情…）；**不在表里的名字会原样显示英文 code**，属性键同理（`kind` 类型、`type` 搜索方式、`sort` 排序、`range` 时间范围、`count` 数量）。
- 想加新事件名，先跟 Android 端对一下，再在 `feedback-server/admin_server.py` 的 `EVENT_LABELS` / `PROP_LABELS` / `VALUE_LABELS` 里补中文。

---

## 5. 绝对不要上报

- 搜索词、标签原文、作品标题、作者名、作品 id / 作者 id
- 账号、UID、邮箱、登录令牌、Cookie、API Key
- 设备硬件标识（IMEI、ANDROID_ID、IDFA、MAC、序列号）
- 精确位置、剪贴板、通讯录等任何无关信息

属性只放**分类值**（枚举、计数、布尔），不放自由文本。

---

## 6. 开关与隐私

- 必须提供一个「匿名使用统计」开关（Android 在「设置 → 其他 → 隐私与统计」，默认开）。
- 关掉后：不再记录新事件、清空待发送队列、取消定时任务；重新打开后恢复。
- 如果端上有隐私政策 / 引导页，补一条「匿名使用统计」说明：记什么、不记什么、保留 90 天、在哪关。
- 用户撤回同意后，同样要停止上报并清空队列。

---

## 7. 各端参考实现

事件 id：16 位十六进制随机串（`UUID.randomUUID().toString().replace("-", "").take(16)`，或各端等价写法）。

### Windows（Electron，主进程）

```js
const crypto = require('crypto');
const https = require('https');
const fs = require('fs');

const CA = fs.readFileSync(caPath); // feedback-server/ca.crt
let queue = [];        // 从本地文件读回，最多 200 条
let timer = null;
let flushing = false;

function logEvent(name, props = {}, immediate = false) {
  if (!settings.analyticsEnabled) return;
  queue.push({ id: crypto.randomBytes(8).toString('hex'), name, t: Math.floor(Date.now() / 1000), p: props });
  if (queue.length > 200) queue.shift();
  saveQueue(queue);
  if (immediate || queue.length >= 20) flush();
  else if (!timer) timer = setTimeout(() => { timer = null; flush(); }, 20000);
}

function flush() {
  if (flushing || !queue.length) return;
  flushing = true;
  const batch = queue.slice(0, 50);
  const body = JSON.stringify({
    device_id: deviceId, app_version: app.getVersion(), platform: 'Windows',
    os_version: os.release(), device_model: os.cpus()[0]?.model || '', locale: app.getLocale(),
    events: batch,
  });
  const req = https.request({
    host: '103.236.70.241', port: 23533, path: '/api/analytics/events', method: 'POST',
    ca: CA, headers: { 'Content-Type': 'application/json; charset=utf-8' },
  }, (res) => {
    let raw = '';
    res.on('data', (c) => raw += c);
    res.on('end', () => {
      flushing = false;
      if (res.statusCode === 200) {
        const ids = new Set(batch.map((e) => e.id));
        queue = queue.filter((e) => !ids.has(e.id));
        saveQueue(queue);
        if (queue.length) flush();       // 还有剩的接着发
      } else {
        setTimeout(flush, 60000);        // 429 / 5xx：60 秒后再试
      }
    });
  });
  req.on('error', () => { flushing = false; setTimeout(flush, 60000); });
  req.end(body);
}
```

> Electron 里如果走 Chromium 的 `fetch`，需要用 `session.setCertificateVerifyProc` 只对 `103.236.70.241` 放行自签 CA；主进程 `https` 传 `ca` 更省事。参考 `docs/pixshaft-relay-api.md` §1 的三端 TLS 写法。

### iOS（Swift）

- `URLSession` 用 `URLSessionDelegate.urlSession(_:didReceive challenge:)` 只对 `103.236.70.241` 用内嵌的 CA 证书做 `SecTrustEvaluateWithError`，其余域名走系统默认。
- 队列用 `UserDefaults` 存 JSON 数组；`t` 用 `Int(Date().timeIntervalSince1970)`。

### HarmonyOS NEXT（ArkTS）

- `@ohos.net.http` 的 `caPath` 指向把 `pexiov_feedback_ca.crt` 拷进 `resources/rawfile` 后释放的文件，或用 `httpRequest` 的证书校验选项；`platform: 'HarmonyOS'`。
- 队列用 `preferences` 存 JSON 字符串。

---

## 8. 上线前检查清单

- [ ] `GET /api/analytics/ping` 返回 `{"ok":true,…}`（说明 TLS 信任没问题）
- [ ] 发一条 `app_open` → `200 {"ok":true,"accepted":1,"dropped":0}`
- [ ] 原样再发一次 → `accepted: 0, dropped: 1`（幂等生效）
- [ ] 后台 `https://pexiov.top/admin/` →「Analytics 概览」：事件计数里出现「打开应用」，版本分布里出现你的端版本
- [ ] 「设备与系统」能看到你的端设备；`platform` 字段是 `iOS` / `HarmonyOS` / `Windows`
- [ ] 关掉开关后再操作应用：抓包确认不再向 `23533` 发请求，本地队列文件清空
- [ ] 发 60 条一批 → 返回 `400 一次最多 50 条事件喵`
- [ ] `t` 用毫秒试一次 → 被丢弃（确认自己没写成毫秒）

---

## 9. 常见问题

**后台「事件计数」里我的事件显示英文？**
事件名不在 §4 表里（或拼错了）。照表里的名字发；要加新名字，去 `feedback-server/admin_server.py` 补 `EVENT_LABELS`。

**所有事件都被丢（`400 事件格式不对喵`）？**
最常见是 `t` 写成了毫秒，或者 `id` 短于 8 位、`name` 带大写字母。

**429 了怎么办？**
说明攒批或频率不对。检查是不是每次操作都发一批，或者把每批条数调大（不超过 50）、触发阈值调到 20 条 / 20 秒。

**数据能在哪里看？**
管理后台 `https://pexiov.top/admin/`（令牌在 VPS 的 `/opt/pexiov-feedback/admin_token`），「Analytics 概览」可按 7 / 14 / 30 / 90 天查看。
