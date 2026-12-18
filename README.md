# Pexiov

非官方 pixiv 排行 / 搜索 / 收藏 / 珍藏册 Android 客户端。Kotlin + Jetpack Compose，UI 基于 [NexioUI](https://github.com/HaoZai000/NexioUI) 与 [SoftGlass](https://github.com/HaoZai000/SoftGlass) 液态玻璃，观感对齐 HyperOS。

> 本项目与 pixiv 官方无关。数据来自 pixiv 公开网页接口与 app-api；登录走官方 WebView PKCE，不经过任何第三方服务器。请遵守 pixiv 服务条款，控制请求频率。

## 截图

<table>
  <tr>
    <td><img src="docs/screenshots/recommend.png" width="220" alt="推荐"></td>
    <td><img src="docs/screenshots/ranking.png" width="220" alt="排行"></td>
    <td><img src="docs/screenshots/favorites.png" width="220" alt="星标"></td>
  </tr>
  <tr>
    <td align="center">推荐：顶部 pixivision 特辑轮播</td>
    <td align="center">排行：日 / 周 / 月 / 原创</td>
    <td align="center">星标：本地 + 账号同步</td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/profile.png" width="220" alt="我的"></td>
    <td><img src="docs/screenshots/collections.png" width="220" alt="珍藏册"></td>
    <td></td>
  </tr>
  <tr>
    <td align="center">我的：账号 / 浏览 / 设置</td>
    <td align="center">珍藏册：官方推荐标签 + 册内作品</td>
    <td></td>
  </tr>
</table>

## 功能

### 浏览与阅读

- 首页推荐：登录后按账号口味取 `v1/illust/recommended`，上滑触底按 `next_url` 续接，去重追加
- 推荐页顶部 pixivision 特辑轮播：无限循环、甩动曲线跟手，点开进特辑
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
# 需要 JDK 21+、Android SDK（platform 37.2 / build-tools 37）
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew :app:assembleDebug
```

签名用环境变量传入（不入库）：

```bash
export PEXIOV_KEYSTORE=/path/to/pexiov.jks
export PEXIOV_STOREPASS=yourpass
./gradlew :app:assembleRelease
```

- AGP 9.5.3 / Kotlin 2.5 / Compose BOM 2026.12.00 / minSdk 33 / compileSdk 37.2
- 依赖：NexioUI 0.1.11、SoftGlass 0.1.9（JitPack）、OkHttp、Gson、Coil、Palette、Miuix

## 检查与测试

```bash
bash tools/check_rules.sh          # 规范护栏（prefs 键 / OkHttpClient / Gson 唯一出处 / 格式文件）
./gradlew :app:ktlintCheck         # ktlint（.editorconfig，android_studio 规则集）
./gradlew :app:ktlintFormat        # 自动修正格式与导入顺序
./gradlew :app:testDebugUnitTest   # JVM 单测（解析 / URL / 搜索规则 / 模型）
```

本地手动执行上述四项检查；仓库不配置 GitHub Actions 自动构建，发布走本地打包。

## 命令行抓取脚本

`tools/pxfetch.py` 只依赖 Python 标准库：

```bash
python3 tools/pxfetch.py --mode daily --pages 1 --images
python3 tools/pxfetch.py --mode weekly --images --size master
```

图片接口需要 `Referer: https://www.pixiv.net/`；部分网络环境需要代理（`--proxy`）。

## 特别致谢

- **图标设计**：[Alittlejelly](https://github.com/Alittlejelly)
- **功能与数据层参考**：[Silorny / Hikari-Pixiv](https://github.com/silorny/Hikari-Pixiv)
- **UI 修改与横屏适配**：[Sennagi](https://github.com/Sennagi)
- **NexioUI / SoftGlass**：HaoZai000
- **Miuix**：Yukonga（[compose-miuix-ui/miuix](https://github.com/compose-miuix-ui/miuix)）
- **OkHttp**：Square；**Coil**：Coil-kt；**Gson**：Google

## 许可

AGPL-3.0。NexioUI / SoftGlass 等上游库各自的许可证见其仓库。
