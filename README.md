# Pexiov

非官方 pixiv 排行 / 搜索 / 收藏 Android 客户端。Kotlin + Jetpack Compose，UI 基于 [NexioUI](https://github.com/HaoZai000/NexioUI) 与 [SoftGlass](https://github.com/HaoZai000/SoftGlass) 液态玻璃，观感对齐 HyperOS。

> 本项目与 pixiv 官方无关。排行数据来自 pixiv 公开网页接口；登录走官方 WebView PKCE，不经过任何第三方服务器。请遵守 pixiv 服务条款，控制请求频率。

## 截图

<table>
  <tr>
    <td><img src="docs/screenshots/01-recommend.jpg" width="240" alt="推荐"></td>
    <td><img src="docs/screenshots/03-ranking.jpg" width="240" alt="排行"></td>
    <td><img src="docs/screenshots/04-ranking-calendar.jpg" width="240" alt="按日历翻榜"></td>
    <td><img src="docs/screenshots/05-favorites.jpg" width="240" alt="星标"></td>
  </tr>
  <tr>
    <td align="center">推荐：倒影玻璃卡片</td>
    <td align="center">排行：日 / 周 / 月 / 原创</td>
    <td align="center">按日历翻到任意一期</td>
    <td align="center">星标：本地 + 账号同步</td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/06-search-artist.jpg" width="240" alt="搜索画师"></td>
    <td><img src="docs/screenshots/09-user.jpg" width="240" alt="画师主页"></td>
    <td><img src="docs/screenshots/10-ai.jpg" width="240" alt="AI 翻译配置"></td>
    <td><img src="docs/screenshots/07-settings.jpg" width="240" alt="设置与材质档"></td>
  </tr>
  <tr>
    <td align="center">搜索：作品 / 画师 / 小说 + 筛选</td>
    <td align="center">画师主页：资料卡 + 作品</td>
    <td align="center">AI 翻译：配置 / 模型</td>
    <td align="center">设置：四档材质（液态玻璃）</td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/08-about.jpg" width="240" alt="关于"></td>
    <td></td>
    <td></td>
    <td></td>
  </tr>
  <tr>
    <td align="center">关于</td>
    <td></td>
    <td></td>
    <td></td>
  </tr>
</table>

宽屏 / 平板下顶栏避让侧栏，导航收进左侧导航栏：

<img src="docs/screenshots/02-recommend-wide.jpg" width="720" alt="宽屏下的推荐页与侧栏导航">

## 功能

- 首页推荐：登录后按账号口味取 v1/illust/recommended，上滑触底自动按 next_url 续接下一页（去重追加、序号续编）
- 日 / 周 / 月 / 原创排行，按天翻榜 + 日历选日期
- 排列可调：1~5 列（单列大卡 / 两列至五列瀑布流，高度跟原始宽高比走，天然非对称），行高紧凑 / 标准 / 宽松
- 网格卡片：完整封面 + 底部倒影玻璃模糊带（标题 / 作者 / 收藏数 / 名次信息全部编排在带内），加载中灰卡 + 无限旋转，资源齐了整体淡入
- R-18 排行（登录 + 设置开关后可见，四档可切、可翻日期）
- 搜索排序可切换：按热度（非会员前 30，会员可翻页）/ 按最新
- 推荐标签四列纵向不对称排布（登录后带缩略图），搜索历史可单条删除
- 筛选面板：最低收藏数 6 档 + 最低浏览量 5 档，搜索页支持作品 / 画师搜索、PID 直开详情
- 作品详情 + 全屏看图（双击 / 捏合缩放）+ 相关推荐多级返回
- 星标本地收藏，登录后可与账号收藏同步；保存原图到相册
- 原图保存：反推 `img-original` 地址，jpg / png / gif 依次尝试，命中即停
- 漫画多页阅读：详情页缩略条切页、全屏左右翻页或竖读、页码角标、保存当前 / 全部
- 小说：搜索 / 阅读 / 保存 txt，支持 AI 整篇翻译（OpenAI 兼容接口，Key 只存本机并做 Keystore 加密）
- 画师主页：资料卡 + 作品流，可关注 / 取关；搜索页画师结果与详情页作者行同一套
- 液态玻璃底栏（SoftGlass 定制参数，拖动带果冻拉伸回弹）、折叠大标题、渐进模糊顶栏、页面栈转场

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
- 依赖：NexioUI 0.1.11、SoftGlass 0.1.9（JitPack）、OkHttp、Gson、Coil、Palette

## 检查与测试

```bash
bash tools/check_rules.sh          # 规范护栏（prefs 键 / OkHttpClient / Gson 唯一出处 / 格式文件）
./gradlew :app:ktlintCheck         # ktlint（.editorconfig，android_studio 规则集）
./gradlew :app:ktlintFormat        # 自动修正格式与导入顺序
./gradlew :app:testDebugUnitTest   # JVM 单测（解析 / URL / 搜索规则 / 模型）
```

本地手动执行上述四项检查；仓库不再配置 GitHub Actions 自动构建，发布走本地打包。

## 命令行抓取脚本

`tools/pxfetch.py` 只依赖 Python 标准库：

```bash
python3 tools/pxfetch.py --mode daily --pages 1 --images
python3 tools/pxfetch.py --mode weekly --images --size master
```

图片接口需要 `Referer: https://www.pixiv.net/`；部分网络环境需要代理（`--proxy`）。

## 许可

AGPL-3.0。NexioUI / SoftGlass 等上游库各自的许可证见其仓库。
