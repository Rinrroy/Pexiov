# Pexiov

An unofficial pixiv client for Android — ranking, search, bookmarks, collections.
非官方 pixiv 客户端：排行、搜索、收藏与珍藏册。

**[English](#english)** | **[简体中文](#简体中文)** | **[繁體中文](#繁體中文)** | **[日本語](#日本語)**

[![version](https://img.shields.io/github/v/release/Rinrroy/Pexiov?label=version&color=blue)](https://github.com/Rinrroy/Pexiov/releases/latest)
[![platform](https://img.shields.io/badge/platform-Android%2013%2B-3DDC84)](https://github.com/Rinrroy/Pexiov)
[![license](https://img.shields.io/badge/license-AGPL--3.0-blue)](https://github.com/Rinrroy/Pexiov/blob/main/LICENSE)
[![release](https://img.shields.io/github/release-date/Rinrroy/Pexiov?label=updated)](https://github.com/Rinrroy/Pexiov/releases/latest)
[![downloads](https://img.shields.io/github/downloads/Rinrroy/Pexiov/total)](https://github.com/Rinrroy/Pexiov/releases)
[![stars](https://img.shields.io/github/stars/Rinrroy/Pexiov)](https://github.com/Rinrroy/Pexiov/stargazers)
[![status](https://img.shields.io/badge/status-beta-8957e5)](#english)

<table>
  <tr>
    <td><img src="docs/screenshots/recommend.png" width="200" alt="For you"></td>
    <td><img src="docs/screenshots/ranking.png" width="200" alt="Ranking"></td>
    <td><img src="docs/screenshots/favorites.png" width="200" alt="Saved"></td>
    <td><img src="docs/screenshots/profile.png" width="200" alt="Profile"></td>
    <td><img src="docs/screenshots/collections.png" width="200" alt="Collections"></td>
  </tr>
  <tr>
    <td align="center">For you · pixivision</td>
    <td align="center">Ranking</td>
    <td align="center">Saved</td>
    <td align="center">Profile</td>
    <td align="center">Collections</td>
  </tr>
</table>

---

## English

Kotlin + Jetpack Compose client built on [NexioUI](https://github.com/HaoZai000/NexioUI) and [SoftGlass](https://github.com/HaoZai000/SoftGlass) liquid glass, tuned to feel native on HyperOS.

> Unofficial project, not affiliated with pixiv. Data comes from pixiv's public web endpoints and app-api; login uses the official WebView PKCE flow and never touches a third-party server.

### Features

- **For you** — personalised feed from `v1/illust/recommended`, infinite scroll with `next_url`
- **pixivision carousel** at the top of For you: looping pager, opens the feature article
- **Article reader** — the original HTML is parsed into native headings, paragraphs, quotes, lists, images and links, so layout changes on the site don't break content; pixiv links inside open in-app
- **Ranking** — daily / weekly / monthly / original, jump to any date
- **Grid** — 1–5 columns, true staggered layout by image ratio, glass reflection band with title / artist / bookmarks / rank
- **Detail & viewer** — pinch-zoom, related works, manga paging or vertical reading, save current or all
- **Collections** — official recommended tags, pull to refresh, paging, per-collection works
- **History** — artworks and artists, newest first, clearable
- **Downloads** — original image probing, saved into `Pictures/NexioPixiv/<type>` and `Download/NexioPixiv/小说`
- **New-work alerts** — background polling with system notifications (local only, no official push)
- **Link handling** — `pixiv.net`, `touch.pixiv.net`, `pixivision.net`, `pixiv.me`, plus "Open with Pexiov" in the text selection menu
- **Languages** — Simplified Chinese / Traditional Chinese / English / Japanese, switched in app without rebuilding the page
- **AI translation** for novels, OpenAI-compatible endpoints, key stored locally with Keystore

### Build

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew :app:assembleDebug

export PEXIOV_KEYSTORE=/path/to/pexiov.jks
export PEXIOV_STOREPASS=yourpass
./gradlew :app:assembleRelease
```

- AGP 9.5.3 · Kotlin 2.5 · Compose BOM 2026.12.00 · minSdk 33 · compileSdk 37.2
- NexioUI 0.1.11, SoftGlass 0.1.9 (JitPack), OkHttp, Gson, Coil, Palette, Miuix

### Checks

```bash
bash tools/check_rules.sh
./gradlew :app:ktlintCheck :app:testDebugUnitTest
```

---

## 简体中文

Kotlin + Jetpack Compose 实现的非官方 pixiv Android 客户端，UI 基于 [NexioUI](https://github.com/HaoZai000/NexioUI) 与 [SoftGlass](https://github.com/HaoZai000/SoftGlass) 液态玻璃，观感对齐 HyperOS。

> 本项目与 pixiv 官方无关。数据来自 pixiv 公开网页接口与 app-api；登录走官方 WebView PKCE，不经过任何第三方服务器。请遵守 pixiv 服务条款，控制请求频率。

### 功能

**浏览与阅读**

- 首页推荐：登录后按账号口味取 `v1/illust/recommended`，上滑触底按 `next_url` 续接，去重追加
- 推荐页顶部 pixivision 特辑轮播：无限循环、甩动跟手，点开进特辑
- 特辑正文原生渲染：抓原文 HTML 后按标签语义转成标题 / 段落 / 引用 / 列表 / 图片 / 链接，站点改版不影响取到内容；正文里的 pixiv 链接回流到应用内作品、画师页
- 日 / 周 / 月 / 原创排行，按天翻榜 + 日历选期
- 排列可调：1~5 列（单列大卡 / 非对称瀑布流，高度跟原始宽高比走），行高紧凑 / 标准 / 宽松
- 网格卡片：完整封面 + 底部倒影玻璃模糊带（标题 / 作者 / 收藏数 / 名次）
- 作品详情 + 全屏看图（双击 / 捏合缩放）+ 相关推荐多级返回
- 漫画多页阅读：缩略条切页、左右翻页或竖读、页码角标、保存当前 / 全部
- 画师主页：资料卡 + 作品流，可关注 / 取关
- 搜索：作品 / 画师 / 小说，最低收藏数与浏览量筛选、排序与时间范围、PID 直开详情、搜索历史单条删除
- 小说：搜索 / 阅读 / 保存 txt，支持 AI 整篇翻译（OpenAI 兼容接口，Key 只存本机并做 Keystore 加密）

**珍藏册与历史**

- 珍藏册（网页端 collections）：按官方推荐标签筛选、下拉刷新、翻页；点进去看册内作品，插画进详情，小说开浏览器
- 结构化数据取不到时，一键退回原网页，不会白屏
- 全局浏览历史：作品与画师按时间倒序，可一键清空（二次确认）

**收藏与下载**

- 星标本地收藏，登录后与账号公开收藏双向同步；列表卡片可就地加星
- 原图保存：反推 `img-original` 地址，jpg / png / gif 依次尝试，命中即停
- 保存按类型分目录：插画 / 漫画 / 动图进 `Pictures/NexioPixiv/<类型>`，小说进 `Download/NexioPixiv/小说`
- 文件名可选「画师 - 标题 - id_p页」

**提醒与跳转**

- 关注新作提醒：后台定时查关注时间线，本地比对作品 id，有新作才发系统通知（可关，需通知权限）
- 站内链接接管：`pixiv.net`、`touch.pixiv.net`、`pixivision.net`、`pixiv.me`，支持在划词菜单里「用 Pexiov 打开」，也可作为系统默认打开方式
- 多语言：简体中文 / 繁體中文 / English / 日本語，切换即时生效，不打断当前页面
- R-18 / R-18G / AI 三态过滤；R-18 排行需登录并手动开启

**视觉**

- 液态玻璃底栏（SoftGlass 定制参数，拖动带果冻回弹）、折叠大标题、渐进模糊顶栏、页面栈转场
- 材质四档：液态玻璃 / 柔光玻璃 / 清透磨砂 / 无材质；暖色莫奈取色（Android 12+）

### 构建

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew :app:assembleDebug
```

签名用环境变量传入（不入库）：

```bash
export PEXIOV_KEYSTORE=/path/to/pexiov.jks
export PEXIOV_STOREPASS=yourpass
./gradlew :app:assembleRelease
```

### 检查与测试

```bash
bash tools/check_rules.sh          # 规范护栏
./gradlew :app:ktlintCheck         # ktlint
./gradlew :app:testDebugUnitTest   # JVM 单测
```

---

## 繁體中文

以 Kotlin 與 Jetpack Compose 撰寫的非官方 pixiv 用戶端，介面基於 [NexioUI](https://github.com/HaoZai000/NexioUI) 與 [SoftGlass](https://github.com/HaoZai000/SoftGlass) 液態玻璃，觀感對齊 HyperOS。

> 與 pixiv 官方無關。資料取自 pixiv 公開網頁介面與 app-api，登入走官方 WebView PKCE，不經第三方伺服器。

### 功能

- **推薦**：依帳號口味取用推薦 API，上滑自動續接下一頁
- **pixivision 輪播**：推薦頁頂部無限循環，點開進入特輯
- **特輯閱讀**：抓取原文 HTML 後轉為原生標題、段落、引用、清單、圖片與連結，網站改版仍能取得內容；文中 pixiv 連結回到 App 內
- **排行**：日 / 週 / 月 / 原創，可依日曆選期
- **排版**：1~5 欄、非對稱瀑布流、行高緊湊 / 標準 / 寬鬆
- **珍藏冊**：官方推薦標籤、下拉重新整理、翻頁、冊內作品
- **瀏覽歷史**：作品與繪師，時間倒序，可清空
- **下載**：原圖存入 `Pictures/NexioPixiv/<類型>`，小說存 `Download/NexioPixiv/小说`
- **追蹤新作通知**：背景定時比對作品 id，有新作才以系統通知提醒
- **連結接管**：`pixiv.net`、`touch.pixiv.net`、`pixivision.net`、`pixiv.me`，並支援選字選單「用 Pexiov 開啟」
- **多語系**：簡體中文 / 繁體中文 / English / 日本語，切換即時生效
- **小說 AI 翻譯**：OpenAI 相容介面，金鑰僅存本機並以 Keystore 加密

### 建置

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
export PEXIOV_KEYSTORE=/path/to/pexiov.jks
export PEXIOV_STOREPASS=yourpass
./gradlew :app:assembleRelease
```

---

## 日本語

Kotlin + Jetpack Compose 製の非公式 pixiv クライアントです。UI は [NexioUI](https://github.com/HaoZai000/NexioUI) と [SoftGlass](https://github.com/HaoZai000/SoftGlass) のリキッドグラスで構成しています。

> pixiv 公式とは無関係です。データは pixiv の公開 Web API と app-api から取得し、ログインは公式の WebView PKCE を使用します（第三者サーバーは経由しません）。

### 機能

- **おすすめ**：アカウントに合わせたおすすめを取得し、末尾で自動的に次ページを読み込み
- **pixivision カルーセル**：おすすめ上部で無限ループ、タップで特集へ
- **特集ビューア**：元の HTML を解析し、見出し／段落／引用／リスト／画像／リンクとして表示。サイト改修後も内容を取得でき、pixiv リンクはアプリ内で開きます
- **ランキング**：日間／週間／月間／オリジナル、カレンダーで日付指定
- **レイアウト**：1〜5 列の非対称ウォーターフォール、行高はコンパクト／標準／ゆったり
- **コレクション**：公式おすすめタグ、引いて更新、ページ送り、冊子内の作品表示
- **閲覧履歴**：作品と絵師を新しい順に、まとめて削除可
- **ダウンロード**：原寸画像は `Pictures/NexioPixiv/<種類>`、小説は `Download/NexioPixiv/小说`
- **新着通知**：バックグラウンドで作品 ID を照合し、新着時のみシステム通知（公式プッシュは使用しません）
- **リンク処理**：`pixiv.net`、`touch.pixiv.net`、`pixivision.net`、`pixiv.me`、「Pexiov で開く」にも対応
- **多言語**：简体中文 / 繁體中文 / English / 日本語、切り替えは即時反映
- **小説の AI 翻訳**：OpenAI 互換 API、キーは端末内の Keystore で暗号化して保存

### ビルド

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
export PEXIOV_KEYSTORE=/path/to/pexiov.jks
export PEXIOV_STOREPASS=yourpass
./gradlew :app:assembleRelease
```

---

## 致谢 / Credits

| 项目 | 作者 |
| --- | --- |
| 图标设计 | [Alittlejelly](https://github.com/Alittlejelly) |
| 功能与数据层参考 | [Silorny / Hikari-Pixiv](https://github.com/silorny/Hikari-Pixiv) |
| UI 修改与横屏适配 | [Sennagi](https://github.com/Sennagi) |
| NexioUI / SoftGlass | [HaoZai000](https://github.com/HaoZai000) |
| Miuix | [Yukonga](https://github.com/compose-miuix-ui/miuix) |
| OkHttp / Gson | [Square](https://github.com/square/okhttp) / Google |
| Coil | [Coil-kt](https://github.com/coil-kt/coil) |

命令行抓取脚本 `tools/pxfetch.py` 只依赖 Python 标准库：

```bash
python3 tools/pxfetch.py --mode daily --pages 1 --images
python3 tools/pxfetch.py --mode weekly --images --size master
```

## 许可 / License

AGPL-3.0。NexioUI / SoftGlass 等上游库各自的许可证见其仓库。
