# Pexiov

非官方 pixiv 排行 / 搜索 / 收藏 Android 客户端。Kotlin + Jetpack Compose，UI 基于 [NexioUI](https://github.com/HaoZai000/NexioUI) 与 [SoftGlass](https://github.com/HaoZai000/SoftGlass) 液态玻璃，观感对齐 HyperOS。

> 本项目与 pixiv 官方无关。排行数据来自 pixiv 公开网页接口；登录走官方 WebView PKCE，不经过任何第三方服务器。请遵守 pixiv 服务条款，控制请求频率。

## 功能

- 首页推荐：登录后按账号口味取 v1/illust/recommended
- 日 / 周 / 月 / 原创排行，按天翻榜 + 日历选日期
- 排列可调：单列大卡 / 两列 / 三列瀑布流（高度跟原始宽高比走，天然非对称），行高紧凑 / 标准 / 宽松
- R-18 排行（登录 + 设置开关后可见，四档可切、可翻日期）
- 热度搜索：非会员取收藏最高前 30（popular-preview），会员可翻页；搜索历史可单条删除
- 搜索页带推荐标签（登录后带缩略图）与收藏数筛选（不限 / 500+ / 5000+ / 5万+）
- 作品详情 + 全屏看图（双击 / 捏合缩放）+ 相关推荐多级返回
- 星标本地收藏，登录后可与账号收藏同步；保存原图到相册
- 液态玻璃底栏（SoftGlass 定制参数）拖动切换、折叠大标题、渐进模糊顶栏、页面栈转场

## 构建

```bash
# 需要 JDK 21+、Android SDK（platform 37.2 / build-tools 37）
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew :app:assembleDebug
```

- AGP 9.5.3 / Kotlin 2.5 / Compose BOM 2026.12.00 / minSdk 33 / compileSdk 37.2
- 依赖：NexioUI 0.1.11、SoftGlass 0.1.9（JitPack）、OkHttp、Gson、Coil

## 命令行抓取脚本

`pxfetch.py` 只依赖 Python 标准库：

```bash
python3 pxfetch.py --mode daily --pages 1 --images
python3 pxfetch.py --mode weekly --images --size master
```

图片接口需要 `Referer: https://www.pixiv.net/`；部分网络环境需要代理（`--proxy`）。

## 许可

AGPL-3.0。NexioUI / SoftGlass 等上游库各自的许可证见其仓库。
