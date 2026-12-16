# Pexiov 项目交接说明（AGENT.md）

给新会话的上下文笔记。读这一份就够开工；细节不确定时再翻代码或 `git log`。

## 一、这是什么

Android 客户端 **Pexiov**（包名 `com.nexio.pixiv`），用来浏览 pixiv 排行、搜索、收藏，不启动 pixiv 官方 App。
仓库 `https://github.com/Sennagi/Pexiov`（远程名 `origin`）。
当前版本 **1.4.4（versionCode 144）**；已发布 v1.0.0 / v1.2.0 / v1.3.0 / v1.4.0 / v1.4.1 / v1.4.2 / v1.4.4（v1.4.3 坏包已删）。
**规矩：成品没被主人确认前，不要发布 release。**
**推送**：日常推 `git push origin main`；22 端口不通时用 `git push ssh://git@ssh.github.com:443/Sennagi/Pexiov.git main`。

## 二、环境（Windows 本机）

| 项 | 值 |
| --- | --- |
| 项目目录 | `D://All_Project//Androidapp_Project//Pexiov` |
| Android SDK | `D:/All_Project/Android_SDK`（platform 37.2） |
| JDK | `D:/All_Project/Android/.gradle/jdks/azul_systems__inc_-21-amd64-windows.2` |
| Gradle | `$GRADLE_USER_HOME/wrapper/dists/gradle-9.6.1-bin/4ticwg1pgcbps2hj28r8so764/gradle-9.6.1/bin/gradle`（`GRADLE_USER_HOME=D:/All_Project/Android/.gradle`） |
| 签名 keystore | 环境变量传：`PEXIOV_KEYSTORE`（jks 绝对路径）、`PEXIOV_STOREPASS`，alias `pexiov`，**在仓库外，勿提交** |
| 设备 | 平板 `192.168.10.197:5555`（横屏 3008×1880 @450dpi），手机 `192.168.10.248:5555`；adb 在 `D:/All_Project/Android_SDK/platform-tools/adb.exe` |

构建与检查（先 `unset http_proxy https_proxy HTTP_PROXY HTTPS_PROXY all_proxy ALL_PROXY`）：

```sh
gradle :app:assembleDebug --console=plain   # 或 assembleRelease
gradle :app:ktlintCheck :app:testDebugUnitTest :app:assembleDebug --console=plain
gradle :app:ktlintFormat --console=plain   # 自动修格式 / 导入顺序
bash tools/check_rules.sh                                             # 规范护栏（prefs / HttpClient / Gson / 格式文件）
```

规范验收口径：`ktlintCheck` 通过、单测 30/0/0/0、`check_rules.sh` 全过、release APK 约 3,093,193 B。
仓库不配置 GitHub Actions 自动构建（已取消 `build-test.yml`），全部检查本地手动执行。

装包（debug 与 release 共用同一签名，`-r` 覆盖安装保留登录态与收藏）：

```sh
adb -s <设备> install -r app/build/outputs/apk/debug/app-debug.apk
adb -s <设备> shell am start -n com.nexio.pixiv/.MainActivity
```

截图：`adb -s <设备> shell screencap -p //sdcard/x.png` + `pull`。手机常息屏（`mWakefulness=Dozing`），先 `input keyevent 26` 唤醒。

## 三、技术栈

AGP 9.5.3 / Kotlin 2.5.0 / Compose BOM 2026.12.00 / compileSdk 37.2 / minSdk 33 / versionName 1.4.4 / versionCode 144。
版本全部收在 `gradle/libs.versions.toml`（唯一出处）。
UI 全部用 **NexioUI 0.1.11**（JitPack，源码在 `refs/NexioUI/` 可查）+ **SoftGlass 0.1.9**。
OkHttp、Gson、Coil、Palette、kotlinx-datetime。
测试：JUnit 4.13.2（JVM 单测）。格式：ktlint Gradle 插件 15.0.1 + CLI 1.8.0，规则集 `ktlint_code_style = android_studio`（见 `.editorconfig`）。
Release：`isMinifyEnabled = true` + `isShrinkResources = true`（R8），规则见 `app/proguard-rules.pro`。

## 四、代码结构

```
app/src/main/java/com/nexio/pixiv/
├── MainActivity.kt          edge-to-edge、透明手势条
├── data/
│   ├── PrefsKeys.kt         全部 prefs 文件名 + 键名唯一出处（L1-1）
│   ├── Illust.kt            作品模型（含 masterUrl / thumbUrl）+ RankingMode / SearchBatch / RecommendedTag
│   ├── PixivUser.kt         画师模型（userId / name / avatarUrl / profileUrl）
│   ├── PixivRepository.kt   网络请求编排：排行、R18、推荐、相关、搜索、网页搜索、PID 详情、用户搜索、标签墙
│   ├── PixivParsers.kt      纯逻辑：各接口 JSON → 模型（可单测）
│   ├── PixivUrls.kt         纯逻辑：各接口 URL 拼接 / 查询串编码 / 分页（可单测）
│   ├── SearchRules.kt       纯逻辑：门槛匹配、翻页预算、跨页去重、末页判断（可单测）
│   ├── AppHttp.kt           OkHttpClient 唯一出处（newBuilder() 复用连接池）
│   ├── AppJson.kt           Gson 唯一出处
│   ├── AuthManager.kt       PKCE 登录、token 续期、is_premium
│   ├── AppSettings.kt       列数、行高、收藏数/浏览量下限、按热度/最新、原图开关、R18、触感
│   ├── FavoritesStore.kt    本地收藏 + 账号同步
│   ├── SearchHistory.kt     搜索历史
│   ├── ImageSaver.kt        保存原图到相册
│   └── ErrorText.kt         网络错误文案
└── ui/
    ├── NexioPixivApp.kt     根布局：主题、图片加载器（带 Referer）、Scaffold、页面栈
    ├── MainTopBar.kt        主页顶栏（渐进模糊 + 折叠标题栏）
    ├── MainPagerContent.kt  主页四 tab 的 HorizontalPager 内容
    ├── RankingViewModel.kt
    ├── components/          IllustTile（近期上新卡外壳）、IllustTileArtwork（CardCache / 倒影素材 / 占位卡 / 主色取色）、
    │                        IllustReflection（倒影玻璃算法）、IllustCard、PexiovBottomBar + PexiovLiquidBottomBar（液态档底栏）、
    │                        PexiovNavigationRail、TopBarDateRow、AppIcon、DetailPageBackdrop
    ├── glass/               AppMaterialSettings（材质档）、LiquidGlass
    ├── theme/               Theme.kt
    └── screens/             Ranking / Recommend / Search（SearchWidgets：筛选行 / 标签墙 / 画师行）/ Detail / ImageViewer /
                             Login / Favorites / Settings / About
```

单测（JVM）：`app/src/test/java/com/nexio/pixiv/data/` 下 `PixivParsersTest`、`PixivUrlsTest`、`SearchRulesTest`、`IllustTest`。
工具脚本：`tools/pxfetch.py`（命令行抓排行，只依赖 Python 标准库）、`tools/check_rules.sh`（规范护栏）。

## 五、接口一览（pixiv 两种来源）

- 排行（网页 JSON，无需登录）：`https://www.pixiv.net/ranking.php?mode=day|week|month|day_original&date=YYYYMMDD&format=json`
- R18 排行（app-api，需登录）：`app-api.pixiv.net/v1/illust/ranking?mode=day_r18|week_r18|day_male_r18|day_female_r18`
- 推荐：`v1/illust/recommended`（需登录；响应带 `next_url`，上滑触底按 next_url 续接下一页）
- 相关：`v2/illust/related`
- 热度：`v1/search/popular-preview/illust`（非会员只有前 30，不能翻页）
- 搜索（登录）：`v1/search/illust?sort=date_desc|popular_desc&offset=`
- 搜索（未登录，网页）：`www.pixiv.net/ajax/search/artworks/{q}?...&order=date_d&p=页号` → 取 `body.illustManga.data`，每页约 36 条，**没有 bookmarkCount**
- PID 详情（网页）：`www.pixiv.net/ajax/illust/{id}` → `tags` 是对象（`tags.tags[].tag`），不是数组
- 用户搜索（需登录）：`v1/search/user` → `user_previews[].user`
- 图片域 `i.pximg.net` 必须带 `Referer: https://www.pixiv.net/`

## 六、本轮已做（待验证）

1. **搜索 400 修好**：`PixivRepository.search()` 在无 token 时直接转 `searchWeb()`；网页搜索先 `warmUp()` 打一次首页拿 Cookie。
2. **PID 搜索**：搜索框输入 ≥6 位纯数字 → `illustDetail(id)` → 直接开详情页；失败提示「没找到 PID xxx 的作品」。
3. **画师搜索**：登录后搜索结果顶部出现「画师」区（头像 + 名字 + UID，点开 pixiv 主页）。
4. **标签墙缩略图**：未登录走 `fallbackTags(8)`，8 个固定标签并发取搜索结果首图；失败回退纯色渐变。
5. **收藏数下拉修好**：根因是下拉菜单要注册进 NexioUI `Scaffold` 的弹层宿主，而搜索页属于二级页面栈、在根 Scaffold 之外 → 给 SearchScreen 自带了一个零 insets 的 Scaffold。已实测能展开并选中。
6. **底栏果冻收敛**：删掉自绘的 shift/stretch 整条动画（原来 0.28 阻尼过冲很晃），改成和 NexioUI BottomBar 同一套参数：按压 2dp 放大 + stretch 0.012 + translation damping 0.032 + tanh 阻尼。
7. 搜索页布局：未登录时隐藏排序/收藏数筛选，改为一行说明「网页接口只按最新排序，收藏数筛选要登录」；搜索历史改成整行条目（四列里太挤）。
8. 清空输入框（右侧 ×）会同时回到标签墙，不再停在上次结果里；网页结果没有浏览量，`IllustCard` 在 viewCount=0 时只显示尺寸。

### 追加改动（第二轮反馈）

- 搜索类型选择：登录后出现「作品 / 画师」分段控件，默认作品；画师模式只查用户，作品模式才显示排序与收藏数筛选。作品模式输入 ≥6 位纯数字仍直开 PID 详情。
- 画师头像补全：app-api 的 `v1/search/user` 不回头像，补一次网页 `ajax/user/{id}?full=1` 取 `body.image`；取不到就用名字首字母兜底。
- 标签墙：改成 `LazyColumn` 里按 8 个一组（4 列 × 上下两格）手动排布；每列两格高度互补（总和 1.8 列宽），整块上下边缘齐平，行内仍留 0.82–0.98 的轻微错落。标签名 1 行截断、字号 10sp。

### 收藏数筛选（第三轮）

- 档位扩到 6 档：不限 / 500+ / 1000+ / 5000+ / 1万+ / 5万+。
- 过滤改到仓库层 `searchFiltered()`：一页凑不够目标条数就自动往后翻（最多 6 页），避免高门槛直接空白；app-api 30 条/页、网页 36 条/页，不足 20 视为最后一页。
- 选大于 0 的门槛会自动切到「按热度」——高收藏作品都在热度序里，按最新筛几乎必然 0 条。
- 输入框搜索后会清空，所以另存 `lastQuery` 给筛选/排序切换时重跑用。
- 未登录（网页接口没有 bookmarkCount）不套筛选；空态会提示「没有找到收藏数超过 N 的作品」。

### 排序与筛选解耦（第四轮，主人的反馈）

- 搜索后不再收起搜索框，输入内容保留（原来 `expanded = false` 会把文字藏起来）。
- 切收藏数不再动排序（上一版的自动切热度已移除）。
- 「按最新」时不显示收藏数下拉，改显示一行「按时间排序不筛收藏数，切回按热度可用」；`effectiveMin` 在时间序下按 0 处理。
- 收藏数筛选只在「按热度 + 已登录」时生效；验证：500+ / 5000+ 都能出结果。

### 排序改成按收藏 / 按最新（第五轮）

- `AppSettings.searchSort`：0 = 按收藏（服务端 popular-preview，本身就是收藏序），1 = 按最新（date_desc）。默认 0。
- 试过「多抓几页本地按收藏数排」，结果最新页里的作品收藏普遍低，高门槛直接空白，已放弃。
- 收藏数筛选只在按收藏时显示；按最新换成一行说明。输入框在搜索后保留文字。
- 旧字段 `searchByPopular` / `popularSearch` 已删除，改用 `searchSort`。

### 搜索页重构（第六轮，主人截图反馈）

- 排序只留「热度 / 最新」两档：热度=服务端 popular-preview（非会员就 30 条），最新=date_desc。
- 新增**筛选面板**（BlurBottomSheet，挂在 SearchScreen 自带的 Scaffold 上）：最低收藏数 6 档 + 最低浏览量 5 档，重置 / 应用。筛选在仓库层 `searchFiltered(minBookmarks, minViews)` 里生效，多翻几页凑够数。
- 搜索结果不再显示名次（`IllustCard(showRank = false)`），翻页后不会出现 #1、#2 重号。
- 搜索状态放到 `SearchSession` 单例：二级页被详情页盖住会重建，这样回来文字和结果都还在。
- 搜索后 `focus.clearFocus()` 收起光标，文字保留。
- `SegmentedControl(selectOnPress = true)`：解决第一下点不动、要点两下的问题。
- **坑**：NexioUI `SearchBar` 在 `expanded == false` 时会 `onQueryChange("")` 清空输入，必须过滤掉这个空值，否则搜索词会被抹掉。
- 筛选面板内容要留 `padding(top = 56.dp)`，否则和弹层标题叠在一起。

### 第七轮小修

- 筛选后「加载更多」：抽出 `loadMore()`，列表底部加按钮、空态加「继续往后找」；筛选把整页滤光时不会卡住。
- 退出搜索页（回主页）时 `DisposableEffect` 清空 `SearchSession`，下次进来是干净的空输入框；从详情页返回仍然保留搜索词与结果。
- 注意：`DisposableEffect` 只在搜索页真正退出时触发，不要把清空逻辑挪进组合内部。

### 第八轮（滑动切页 / 手势条 / 图标）

- 主页四个 tab 换成 `HorizontalPager`，底栏点击与左右滑动共用 `tab`；`beyondViewportPageCount = 0`，避免两个列表同时挂同一个 `LazyListState`。
- `MainActivity` 用 `enableEdgeToEdge(SystemBarStyle.auto(透明, 透明))` + `window.isNavigationBarContrastEnforced = false` 关掉系统给手势条加的半透明底。
- **真正的遮罩来源**：主页 `Scaffold` 没设 `contentWindowInsets`，内容被 `padding(bottom = padding.calculateBottomPadding())` 顶到手势条上方，底下露出白色背景层。改成 `contentWindowInsets = WindowInsets(0,0,0,0)` 并去掉那段 bottom padding，内容就会铺到屏幕底边、从手势条后面滑过。列表自身已有 96–110dp 的 bottom contentPadding，不会挡内容。
- 应用图标（最终版）：**只用主人给的原图，不许改图/重绘**。原图存在 `/storage/emulated/0/Pictures/1797328174779.png`（1536px，其实是粉底白 P + 四周白边）。
  - 前景：`drawable-{mdpi..xxxhdpi}/ic_launcher_foreground.png`，108dp 画布上把原图等比缩到 72dp 居中（84dp 还是显大，主人又让缩了一次）（`/tmp/iconbuild/GenIcon.java` 生成，PIL 没装；用 JDK ImageIO）。
  - 背景：`drawable/ic_launcher_background.xml` 纯粉 #F78CB8。
  - 关于页 `AppIcon` 把前景放大 1.59 倍（对应 72dp 前景，原图里粉块只占画布 52%；改前景比例时这个倍率要同步改），并用 `continuousClip(28.dp)` 裁掉白边，否则会看到「白框套框」。
  - 版本 1.4.1（141）已发布。

### 底栏拖动落点 / 卡住修复（第九轮）

- 落点原来取 `capsule.centerPx`（弹簧滞后 ~0.15s，拖到屏幕边松手时胶囊还没到，算出来是相邻格，导致最左/最右切不到）。改成跟踪手指的 `dragLeft`（已夹在 `minLeftPx..maxLeftPx`）再 `indexAtLeft()` 取整。
- `awaitEachGesture` 里用 `try/finally`：手势被取消（系统打断/重组）时也按跟手位置落回最近格并 `settleToSlot`，不再停在半路。
- 主页 pager 回写 `tab` 改用 `pagerState.settledPage`，不再用 `currentPage`（滑动途中会跳中间页，回写会打断 `animateScrollToPage`，把页面卡在两页之间）。

### 第十轮：材质档修复 + miuix 风格统一 + 液态玻璃调参

- **材质档切不动的根因**：`PexiovBottomBar` 的 `glassStyle = remember(isLightTheme)` 没把 `NexioMaterial.level` 放进 key，切档不重建；且设置页只写内存不持久化。现在：`AppSettings.materialLevel` 持久化（0 柔光/1 液态/2 磨砂/3 无材质），主入口 `LaunchedEffect` 落到 `NexioMaterial.level`，底栏 remember key 加 `materialLevel`。
- **液态档调参**（对照 Kyant0/AndroidLiquidGlass、CZero 反编译、NexioSchedule）：底栏液态 lens 用 `LiquidLens(5.dp, 25.dp, chromaticAberration = 0.6f)`（NexioSchedule 的 5/25 小控件口径 + CZero 的色散开关），模糊 10→6dp，底色 alpha 0.62→0.3；无材质档底色实化。SoftGlass 的 liquidClear/位移场/7 采样色散已覆盖 Kyant 核心，不需要换库。
- **miuix 统一**：筛选面板自绘胶囊 → `BasicComponent` 单选行 + `NexioIcons.Basic.Check` 打勾（miuix RadioButtonPreference 风格）；设置页「排行来源」死行改 `BasicComponent` 无箭头；三个下拉补 `liquidGlassBackdrop`。NexioUI 本身就是 miuix 派生，其余页面组件已对齐，不需要引 miuix 原库。
- 筛选面板布局：标题留白放滚动区外，选项区 `heightIn(max=480.dp).verticalScroll`，重置/应用按钮固定在底部不随滚动。

### 第十一轮（筛选满高 / 星标直切 / 液态光照）

- 筛选面板显示不全：`BlurBottomSheet(isAlwaysExpanded = true)` 打开即满高，选项区 `weight(1f).verticalScroll`，重置/应用固定底部 + `navigationBarsPadding`。之前 `heightIn(max=480.dp)` 会把面板撑出屏幕。
- 详情页星标：删掉 `MorphDropdownMenu`（加星标/保存原图两项菜单），改成 `IconButton` 单击直接 toggle；保存原图只走页面大按钮。
- 液态档底栏加强（对照主人发的 CZero 截图）：`LiquidLens(8dp, 36dp, chromaticAberration=1.2f)` + bodyDensity 0.32 + reflectionStrength 1.0 + lightIntensity 2.0；按压光斑由 InteractiveHighlight 跟手指，即「长按出现带光照折射的液态玻璃」。
- **教训**：用 python 大段替换 SearchScreen 时差点把 TagWall 整段吞掉（git checkout 恢复后改用精确锚点替换）。改大文件前先确认锚点唯一。

### 第十二轮（筛选面板高度 / 液态玻璃再调）

- 筛选面板按钮跑出屏幕：试过 `isAlwaysExpanded`、写死屏高 72%、横向胶囊、写死 56% 都不对（弹层标题区也会占高度）。**最终定稿：不写死高度**，弹层按内容自适应；选项区 `heightIn(max = 300.dp).verticalScroll`，`BasicComponent` 行 `insideMargin = 6dp` 压紧，按钮固定在滚动区下方 + 底部 20dp。实测「重置 / 应用」完整在屏内、距手势条有留白（选项区 240dp 上限 + 底部 40dp）。
- 液态玻璃：读完 `refs/AndroidLiquidGlass`（Kyant0）确认 SoftGlass 的 `uLiquid` 分支已复刻其位移场 `circleMap` 与 7 次采样色散；`NexioMaterial.chromeGlassStyle` 在 Liquid 档会 `liquidRefraction = true + liquidClear()`。底栏再叠：edgeWidth 120f、bodyDensity 0.45、innerColorWhite 0.1、saturation 1.5、lens 14/52dp、色散 1.6，按压时随 `pressProgress` 放大到 20/78dp、色散 3.0。
- 另外在 `onDrawSurface` 给液态档画了一圈淡彩边（横向彩虹渐变描边 1.6dp），白底上也能读出一层液态质感。
- **限制**：底栏下方往往是页面白色背景，没有可折射的内容，所以看起来只是「透明玻璃」；要看到彩边/扭曲必须让图片滑到底栏后面。已加顶部高光带 + 底缘反光，白底上也能读出一层玻璃。
- 详情页星标：单击直切（`IconButton`），保存原图仍走页面大按钮。

### 日历弹层（第十三轮）

- `TopBarDateRow` 的日历弹层：高度 `screenHeightDp * 0.50f`（62% 会顶到手势条），日历 `weight(1f)`，「回到最新一期」放最下方、底部留 56dp。实测日期完整、非全屏、按钮与手势条有明显间距（对齐筛选面板的观感）。

### 实测结论（虚拟屏 25/26/27/28/29/30/31/33/42/43/44/45/49）

- 标签墙 8 个标签都带上了搜索结果首图缩略图。
- 输入「初音ミク」出结果，不再 HTTP 400。
- 输入 PID `153267573` 直接进详情页（标题 log / nabi / 标签 / 保存原图）。
- 收藏数下拉能展开能选中（`500+` 生效）；未登录时按设计隐藏。
- 登录态：作品/画师切换正常，画师搜索（nabi）出头像与 UID。
- 收藏数 5000+ + 按热度搜「初音ミク」能正常出结果（已验证）。


## 七、待办 / 下一步

- [x] 版本 1.4.4（versionCode 144）已发布，APK 已上传 Release（资产名 `Pexiov-v1.4.4.apk`）。
- [ ] 详情页 hero 大图不显示问题（遗留）。
- [ ] 手机端（192.168.10.248）网络需通 pixiv 后再复验卡片。
- [x] 规范优化第二批：GitHub Actions CI + PixivRepository 纯逻辑单测（28 条）。
- [x] 规范优化第三批：ktlint、AppHttp/AppJson 收口、结构拆分、check_rules.sh 护栏。

## 八、踩过的坑（务必遵守）

1. **玻璃控件必须画在 `layerBackdrop` 录制子树之外**，否则 RenderThread 栈溢出 SIGSEGV。
2. `BlurBottomSheet` 的 content 是 Box 作用域，要自己包 Column；header/endAction 会和日历翻月箭头重叠。
3. `NexioIcons.Search` / `Close` 在 `NexioIcons.Basic` 子对象里。
4. NexioUI 的 BottomBar 不接受自定义 SoftGlassStyle，要定制就自绘（现用 `CapsuleSelector` + `capsuleSliderPill` + `InteractiveHighlight`）。
5. **NexioUI 所有弹层（下拉、Dialog、BottomSheet）都要挂在 Scaffold 的 `popupHost` 上**。页面栈里的二级页不在根 Scaffold 内，必须自带 Scaffold，否则弹层点了没反应（不报错）。
6. `INSTALL_FAILED_*` 信号冲突先问用户，不要擅自卸载（会丢登录态与本地数据）。
9. 卡片取图必须用 `LocalImageLoader.current`（应用注入、带 Referer）；`context.imageLoader` 是全局单例，取 `i.pximg.net` 全失败。
10. 卡片倒影 `saveLayer` / 遮罩边界要对齐整数像素，否则接缝处留 1px 黑线。
8. Gradle 内存紧张（`org.gradle.jvmargs=-Xmx4096m`），长时间构建用后台任务，别在前台命令里硬等。

## 九、测试流程（主人要求）

真机验证走 adb（平板 / 手机地址见第二节）：`screencap` 截图、`uiautomator dump` 取 bounds 定位节点。

## 十、写作规矩

界面文案中文、句子短；不要自称 AI；不要替主人决定；发布类动作等确认。

## 十五、回滚图源功能（2026-12-15）

- 主人决定回滚「图片源 / 接口中转」：普通用户门槛太高。已删除 `ImageHost`、`ApiRelay`、设置页「图片源」组与两个弹窗，图片与接口恢复直连 pixiv。
- **顺手修了 .gitignore**：原来写的 `data/` 把 `app/src/main/java/com/nexio/pixiv/data/` 整包排除了，仓库里一直缺这 8 个源码文件；改成 `/data/`（只忽略仓库根目录的 data）后已补进仓库。
- 发布前记得把 versionName 提到 1.4.3（1.4.2 已被占用）。

## 十六、失败提示居中与重试（2026-12-15 · v1.4.3）

- 三个列表页（排行 / 推荐 / 搜索）的失败态统一改成 **`Box(fillMaxSize, contentAlignment = Center)` 垂直水平居中**，下面跟一个「再试一次」`FlatTextButton`。
- 之前的问题：`Box` 没设 `contentAlignment`，`StateCard` 贴左上角，被浮层 `ProgressiveBlurTopBar`（大标题 + 搜索/刷新按钮）压住，文字和图标叠在一起。
- 搜索页原来失败后只能退出重搜，现在重试按钮会取 `SearchSession.lastQuery`（回退 `SearchSession.query`）再跑一次 `doSearch`。
- 版本 1.4.3（versionCode 143）→ 复核后重发为 1.4.4（versionCode 144）。
- [x] 版本 1.4.4 已发布，APK 已上传 Release。

## 十七、Release 上传踩坑（2026-12-15）

- 用 urllib 手写 multipart 往 `uploads.github.com` 传 APK，GitHub 不解析 boundary，**把整个 body 当文件**，APK 前面多出 163 字节 multipart 头 → 手机安装报「解析软件包时出现问题 (33) packageInfo is null」。
- 正确姿势：`curl --data-binary @app-release.apk -H "Content-Type: application/octet-stream" ".../assets?name=xxx.apk"`，不要自己拼 multipart。
- 上传后必须抽查：asset size 与本地一致、range 取前 4 字节为 `PK\x03\x04`。
- 同名 asset 删掉重传会被 CDN 缓存命中（旧的坏文件还在），换文件名才能立刻生效。
- v1.4.3 的坏 release 已删除；v1.4.4 的资产文件名为 `Pexiov-v1.4.4.apk`。

## 十八、规范优化第二三批（2026-12-16）

- **L2 纯逻辑抽离 + 单测**：`PixivRepository` 只剩编排，解析 / URL / 搜索规则分别进 `PixivParsers`、`PixivUrls`、`SearchRules`（均 `internal object`），`PixivRepository` 全部委托调用。JVM 单测 4 个文件 28 条，`testDebugUnitTest` 28/0/0/0。
- **L1-4 CI**（现已取消，见第二十一节）：`.github/workflows/build-test.yml`，单 job 顺序 `check_rules.sh` → `ktlintCheck` → `testDebugUnitTest` → `assembleDebug`，`concurrency` 同 ref 取消旧跑。
- **L1-3 ktlint**：插件 `org.jlleitschuh.gradle.ktlint` 15.0.1，CLI 1.8.0。`.editorconfig` 设 `ktlint_code_style = android_studio` 并显式 disabled 8 条与现有代码 / Compose 冲突的规则（每条带原因注释）；`ktlintFormat` 自动修了约 20 个文件的缩进与导入顺序。
- **AppHttp / AppJson 收口**：所有 `OkHttpClient()` / `Gson()` 只允许出现在 `AppHttp.kt` / `AppJson.kt`；`NexioPixivApp` 图片加载器用 `AppHttp.newBuilder()`，`AuthManager` / `ImageSaver` / `FavoritesStore` / `SearchHistory` 全部改走单例。
- **护栏 `tools/check_rules.sh`**：4 条规则（prefs 键唯一出处、OkHttpClient 唯一出处、Gson 唯一出处、格式约定文件与 ktlint 插件存在），配合 `.gitattributes`（`* text=auto eol=lf`，防止 CRLF 把 shell 脚本弄坏）。
- **结构拆分**（行为零变化）：
  - `PexiovBottomBar.kt`(107) → `+ PexiovLiquidBottomBar.kt`(525，液态玻璃档底栏 / lens / shader)
  - `IllustTile.kt`(304) → `+ IllustTileArtwork.kt`(131，`CardCache` / `CardArtwork` / `TilePlaceholder` / `dominantCardColor`)
  - `NexioPixivApp.kt`(373) → `+ MainTopBar.kt`(91) `+ MainPagerContent.kt`(65)
  - `SearchScreen.kt`(600) → `+ SearchWidgets.kt`(232，`FilterChipRows` / `TagWall` / `UserRow`)
- 验收：`ktlintCheck` 通过、单测 28/0/0/0、`assembleDebug` 通过、`assembleRelease` 3,093,193 B、平板 197 冷启动无 FATAL。

## 十九、卡片渐进加载 + 下拉刷新 + 二级页采样框架（2026-12-16）

- **推荐 / 排行去「为你推荐」小标题**（推荐页 `hint` 项删除），未加载直接出 `TileSkeleton`（灰卡 high = 宽 × 2 + 脉冲 `rememberTilePulse`，不占位旋转动画），推荐与排行共用（单列 4 个、多列 `columns * 4`）。
- **`IllustTile` 三段渐进**：占位灰卡+脉冲 → 64px 预览（轻微模糊+主色渐染）→ 512px 完整（封面+倒影+主色就绪才淡入）；高度 `Animatable` 从 `TilePlaceholderRatio(0.5)` 动画到真实比例。`CardCache` 两段 LruCache（CardArtwork 28MB / CardPreview 4MB）+ `loadDispatcher = IO.limitedParallelism(4)`。
- **尺寸占位记忆**（修「滑动回来网格全在变形」）：`CardCache.ratioCache` 按 `illust.id` 记住已知比例，滚出屏幕再滚回来的卡片直接以真实比例起，不再从 0.5 重新长一遍 → 瀑布流不重排。脉冲动画只在等待期间组合，加载完即停。
- **miuix 下拉刷新**：`gradle/libs.versions.toml` 加 `miuix = "0.9.5-beta03"` + `miuix-ui-android`（要求 compileSdk ≥ 37.2，与 NexioUI 并存）。推荐页 `PullToRefresh(isRefreshing, onRefresh, contentPadding = PaddingValues(top = topBarContentTopPadding(scrollBehavior)), color, refreshTexts, refreshTextStyle)` 包住列表；`topAppBarScrollBehavior` 类型是 miuix 自带 `ScrollBehavior`，与 NexioUI `SharedScrollBehavior` 不兼容，保持 null。`MainTopBar` 去掉右上刷新按钮（只剩搜索）。
- **二级页采样框架**（`DetailPageBackdrop`）：页底色 `.background(surface)` 移进 `layerBackdrop` 录制层内（与主页同口径：外层 Box → layerBackdrop → Box(background) → content），否则玻璃采到透明处发黑；noneTier 不挂层。
- **`DetailScreen`**：`ProgressiveBlurTopBar` 补 `blurAlpha = material.alpha()`（真机 RenderEffect 分支只认 blurAlpha，maskAlpha 只管渐变遮罩）与 `resampleKey = resampleEpoch`（随 `listState.isScrollInProgress`、`related.size`、`saveResult` 自增）。
- **`SearchScreen` 重构**：内容（结果 / 标签墙 / 用户列表 / 空态）移入 `DetailPageBackdrop.content` 并接 `scrollEdge` + `nestedScroll`，`contentPadding.top = statusBar + 实测 headerOverlay 高度`；搜索框 / 分段控件 / 筛选弹层等玻璃控件仍在 `headerOverlay`（采样层外，采内容层，不采自己）。`TagWall` 加 `state` / `modifier` / `contentPadding` 参数。
- 验收：`check_rules.sh` 全过、`ktlintCheck` 通过、单测 28/0/0/0、`assembleDebug` 通过、平板 197 冷启动推荐页正常、顶栏滚动模糊正常、下拉刷新头显示「松手刷新」。

## 二十、顶栏模糊防丢失 + 卡片尺寸直出 + 渐变动画性能（2026-12-16）

- **4/5 列卡片文字上移**：dense（≥4 列）信息区 `verticalArrangement = Arrangement.Top`、`padding top 2dp / bottom 0`、`lineHeight` 收紧（15/13sp），第二行不再被卡片 20dp 圆角裁切。
- **顶栏模糊在切页 / 侧栏形态变化时丢失**：
  - `PexiovNavigationRail.kt` 新增 `tabletNavExpandSampleTrack = { expandProgress.floatValue + morphProgress.floatValue }`，传给 `ProgressiveBlurTopBar(sampleTrack = …)`（`MainTopBar` 透传），侧栏 morph 期间糊层在 draw 阶段逐帧重采样。
  - `rememberMainContentMustRecord(scrollBehavior, listState, pagerState, forceRecordFrames, resampleEpoch)` 取代 `rememberTabletNavMustRecord()`：录制判据纳入侧栏 expand/morph 进度、折叠位移、列表滚动/过滚动、pager 滑动与未停稳、续录帧、采样指纹变化。
  - `NexioPixivApp`：`railForceRecordFrames = remember { intArrayOf(0) }`；`LaunchedEffect(TabletNavSideState.expanded, TabletNavSideState.topBarMode)` → `forceRecordFrames[0] = 12; delay(360); topBarResampleEpoch++`；epoch 另在 `listState.isScrollInProgress / pagerState.settledPage / tab`、`pagerState.isScrollInProgress`、`stack.size` 变化时自增。照搬 NexioSchedule 的 railForceRecordFrames + 延迟 bump epoch 做法。
  - `DetailScreen` 的 `ProgressiveBlurTopBar` 补 `sampleTrack = { heightOffset + scrolledPx + overScrollPx }`。
- **可伸缩网格撤掉**：`IllustTile` 不再做「占位 0.5 → 真实比例」动画，直接拿作品比例（`coerceIn(0.5..1.6)`）当尺寸；删除 `CardCache.ratioCache / knownRatio / rememberRatio` 与 `Animatable` 相关导入。瀑布流尺寸直出、不重排。
- **渐变与倒影性能**（视觉不变）：
  - 卡片底色 `animateColorAsState` 改为在独立 `Box.drawBehind { drawRect(cardColor.value) }` 绘制期读值，渐变期间不重组 `Card`（原 `by` 解包每帧重组卡片 + 圆角裁切 + 倒影画布）；`Card` 自身用静态占位色。
  - `previewFade` / `fade` 同样改成 draw 阶段读 `.value`；`fade` 完成后 `finishedListener` 置空 `preview`，撤掉底下那层预览图少画一层。`previewFade` 目标值改为 `preview != null || artwork != null`（缓存命中时不再缺一帧预热）。
  - `IllustReflectionArtwork` 从 `Canvas` 改为 `Spacer(modifier.drawWithCache)`：Paint / 渐变遮罩 / Xfermode / 目标矩形只在尺寸或位图变化时重建，绘制只做 drawBitmap + saveLayer。
- 验收：`ktlintCheck` 通过、单测 28/0/0/0、`assembleDebug` 通过、`check_rules.sh` 全过；平板 197 验证：滚动顶栏模糊正常、切 tab 回来模糊正常、侧栏↔顶栏胶囊来回切换后侧栏/顶栏模糊正常、卡片圆角底色倒影正常、滑动 gfxinfo 90th 17ms。

## 二十一、推荐触底续载 + 搜索页顶栏模糊 + 筛选弹层修正（2026-12-16）

- **推荐触底自动加载**：
  - `Illust.kt` 新增 `RecommendBatch(items, nextUrl)`；`PixivParsers.parseRecommendBatch(body)` 解析 `illusts` + `next_url`（空/缺/null 视为到底），`parseAppRanking` 复用内部 `parseAppIllusts`。
  - `PixivUrls.recommended(nextUrl: String? = null)`：只接受 `https://app-api.pixiv.net/v1/illust/recommended` 前缀的 `next_url`，其余回落首屏固定 URL（防误请求外部地址）。
  - `PixivRepository.recommended(nextUrl)` 返回 `RecommendBatch`。
  - `RecommendViewModel` 增 `loadingMore / endReached` 与 `nextUrl` 游标、`loadMore()`：按 id 去重追加并续编 `rank`（跨页不从 1 重排），失败静默保留游标；`load()` 重置游标与 `endReached`。
  - `RecommendScreen` 单列与多列瀑布流分别用 `snapshotFlow { (lastVisibleIndex, total) }` 触发 `loadMore()`（单列距底 3 项、多列距底 `columns*2` 项），尾部 `RecommendFooter`（加载中转圈 / 到底「没有更多推荐了」）。
- **搜索页顶栏模糊**：
  - `DetailPageBackdrop` 新增 `headerBlur` 槽位：画在内容采样层之上、`headerOverlay` 控件之下（对齐 Nexio `DocumentPageScaffold`）；并 `CompositionLocalProvider(LocalOverlayDialogBackdrop provides contentBackdrop)` 把二级页弹层采样层指向本页内容层。
  - `SearchScreen` 在 `headerBlur` 挂 `ProgressiveBlurTopBar(height = statusBar + headerHeight + 20.dp, tintIntensity = 0.14f, resampleKey, sampleTrack, edgeFadeStart = 0.86f)`，`resampleEpoch` 随滚动/搜索结果/类型/标签变化自增。
- **筛选弹层渲染修正**：
  - 弹层宿主 `Scaffold + NexioPopupHost` 从 `headerOverlay` 内（受状态栏内边距影响）提到 `SearchScreen` 最外层全屏；玻璃采样层直接用搜索页 `backdrop`，不再经 `overlayDialogBackdrop` 误采根部主页旧采样层。
  - 平板走 `BlurBottomSheetTablet(dimBackground = true, isBottomAligned = true, contentRecordKey, contentMustRecord)`，手机走 `BlurBottomSheet(dimBackground = true, …)`；筛选内容抽成 `FilterSheetBody`（选项区 240dp 限高内部滚动，重置/应用固定下方）。
- **工程清理**：删除 GitHub Actions 工作流 `.github/workflows/build-test.yml`（取消自动构建）；删除未引用的死文件 `ui/components/CardGlass.kt`；`.gitignore` 增 `.tmp/`。
- 验收：`ktlintFormat` / `ktlintCheck` 通过、单测 30/0/0/0、`assembleDebug` 通过、`check_rules.sh` 全过；平板 197 实测推荐上滑触底续载（#序延续）、搜索页滚动顶栏模糊出现、平板筛选弹层居中且无残影错位。

## 十八、合并 PR #1 与 main 修复（2026-12-16 · v1.4.5）

- 远端 main 曾被覆盖成一条**孤儿提交** `bfe4383`（LingLuoYi 的 v0.10.2 快照，1072 文件）：把整个 `ref/` 参考仓库（1028 个文件）和 `__pycache__/*.pyc` 一起提交，`.gitignore` 又退回 `data/` 导致 9 个 `data/` 源码丢失、无法编译，版本号还是 0.1.0。
- 真正的 PR 在 `refs/pull/1/head`（作者 Sennagi，基于 1.4.4 的 21 个提交）：推荐页、`PexiovNavigationRail` 侧栏、`RecommendViewModel`、倒影玻璃卡片、单测、ktlint、护栏脚本、`tools/pxfetch.py` 全部在此。
- 处理：以 pr1 为基线（`merge/pr1` 分支），main 强制恢复到 pr1；`fix/pr-cleanup` 分支保留了「清理孤儿快照」的备选方案。
- 备份：`backup/v1.4.4-local` 存旧 1.4.4 全史（已推远端）。
- 版本 1.4.5（versionCode 145），release 开 R8 full mode + 资源裁剪，APK 约 3 MB。
- 冒烟：推荐 / 排行 / 搜索（标签墙、热门标签）加载正常，12-16 无新增崩溃（历史三次 SIGSEGV 都在 12-15 旧版本）。
- [x] 版本 1.4.5 已发布（Pexiov-1.4.5.apk，3.0 MB），旧 release/tag 已清理。

## 十九、小说页与主人偏好（2026-12-16）

- 小说页**白底**（surface），不用 BgEffectBackground 流光（主人明确不要）。
- 顶栏固定一行：返回 IconButton / 标题 / 保存 MorphDropdownMenu；不用折叠大标题（正文会压标题）。
- MorphDropdownMenu 默认 TopEnd 展开即可，**不要 offset/padding 下移**（压标题或被裁）。点空白收回=透明全屏点击层。
- 等比图：masterUrl 换 _master1200 + img-master；coverUrl=/c/540x540_70/；卡片按真实比例不裁。
- 漫画：侧翻+竖读可选（readMode）；缩略图跳页；保存当前/全部；详情缩略图切主图、点主图才全屏。

## 二十、小说页崩溃复盘（2026-12-16）

- 症状：点开小说直接闪退。`logcat -b crash` 里 RenderThread 栈有 **500+ 层 `RenderNode::prepareTreeImpl` 递归**，最终 SIGSEGV。
- 根因：信息卡右上角的「复制」用了 NexioUI 的玻璃 `IconButton`（要 backdrop 采样），而卡片位于 `DetailPageBackdrop` 的 **content 采样子树内** → 玻璃采到自己 → 无限递归。
- 修法：采样层内的按钮一律用普通控件（material3 `Icon` + 自绘圆钮），玻璃只放在 overlay 顶栏。
- 加了护栏：`tools/check_glass_in_backdrop.py` + `check_rules.sh` 规则 5，扫描 `DetailPageBackdrop` 的 content 块里是否出现 `IconButton(` / `MorphDropdownMenu(`，有就报错。

## 二十一、小说保存“点了没反应”排查（2026-12-16）

- 现状：保存/复制的结果只写到 LazyColumn 末尾的 `hint` 文本里，正文很长时根本看不到，体感就是“没反应”。
- 已加：`Toast` + `Log.d("PexiovNovel", ...)`，点击、开始保存、保存结果三处都打点。
  复现时 `logcat -s PexiovNovel` 能分清是「按钮没触发」还是「触发了但写盘失败」。
- 保存走 `NovelSaver`（MediaStore.Downloads，Download/NexioPixiv），API 29+ 无需权限。

## 二十二、阶段 4/5 进度（2026-12-16）

### 阶段 5：人气标签（已完成一项）
- 标签墙点标签时强制切到「热度」排序再搜（`AppSettings.updateSearchSort(0)`），点进去就是高人气作品。

## 二十四、莫奈取色（2026-12-16）

- `AppSettings.monetColor`（默认开）+ 设置 → 外观 → 莫奈取色；Android 12+ 用 `dynamicLight/DarkColorScheme`。
- `Theme.kt` 里 `NexioColorScheme.fromMaterial()` 把 Material You 语板映射到 NexioUI 语板，并给 `NexioTheme(isDynamicColor = true)`，
  这样 NexioUI 的弹层 / 底栏容器会走容器色而不是固定色。
- 深色仍跟随系统（`isSystemInDarkTheme`），没有单独的深色开关。

## 二十五、保存改为真·原图（2026-12-16）

- 新 bug：保存原图存的是 1200px 的 `_master1200`（压缩版）。
- 修法：`PixivOriginal.candidates(masterUrl, index)` 反推 `img-original/img/年/月/日/时/分/秒/{id}_p{页}.{ext}`，
  扩展名按 **jpg → png → gif** 逐个试（jpg 最常见，少一次 404）；`ImageSaver.saveOriginal()` 命中即停，文件名按实际扩展名。
- 实测：PID 140911578 的 `_p0.jpg` 原图 200、**17.5MB**（master1200 只有几百 KB），确认拿到的是原图。
- 单测：`PixivOriginalTest`（三种格式候选、页序号、解析失败兜底）。

## 二十六、作者行 + 关注功能（2026-12-16）

- 插画详情页与小说详情页的信息卡都换成 `AuthorRow`（作者名在左、关注按钮在右），
  小说页那行同时带字数 / 阅读时长 / PID。
- 关注走 app-api，**实测端点**：
  - 查询：`GET /v1/user/follow/detail?user_id=` → `follow_detail.is_followed`
  - 关注：`POST /v1/user/follow/add`（form：`user_id`、`restrict=public`）
  - 取关：`POST /v1/user/follow/delete`（form：`user_id`）
  - ⚠️ `POST /v2/user/follow`（pixivpy 里的写法）现在返回「指定的端点不存在」，别再用。
- 未登录时按钮显示「登录后关注」，点击只提示，不跳转；已登录先查一次关注态再切换。

## 二十七、作者行与画师主页（2026-12-16）

- 详情页（插画 / 小说）的作者信息换成 `AuthorRow`：**圆形头像 + 名字 + UID（可带名次 / 字数）**，
  右侧是关注按钮；点整行进画师主页。
- 画师主页 `UserScreen`：`DetailPageBackdrop` + 固定顶栏（不显示折叠大标题），
  内容 = 作者卡（头像 56dp、名字、UID / 关注数 / 作品数、简介、关注按钮）+ 两列作品。
- 数据：
  - 资料：`ajax/user/{id}?full=1`（网页，未登录可用）→ `userId/name/image/comment/isFollowed/following`
  - 作品：`/v1/user/illusts?user_id=&filter=for_android&type=illust`（app-api，**需登录**；未登录时页面提示去登录）
  - ⚠️ 网页的 `ajax/user/{id}/illusts?p=1` 会返回「不正なリクエストです」，别用。

## 二十八、AI 翻译（2026-12-16）

- 思路照 NexioSchedule 的云端接入：地址 / 密钥 / 模型全放本地 prefs（`AiSettings`），应用不内置 key、不经中转。
  实际调用走 **OpenAI 兼容的 `/v1/chat/completions`**（NexioSchedule 那套是 MCP 协议，用来让它控日程，不适合做翻译）。
- `AiTranslator.translateNovel()`：正文按空行切段 → 每批 ≤1800 字 → 段落之间用 `\u0000` 占位，
  译文按 `\u0000` 还原段落，保证原文/译文段落一一对应。
- 小说页信息卡下面多了「AI 翻译」按钮：翻译中显示 `翻译中 2/5`，完成后变「看原文/看译文」可来回切。
- 设置 → AI 翻译：启用开关 + 接口地址 / API Key / 模型 / 目标语言，点哪行就地编辑（OutlinedTextField）。
- 单测：`AiTranslatorTest` 覆盖响应解析与错误透出。

## 二十九、AI 翻译二级页 + 模型列表（2026-12-16）

- 设置里只剩一行「AI 翻译」入口，点开是独立二级页 `AiScreen`（DetailPageBackdrop + 固定顶栏，和小说 / 画师页同构）：
  开关、接口地址、API Key（密码遮罩）、模型（旁边「获取模型」）、目标语言、保存 / 测试一下。
- **翻译失败的根因**：用户填的是 base 地址（`http://host:port/v1`），旧代码直接拿它当 chat/completions 用 → 404。
  现在 `AiSettings.chatUrl()` 规范化：含 `/chat/completions` 原样；以 `/v1` 结尾补 `/chat/completions`；其余补 `/v1/chat/completions`。
  `modelsUrl()` = chat 地址去掉 `/chat/completions` 再拼 `/models`。
- 「获取模型」调 `/models` 解析 `data[].id`，列出前 40 个点击填入。
- 画师页空列表文案区分两种情况：未登录 → 提示 + 「去登录」按钮；已登录 → 「可能只发小说」。

## 三十、AI 入口点不动的原因（2026-12-16）

- 症状：设置里点「AI 翻译」没反应；小说页点翻译也像没生效。
- 原因 1：`SettingsScreen` 不是在 `NexioPixivApp` 里调用的，而是在 **`MainPagerContent`** 里；
  回调只加在 App 侧没传下去，`onOpenAiTranslate` 用的是默认空 lambda → 点了什么也不发生。
- 原因 2：小说页在 `AiSettings.isReady()` 为 false 时只写一行 hint（在正文末尾，看不见），体感就是“点了没用”。
  现在改成 Toast + 直接跳 AI 设置页。
- 教训：**加页面级回调要顺着 `NexioPixivApp → MainPagerContent → 具体页面` 这条链逐层加**，只在 App 里改不生效。

## 三十一、AI 接口的两种报错（2026-12-16）

- `CLEARTEXT communication to ... not permitted by network security policy`：
  Android 9+ 默认禁明文 HTTP。AI 接口常是局域网 http（如 `http://10.232.x.x:8345/v1`），
  已在 `AndroidManifest.xml` 的 `<application>` 加 `android:usesCleartextTraffic="true"`。
- `HTTP 401 Authentication Fails, Your api key is invalid`：Key 贴错了（截图里那串被粘进了「模型」框）。
  模型框标签改成「模型（别把 Key 粘这里）」，地址标签注明支持 http。

## 三十二、翻译报「请求体不是合法的 JSON 对象」（2026-12-16）

- 现象：AI 返回 HTTP 400 `invalid_request_error / 请求体不是合法的 JSON 对象`。
- 根因：**手写字符串拼 JSON**。prompt 里带段落分隔符 `\u0000`，手写的 `buildJson` 只转义了 `\ "` 和换行，
  没处理 `\u0000`，拼出来的 body 在 JSON 层面就是非法的。
- 修法：`AiTranslator.buildJson()` 改用 Gson（`AppJson.gson`）构造 `{model, temperature, messages[]}`。
- 单测：`buildJson_keeps_prompt_intact` —— 含 `\u0000`、引号、反斜杠的 prompt 序列化后能原样解析回来。
- 结论：**任何要发给服务器的 JSON 都不要手拼**，一律走 Gson。

## 三十三、翻译太慢 / 连接中断（2026-12-16）

- `Software caused connection abort`：单批太大（1800 字）＋推理模型先思考，请求时长顶到 socket 超时。
  处理：批次降到 **900 字**；连接异常自动重试一次。
- 默认「不思考」：`AiSettings.noThinking = true`，请求体带 `enable_thinking=false`（DashScope/vLLM 认这个）；
  若服务端不认（HTTP 400 且 body 提到 enable_thinking），自动去掉该字段重试一次。
- 提示词改写：明确「只输出译文、不要前后缀、不要代码块」；保留 `\u0000` 段落分隔；专有名词按常见译法；不扩写不合并。
- 小说页翻译状态挪到按钮同一行（`翻译中 2/5`、`当前显示译文`、`未配置 AI 翻译`），不再只在正文末尾显示。

## 三十四、译文串段 / 缓存 / 按钮（2026-12-16）

- **`\u0000` 直接显示出来**：让模型「保留 `\u0000`」是错的，它会把分隔符当普通文本原样吐回来，
  结果整篇变成一段、还带着 `\u0000` 字面量。改用纯文本标记 **`[[P]]`**，解析时 `split("[[P]]")`，
  同时清掉残留的 `\u0000` / `\u0000` 字面量、去掉首尾空白。
- 段落内多余空格：提示词加「每段开头不要加空格或缩进，段内不要插入多余空白」。
- **加速**：批次 900 字 + 并发 2 路（`Semaphore(2)` + `async`，按批索引回填顺序）。
- **缓存**：`AiTranslationCache` 把译文按 `filesDir/ai-translations/{novelId}_{langHash}.txt` 存下来（一行一段），
  进书先读缓存直接显示，翻译成功后再写回。换目标语言会命中不同文件。
- 按钮：`AI 翻译 / 看原文 / 看译文` 文案固定，右侧单独一行状态（`翻译中 1/2`、`译文 · 已缓存`、`未配置`），不再重复。

## 三十五、AI 页观感与动画（2026-12-16）

- Material 控件默认色（紫开关、默认聚焦色）和应用主题不搭：给 `Switch` 与 `OutlinedTextField` 套了
  `switchColors()` / `fieldColors()`，统一走 `NexioTheme.colorScheme.primary`。
- 「获取模型」拉到的列表用 `AnimatedVisibility(fadeIn + expandVertically)` 展开，收起时 shrink；
  状态提示（保存/测试结果）淡入，不再突然出现。
- 二级页转场本身由 `NexioNavStack` 负责（含预测性返回），不需要在页面里再加位移动画。

## 三十六、单页居中 + 排行页热门标签（2026-12-16）

- 单页作品进全屏时**强制横向 pager**（`vertical = pages.size > 1 && readMode == 1`），
  这样 `ContentScale.Fit` 才会居中；多页仍按用户设置（侧翻 / 竖读），单页里方向切换按钮隐藏。
- 排行页顶部加了一行**热门标签**（`HotTagRow`，取 `recommendedTags(10)`），
  点标签 → `SearchSession.pendingQuery = tag`、`searchType = 0`、`searchSort = 0` → 跳搜索页自动按热度搜。
  `SearchSession` 由 private 改成 internal，App 侧才能预置搜索词。
- 搜索页新增 `LaunchedEffect(Unit)` 消费 `pendingQuery`，只触发一次。

## 三十七、搜索页顶栏叠字（2026-12-16）

- 现象：搜索历史多、页面能滚动之后，标签墙会从「热度 / 最新 / 筛选」这一行下面穿上来叠字。
- 原因：`headerOverlay` 的 Column 只有玻璃控件没有底色，内容是「从控件下方穿过」的设计，一旦滚动就透出。
- 修法：给 headerOverlay 的 Column 加 `background(surface.copy(alpha = 0.94f))`，实底挡住穿过的内容；
  `topInset` 仍按 header 实测高度走，玻璃控件继续采内容层。

## 三十八、搜索页顶栏叠字（二次修复，2026-12-16）

- 主人明确不要实底，所以撤掉 `background(surface)`，改成在 headerOverlay 里垫一层 **ProgressiveBlurTopBar**：
  高度取 header 实测高度，`blurAlpha/maskAlpha = 1f`，穿过的标签墙会被模糊掉，不会和「热度 / 最新 / 筛选」叠字。
- 结构：`Box { ProgressiveBlurTopBar(matchParentSize) ; Column(控件) }`，`headerHeightPx > 0` 才画模糊层。
- 实测确认：`热门标签` 标题在 y≈519、第一行卡片 y≈649，静态布局本来就不重叠；叠字只发生在**滚动后**，
  所以靠模糊/实底这类遮盖解决，而不是继续加 padding。

## 三十九、热门标签整体 sticky（2026-12-16）

- 主人要求「把热门标签完全固定住」：`TagWall` 里把「标题 + 全部标签带」合成一个 `stickyHeader`，
  滚动时整块贴在顶栏下方不动，搜索历史在它下面滚 —— 从结构上就不可能再顶到「热度 / 最新 / 筛选」下面叠字。
- `stickyHeader` 是 `LazyListScope` 的成员，**不要**额外 import（写了会有 Unresolved reference）。
- 代价：标签区高度占满首屏，搜索历史要往下滚才看得到。
- 实测截图确认：滚动后标签完整贴顶栏，无叠字。

## 四十、新图标：小果冻素材（2026-12-16）

- 素材来自 `/storage/emulated/0/CZero/Archives/小果冻的素材.zip`：192×192 的 SVG（青底 `#80E3E0` + 白色 P）+ 3 张 PNG 副本。
- 直接**矢量化**：`drawable/ic_launcher_foreground.xml` 用素材的 pathData（viewport 192 → 108dp），
  `ic_launcher_background.xml` 纯青底；删掉旧的 5 个 `drawable-*/ic_launcher_foreground.png`（粉色原图，会与矢量同名冲突）。
- `AppIcon`（关于页）去掉 1.59 倍放大与裁白边的逻辑，矢量本身铺满即可。
- 实机截图确认：关于页图标为青底白 P，正常。
