# Pexiov 三端接入 PixShaft 数据接口指南（走 Pexiov VPS 中转）

> 读者：Pexiov 的 iOS / HarmonyOS NEXT / Windows 移植端维护者，以及帮他们写代码的 AI。
> 目标：**不申请任何 PixShaft 凭据**，所有数据都从 Pexiov 的 VPS 中转取。
> 先看 §0 一分钟接入、§3 限流、§11 检查清单；要写具体页面时再翻 §5 和 §8。

---

## 0. 一分钟接入

| 项 | 值 |
| --- | --- |
| Base URL | `https://103.236.70.241:23533/api/pixshaft/`（结尾斜杠要保留） |
| 认证 | **不需要**。不要发 `Authorization`、`X-API-Key` 之类的头，也不要去申请 Key / Secret |
| TLS | 自签 CA（§1），客户端必须信任它；不支持纯 HTTP |
| 健康检查 | `GET …/api/pixshaft/healthz` → `{"ok":true}` |
| 数据接口 | 拼在 Base 后：`v1/rankings…`、`v1/corpus/…`、`v1/search/…`、`v1/usage` |
| 编码 | 查询参数必须 URL 编码（中文 / 日文 / 空格都要 `%XX`）；路径和查询串只允许 ASCII 0x21–0x7E |
| 图片 | 条目里的 `url` / `original_url` 是 pixiv 的 `i.pximg.net`，加载时带 `Referer: https://www.pixiv.net/`；**不要**把任何凭据发给图片域名 |

最小示例（能跑通说明网络和 CA 没问题）：

```bash
curl -sS --cacert ca.crt \
  "https://103.236.70.241:23533/api/pixshaft/v1/rankings/conversion-works?scope=gem&limit=5"
```

> 开发者凭据只存在 VPS 上，中转替客户端换令牌。**不要**直连 `open.pixshaft.com` 或 `pixshaft.com`，客户端里也不要出现 `/oauth/token`。

### 给 AI 的硬性规则（先照做，再看细节）

1. 只请求 `https://103.236.70.241:23533/api/pixshaft/` 下 §2 白名单里的路径。
2. 代码里不出现任何 API Key / Secret / `Authorization`；借号 SDK 除外（§10）。
3. TLS 只信任 Pexiov Feedback CA（或按指纹钉住），**禁止**全局关证书校验。
4. 列表页必须有本地缓存、**不轮询**；429 必须按 `Retry-After` 等。
5. 图片请求带 `Referer: https://www.pixiv.net/`，不带任何凭据。
6. 参数以 `/v1/rankings` 的线上 `catalog` 为准，别自己发明参数名。

---

## 1. TLS：信任自签 CA

- 服务器证书：`CN=Pexiov Feedback`，签发者 `CN=Pexiov Feedback CA`，
  SAN `IP 103.236.70.241`（另有 `127.0.0.1`），有效期至 2036-12-18。
- 同一张 CA 也签了同端口上的反馈接口 `/api/feedback`，信任一次两边通用。
- CA 是公开证书、不是机密；来源：Pexiov 仓库 `feedback-server/ca.crt`
  （App 内是 `app/src/main/res/raw/pexiov_feedback_ca.crt`），全文见附录 A。
- SHA-256 指纹（可做二次校验）：
  `EB:B2:00:1D:D3:43:BA:0F:39:8C:E8:34:ED:8D:A7:26:44:F5:E2:A6:00:CD:51:5B:79:A0:F1:00:D2:4B:A8:51`

各端做法：

- **iOS（Swift / URLSession）**：Bundle 里放 `pexiov_feedback_ca.cer`（DER）。在
  `URLSessionDelegate.urlSession(_:didReceive:completionHandler:)` 中，对
  `103.236.70.241` 的 `NSURLAuthenticationMethodServerTrust` 调用
  `SecTrustSetAnchorCertificates(trust, [ca] as CFArray)` + `SecTrustEvaluateWithError`，
  通过才 `.useCredential`，其余挑战照系统默认。
- **HarmonyOS NEXT（ArkTS / @ohos.net.http）**：把 CA 放进 rawfile，拷到应用沙箱后，
  在请求选项里指定自定义 CA（`caPath` 等字段名以当前 API 版本文档为准），或按官方
  network config 方式配置信任锚；不要用「忽略证书校验」开关。
- **Windows（Electron）**：
  - 主进程 Node `https` / `fetch`：传 `ca: [fs.readFileSync(caPath)]`；
  - Chromium 栈：`session.setCertificateVerifyProc`（或 `app.on('certificate-error')`）
    只对 `103.236.70.241` 且指纹匹配时放行，其他保持拒绝。

---

## 2. 路径白名单与请求限制

Base 之后只放行下列路径，**其余一律 `404 {"error":"not_found"}`**：

- `GET /healthz`
- `GET /v1/rankings`、`GET /v1/rankings/<21 个榜单名>`、`GET /v1/usage`
- `GET /v1/search/works`、`GET /v1/search/artists`
- `GET /v1/corpus/works`、`GET /v1/corpus/topic-authors`、`POST /v1/corpus/topic-updates`
- `GET|POST /v1/borrow/*`、`/v1/account/*`（借号 SDK 用，见 §10）

限制：

| 项 | 上限 | 超出时 |
| --- | --- | --- |
| 路径长度 | 200 字符 | `414 {"error":"uri_too_long"}` |
| 查询串长度 | 1024 字符 | 同上 |
| 请求体 | 16 KB；`topic-updates` 8 KB | `413 {"error":"body_too_large"}` |
| 字符 | 路径 + 查询串只允许 ASCII 0x21–0x7E | `400 {"error":"invalid_characters"}` |
| 方法 | 只有 GET / POST；PUT、DELETE、PATCH、HEAD | `405 {"error":"method_not_allowed"}` |

- `/oauth/token`、未知榜单名、任意拼接路径都是 404。
- **方法用错也是 404**：例如用 GET 调 `/v1/corpus/topic-updates`、用 POST 调 `/v1/rankings/bookmarks`，都返回 `404 not_found`（不是 405）。
- 所有响应都带 `Cache-Control: no-store`，系统 / 浏览器的 HTTP 缓存**不会**保存，客户端要自己做应用层缓存。
- 服务端**没有 CORS 头**：浏览器上下文（Electron 渲染进程的 `fetch` / `axios`）会被同源策略拦住，必须从主进程或原生网络层发请求。
- 常见拼错：少了 Base 末尾的 `/`（变成 `/api/pixshaftv1/...`）、少了 `/v1`。

---

## 3. 限流、额度与缓存（三端共享同一份，最重要）

| 项 | 值 | 说明 |
| --- | --- | --- |
| 数据接口令牌桶 | 容量 10，每分钟回补 10 个 | **全局共享**（三端所有用户一起算）。没令牌时最多排队等 2 秒，再不行返回 `429 {"error":"rate_limited"}` + `Retry-After` |
| 上游并发 | 2 | 并发占满等 6 秒仍无空位 → `429 {"error":"busy"}` + `Retry-After: 2` |
| GET 成功响应缓存 | 60 秒，最多 256 条 | 相同路径+查询串命中缓存时带 `X-Relay-Cache: hit`，**不消耗**令牌 |
| nginx 每 IP | 60 次/分，burst 20 | 超出返回 429（HTML，不是 JSON） |
| 月额度 | 20000 次 / UTC 自然月 | 三端共享，每次真正打上游计 1 次；响应头 `X-Quota-Remaining` 是剩余 |

要求：

- **不要轮询**。只在进页面、切榜单、切筛选、下拉刷新、翻页时请求。
- 客户端再缓存一层（内存 + 磁盘都行）：中转响应带 `Cache-Control: no-store`，系统 HTTP 缓存不会保存；同榜单别几分钟内反复拉。
- 收到 429 必须按 `Retry-After` 秒数等待，不要立刻重试、不要并发补发。
- 502 / 503 退避重试一次；400 不重试，改参数。
- `limit` 能小就小（1–20），三端共享 20000 / 月，别一次拉满。
- `/v1/usage` 也走同一个令牌桶，且同样被缓存 60 秒；别把它当心跳接口。

---

## 4. 响应结构

### 4.1 外壳

榜单类（`/v1/rankings/...`）：

```json
{ "ranking": "conversion-works", "items": [ ... ], "next_cursor": "1", "has_more": true }
```

检索 / 搜索类（`/v1/search/*`、`/v1/corpus/works`）没有 `ranking` 字段：

```json
{ "items": [ ... ], "next_cursor": null, "has_more": false }
```

题材类（`/v1/corpus/topic-authors`、`/v1/corpus/topic-updates`）再多两个布尔值：

```json
{ "items": [], "next_cursor": null, "has_more": false, "pending": true, "incomplete": false }
```

翻页规则：

- 首页不传 `cursor`；下一页把上一页的 `next_cursor` **原样**传回 `cursor`，其他参数保持不变。
- `next_cursor` 为 `null` 或 `has_more=false` 即到底；最多前 100 条（`prime-tags` 1000 条）。
- 按 `work_id` 去重（不同榜单/标签间可能重复）。
- `cursor` 格式：大多数榜单是 `0`–`99` 的数字串；`prime-tags` 可到 3 位；
  `/v1/corpus/works` 是 4–256 位 `[A-Za-z0-9_-]` 字符串，**不要自己构造**。

### 4.2 作品条目 `work`（绝大多数榜单）

真实样例（截取）：

```json
{
  "rank": 1, "work_id": 146430623, "type": "illust", "title": ":D",
  "source_url": "https://www.pixiv.net/artworks/146430623",
  "url": "https://i.pximg.net/c/600x1200_90_webp/img-master/.../146430623_p0_master1200.jpg",
  "original_url": "https://i.pximg.net/img-original/.../146430623_p0.jpg",
  "image_urls": { "square_medium": "...", "medium": "...", "large": "...", "original": "..." },
  "page_count": 1, "meta_pages": [], "width": 2700, "height": 5400,
  "collected_at": null, "artist_id": 56627683, "artist_name": "SWKL:D",
  "bookmark_count": 13332, "view_count": 45900, "is_ai": false,
  "created_at": "2026-06-25T13:13:28+09:00"
}
```

| 字段 | 说明 |
| --- | --- |
| `rank` | 名次，从 1 起（检索类 `dataWork` 没有此字段） |
| `work_id` | pixiv 作品 ID |
| `type` | `illust` / `manga` / `novel` |
| `title` | 可能为 `null` |
| `source_url` | 原作页 `https://www.pixiv.net/artworks/<id>` |
| `url` | 首图 / 小说封面，可能为 `null`（为空用 `source_url` 兜底） |
| `original_url` | 首图原图，未收录时 `null` |
| `image_urls` | `{square_medium, large, medium, original}`，各值都可能为 `null` |
| `page_count` | 总页数（小说为正文页数），未知 `null` |
| `meta_pages` | 多图各页 `[{ "image_urls": {...} }]`；单图 / 小说为空数组 |
| `artist_id` / `artist_name` | 作者，都可能为 `null` |
| `width` / `height` | 原图像素，可能为 `null` |
| `collected_at` | 收录时间，可能为 `null` |
| `created_at` | 发表时间（ISO 8601，带时区） |
| `bookmark_count` / `view_count` | 收录时的收藏数 / 浏览数（快照，不是实时值） |
| `is_ai` | `true` / `false` / `null`（未标注）；`ai=exclude` 只排 `true`，保留 `null` |

额外字段：`recent` 多 `window_bookmarks`（仅 `window=day|week|month` 时）；
`trending-works` / `site` 多 `window_bookmarks`、`score`。

`/v1/corpus/works`、`/v1/search/works`、`topic-updates` 的 items（schema 名 `dataWork`）字段同上，**没有 `rank`**。

### 4.3 其他条目

| schema | 出现在 | 字段 |
| --- | --- | --- |
| `primeTag` | `prime-tags` | `rank, tag, translated_name, work_count` |
| `tag` | `tags` | `rank, tag, work_count` |
| `artist` | `artists` | `rank, artist_id, artist_name, work_count, total_bookmarks, avg_bookmarks` |
| `dataArtist` | `search/artists` | `artist_id, artist_name, work_count, total_bookmarks, avg_bookmarks`（无 `rank`） |
| `trendingArtist` | `trending-artists` | `rank, artist_id, artist_name, score, follow_count` |
| `series` | `manga-series` / `novel-series` | `rank, series_id, type, title, artist_id, cover_work_id, cover_url, source_url, total_bookmarks, work_count` |
| `consistentArtist` | `consistent-artists` | `rank, artist_id, artist_name, work_count, p50_bookmarks, p25_bookmarks, hit_rate, consistency_score` |
| `topicArtist` | `topic-authors` | `artist_id, artist_name, works`（`works` 最多 3 个 `dataWork`） |

---

## 5. 接口清单

所有路径都拼在 `https://103.236.70.241:23533/api/pixshaft` 后面。
通用分页参数：`limit`（1–20，默认 20）、`cursor`（首页省略）。
`ai`：`all`（默认）| `exclude`。

### 5.1 榜单（GET，共 21 个）

| 路径 `/v1/rankings/...` | 名称 | 专属参数（粗体必填） |
| --- | --- | --- |
| `bookmarks` | 收藏榜 | `type`=illust\|manga\|novel（默认 illust）；`ai`；`length`=all\|short\|medium\|long（仅小说） |
| `views` | 浏览榜 | `type`；`ai` |
| `ai` | AI 作品收藏榜 | `type`=illust\|manga（**只有这两种**） |
| `wallpapers` | 壁纸榜 | `screen`=desktop\|phone（**默认 desktop**）；`ai` |
| `recent` | 当前最热 | `type`；`window`=live\|day\|week\|month（默认 live）；`ai` |
| `site` | 本月收藏（站长推荐） | `type`；`ai` |
| `prime-tags` | 热度标签 | 无（只有 limit / cursor） |
| `prime-works` | 热度标签作品 | **`tag`**（原名，≤64 字）；`ai` |
| `trending-works` | 热门作品榜 | `type`；`window`=week\|day\|month（默认 week）；`sort`=score\|bookmark；`ai` |
| `trending-artists` | 热门画师榜 | `window`=week\|day\|month（默认 week） |
| `yearly` | 年度收藏榜 | `type`；**`year`**=`YYYY`；`ai` |
| `monthly` | 月度收藏榜 | `type`；**`month`**=`YYYY-MM`；`ai` |
| `by-tag` | 标签作品榜 | `type`；**`tag`**；`ai` |
| `tags` | 标签排行榜 | 无 |
| `manga-series` | 漫画系列榜 | 无 |
| `novel-series` | 小说系列榜 | 无 |
| `artists` | 画师排行榜 | `sort`=total\|avg（默认 total；avg 只算 ≥20 件插画的画师） |
| `consistent-artists` | 无废片实力画师榜 | `type`=illust\|novel；`sort`=p50\|hit_rate\|p25（默认 p50）；`min_works`=`20`\|`10`\|`30`\|`50`（**字符串**，默认 `"20"`）；`ai` |
| `conversion-works` | 一眼沦陷榜 | `scope`=all\|gem（默认 all，gem=小众佳作）；`ai` |
| `single-works` | 单图作品榜 | `scope`=all\|original\|recent（默认 all，recent=近 180 天）；`ai` |
| `gallery-works` | 多图作品榜 | `tier`=8p\|15p\|story（默认 8p）；`ai` |

说明：

- `type` 默认 `illust`，要漫画/小说必须显式传。
- 各榜说明（来自线上 catalog）：
  - `bookmarks`：按收录时收藏总数降序；
  - `ai`：只收录标记为 AI 的作品；
  - `wallpapers`：按屏幕比例筛选插画，再按收藏数排序；
  - `recent`：实时模式按最近收藏时间倒序去重；日/周/月模式按窗口内收藏次数排序；
  - `site`：按近 7 天站内收藏次数排序（自然月请用 `monthly`）；
  - `trending-works`：按指定周期站内综合热度或收藏次数排序；
  - `conversion-works`：按浏览转化为收藏的表现排序；
  - `single-works` / `gallery-works`：按收藏量精选，限制头部同作者重复。
- 表里没列的参数不要传，上游会 `400 invalid_query`。
- 线上最新参数表：`GET /v1/rankings` 的 `catalog` 字段（见 §5.6）。

### 5.2 作品库检索（GET `/v1/corpus/works`）

| 参数 | 值 |
| --- | --- |
| `kind` | `illust`（插画库，含漫画）\| `novel`，默认 `illust` |
| `tag` / `keyword` / `artist` | **最多传一个**。`tag` 标签原名精确匹配；`keyword` 标签原名或已收录关键词；`artist` 是 pixiv 画师 ID（`^[1-9][0-9]{0,14}$`） |
| `sort` | `popular`（默认，收藏数降序）\| `new`（最新发表）\| `shelf`（关键词收录顺序，**必须配 `keyword`**） |
| `min_bookmarks` | `0`–`999999999` 的**字符串**，默认 `"0"`；>0 时过滤收藏数未知或低于门槛的快照 |
| `ai` | `all` \| `exclude` |
| `limit` / `cursor` | 同上（cursor 是 4–256 位字符串，原样传回） |

### 5.3 题材代表画师（GET `/v1/corpus/topic-authors`）

- `tag`（**必填**）：标签原名或已收录关键词，≤64 字。
- `limit`：1–15，默认 12（是画师人数，不是作品数）。
- 响应：`{items:[{artist_id, artist_name, works:[≤3 个 dataWork]}], next_cursor:null, has_more:false, pending, incomplete}`。
- `pending=true`（后台生成中）或 `incomplete=true`（部分缺失）：**空结果不是错误**，等 ≥15 秒再试；
  中转会把 200 响应缓存 60 秒，所以 15 秒时重试很可能仍拿到同一个 `pending` 响应
  （带 `X-Relay-Cache: hit`）。建议退避：15s → 30s → 60s，最多 3 次，仍空就退回各端现有画师搜索。
- 空结果的 pending 响应通常不计入月额度，但会消耗中转令牌桶一个令牌。

### 5.4 多标签推荐（POST `/v1/corpus/topic-updates`）

- 请求头 `Content-Type: application/json`；参数**只能放 body**，不要放 URL 查询串。
- 请求体 ≤ 8192 字节：

```json
{ "tags": ["雪ミク", "初音ミク"], "limit": 20, "ai": "exclude" }
```

  - `tags`：1–12 个字符串，每个 1–64 字，不要带 `#`；数组不能为空（中转会先校验）。
  - `limit`：1–20，默认 20；`ai`：`all`（默认）| `exclude`。
- 响应：`{items:[dataWork...], next_cursor:null, has_more:false, pending, incomplete}`。
  混合不同题材并去重，优先近 90 天作品，候选不足补较早的热门作品；结果无需同时包含所有标签。
- `pending` / `incomplete` 处理同 §5.3。没有 `cursor` 翻页（一次最多 20 条）。

### 5.5 搜索

- **作品搜索** `GET /v1/search/works`
  - `q`（**必填**，标题或画师名连续片段，≤64 字）
  - `type`=`illust|manga|novel`；`tag`（精确标签）；`ai`；`length`（仅小说）
  - `year`=`YYYY` 与 `month`=`YYYY-MM` **二选一**（不能同时传）
  - 按收录时收藏数降序；条目是 `dataWork`；cursor 为数字串。
  - 查某标签下的最新作品用 `/v1/corpus/works`，不是这里。
- **画师搜索** `GET /v1/search/artists`
  - `q`（**必填**，名字片段，曾用名也能匹配）
  - `sort`=`total`（默认）| `avg`（均值榜只含 ≥20 件插画的画师）
  - 条目是 `dataArtist`（**没有头像字段**）。

### 5.6 目录与用量

- `GET /v1/rankings`（榜单目录，会缓存 60 秒）：
  `{rankings:[21 个榜单名], catalog:[{name, path, title, group, description, parameters, item, maxRank}], endpoints:[...]}`。
  `parameters` 里有每个参数的 `description`、`values`、`default`、`pattern`、`required`——写死参数前先查它。
- `GET /v1/usage`：`{used, quota, remaining, scope, period, minute_used, minute_limit, minute_resets_at, inflight, concurrency_limit}`。
  样例：`{"used":68,"quota":20000,"remaining":19932,"scope":"rankings:basic","period":"month_utc","minute_used":1,"minute_limit":10,"minute_resets_at":"2026-12-23T06:46:41.665Z","inflight":0,"concurrency_limit":2}`。
  也走全局令牌桶并缓存 60 秒，别频繁查。

---

## 6. 图片怎么用

- 列表封面：优先 `url`；为空就退回 `source_url` 让用户点开原作页。`image_urls.square_medium` 适合做小缩略图。
- 多图：用 `meta_pages[i].image_urls.original`（或 `large` / `medium`）逐页取；每页格式可能不同，直接用返回的地址，不要自己拼。
- 加载 `i.pximg.net` 必须带 `Referer: https://www.pixiv.net/`（URLSession、OkHttp、ArkTS http、Electron net 都一样）。
- **不要**在图片请求里带任何 API 凭据或令牌；中转也不代理图片。
- 地址为 `null` 或 403 时退回 `source_url`。

---

## 7. 错误码与处理

| 状态 | body `error` | 含义 / 处理 |
| --- | --- | --- |
| 400 | `invalid_query` | 参数错（缺失/取值不在范围/同时传了互斥参数）。看 `message` 改，**不重试** |
| 400 | `invalid_json` | `topic-updates` 的 body 不是 JSON 对象 |
| 400 | `invalid_characters` | 路径或查询串有非 ASCII 字符（忘了 URL 编码） |
| 400 | `invalid_content_length` | `Content-Length` 不合法 |
| 404 | `not_found` | 路径不在白名单（或拼错），或方法用错（如 GET 调 `topic-updates`） |
| 405 | `method_not_allowed` | 用了 PUT / DELETE / PATCH / HEAD |
| 413 | `body_too_large` | 请求体超限（`topic-updates` >8 KB，其余 >16 KB） |
| 414 | `uri_too_long` | 路径 >200 或查询串 >1 KB |
| 429 | `rate_limited` + `Retry-After` | 中转令牌桶空（或上游限流透传）。按 `Retry-After` 秒等 |
| 429 | `busy` + `Retry-After: 2` | 并发闸门占满，等 2 秒 |
| 502 | `bad_gateway` | 上游连不上 / 返回非 JSON。稍后重试一次 |
| 502 | `upstream_auth_unavailable` | 中转取令牌失败，稍后重试一次 |
| 503 | （上游） | 上游暂不可用，稍后重试 |

- 上游的 429（含月额度用尽）会带 `Retry-After` / `X-Quota-Remaining` 原样透传；
  看到 `X-Quota-Remaining: 0` 就切到离线/缓存态，等 UTC 月初重置（`period` 是 `month_utc`）。
- 透传的响应头：`Content-Type`、`Retry-After`、`X-Request-Id`、`X-Quota-*`、`X-RateLimit-*`；
  命中缓存时多一个 `X-Relay-Cache: hit`。
- `pending` / `incomplete` 不是错误（见 §5.3）。
- 400 的 body 可能带 `parameter` 字段指明哪个参数错了。

---

## 8. 三个页面怎么接（三端通用）

### 8.1 特色榜（一眼沦陷 / 无废片 / 壁纸 / 单图 / 多图）

```
GET /api/pixshaft/v1/rankings/conversion-works?scope=gem&limit=20
GET /api/pixshaft/v1/rankings/consistent-artists?sort=hit_rate&min_works=20&limit=20
GET /api/pixshaft/v1/rankings/wallpapers?screen=phone&limit=20
GET /api/pixshaft/v1/rankings/single-works?scope=recent&limit=20
GET /api/pixshaft/v1/rankings/gallery-works?tier=15p&limit=20
```

- 翻页保持 `scope`/`sort`/`min_works`/`screen`/`tier`/`limit` 不变，只换 `cursor`。
- `wallpapers` 的 `screen` 默认是 `desktop`；做手机壁纸必须显式传 `phone`。
- `consistent-artists` 条目只有统计（`work_count`、`p50_bookmarks`、`p25_bookmarks`、`hit_rate`、`consistency_score`），**没有头像和作品图**。头像用 `artist_id` 走各端已有的 pixiv 头像通道补，拿不到就首字兜底。
- `single-works` 的 `scope=original` 是原创、`recent` 是近 180 天；`gallery-works` 的 `tier=story` 是故事向多图。

### 8.2 题材画师（`topic-authors`）

```
GET /api/pixshaft/v1/corpus/topic-authors?tag=%E5%88%9D%E9%9F%B3%E3%83%9F%E3%82%AF&limit=12
```

展示 `artist_name` + `works[].url`（最多 3 张缩略图，带 Referer）；点卡片用 `artist_id` 进画师页。
`pending` / `incomplete` 按 §5.3 退避重试。

### 8.3 多标签推荐（`topic-updates`）

```bash
curl -sS --cacert ca.crt -X POST \
  "https://103.236.70.241:23533/api/pixshaft/v1/corpus/topic-updates" \
  -H 'Content-Type: application/json' \
  --data '{"tags":["初音ミク","雪ミク"],"limit":20,"ai":"exclude"}'
```

用户输入按空格 / 逗号拆开、去掉开头 `#`、去重、最多 12 个。响应条目是 `dataWork`（无 `rank`），按 `work_id` 去重。

### 8.4 搜索页

- 用户搜标题 / 画师名 → `/v1/search/works?q=...&type=illust`（作品）或 `/v1/search/artists?q=...`（画师）。
- 「用户」分类用 `search/artists`，头像照旧走各端 pixiv 通道（该接口不给头像）。
- 标签下的最新作品用 `/v1/corpus/works?tag=...&sort=new`。

---

## 9. 平台注意点

- **iOS（Swift）**：`URLSession` + 自签 CA delegate（§1）；响应是 `Cache-Control: no-store`，
  `URLCache` 不会缓存，自己用内存 / 磁盘缓存（如按「路径+参数」存 JSON，60 秒以上）；
  图片请求 `URLRequest.setValue("https://www.pixiv.net/", forHTTPHeaderField: "Referer")`。
  中文 query 用 `addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed)` 后再确认只剩 ASCII。
- **HarmonyOS NEXT（ArkTS）**：`@ohos.net.http` 指定自定义 CA；`encodeURIComponent` 处理 query；
  `header: { Referer: "https://www.pixiv.net/" }`；不要开全局跳过证书校验；自己缓存 JSON。
- **Windows（Electron）**：
  - **必须从主进程发请求**（Node `https` / `fetch`，请求选项传 `ca`），或用 `electron.net` +
    `session.setCertificateVerifyProc` 仅对 `103.236.70.241` 放行；渲染进程 `fetch` 会被 CORS 拦（服务端不发 CORS 头），
    要调用就走 preload + IPC。
  - 主进程缓存结果（内存 + `app.getPath('userData')` 磁盘），启动时不要一次预拉多个榜
    （全局 10 次/分，三端共享）。

---

## 10. 借号接口（只有接了借号 SDK 的端才看）

中转同时反代了 `pixshaft.com` 的借号接口：`/api/pixshaft/v1/borrow/*`、`/api/pixshaft/v1/account/*`：

- 放行的具体路径：`POST /v1/borrow/token`、`/v1/borrow/session`、`/v1/borrow/logout`；
  `GET|POST /v1/account/online`、`/v1/account/nana7mi/quota`、`/v1/account/nana7mi/invalid`。
  路径段只允许 `[a-z0-9/_-]`，最长 64 字符。
- 借号库配置：`baseUrl = https://103.236.70.241:23533/api/pixshaft/`，
  `clientId` / `clientSecret` 填任意非空占位（如 `pexiov-relay`）；真实凭据由中转注入。
- 客户端发来的 `Basic` 会被中转丢弃并换成真实凭据（`/v1/borrow/token` 一律替换）；
  `Bearer`（借号令牌）原样转发。
- 只做榜单 / 检索 / 推荐的端**不需要**碰这组，直接用 §5 的接口。

---

## 11. 检查清单（AI 写完接入后逐项核对）

- [ ] 所有请求都指向 `https://103.236.70.241:23533/api/pixshaft/`，没有直连 `open.pixshaft.com` / `pixshaft.com`
- [ ] 代码里没有 API Key / Secret，数据请求没有 `Authorization` 头，没有 `/oauth/token`
- [ ] TLS 信任 Pexiov Feedback CA（或按指纹钉住），不是全局关校验
- [ ] 列表页有本地缓存、不轮询；只在切页 / 切筛选 / 下拉时请求（响应是 `no-store`，缓存是应用层自己做的）
- [ ] Windows 端请求从 Electron 主进程发出（不靠渲染进程 `fetch`，服务端没有 CORS 头）
- [ ] 429 按 `Retry-After` 等；502 / 503 退避重试一次；400 不重试
- [ ] 翻页用 `next_cursor` 且其他参数不变；按 `work_id` 去重；`next_cursor=null` 停
- [ ] `topic-authors` / `topic-updates` 的 `pending` / `incomplete` 有退避重试（15s→30s→60s）
- [ ] `wallpapers` 要手机壁纸时显式传 `screen=phone`
- [ ] `yearly` / `monthly` / `by-tag` / `prime-works` 的必填参数有传，`year` 与 `month` 不同时传
- [ ] `min_works`、`min_bookmarks` 按字符串传
- [ ] 图片请求带 `Referer: https://www.pixiv.net/`，不带凭据；`url` 为空用 `source_url`
- [ ] 中文 / 日文 query 已 URL 编码；查询串 ≤1 KB
- [ ] 自检：`GET /healthz` 200；`GET /v1/usage` 能读出 `remaining`；任一榜单能拿到 `items`

---

## 附录 A：Pexiov Feedback CA（PEM，与 `feedback-server/ca.crt` 逐字节一致）

```pem
-----BEGIN CERTIFICATE-----
MIIFKzCCAxOgAwIBAgIUUN0HuBPyDZcfe51jcvhg2qdpOc8wDQYJKoZIhvcNAQEL
BQAwHTEbMBkGA1UEAwwSUGV4aW92IEZlZWRiYWNrIENBMB4XDTI2MTIyMTEyMTYz
NFoXDTM2MTIxODEyMTYzNFowHTEbMBkGA1UEAwwSUGV4aW92IEZlZWRiYWNrIENB
MIICIjANBgkqhkiG9w0BAQEFAAOCAg8AMIICCgKCAgEAi7/9TKhhNfXTs91Lv3Lw
nipgd9TM9iC5lY7sT8lnyz1Hclb9zdWsCnht/kP9BFqnmAbzSJU4N8RFoSVTKxoC
QzzOAhQOrhy4Qidxzwl4OlosrRTbznww3lpJA8zRGyOIfbYLQtXCzEiUSik+BLN6
5ZzbF/wqTpV8Z9DiH7V/hZ7k7dGpxdKDY3pGrn1IzPHBvEqp1RJed41UUxwmF/Pu
XTwXrPB42Zb+9xrblR9kHcSeKHxFFZCOIjYctHWF8eHOC216jYT1nPG2zh9XQmMZ
+XKIFMgrGbxjAM71cYPhb/cPipVLZGPNRD6o/itVcNK3c8jUe7U1YE+AR3X1HPz9
ulXK76hyLHvyPTzPS21ee6dtP19eHy9K3dxtmdd2yIUvgqUk0zTiM3+CEMrFhSMu
vuxb/zhvsd/VJoFCQC8jgsK3MIIa+3rXU98o3J7Oo6BHj6tVs/xAMKRfOInrk2bC
7YFAZieZ7HTPlYI8GY6qcR5WLtMlGQJH/umX6daSVMjiWO4Cp090Eq+2D2D7PvlN
hcBhhTI7lB1LijkHNmkPqDM/m6fNgtqzEBbSdS+C4DodE6AQV2k0/T4hZVKtZgvu
9Qby33h8ACIbX27GfT8rnVzvVSnLsdyu0SeG5Xx9Bg3BXC0T2uFdqxZLUYXJhAQF
Jv9zKyuygrfEJ/j1Xi0hjEcCAwEAAaNjMGEwHQYDVR0OBBYEFBd+1okWIL8ZBOqd
OZ/WywSCaUJjMB8GA1UdIwQYMBaAFBd+1okWIL8ZBOqdOZ/WywSCaUJjMA8GA1Ud
EwEB/wQFMAMBAf8wDgYDVR0PAQH/BAQDAgEGMA0GCSqGSIb3DQEBCwUAA4ICAQBK
Yz4e0xbb9hW8A7H7morsZ7SLqW7vzpd7f+EdIyYPBqyq5d/TRyWInVesgapMHBLZ
xzGtY3WuITMS+tV3SAGxfenBQ1aYnWgiAZa0FcISUROcICOwaEsXIq6m8sivgFYl
0Z+qBa/+vJNnJi4izk0Uf4TPZNrj+X/hx13lNpos6cdha4F5ItZBHYLsWVy1RMNH
KtxmcayFUlglP98hwsXdi0iWykAfX+G9m8RIfwwjsQFlT5ceVyrZ8AUfgnov7LbZ
XaCcHTkM74uJ8NGZdH6Rvt6Qo7AoD+qSbqleNRaK15P440qkUFSZwChfV75zBmaT
o6H0xJgRS5zYherolPvT+gpFZbAUW0OpRv21W4KnRFzN4OnEhg1iCrm8Zm1D2UKr
EbRP/bh5sEgUo78/Dbr8Xi1SKSAyP5K6L52xKQlbPiBWUZFwsvz864E0g0XauBXQ
v27o9o6tyLw/kcmDaydMn5VddXOFtYcWGaqNaWgFJpBLFCHjMejCMu8SlzzkDkrs
+LBySyXVqHH2E3dxjnBddHmqYMMK0pRR7oNDWE7eS9qzZow4A6GGvy/SvCy7j3TE
ULQQpHUCfnuG72EaRGQ3UW1U3gDvV5wRZMIBTJjI+WhQZJ+/Ddq5fLRz+xgJXJm8
CAOdIUD+Zobm6q2qPQrscinAxHNnrLveyzMhBPPThA==
-----END CERTIFICATE-----
```

## 附录 B：常见问题

**Q：为什么不能直连 open.pixshaft.com？**
A：开发者凭据只放在 VPS 上，中转替客户端换令牌；客户端里放 Key/Secret 不安全，也没必要。

**Q：返回 404？**
A：先看路径：Base 后必须带 `/`，路径要在 §2 白名单里，`/v1` 不能少，`/oauth/token` 必定 404。

**Q：三端一起用突然 429？**
A：数据接口全局令牌桶（容量 10、回补 10 次/分）、并发 2，三端共享。做本地缓存、别轮询、按 `Retry-After` 等。

**Q：`pending=true` 是什么？**
A：题材接口（`topic-authors`、`topic-updates`）的冷门题材要后台生成。等 15 秒以上再请求；中转缓存 60 秒，所以按 15s→30s→60s 退避最稳。

**Q：画师头像呢？**
A：数据接口不返回头像。用 `artist_id` 走各端已有的 pixiv 头像渠道补，拿不到用首字兜底。

**Q：有 R-18 吗？**
A：作品条目只含公开全年龄作品；画师、标签、系列汇总可能含全部收录记录。各端自己的分级 / 屏蔽开关照旧生效。

**Q：收藏数是实时的吗？**
A：不是，是收录时的快照（`bookmark_count` / `view_count`），所以同一作品在不同榜单里数字可能不同。

**Q：`ai=exclude` 会漏掉未标注的作品吗？**
A：不会，它只排除 `is_ai=true`，保留 `false` 和 `null`。
