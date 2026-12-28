<p align="center">
  <img src="docs/logo.png" width="128" alt="Pexiov logo">
</p>

<h1 align="center">Pexiov</h1>

<p align="center"><b>非官方 Android pixiv 客户端 · 液态玻璃界面 · 插画、漫画与小说的一站式阅读</b></p>

<p align="center">
  <a href="https://github.com/Rinrroy/Pexiov/releases/latest"><img src="https://img.shields.io/github/v/release/Rinrroy/Pexiov?label=version&color=blue&cacheSeconds=60" alt="version"></a>
  <a href="https://github.com/Rinrroy/Pexiov"><img src="https://img.shields.io/badge/platform-Android%2013%2B-3DDC84" alt="platform"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-blue" alt="license"></a>
  <a href="https://github.com/Rinrroy/Pexiov/releases/latest"><img src="https://img.shields.io/github/release-date/Rinrroy/Pexiov?label=updated&cacheSeconds=60" alt="updated"></a>
  <a href="https://github.com/Rinrroy/Pexiov/releases"><img src="https://img.shields.io/github/downloads/Rinrroy/Pexiov/total?cacheSeconds=60" alt="downloads"></a>
  <a href="https://github.com/Rinrroy/Pexiov/stargazers"><img src="https://img.shields.io/github/stars/Rinrroy/Pexiov?cacheSeconds=60" alt="stars"></a>
</p>

<p align="center">
  <a href="https://github.com/Rinrroy/Pexiov/releases/download/v1.6.137/Pexiov-1.6.137.apk"><b>⬇️ 下载 Pexiov-1.6.137.apk</b></a>
  &nbsp;·&nbsp; Android 13+
  &nbsp;·&nbsp; <a href="https://github.com/Rinrroy/Pexiov/releases/tag/v1.6.137">更新说明与 SHA-256</a>
</p>

<p align="center">
  <b>简体中文</b> ｜ <a href="README_en.md">English</a> ｜ <a href="README_zh-TW.md">繁體中文</a> ｜ <a href="README_ja.md">日本語</a>
</p>

---

Pexiov 是一款非官方 Android pixiv 客户端，使用 Kotlin + Jetpack Compose 编写，界面基于 [NexioUI](https://github.com/HaoZai000/NexioUI) 与 [SoftGlass](https://github.com/HaoZai000/SoftGlass) 的液态玻璃，支持浏览插画、播放动图、追更漫画和小说。

### 亮点

- **液态玻璃界面**：液态玻璃底栏、渐进模糊顶栏、一镜到底转场与预测性返回，四档材质与壁纸取色，四个主页各自保存顶栏状态。
- **推荐、排行与搜索**：个性化推荐与 pixivision 原生特辑，日 / 周 / 月 / 原创排行与 PixShaft 特色榜，作品、画师、小说搜索，标签组合、在线联想与排序筛选。
- **星标与收藏**：轻点星标先存本地并同步 pixiv 收藏，长按改公开 / 私密与标签，点按收藏按钮的动作也能自定义。
- **阅读体验**：大图缩放、动图原帧播放、漫画左右翻页或连续竖读、1–5 列瀑布流与行距调节。
- **追更与评论区**：系列追更、pixiv 云端追更、「动态」和「我的喜欢」均可切换插画、漫画和小说；详情页直接看评论，还能发评论、回复、表情贴纸并删自己的评论。
- **AI 翻译**：小说双语对照与断点续译；漫画对白识别后原位嵌字回气泡，支持横排、竖排、连体与异形气泡。
- **FANBOX 原生页面**：应用内浏览 FANBOX 推荐与关注流、搜索、创作者方案与投稿详情，并翻译投稿正文。
- **网络与隐私**：免代理直连（ECH）在系统 VPN / 代理下自动让路；匿名使用统计可单独关闭；API 密钥与令牌本机加密保存。

### 社区移植

- iOS：[Akina114/Pexiov-iOS](https://github.com/Akina114/Pexiov-iOS)（SwiftUI 重写，独立仓库，提供未签名 IPA）
- HarmonyOS NEXT：[trusts3596-create/Pexiov-ohos](https://github.com/trusts3596-create/Pexiov-ohos)（ArkTS / ArkUI 原生重构，HAP 调试包）
- Windows：[Linglu233/Pexiov-Windows](https://github.com/Linglu233/Pexiov-Windows)（Electron 桌面复刻，便携版）

> 本项目与 pixiv 官方无关。数据来自 pixiv 公开网页接口与 app-api。请遵守 pixiv 服务条款，控制请求频率。

## 登录

网页授权使用系统 WebView。如果登录页打不开，可在「我的」选择「使用 Refresh Token 登录」。请只使用自己的令牌，切勿分享。登录页加载完成前显示与主题一致的底色和进度指示，进入或返回时不会闪白。登录页加载失败或超时会给出提示，可直接重试，也可改用 Refresh Token 登录。

## 界面预览（部分截图来自早期版本）

<table>
  <tr>
    <td><img src="docs/screenshots/detail-live.webp" width="200" alt="作品详情"></td>
    <td><img src="docs/screenshots/feed.webp" width="200" alt="动态 · 关注"></td>
    <td><img src="docs/screenshots/novel-reader.webp" width="200" alt="小说阅读器"></td>
    <td><img src="docs/screenshots/manga-a.webp" width="200" alt="漫画翻译"></td>
    <td><img src="docs/screenshots/home.webp" width="200" alt="推荐"></td>
  </tr>
  <tr>
    <td align="center">作品详情</td>
    <td align="center">动态 · 关注</td>
    <td align="center">小说阅读器</td>
    <td align="center">漫画对白翻译</td>
    <td align="center">推荐</td>
  </tr>
</table>

<table>
  <tr>
    <td><img src="docs/screenshots/recommend.webp" width="200" alt="推荐"></td>
    <td><img src="docs/screenshots/ranking.webp" width="200" alt="排行"></td>
    <td><img src="docs/screenshots/favorites.webp" width="200" alt="星标"></td>
    <td><img src="docs/screenshots/profile.webp" width="200" alt="我的"></td>
    <td><img src="docs/screenshots/collections.webp" width="200" alt="珍藏册"></td>
  </tr>
  <tr>
    <td align="center">推荐 · pixivision</td>
    <td align="center">排行</td>
    <td align="center">星标</td>
    <td align="center">我的</td>
    <td align="center">珍藏册</td>
  </tr>
</table>

<table>
  <tr>
    <td><img src="docs/screenshots/ranking-special.webp" width="200" alt="特色榜"></td>
    <td><img src="docs/screenshots/search-topic-artists.webp" width="200" alt="题材画师"></td>
  </tr>
  <tr>
    <td align="center">特色榜 · 无废片画师</td>
    <td align="center">搜索 · 题材画师</td>
  </tr>
</table>

## 功能

### 首次使用

首次启动时，跟随引导选择语言、阅读使用声明、设置默认启动页、作品列数、材质和网络。教学页的星标可以轻点和长按练习，操作不会写入真实收藏。覆盖升级不会强制重看，可从「我的 → 设置 → 启动与操作 → 使用引导」进入。

「我的 → 设置 → 启动与操作 → 默认启动页」提供**推荐、排行、动态、我的**四个选项，下次启动时生效。登录后可在「动态」按时间浏览关注画师的新作，或在「我的 → 关注的作者」按公开、非公开分组查看画师和作品预览。

### 检查更新

打开应用或从后台返回时，Pexiov 默认检查 GitHub 最新正式版。可在「我的 → 版本更新 → 更多 → 更新设置」管理自动检查、弹窗提醒和后台更新通知，也可从「我的 → 版本更新」手动检查，更新页里能翻看各版本的更新日志。

「我的 → 缓存管理」按图片缓存、小说译文、漫画译文、标签译文和安装包分类显示占用，可一键清理或单独清理。

从 v1.6.85 起，优先读取 GitHub 发布页，信息不足时再调用 API。点「下载并安装」才会下载，校验通过后由 Android 确认安装。旧版如遇限流，可用本页顶部的 APK 覆盖安装。

### 问题反馈

「我的 → 问题反馈」里有联系我们、GitHub Issues、应用内反馈和开发进度。应用内反馈可以选 Bug 反馈或功能建议，提交后会拿到单号，可在「我的反馈」里看进度；开发进度页公开新功能与修复的进展。

### 星标与收藏

| 操作 | 结果 |
| --- | --- |
| 轻点作品星标 | 先存本地。已登录时同步这幅作品到 pixiv，**新收藏默认公开**。已有收藏保留原来的公开范围和标签。 |
| 再点已亮起的星标 | 只移除本地星标，pixiv 收藏保留。 |
| 长按星标 | 登录后可选公开或私密、编辑标签，或确认删除账号收藏。 |
| 我的 → 我的喜欢 | 切换本地、公开和私密列表。账号收藏可按标签或未分类筛选。同步未确认时，可在本地列表重试。 |
| 我的 → 账号管理 → 同步公开收藏 | 仅更新当前账号的公开收藏副本，不会批量上传本地星标。 |

作品详情右上角的收藏圆钮支持轻点收藏、长按编辑，并保留玻璃按压高光和拖动回弹。

### 浏览、搜索与屏蔽

- 登录后查看个性化推荐，按日、周、月或原创查看排行，用日历切换日期。列表支持 1–5 列和多档行距，保留作品比例。排行页的「特色榜」收录 PixShaft 的一眼沦陷、无废片画师、壁纸、单图、多图五张榜，各带筛选（小众佳作、达标率、手机 / 桌面等），上滑续页。
- 搜索作品、画师和小说，或输入作品 PID。作品搜索默认按关键词查找；要搜标签就在词前加 `#`，可同时写多个标签（如 `#猫 #女の子`）。插画搜索支持排序、日期和热度筛选，小说搜索同样支持热门、日期递减、日期递增和时间范围。输入标签时，登录用户可看到在线联想，未登录或请求失败时使用本地候选。搜索会记住上次的排序与时间范围；单列、瀑布流结果和小说搜索接近底部会自动加载更多，失败时可点重试。按热度排序时，登录后会在第 1 页刷新会员状态：会员可跟随响应游标继续加载全部热度结果；非会员会向 pixshaft.com 借用共享会话继续翻页，借用失败时退回热门预览前 30 条。切到「用户」分类搜索时，还会按题材标签列出 PixShaft 的题材代表画师（每人最多三件代表作），点进画师主页。
- 长按热门标签加入「我的标签」，轻点已存标签可组合搜索。长按搜索历史只删除该条。
- 在作品详情或画师主页屏蔽作品、标签或画师，在「我的 → 屏蔽管理」解除。屏蔽规则由本机账号共用。另有 R-18、R-18G 和 AI 内容开关，成人排行需登录并手动开启；R-18 / R-18G 开关会同步到 pixiv 账号的网页浏览设置（需应用内网页登录）。
- 推荐页可阅读原生排版的 pixivision 特辑。特辑顶栏可分享原文链接；「本文标签」里的漫画相关标签会高亮并标出「漫画特辑」，轻点即可搜索。「我的 → 珍藏册」支持按标签筛选、刷新和翻页，册内插画在应用内打开，小说跳转浏览器。

### 阅读、追更与翻译

- 大图支持双指缩放。漫画可左右翻页或连续竖读，用缩略条跳页。动图在详情页按原帧时序播放，轻点暂停或继续，下载时可选择动图 GIF 或静态封面。
- 小说支持阅读、导出 TXT 和按段落续读。从「我的 → 浏览历史」返回上次阅读位置。**清空历史也会清除小说阅读进度。**
- 登录后从漫画或小说详情打开「系列目录与追更」。追更记录按账号保存在本机，打开「我的 → 系列追更」时检查更新，也可手动刷新。画师新作通知在设置中单独开启。
- 「我的喜欢」和动态的「关注者」「好P友」「最新」可切换插画、漫画和小说；追更列表还包含「pixiv 云端追更」，读取 pixiv 账号里追更的小说系列（需应用内网页登录）。
- 插画 / 小说详情页内嵌评论区，可看评论、展开回复、进入完整评论页；在应用内网页登录过 pixiv 后还能写评论、回复、发表情贴纸（4 套 40 个）并删除自己的评论。
- 「我的 → FANBOX」或打开 fanbox.cc 链接会进入原生 FANBOX 页面：推荐与关注流、搜索与标签、创作者方案与投稿列表、投稿详情（会员限定内容会提示加入会员）以及投稿正文翻译。
- 翻译支持两组 OpenAI 兼容服务配置和 Ollama，可导入 `prompt-inject.md` 或 dsh-purge 的 `/override` JSON 规则。支持断点续译、识别拒译和单段重试。翻译时原文会发送给所选服务，API 密钥在本机加密保存。
- 识别为漫画的作品可在全屏阅读页逐页 AI 翻译对白，并把译文原位嵌回气泡：支持横排、竖排、连体与异形气泡，深色气泡上的反白字会按对比度处理；可切换原文与译文、重译当前页、翻译全部页，漏字可补译，进度按页缓存。特辑正文不做翻译，翻译对象是漫画页内对白。

### 下载与其他设置

- 在作品详情保存当前页或全部原图，全屏看图还可指定页码。「我的 → 下载队列」支持暂停、继续、单项或批量重试。重新打开应用后可恢复等待中的任务，清理已完成记录会保留相册图片。
- 图片存入 `Pictures/NexioPixiv`，小说存入 `Download/NexioPixiv`。可按类型分目录，图片可用「画师 - 标题 - id_p页」命名。 「设置 → 保存设置 → 保存到相册的顺序」可选择新保存图片的页序：默认「正序」按软件页序排列，「倒序」从最后一页排到第一页；只影响之后入队的保存，已排队的任务和 GIF 不变。相册按最新保存在最前显示时就能看到所选页序，具体排列仍取决于相册的排序方式。
- 支持站内链接接管、划词打开、简体中文、繁體中文、英语和日语切换、液态玻璃底栏、渐进模糊顶栏、四档材质及壁纸取色。四个主页分别保存顶栏状态，切换、刷新或滑动后渐进模糊更稳定，底栏选中态与左右滑动保持同步。免代理直连（ECH）可在「设置 → 网络」开启，检测到系统 VPN 或代理时会自动让路，断开后自动恢复。

## 构建

```bash
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug

export PEXIOV_KEYSTORE=/path/to/pexiov.jks
read -rsp "Keystore password: " PEXIOV_STOREPASS
export PEXIOV_STOREPASS
./gradlew :app:assembleRelease
unset PEXIOV_STOREPASS
```

签名发布包使用自己的密钥库，别名为 `pexiov`，密钥与密钥库密码相同。自签名包无法直接覆盖使用其他签名的安装包。

项目依赖 NexioUI `0.2.2-pexiov1`：基于官方 NexioUI 0.2.2 打了本地补丁 `docs/nexioui-0.2.2-pexiov1.patch`（修复二级菜单锚点错位），**JitPack 上没有这个版本**，构建前需要先跑一次 `bash tools/build-nexioui-patch.sh` 把补丁版发布到 `mavenLocal`（会 clone 上游 0.2.2 并本地构建）。SoftGlass `0.1.12` 通过 `includeBuild("renderer")` 从本仓库的 `renderer/` 模块构建，不走 JitPack。底栏横排 `horizontalItems` 等库特性在 0.2.2 已内置；详情页一镜到底用库官方形变 API（`rememberMorphTransition` / `MorphOverlayPage` / `LiveMirroredMorphBackdrop` + `morphSourceExclusion`），预测性返回统一走 `rememberNavigationBack` / `NexioNavStack.predictiveBackEnabled` / `LocalNexioPredictiveBackEnabled`。

- AGP 9.5.3 · Kotlin 2.5 · Compose BOM 2026.12.00 · minSdk 33 · compileSdk 37.2
- NexioUI 0.2.2-pexiov1（mavenLocal，见上）、SoftGlass 0.1.12（本仓库 `renderer/`）、OkHttp、Gson、Coil、Palette、Miuix、pixiv-premium-session

PixShaft 的借号与数据接口都直连上游（借号 pixshaft.com、数据 open.pixshaft.com）；开发者凭据构建时从 `local.properties` / 环境变量 `PIXSHAFT_CLIENT_ID` / `PIXSHAFT_CLIENT_SECRET` 注入、随包内嵌，已与作者确认；没有凭据的构建不借号，非会员热度搜索直接退回热门预览前 30 条（上游按设备 5 小时 5 次借号限流）。注意：借用共享会话会向 pixshaft.com 发送你的 pixiv 账号 UID 和搜索关键词（不属于匿名统计），详见应用内隐私政策第五节。

## 检查与测试

```bash
bash tools/check_rules.sh          # 规范护栏
./gradlew :app:ktlintCheck         # ktlint（有既有基线，见 app/config/ktlint/baseline.xml）
./gradlew :app:testDebugUnitTest   # JVM 单测
./gradlew :app:assembleDebug       # 编译检查
```

向任意分支推送代码，或新建、重新打开 PR 及更新 PR 提交时，[`build.yml`](.github/workflows/build.yml) 会构建 Debug APK。工程约定检查、ktlint 和单测在独立的 job 中运行，与构建并行。

在 **Actions → Build → Run workflow** 中可选择 `debug` 或 `release`，并填写完整的 commit SHA（留空使用所选分支或标签）。分支、PR 和手动构建的 APK 文件名包含构建类型和提交哈希的前 8 位，例如 `Pexiov-debug-197a803f.apk` 或 `Pexiov-release-197a803f.apk`。

手动和标签触发的 Release 构建都会使用 `apksigner` 签名并验签，随后在 Actions 中分别上传一个签名 APK 和对应的 R8 映射文件，例如 `Pexiov-release-197a803f-mapping.txt`。签名需要仓库 Secrets `KEYSTORE_BASE64` 和 `KEYSTORE_PASSWORD`，`KEY_ALIAS` 默认为 `pexiov`，`KEY_PASSWORD` 默认使用密钥库密码。

推送以 `v` 或 `V` 开头的标签会构建 Release APK，自动生成 GitHub Release 说明并附上安装包。例如，`v1.6.135` 对应 `Pexiov-1.6.135.apk` 和 `Pexiov-1.6.135-mapping.txt`。

## 致谢

| 项目 | 作者 |
| --- | --- |
| 旧版图标设计 | [Alittlejelly](https://github.com/Alittlejelly) |
| 功能与数据层参考 | [Silorny / Hikari-Pixiv](https://github.com/silorny/Hikari-Pixiv) |
| UI 修改与横屏适配 | [Sennagi](https://github.com/Sennagi) |
| 首次引导设计参考 | [NexioSchedule](https://github.com/HaoZai000/NexioSchedule) |
| NexioUI / SoftGlass | [HaoZai000](https://github.com/HaoZai000) |
| Miuix | [Yukonga](https://github.com/compose-miuix-ui/miuix) |
| 技术支持 | [SoxiaLiSA](https://github.com/SoxiaLiSA) |
| 社区贡献 | [suiren0219](https://github.com/suiren0219) / [tanxue0118](https://github.com/tanxue0118) / [SystemTemp](https://github.com/SystemTemp) |
| OkHttp / Gson | [Square](https://github.com/square/okhttp) / [Google](https://github.com/google/gson) |
| Coil | [Coil-kt](https://github.com/coil-kt/coil) |
| kotlinx-datetime | [JetBrains](https://github.com/Kotlin/kotlinx-datetime) |
| AndroidX / Jetpack Compose | [Google](https://developer.android.com/jetpack/androidx) |

## 许可

AGPL-3.0，见 [LICENSE](LICENSE)。NexioUI / SoftGlass 等上游库各自的许可证见其仓库。
