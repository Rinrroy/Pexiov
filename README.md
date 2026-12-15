# Pexiov

非官方 pixiv 排行 / 搜索 / 收藏 Android 客户端。Kotlin + Jetpack Compose，UI 基于 [NexioUI](https://github.com/HaoZai000/NexioUI) 与 [SoftGlass](https://github.com/HaoZai000/SoftGlass) 液态玻璃，观感对齐 HyperOS。

> 本项目与 pixiv 官方无关。排行数据来自 pixiv 公开网页接口；登录走官方 WebView PKCE，不经过任何第三方服务器。请遵守 pixiv 服务条款，控制请求频率。

## 功能

- 首页推荐：登录后按账号口味取 v1/illust/recommended
- 日 / 周 / 月 / 原创排行，按天翻榜 + 日历选日期
- 排列可调：单列大卡 / 两列 / 三列瀑布流（高度跟原始宽高比走，天然非对称），行高紧凑 / 标准 / 宽松
- R-18 排行（登录 + 设置开关后可见，四档可切、可翻日期）
- 搜索排序可切换：按热度（非会员前 30，会员可翻页）/ 按最新
- 推荐标签四列纵向不对称排布（登录后带缩略图），搜索历史可单条删除
- 最低收藏数下拉筛选（不限 / 500+ / 5000+ / 5万+）
- 作品详情 + 全屏看图（双击 / 捏合缩放）+ 相关推荐多级返回
- 星标本地收藏，登录后可与账号收藏同步；保存原图到相册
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
- 依赖：NexioUI 0.1.11、SoftGlass 0.1.9（JitPack）、OkHttp、Gson、Coil

## 命令行抓取脚本

`pxfetch.py` 只依赖 Python 标准库：

```bash
python3 pxfetch.py --mode daily --pages 1 --images
python3 pxfetch.py --mode weekly --images --size master
```

图片接口需要 `Referer: https://www.pixiv.net/`；部分网络环境需要代理（`--proxy`）。

## 无代理使用：Cloudflare Worker 中转

pixiv 的接口域名在国内大多连不上，图片可以走现成镜像（`i.pixiv.re`），接口则建议自建一个 Worker 反代。

1. 打开 Cloudflare Dashboard → **Workers & Pages** → **Create Worker**，名字随便取；
2. 把仓库里 `worker/pixiv-proxy.js` 的内容整段粘进编辑器，**Deploy**；
3. 记下 `https://<名字>.<账号>.workers.dev`；
4. App → 设置 → **图片源 → 接口中转**，填这个地址并保存。

路径约定（Worker 与 App 一致）：

| 前缀 | 转发到 |
| --- | --- |
| `/api/*` | `app-api.pixiv.net` |
| `/web/*` | `www.pixiv.net` |
| `/img/*` | `i.pximg.net`（自动补 Referer） |
| `/oauth/*` | `oauth.secure.pixiv.net` |

设置好之后，图片默认也会走 `/img`（「图片来源」保持官方即可）；想省流量也可以继续用 `i.pixiv.re`。
登录用的 OAuth 授权页在 WebView 里是网页跳转，Worker 只能代理接口，首次登录可能仍需一次能连外网的环境。

## 许可

AGPL-3.0。NexioUI / SoftGlass 等上游库各自的许可证见其仓库。
