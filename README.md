# Pexiov

非官方 Android pixiv 客户端，支持免代理直连（ECH）、排行、搜索、收藏与珍藏册。
Kotlin + Jetpack Compose，UI 基于 [NexioUI](https://github.com/HaoZai000/NexioUI) 与 [SoftGlass](https://github.com/HaoZai000/SoftGlass) 液态玻璃。

**[English](README_en.md)** ｜ **简体中文** ｜ **[繁體中文](README_zh-TW.md)** ｜ **[日本語](README_ja.md)**

> 徽章是动态生成的，版本 / 更新时间 / 下载量 / 星标会随仓库变化；GitHub 的图片代理会缓存一阵，最迟几小时后刷新，属正常现象。

[![version](https://img.shields.io/github/v/release/Rinrroy/Pexiov?label=version&color=blue&cacheSeconds=60)](https://github.com/Rinrroy/Pexiov/releases/latest)
[![platform](https://img.shields.io/badge/platform-Android%2013%2B-3DDC84)](https://github.com/Rinrroy/Pexiov)
[![license](https://img.shields.io/badge/license-AGPL--3.0-blue)](LICENSE)
[![updated](https://img.shields.io/github/release-date/Rinrroy/Pexiov?label=updated&cacheSeconds=60)](https://github.com/Rinrroy/Pexiov/releases/latest)
[![downloads](https://img.shields.io/github/downloads/Rinrroy/Pexiov/total?cacheSeconds=60)](https://github.com/Rinrroy/Pexiov/releases)
[![stars](https://img.shields.io/github/stars/Rinrroy/Pexiov?cacheSeconds=60)](https://github.com/Rinrroy/Pexiov/stargazers)

> 本项目与 pixiv 官方无关。数据来自 pixiv 公开网页接口与 app-api。请遵守 pixiv 服务条款，控制请求频率。

## 免代理直连（ECH）

**Android 17 及以上**可在「我的 → 设置 → 网络」开启「免代理直连（ECH）」。开关默认关闭，开启后，新发起的 pixiv 接口和图片请求会使用加密握手。能否直连取决于当前网络。Android 13–16 仍可使用常规连接。

- **检查当前网络**按当前设置测试作品详情、排行、搜索和图片下载。登录后还会检查个人推荐。
- **仅用 Wi-Fi 对照**会绕过系统 VPN，通过 Wi-Fi 匿名测试一次 ECH，不更改开关。
- 网页授权仍使用系统 WebView。如果登录页打不开，可在「我的」选择「使用 Refresh Token 登录」。请只使用自己的令牌，切勿分享。

<p align="center">
  <img src="docs/screenshots/network-ech.jpg" width="280" alt="网络设置与 ECH 直连自检">
</p>

<table>
  <tr>
    <td><img src="docs/screenshots/recommend.png" width="200" alt="推荐"></td>
    <td><img src="docs/screenshots/ranking.png" width="200" alt="排行"></td>
    <td><img src="docs/screenshots/favorites.png" width="200" alt="星标"></td>
    <td><img src="docs/screenshots/profile.png" width="200" alt="我的"></td>
    <td><img src="docs/screenshots/collections.png" width="200" alt="珍藏册"></td>
  </tr>
  <tr>
    <td align="center">推荐 · pixivision</td>
    <td align="center">排行</td>
    <td align="center">星标</td>
    <td align="center">我的</td>
    <td align="center">珍藏册</td>
  </tr>
</table>

## 功能

### 首页与首次使用

- 登录后打开「动态」，按时间浏览关注画师发布的插画、漫画和动图。支持下拉刷新、翻页、进入画师主页和加星标。系统通知仍由「关注新作提醒」单独控制。
- 在「我的 → 设置 → 外观 → 默认启动页」选择推荐、排行、动态、星标或我的，下次启动时生效。
- 首次使用可选择语言，阅读使用声明和隐私说明，再设置启动页、作品列数、材质和 ECH。老用户可在「设置 → 外观 → 使用引导」重看。

### 浏览与阅读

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

### 珍藏册与历史

- 珍藏册（网页端 collections）：按官方推荐标签筛选、下拉刷新、翻页；点进去看册内作品，插画进详情，小说开浏览器
- 结构化数据取不到时，一键退回原网页，不会白屏
- 全局浏览历史：作品与画师按时间倒序，可一键清空（二次确认）

### 收藏与下载

- 星标本地收藏，登录后与账号公开收藏双向同步；列表卡片可就地加星
- 原图保存：反推 `img-original` 地址，jpg / png / gif 依次尝试，命中即停
- 保存按类型分目录：插画 / 漫画 / 动图进 `Pictures/NexioPixiv/<类型>`，小说进 `Download/NexioPixiv/小说`
- 文件名可选「画师 - 标题 - id_p页」

### 提醒与跳转

- 关注新作提醒：后台定时查关注时间线，本地比对作品 id，有新作才发系统通知（可关，需通知权限）
- 站内链接接管：`pixiv.net`、`touch.pixiv.net`、`pixivision.net`、`pixiv.me`，支持在划词菜单里「用 Pexiov 打开」，也可作为系统默认打开方式
- 多语言：简体中文 / 繁體中文 / English / 日本語，切换即时生效，不打断当前页面
- R-18 / R-18G / AI 三态过滤；R-18 排行需登录并手动开启

### 视觉

- 液态玻璃底栏（SoftGlass 定制参数，拖动带果冻回弹）、折叠大标题、渐进模糊顶栏、页面栈转场
- 材质四档：液态玻璃 / 柔光玻璃 / 清透磨砂 / 无材质；暖色莫奈取色（Android 12+）

## 构建

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew :app:assembleDebug

export PEXIOV_KEYSTORE=/path/to/pexiov.jks
export PEXIOV_STOREPASS=yourpass
./gradlew :app:assembleRelease
```

- AGP 9.5.3 · Kotlin 2.5 · Compose BOM 2026.12.00 · minSdk 33 · compileSdk 37.2
- NexioUI 0.1.11、SoftGlass 0.1.9（JitPack）、OkHttp、Gson、Coil、Palette、Miuix

## 检查与测试

```bash
bash tools/check_rules.sh          # 规范护栏
./gradlew :app:ktlintCheck         # ktlint
./gradlew :app:testDebugUnitTest   # JVM 单测
```

## 致谢

| 项目 | 作者 |
| --- | --- |
| 图标设计 | [Alittlejelly](https://github.com/Alittlejelly) |
| 功能与数据层参考 | [Silorny / Hikari-Pixiv](https://github.com/silorny/Hikari-Pixiv) |
| UI 修改与横屏适配 | [Sennagi](https://github.com/Sennagi) |
| 首次引导设计参考 | [NexioSchedule](https://github.com/HaoZai000/NexioSchedule) |
| NexioUI / SoftGlass | [HaoZai000](https://github.com/HaoZai000) |
| Miuix | [Yukonga](https://github.com/compose-miuix-ui/miuix) |
| OkHttp / Gson | [Square](https://github.com/square/okhttp) / Google |
| Coil | [Coil-kt](https://github.com/coil-kt/coil) |

命令行抓取脚本 `tools/pxfetch.py` 只依赖 Python 标准库：

```bash
python3 tools/pxfetch.py --mode daily --pages 1 --images
python3 tools/pxfetch.py --mode weekly --images --size master
```

## 许可

AGPL-3.0，见 [LICENSE](LICENSE)。NexioUI / SoftGlass 等上游库各自的许可证见其仓库。
