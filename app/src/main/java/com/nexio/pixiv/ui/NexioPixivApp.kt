package com.nexio.pixiv.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.haooz.nexioui.bottombar.BottomBarItem
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Community
import com.haooz.nexioui.icon.extended.ContactsCircle
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.Promotions
import com.haooz.nexioui.icon.extended.Sort
import com.haooz.nexioui.navigationback.LocalNexioPredictiveBackEnabled
import com.haooz.nexioui.navstack.LocalContentFrozen
import com.haooz.nexioui.navstack.MainLayerTransition
import com.haooz.nexioui.navstack.NavStackDirection
import com.haooz.nexioui.navstack.NavTransitionConfig
import com.haooz.nexioui.navstack.NexioNavStack
import com.haooz.nexioui.navstack.rememberNavTransitionState
import com.haooz.nexioui.overlaydialog.LocalOverlayDialogBackdrop
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.rememberSharedScrollBehavior
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.nexioui.window.ScreenCornerRadiiPx
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.LocalGlassInTransit
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.DownloadQueue
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.FollowFeed
import com.nexio.pixiv.data.GuideState
import com.nexio.pixiv.data.HomeTab
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.PrivacyConsent
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.data.SeriesStore
import com.nexio.pixiv.data.themeModeFromPrefs
import com.nexio.pixiv.ui.components.DockBlurRadiusPx
import com.nexio.pixiv.ui.components.DockExitScale
import com.nexio.pixiv.ui.components.DockMotionEasing
import com.nexio.pixiv.ui.components.EditBarHost
import com.nexio.pixiv.ui.components.PexiovBottomBar
import com.nexio.pixiv.ui.components.PexiovEditBottomBar
import com.nexio.pixiv.ui.components.PexiovLandscapeBar
import com.nexio.pixiv.ui.components.PexiovNavigationRail
import com.nexio.pixiv.ui.components.TabletNavSideState
import com.nexio.pixiv.ui.components.dockFadeBlur
import com.nexio.pixiv.ui.components.hideWithoutDispose
import com.nexio.pixiv.ui.components.rememberEditBarHost
import com.nexio.pixiv.ui.components.rememberMainContentMustRecord
import com.nexio.pixiv.ui.components.rememberPexiovWindowForm
import com.nexio.pixiv.ui.components.tabletNavExpandSampleTrack
import com.nexio.pixiv.ui.components.tabletNavRailStartPadding
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import com.nexio.pixiv.ui.morph.DetailHeroRegistry
import com.nexio.pixiv.ui.morph.DetailMorphHostState
import com.nexio.pixiv.ui.morph.DetailMorphLayerHost
import com.nexio.pixiv.ui.morph.MAIN_MORPH_LAYER_KEY
import com.nexio.pixiv.ui.morph.ProvideDetailMorphHosts
import com.nexio.pixiv.ui.morph.rememberDetailMorphHost
import com.nexio.pixiv.ui.screens.AboutScreen
import com.nexio.pixiv.ui.screens.AccountScreen
import com.nexio.pixiv.ui.screens.AiScreen
import com.nexio.pixiv.ui.screens.AppearanceSettingsScreen
import com.nexio.pixiv.ui.screens.BookmarkEditorHost
import com.nexio.pixiv.ui.screens.BrowseSettingsScreen
import com.nexio.pixiv.ui.screens.CacheScreen
import com.nexio.pixiv.ui.screens.CollectionDetailScreen
import com.nexio.pixiv.ui.screens.CollectionsScreen
import com.nexio.pixiv.ui.screens.CommentsScreen
import com.nexio.pixiv.ui.screens.DetailScreen
import com.nexio.pixiv.ui.screens.DonateScreen
import com.nexio.pixiv.ui.screens.DownloadsScreen
import com.nexio.pixiv.ui.screens.DynamicSettingsScreen
import com.nexio.pixiv.ui.screens.FanboxCreatorScreen
import com.nexio.pixiv.ui.screens.FanboxFollowingScreen
import com.nexio.pixiv.ui.screens.FanboxHomeScreen
import com.nexio.pixiv.ui.screens.FanboxPostScreen
import com.nexio.pixiv.ui.screens.FanboxSearchScreen
import com.nexio.pixiv.ui.screens.FanboxTagScreen
import com.nexio.pixiv.ui.screens.FeatureLogScreen
import com.nexio.pixiv.ui.screens.FeedbackHistoryScreen
import com.nexio.pixiv.ui.screens.FeedbackHubScreen
import com.nexio.pixiv.ui.screens.FeedbackRoadmapScreen
import com.nexio.pixiv.ui.screens.FeedbackScreen
import com.nexio.pixiv.ui.screens.FollowingScreen
import com.nexio.pixiv.ui.screens.HistoryScreen
import com.nexio.pixiv.ui.screens.ImageViewerScreen
import com.nexio.pixiv.ui.screens.LinkSettingsScreen
import com.nexio.pixiv.ui.screens.LoginScreen
import com.nexio.pixiv.ui.screens.MaterialSettingsScreen
import com.nexio.pixiv.ui.screens.MuteScreen
import com.nexio.pixiv.ui.screens.NetworkScreen
import com.nexio.pixiv.ui.screens.NotifyScreen
import com.nexio.pixiv.ui.screens.NovelReaderScreen
import com.nexio.pixiv.ui.screens.NovelScreen
import com.nexio.pixiv.ui.screens.OnboardingScreen
import com.nexio.pixiv.ui.screens.PixivisionDetailScreen
import com.nexio.pixiv.ui.screens.PrivacyPolicyScreen
import com.nexio.pixiv.ui.screens.PrivacySettingsScreen
import com.nexio.pixiv.ui.screens.SearchScreen
import com.nexio.pixiv.ui.screens.SeriesScreen
import com.nexio.pixiv.ui.screens.SeriesShelfScreen
import com.nexio.pixiv.ui.screens.SettingsPage
import com.nexio.pixiv.ui.screens.ShiroScreen
import com.nexio.pixiv.ui.screens.StorageSettingsScreen
import com.nexio.pixiv.ui.screens.TokenScreen
import com.nexio.pixiv.ui.screens.UpdateScreen
import com.nexio.pixiv.ui.screens.UpdateSettingsScreen
import com.nexio.pixiv.ui.screens.UserScreen
import com.nexio.pixiv.ui.screens.WidgetSettingsScreen
import com.nexio.pixiv.ui.screens.XiaomiWidgetSettingsScreen
import com.nexio.pixiv.widget.XiaomiWidgetPinning
import com.nexio.pixiv.ui.screens.favoritesVisibilityOptions
import com.nexio.pixiv.ui.screens.feedTabs
import com.nexio.pixiv.ui.theme.NexioPixivTheme
import com.nexio.pixiv.ui.theme.isAppInDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun HomeTab.navigationItem(): BottomBarItem {
    val icon = when (this) {
        HomeTab.RECOMMEND -> NexioIcons.Promotions
        HomeTab.RANKING -> NexioIcons.Sort
        HomeTab.FEED -> NexioIcons.Community
        HomeTab.FAVORITES -> NexioIcons.FavoritesFill
        HomeTab.PROFILE -> NexioIcons.ContactsCircle
    }
    return BottomBarItem(icon = icon, label = t(label))
}

/** 主界面底栏在 [com.nexio.pixiv.ui.morph.BottomDockBounds] 里的登记 key（一镜到底检测卡片是否压到底栏）。 */
private const val HomeDockBoundsKey = "home_dock"

/** 一镜到底进入时底栏让位时长：卡片压在底栏位置上 → 400ms 完整 dock 过渡；其余位置 → 100ms 快速淡出。 */
private const val DockOverlapHideMillis = 400
private const val DockQuickHideMillis = 100

/** 只有 id 时的占位作品：进详情页后按 id 重新拉完整数据。 */
private fun previewIllust(id: Long): Illust = Illust(
    rank = 0,
    id = id,
    title = "",
    userName = "",
    userId = 0,
    tags = emptyList(),
    width = 0,
    height = 0,
    viewCount = 0,
    thumbUrl = "",
)

/** 二级页面栈条目。 */
sealed interface Page {
    val key: String

    data object Downloads : Page {
        override val key = "downloads"
    }

    data object Mutes : Page {
        override val key = "mutes"
    }

    data object SeriesShelf : Page {
        override val key = "series-shelf"
    }

    data class Series(val ref: SeriesRef) : Page {
        override val key get() = "series-${ref.key}"
    }

    data class Detail(
        val illust: Illust,
        val recordHistory: Boolean = true,
    ) : Page {
        override val key get() = "detail-${illust.id}"
    }

    /** 看图 \/ 漫画阅读：一页或多页，[startIndex] 为打开的起始页，[aspectRatio] 供竖读占位。 */
    data class Viewer(
        val urls: List<String>,
        val startIndex: Int = 0,
        val aspectRatio: Float = 0f,
        val thumbs: List<String> = emptyList(),
        val illustId: Long = 0L,
        /** 保存时用来拼文件名。 */
        val title: String = "",
        val userName: String = "",
        /** 保存分目录用：0 插画、1 漫画、2 动图。 */
        val illustType: Int = 0,
        val mangaTag: Boolean = false,
        /** 打开就直接展开漫画翻译面板（详情页的「翻译」按钮走这里）。 */
        val startTranslation: Boolean = false,
    ) : Page {
        override val key =
            "viewer-$illustId-${urls.firstOrNull()?.hashCode()}-${urls.size}-$startIndex-$startTranslation"
    }

    /** AI 翻译设置页。 */
    data object AiSettingsPage : Page {
        override val key get() = "ai-settings"
    }

    /** 桌面小组件设置页；[autoPin] 为 true 时进入后自动调起系统添加确认（长按图标快捷方式用）。 */
    data class WidgetSettings(val autoPin: Boolean = false) : Page {
        override val key get() = "widget-settings"
    }

    /** 小米小部件设置页（小米手机专属 2×2 / 4×2）。 */
    data object XiaomiWidgetSettings : Page {
        override val key get() = "xiaomi-widget-settings"
    }

    /** pixivision 特辑正文。 */
    data class Pixivision(val id: Long, val title: String, val cover: String, val category: String = "") : Page {
        override val key get() = "pixivision-$id"
    }

    /** 珍藏册详情（一册里的作品）。 */
    data class Collection(val id: String, val title: String, val cover: String) : Page {
        override val key get() = "collection-$id"
    }

    /** 关于页长按进入的署名页。 */
    data object Shiro : Page {
        override val key get() = "shiro"
    }

    /** 浏览历史：作品 / 画师 / 特辑 / 珍藏册 共用一份。 */
    data object History : Page {
        override val key get() = "history"
    }

    /** 珍藏册：pixiv 网页端的 collections。 */
    data object Collections : Page {
        override val key get() = "collections"
    }

    /** 从设置重看首次引导，不重置已选偏好。 */
    data object Guide : Page {
        override val key get() = "guide"
    }

    data object Settings : Page {
        override val key get() = "settings"
    }

    /** 设置 · 外观：主题模式、语言、材质与排列、启动与操作。 */
    data object AppearanceSettings : Page {
        override val key get() = "settings-appearance"
    }

    /** 设置 · 材质：单独一页，带无功能底栏预览。 */
    data object MaterialSettings : Page {
        override val key get() = "settings-material"
    }

    /** 设置 · 浏览与内容：内容过滤、图片加载与详情页默认展开。 */
    data object BrowseSettings : Page {
        override val key get() = "settings-browse"
    }

    /** 设置 · 动态：显示哪些标签与动态页列数。 */
    data object DynamicSettings : Page {
        override val key get() = "settings-dynamic"
    }

    /** 设置 · 保存与缓存：命名、分类文件夹与缓存管理入口。 */
    data object StorageSettings : Page {
        override val key get() = "settings-storage"
    }

    /** 设置 · 外部链接与跳转。 */
    data object LinkSettings : Page {
        override val key get() = "settings-links"
    }

    /** 设置 · 隐私与统计：匿名使用统计开关、隐私政策与撤回同意。 */
    data object PrivacySettings : Page {
        override val key get() = "settings-privacy"
    }

    /** 隐私政策全文。 */
    data object PrivacyPolicy : Page {
        override val key get() = "privacy-policy"
    }

    /** 画师主页。 */
    data class User(val userId: Long) : Page {
        override val key get() = "user-$userId"
    }

    /** 小说详情页。 */
    data class Novel(val novel: com.nexio.pixiv.data.Novel) : Page {
        override val key get() = "novel-${novel.id}"
    }

    /** 小说阅读器（沉浸式）。 */
    data class NovelReader(val novel: com.nexio.pixiv.data.Novel) : Page {
        override val key get() = "novel-reader-${novel.id}"
    }

    data object Following : Page {
        override val key get() = "following"
    }

    data object Account : Page {
        override val key get() = "account"
    }

    data object Network : Page {
        override val key get() = "network"
    }

    /** 通知管理：来自 pixiv \/ 来自本应用 \/ 后台省电策略 \/ 检查频率。 */
    data object Notify : Page {
        override val key get() = "notify"
    }

    data object TokenLogin : Page {
        override val key get() = "token-login"
    }

    data object TokenExport : Page {
        override val key get() = "token-export"
    }

    data object Login : Page {
        override val key get() = "login"
    }

    data object About : Page {
        override val key get() = "about"
    }

    /** 更新页：版本卡 + 更新日志 + 检查更新。 */
    data object Update : Page {
        override val key get() = "update"
    }

    /** 更新设置：自动检查更新 / 更新提醒。 */
    data object UpdateSettings : Page {
        override val key get() = "update-settings"
    }

    /** 缓存管理：按分类查看并清理图片、译文等缓存。 */
    data object Cache : Page {
        override val key get() = "cache"
    }

    /** 捐赠支持：收款码 + 累计赞助 + 最近支持。 */
    data object Donate : Page {
        override val key get() = "donate"
    }

    /** 问题反馈入口：联系我们 / GitHub / 应用内反馈 / 开发进度。 */
    data object FeedbackHub : Page {
        override val key get() = "feedback-hub"
    }

    /** 应用内反馈表单。 */
    data object FeedbackForm : Page {
        override val key get() = "feedback-form"
    }

    /** 我的反馈：本机提交过的反馈与进度。 */
    data object FeedbackHistory : Page {
        override val key get() = "feedback-history"
    }

    /** 开发进度：公开的功能与修复条目。 */
    data object FeedbackRoadmap : Page {
        override val key get() = "feedback-roadmap"
    }

    /** 功能日志录制：独立页面，入口在问题反馈里。 */
    data object FeatureLog : Page {
        override val key get() = "feature-log"
    }

    /** 评论区（只读）：插画 / 漫画 / 小说共用，`novel` 区分作品类型。 */
    data class Comments(val id: Long, val novel: Boolean, val title: String) : Page {
        override val key get() = "comments-${if (novel) "n" else "i"}-$id"
    }

    data object Search : Page {
        override val key get() = "search"
    }

    /** FANBOX 原生首页（和官网一样：搜索入口、为您推荐的创作者、来自 FANBOX 的最新消息）。 */
    data object FanboxHome : Page {
        override val key get() = "fanbox-home"
    }

    /** FANBOX「我关注的作者」：pixiv 关注里开了 FANBOX 的创作者。 */
    data object FanboxFollowing : Page {
        override val key get() = "fanbox-following"
    }

    /** FANBOX 创作者主页（官网同款：资料、方案、推荐标签与分页投稿）。 */
    data class FanboxCreator(val creatorId: String) : Page {
        override val key get() = "fanbox-creator-$creatorId"
    }

    /** FANBOX 搜索（创作者・标签）。 */
    data class FanboxSearch(val query: String = "") : Page {
        override val key get() = "fanbox-search-${query.ifBlank { "empty" }}"
    }

    /** FANBOX 标签投稿列表页。 */
    data class FanboxTag(val tag: String) : Page {
        override val key get() = "fanbox-tag-$tag"
    }

    /** FANBOX 投稿详情原生页面。 */
    data class FanboxPost(val postId: String, val title: String = "") : Page {
        override val key get() = "fanbox-post-$postId"
    }
}

@Composable
fun NexioPixivApp(
    /** 外部传进来的 pixiv.net 链接（通知点击、浏览器跳转），消费后回调置空。 */
    pendingLink: String? = null,
    onPendingLinkHandled: () -> Unit = {},
) {
    // 全局预测性返回开关：设置里关掉后，所有 NexioUI 弹层 / 下拉 / 底部弹层 / 页面转场
    // 以及形变详情页都不再跟手预览，返回动作本身照常执行。
    CompositionLocalProvider(
        LocalNexioPredictiveBackEnabled provides !AppSettings.disablePredictiveBack,
    ) {
        NexioPixivAppContent(pendingLink = pendingLink, onPendingLinkHandled = onPendingLinkHandled)
    }
}

@Composable
private fun NexioPixivAppContent(
    pendingLink: String?,
    onPendingLinkHandled: () -> Unit,
) {
    var initialized by remember { mutableStateOf(false) }
    val isDark = isAppInDarkTheme()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loadedFavorites by remember(scope) { mutableStateOf<FavoritesStore?>(null) }
    val activity = LocalActivity.current
    // 初始化前 AppSettings 还没读偏好：冷启动遮罩 / 窗口底色的深浅直接按偏好的主题模式 + 系统夜间状态算。
    val preInitDark = remember {
        val night = context.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        themeModeFromPrefs(context.applicationContext).isDark(night)
    }
    // 初始化前 isDark 还是未读偏好的默认值（跟随系统），先拿 preInitDark 顶上，遮罩与窗口底色才同步。
    val darkNow = if (initialized) isDark else preInitDark
    // 主题模式可手动固定深浅：状态栏图标、手势条与窗口底色跟着应用主题走，不等系统改。
    LaunchedEffect(darkNow) {
        val host = activity as? androidx.activity.ComponentActivity ?: return@LaunchedEffect
        val window = host.window
        val barStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { darkNow }
        host.enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        window.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(
                if (darkNow) android.graphics.Color.BLACK else android.graphics.Color.parseColor("#F4F4F4"),
            ),
        )
    }
    LaunchedEffect(Unit) {
        // 读偏好与 JSON 解码（浏览历史、屏蔽规则、追更）都在 IO 线程，做完再放行首帧。
        val app = context.applicationContext
        val favoritesStore = withContext(Dispatchers.IO) {
            // 登录态是后续设置、星标等初始化的前置条件，先同步读完。
            AuthManager.init(app)
            coroutineScope {
                // AppSettings 持有 app_settings 偏好句柄（AppMaterialSettings.load 等会直接读它），
                // 依赖别的初始化之前先等它完成，别把顺序藏在协程调度里。
                com.nexio.pixiv.data.AppSettings.init(app)
                // 星标和导入副本可能很大，和其他存档一起在后台解码，不占主线程。
                val favorites = async { FavoritesStore(app, scope) }
                // 互不依赖的存储并行初始化，缩短冷启动首帧前的串行等待。
                listOf(
                    async { com.nexio.pixiv.data.HistoryStore.init(app) },
                    async { com.nexio.pixiv.data.NovelBookmarks.init(app) },
                    async { com.nexio.pixiv.data.NovelFavorites.init(app) },
                    async { MuteStore.init(app) },
                    async { SeriesStore.init(app) },
                ).awaitAll()
                favorites.await()
            }
        }
        loadedFavorites = favoritesStore
        // 首帧后再补加载非首屏必需的存储：通知开关只在通知页用（进通知页还会再读一次），
        // 标签对照表只用于屏蔽反查 / 标签联想；两者都不参与首屏渲染，不挡在首帧前面。
        scope.launch(Dispatchers.IO) {
            coroutineScope {
                listOf(
                    async { com.nexio.pixiv.data.NotifySettings.load(app) },
                    async { com.nexio.pixiv.data.TagGlossary.init(app) },
                ).awaitAll()
            }
            // 收藏里带着官方标签译文，等对照表就绪后灌进去（手动按译文屏蔽标签时反查原文）。
            com.nexio.pixiv.data.TagGlossary.recordIllusts(favoritesStore.items)
            com.nexio.pixiv.data.Analytics.log("app_open", immediate = true)
        }
        initialized = true
    }
    // 首次完成前不创建主页、不发起作品请求，也不提前消费外链；这期间画冷启动遮罩（主题底色 + logo）。
    // 系统启动窗口与它同色，交接不会闪黑/闪白；深浅跟着应用的主题模式走。
    if (!initialized) {
        NexioPixivTheme(isDark = preInitDark) { SplashMask() }
        return
    }
    if (AppSettings.guideState == GuideState.PENDING) {
        NexioPixivTheme(isDark = isDark) {
            OnboardingScreen(
                onFinish = {
                    PrivacyConsent.setConsented()
                    AppSettings.completeGuide()
                },
                onExit = { activity?.finish() },
            )
        }
        return
    }
    // 未同意（或撤回同意）当前版本隐私政策：只展示隐私政策同意页，勾选同意后才能继续使用。
    if (!PrivacyConsent.consented) {
        NexioPixivTheme(isDark = isDark) {
            OnboardingScreen(
                onFinish = { PrivacyConsent.setConsented() },
                onExit = { activity?.finish() },
                startAtPrivacy = true,
            )
        }
        return
    }
    val favorites = loadedFavorites ?: return
    // 收藏写盘改成 IO 线程 + 合并通道后，退到后台时把还没写的快照补落盘，
    // 别让刚点完星标就从最近任务划掉 App 时丢掉最后一条。
    val appLifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(favorites, appLifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) favorites.flush()
        }
        appLifecycle.addObserver(observer)
        onDispose { appLifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) { DownloadQueue.init(context.applicationContext) }
    var syncing by remember { mutableStateOf(false) }
    val repository = remember { PixivRepository() }

    NexioPixivTheme(isDark = isDark) {
        // 材质档由 AppMaterialSettings 统一持有：init 时已 load + 同步到 NexioMaterial，
        // 主题里由 SoftGlassTheme 下发；这里只保证首帧前若尚未 init 也落到全局
        LaunchedEffect(Unit) {
            AppMaterialSettings.load()
        }
        val updates: UpdateViewModel = viewModel()
        val recommendViewModel: RecommendViewModel = viewModel()
        val rankingViewModel: RankingViewModel = viewModel()
        val feedViewModel: FeedViewModel = viewModel()
        val recommendScroll = rememberLazyListState()
        val recommendGrid = rememberLazyStaggeredGridState()
        val rankingScroll = rememberLazyListState()
        // 每个主页各有一份顶栏折叠/边缘状态。共用一个实例时，相邻页在 pager 中组合或刷新会互相覆盖。
        val recommendBehavior = rememberSharedScrollBehavior()
        val rankingBehavior = rememberSharedScrollBehavior()
        val feedBehavior = rememberSharedScrollBehavior()
        val favoritesBehavior = rememberSharedScrollBehavior()
        val profileBehavior = rememberSharedScrollBehavior()
        val homeBehaviors = remember(recommendBehavior, rankingBehavior, feedBehavior, favoritesBehavior, profileBehavior) {
            mapOf(
                HomeTab.RECOMMEND to recommendBehavior,
                HomeTab.RANKING to rankingBehavior,
                HomeTab.FEED to feedBehavior,
                HomeTab.FAVORITES to favoritesBehavior,
                HomeTab.PROFILE to profileBehavior,
            )
        }
        // 主页唯一采样层：五个 tab 的内容都录进去；顶栏 / 底栏 / 侧栏 / 页内下拉与弹层
        // 一律画在它之外并采它（Nexio 三层分离：内容 → 采样 → 玻璃控件）。
        val contentBackdrop = rememberLayerBackdrop()
        // 弹窗（OverlayDialog 等）采主页内容：没有它弹窗会采到空底
        CompositionLocalProvider(LocalOverlayDialogBackdrop provides contentBackdrop) {
            // 窗口形态（与 MGAide 同口径）：只有「窗口短边 ≥ 600dp」才算平板走侧栏；
            // 手机横屏（短边 < 600dp 且宽 > 高）不再被 isTabletWidth() 误判成平板，
            // 而是走独立的手机横屏底栏（左下导航胶囊 + 右下搜索圆钮）。
            val windowForm = rememberPexiovWindowForm()
            val isTablet = windowForm.isWideUi
            val isPhoneLandscape = windowForm.isPhoneLandscape
            val initialTab = remember { AppSettings.startTab.ordinal }
            val pagerState = rememberPageSwitchState(initialPage = initialTab)
            // 直接用启动页初始化底栏 / 标题：pagerState 的页数还没写入时 currentPage 会被夹成 0，
            // 拿它当初值会先亮「推荐」再跳到启动页（底栏还会播一遍切换动画）。
            var tab by remember { mutableIntStateOf(initialTab.coerceIn(HomeTab.entries.indices)) }
            val activeTab = HomeTab.entries[tab.coerceIn(0, HomeTab.entries.lastIndex)]
            // 排行页是相邻预挂页，ViewModel 在主页创建时就已存在；改成真正切到排行页时再拉首屏，
            // 避免冷启动停在推荐页时同时发推荐 + 排行两路请求、解析与占内存。
            LaunchedEffect(activeTab) {
                if (activeTab == HomeTab.RANKING) rankingViewModel.ensureLoaded()
            }
            val activeBehavior = homeBehaviors.getValue(activeTab)
            val activeListState = when (activeTab) {
                HomeTab.RECOMMEND -> recommendScroll
                HomeTab.RANKING -> rankingScroll
                HomeTab.FEED -> feedViewModel.scroll
                else -> null
            }
            var dateSheetOpen by remember { mutableStateOf(false) }
            // 星标页标签筛选弹层打开：底栏走与编辑底栏同一套 400ms 让位动画，不再和弹层叠在一起。
            var favoritesPickerOpen by remember { mutableStateOf(false) }
            // 星标页两行分段（本地 / 公开 / 私密胶囊、插画 / 小说文字标签）是列表首项，
            // 状态提到主界面：切走再回来不丢、编辑态外置头部也能拿到当前项。
            var favoritesSelected by remember { mutableIntStateOf(0) }
            var favoritesKind by remember { mutableIntStateOf(0) }
            var requestedTab by remember { mutableStateOf<Int?>(null) }
            var tabJob by remember { mutableStateOf<Job?>(null) }
            // 手指滑动时跟随 currentPage，底栏和标题读同一份 tab；点按后才主动滚到目标页。
            LaunchedEffect(pagerState) {
                snapshotFlow { pagerState.currentPage }.collect { page ->
                    if (requestedTab == null && page in HomeTab.entries.indices) tab = page
                }
            }
            LaunchedEffect(pagerState) {
                snapshotFlow { pagerState.settledPage }.collect { page ->
                    requestedTab = null
                    if (page in HomeTab.entries.indices) tab = page
                }
            }
            fun selectTab(index: Int) {
                if (index !in HomeTab.entries.indices) return
                if (index == tab && !pagerState.isAnimating) return
                com.nexio.pixiv.data.FeatureLog.trace("主页", "tab", index.toString())
                requestedTab = index
                tab = index
                tabJob?.cancel()
                tabJob = scope.launch {
                    pagerState.animateTo(index)
                    if (requestedTab == index && pagerState.settledPage == index) requestedTab = null
                }
            }
            // 点选切页动画还没播完时手指横向拖页：先停掉点选动画并交还跟手位置，
            // 否则滑动会被仍在进行的 animateScrollToPage 抢占/等它结束（参考 NexioSchedule 导入导出页）。
            fun interruptTabSwitchForDrag() {
                if (tabJob?.isActive == true) {
                    tabJob?.cancel()
                    tabJob = null
                }
                requestedTab = null
                if (pagerState.currentPage in HomeTab.entries.indices) tab = pagerState.currentPage
            }

            // 页面栈（NexioUI 契约：稳定 routeKey + 方向 + lastPopped）
            val stack = remember { mutableStateListOf<Page>() }
            var direction by remember { mutableStateOf(NavStackDirection.Push) }
            var lastPopped by remember { mutableStateOf<Page?>(null) }
            val mainTransition = rememberNavTransitionState()
            // 二级页转场的实时进度：玻璃降采样和详情页的延迟加载都读它
            val pageTransition = rememberNavTransitionState(initialValue = 1f)
            // 形变详情页的宿主层：主界面（"main"）与每个页面栈层各一份（各层组合时由 rememberDetailMorphHost 创建）
            val morphHosts = remember { mutableMapOf<String, DetailMorphHostState>() }
            // 重建（旋转 / 深浅切换等）后页面栈是空的：清掉上一轮残留的源卡登记
            LaunchedEffect(Unit) { DetailHeroRegistry.clear() }

            // 屏幕硬件圆角（px）：对齐 VibeMus HomeScreen 的识别方式 —— API 31+ 从
            // WindowMetrics.windowInsets.getRoundedCorner(0) 读真实物理圆角（此前写死 28dp，
            // 和机器实际圆角对不上，形变过渡态四角会露/被多裁）；拿不到时为 0（不裁）。
            // 键里带上当前 Display：窗口被挪到别的屏（虚拟屏等）后重新读一次，别沿用旧值。
            val detailConfig = LocalConfiguration.current
            val displayId = LocalView.current.display?.displayId
            val hardwareScreenCornerPx = remember(displayId, detailConfig.screenWidthDp, detailConfig.screenHeightDp) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    try {
                        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

                        @SuppressLint("WrongConstant")
                        val radius = wm.currentWindowMetrics.windowInsets.getRoundedCorner(0)?.radius?.toFloat() ?: 0f
                        radius
                    } catch (_: Exception) {
                        0f
                    }
                } else {
                    0f
                }
            }
            val fallbackCornerPx = with(LocalDensity.current) { 20.dp.toPx() }
            val morphScreenCorner = remember(hardwareScreenCornerPx, fallbackCornerPx) {
                // 读不到物理圆角（0）时与 NexioSchedule 同口径兜底 20dp，避免转场中裁成硬直角
                ScreenCornerRadiiPx.uniform(if (hardwareScreenCornerPx > 0f) hardwareScreenCornerPx else fallbackCornerPx)
            }

            fun push(page: Page) {
                // 同一个页面已在栈顶时不重复压栈（重复 routeKey 会把导航栈卡住）
                if (stack.lastOrNull()?.key == page.key) return
                direction = NavStackDirection.Push
                com.nexio.pixiv.data.FeatureLog.trace("页面", "push", page.key)
                if (page is Page.Detail) {
                    // 一镜到底（库的形变浮层）：源卡片点击时登记了根坐标矩形；
                    // 取不到（外链直达、浏览历史、系列章节等）照常压栈走库的滑动转场
                    val source = DetailHeroRegistry.take(page.illust.id)
                    if (source != null) {
                        val host = morphHosts[source.layerKey]
                        if (host != null && host.open(page, source)) {
                            // 有源卡片就走形变浮层；同源重复点击 / 有会话挡住时 open 返回 false，
                            // 这时不能把点击吞掉：落到下面按普通页面栈转场打开详情。
                            return
                        }
                    }
                }
                stack.add(page)
            }

            /** 形变卡住（1 秒还没推进）时的兜底：会话已强制收掉，详情改走普通页面栈打开。 */
            val openStalledDetail: (Page.Detail) -> Unit = { stalled ->
                direction = NavStackDirection.Push
                stack.add(stalled)
            }

            // FANBOX 链接（fanbox.cc/@creator、/@creator/posts/123、/posts/123、/tags/xx、/search?q=）
            // 走应用内的原生 FANBOX 页面，不再用通用内嵌网页容器；其它关联网站仍交给外部浏览器。
            DisposableEffect(Unit) {
                val opener: (String) -> Boolean = { url ->
                    when (val link = com.nexio.pixiv.data.FanboxLink.parse(url)) {
                        is com.nexio.pixiv.data.FanboxLink.Post -> {
                            push(Page.FanboxPost(link.postId))
                            true
                        }
                        is com.nexio.pixiv.data.FanboxLink.Creator -> {
                            push(Page.FanboxCreator(link.creatorId))
                            true
                        }
                        is com.nexio.pixiv.data.FanboxLink.Tag -> {
                            push(Page.FanboxTag(link.tag))
                            true
                        }
                        is com.nexio.pixiv.data.FanboxLink.Search -> {
                            push(Page.FanboxSearch(link.query))
                            true
                        }
                        null -> false
                    }
                }
                com.nexio.pixiv.data.ExternalOpen.fanboxOpener = opener
                onDispose {
                    if (com.nexio.pixiv.data.ExternalOpen.fanboxOpener === opener) {
                        com.nexio.pixiv.data.ExternalOpen.fanboxOpener = null
                    }
                }
            }

            fun pop() {
                if (stack.isEmpty()) return
                direction = NavStackDirection.Pop
                val removed = stack.removeAt(stack.lastIndex)
                com.nexio.pixiv.data.FeatureLog.trace("页面", "pop", removed.key)
                // 只清会话、不从表里删宿主：rememberDetailMorphHost 把宿主对象记在记忆里，
                // 表项被删掉后不会重新登记，之后所有详情都只能走滑动转场（一镜到底失效）。
                morphHosts[removed.key]?.clear()
                lastPopped = removed
            }

            fun resetStack() {
                stack.clear()
                morphHosts.values.forEach { it.clear() }
                direction = NavStackDirection.Push
            }

            // 详情页内容：常规栈内页与一镜到底形变外壳共用同一份（返回由调用方决定）
            val detailPageContent: @Composable (Page.Detail, () -> Unit, () -> Boolean) -> Unit = { detailPage, detailBack, ready ->
                CompositionLocalProvider(LocalGlassInTransit provides LocalContentFrozen.current) {
                    DetailScreen(
                        isReady = ready,
                        illust = detailPage.illust,
                        recordHistory = detailPage.recordHistory,
                        onOpenSeries = { push(Page.Series(it)) },
                        onOpenDownloads = { push(Page.Downloads) },
                        favorites = favorites,
                        onBack = detailBack,
                        onOpenViewer = { art, index, translate ->
                            push(
                                Page.Viewer(
                                    urls = art.pageUrls,
                                    startIndex = index,
                                    aspectRatio = if (art.height > 0) {
                                        art.width.toFloat() / art.height
                                    } else {
                                        0f
                                    },
                                    thumbs = art.pageThumbnails,
                                    illustId = art.id,
                                    title = art.title,
                                    userName = art.userName,
                                    illustType = art.type,
                                    mangaTag = !art.isUgoira && com.nexio.pixiv.data.MangaTags.anyManga(art.tags),
                                    startTranslation = translate && !art.isUgoira,
                                ),
                            )
                        },
                        onOpenDetail = { push(Page.Detail(it)) },
                        onOpenUser = { push(Page.User(it)) },
                        onOpenSearch = { push(Page.Search) },
                        onOpenComments = {
                            push(Page.Comments(id = detailPage.illust.id, novel = false, title = detailPage.illust.title))
                        },
                        onOpenLogin = { push(Page.Login) },
                        // 点标签直接从详情页钻进该标签的搜索结果（与排行页热门标签同一套）
                        onOpenTag = { tag ->
                            com.nexio.pixiv.ui.screens.SearchSession.pendingQuery =
                                com.nexio.pixiv.data.SearchQuery.tagToken(tag)
                            com.nexio.pixiv.ui.screens.SearchSession.searchType = 0
                            push(Page.Search)
                        },
                    )
                }
            }

            // 站内链接 / 通知点击：先回到主层，再按链接压一页
            var pixivMeJob by remember { mutableStateOf<Job?>(null) }
            LaunchedEffect(pendingLink) {
                val raw = pendingLink ?: return@LaunchedEffect
                pixivMeJob?.cancel()
                onPendingLinkHandled()
                // 浏览器登录回调：pixiv://account/login?code=… 换令牌，成功后关掉登录页
                val loginCode = com.nexio.pixiv.data.AuthManager.loginCodeFromCallback(raw)
                if (loginCode != null) {
                    // 换令牌是挂起操作，必须放到页面级 scope：上面 onPendingLinkHandled() 清空 pendingLink
                    // 会让这个 LaunchedEffect 被取消，之前放在这里导致回调后一直卡在「已跳到浏览器」。
                    scope.launch {
                        val result = com.nexio.pixiv.data.AuthManager.exchangeCode(loginCode)
                        if (result.isSuccess) {
                            Toast.makeText(context, t(R.string.signed), Toast.LENGTH_SHORT).show()
                            if (stack.lastOrNull() == Page.Login) pop()
                        } else {
                            Toast.makeText(context, t(R.string.sign_failed_please_try_again), Toast.LENGTH_SHORT).show()
                        }
                    }
                    return@LaunchedEffect
                }
                // 应用内通知用的自定义链接：pexiov://series/… 与 pexiov://downloads
                if (raw.startsWith("pexiov://")) {
                    resetStack()
                    when {
                        raw == "pexiov://downloads" -> push(Page.Downloads)
                        raw == "pexiov://ai" -> push(Page.AiSettingsPage)
                        raw == "pexiov://mutes" -> push(Page.Mutes)
                        raw.startsWith("pexiov://xiaomi-widgets") -> push(Page.XiaomiWidgetSettings)
                        raw.startsWith("pexiov://widgets") -> push(
                            if (XiaomiWidgetPinning.isMiuiLauncher(context)) {
                                Page.XiaomiWidgetSettings
                            } else {
                                Page.WidgetSettings(autoPin = raw.contains("add=1"))
                            },
                        )
                        else -> com.nexio.pixiv.data.seriesRefFromLink(raw)?.let { push(Page.Series(it)) }
                    }
                    return@LaunchedEffect
                }
                com.nexio.pixiv.data.FanboxLink.parse(raw)?.let { fanboxLink ->
                    resetStack()
                    when (fanboxLink) {
                        is com.nexio.pixiv.data.FanboxLink.Post -> push(Page.FanboxPost(fanboxLink.postId))
                        is com.nexio.pixiv.data.FanboxLink.Creator -> push(Page.FanboxCreator(fanboxLink.creatorId))
                        is com.nexio.pixiv.data.FanboxLink.Tag -> push(Page.FanboxTag(fanboxLink.tag))
                        is com.nexio.pixiv.data.FanboxLink.Search -> push(Page.FanboxSearch(fanboxLink.query))
                    }
                    return@LaunchedEffect
                }
                val link = com.nexio.pixiv.data.PixivLink.parse(raw)
                if (link is com.nexio.pixiv.data.PixivLink.Unknown) {
                    // 认不出来的路径留在浏览器里，别在应用内开个空页
                    com.nexio.pixiv.data.ExternalOpen.open(context, raw)
                    return@LaunchedEffect
                }
                resetStack()
                when (link) {
                    is com.nexio.pixiv.data.PixivLink.Artwork -> push(
                        Page.Detail(
                            Illust(
                                rank = 0,
                                id = link.id,
                                title = "",
                                userName = "",
                                userId = 0,
                                tags = emptyList(),
                                width = 0,
                                height = 0,
                                viewCount = 0,
                                thumbUrl = "",
                            ),
                        ),
                    )

                    is com.nexio.pixiv.data.PixivLink.Novel -> push(
                        Page.Novel(
                            com.nexio.pixiv.data.Novel(
                                id = link.id,
                                title = "",
                                userName = "",
                                userId = 0,
                                description = "",
                                tags = emptyList(),
                                textCount = 0,
                                bookmarkCount = 0,
                                coverUrl = "",
                                createDate = "",
                            ),
                        ),
                    )

                    is com.nexio.pixiv.data.PixivLink.User -> push(Page.User(link.id))

                    is com.nexio.pixiv.data.PixivLink.Pixivision -> push(
                        Page.Pixivision(link.id, "", ""),
                    )

                    is com.nexio.pixiv.data.PixivLink.Me -> {
                        // 清空 pendingLink 不应中断解析；只有下一条链接或离开页面才取消。
                        pixivMeJob = scope.launch {
                            val userId = repository.resolvePixivMe(link.name)
                            if (userId != null && userId > 0) {
                                push(Page.User(userId))
                            } else {
                                com.nexio.pixiv.data.ExternalOpen.open(context, raw)
                            }
                        }
                    }

                    is com.nexio.pixiv.data.PixivLink.Tag -> {
                        com.nexio.pixiv.ui.screens.SearchSession.pendingQuery = com.nexio.pixiv.data.SearchQuery.tagToken(link.name)
                        com.nexio.pixiv.ui.screens.SearchSession.searchType = 0
                        push(Page.Search)
                    }

                    com.nexio.pixiv.data.PixivLink.Unknown -> Unit
                }
            }

            val title = t(activeTab.label)
            val topBarMaterial = rememberTopBarMaterialState(activeBehavior)
            // 未访问过的标签页也先拿到同一顶栏高度，滑入时内容留白不会先缺一截再跳回来。
            LaunchedEffect(activeBehavior) {
                snapshotFlow { activeBehavior.currentHeightPx }.collect { height ->
                    if (height > 0f) {
                        homeBehaviors.values.forEach { behavior ->
                            if (behavior !== activeBehavior && behavior.currentHeightPx <= 0f) {
                                behavior.currentHeightPx = height
                            }
                        }
                    }
                }
            }
            // 顶栏渐进模糊的采样重录指纹：只在「滚动开始/结束」「切页」「二级页进出」
            // 与侧栏形态变化后自增，强制糊层重建采样（否则停在旧样本，表现为模糊消失）。
            // 折叠进度在 draw 阶段由库自己跟踪，不要拿它当 key，否则动画每一帧都重组整棵树。
            val topBarResampleEpoch = remember { mutableIntStateOf(0) }
            // 侧栏伸缩 / 变顶栏胶囊期间强制续录采样层的帧数（每帧减一，绘制期求值）。
            val railForceRecordFrames = remember { intArrayOf(0) }
            // 读数收进 ResampleOnChange：滚动开始/结束时只重组那个空壳，不再带动整个根布局
            com.nexio.pixiv.ui.components.ResampleOnChange(
                topBarResampleEpoch,
                { tab },
                { activeBehavior },
                { pagerState.isAnimating },
                { stack.size },
            )
            LaunchedEffect(TabletNavSideState.expanded, TabletNavSideState.topBarMode) {
                // 侧栏伸缩形态：前 12 帧补录采样层，等弹簧动画走完再自增指纹让糊层重建
                railForceRecordFrames[0] = 12
                delay(360)
                topBarResampleEpoch.intValue++
            }

            Box(Modifier.fillMaxSize()) {
                ProvideDetailMorphHosts(morphHosts) {
                // 主界面：常驻底座，被二级页推开时做视差；同时是详情形变的宿主层
                MainLayerTransition(state = mainTransition) {
                    val mainMorphHost = rememberDetailMorphHost(MAIN_MORPH_LAYER_KEY)
                    // 收藏页编辑底栏宿主：收藏页上报显隐 / 动作，这里在底栏槽位与主页底栏同层绘制
                    // （共用 contentBackdrop，材质与层级都和主页底栏一致，也不会被列表卡片盖住）
                    val favoritesEditBar = rememberEditBarHost()
                    // 排行 / 推荐 / 动态页编辑底栏宿主：各页长按多选上报到这里，按当前页签取用对应的编辑底栏
                    val rankingEditBar = rememberEditBarHost()
                    val recommendEditBar = rememberEditBarHost()
                    val feedEditBar = rememberEditBarHost()
                    val morphCoordinator = mainMorphHost.coordinator
                    // 一镜到底（插画缩放到详情）的底栏让位：
                    // - 进入：被点开的卡片与底栏重叠（卡片压在底栏位置上、放大时会从底栏后面穿过）→
                    //   底栏按 400ms 完整 dock 过渡（缩小 + 模糊 + 淡出）；其余位置点开的卡片不压底栏 →
                    //   底栏只做 100ms 快速淡出；
                    // - 返回：直接跟随形变自身的缩放进度（session.morph.state.progress：1 = 全屏详情，0 = 卡片归位），
                    //   卡片缩回时底栏同一速度浮回来（含预测性返回手势拖动）。
                    val morphDockEnter by remember(morphCoordinator) {
                        derivedStateOf {
                            morphCoordinator.sessions.lastOrNull { !it.exiting }
                                ?.let { it.id to it.payload.dockOverlap }
                        }
                    }
                    val morphEnterHide = remember(morphCoordinator) { Animatable(0f) }
                    val morphEnterBlur = remember(morphCoordinator) { Animatable(0f) }
                    LaunchedEffect(morphDockEnter) {
                        val entering = morphDockEnter
                        if (entering == null) {
                            // 所有会话都在退场（或已清空）：进入动画归零，让退场进度接管
                            morphEnterHide.snapTo(0f)
                            morphEnterBlur.snapTo(0f)
                            return@LaunchedEffect
                        }
                        val overlap = entering.second
                        coroutineScope {
                            launch {
                                morphEnterHide.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(
                                        durationMillis = if (overlap) DockOverlapHideMillis else DockQuickHideMillis,
                                        easing = DockMotionEasing,
                                    ),
                                )
                            }
                            launch {
                                morphEnterBlur.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(
                                        durationMillis = if (overlap) 150 else DockQuickHideMillis,
                                        easing = LinearEasing,
                                    ),
                                )
                            }
                        }
                    }
                    // 一镜到底底栏让位进度 / 模糊：
                    // 有未退场的会话 → 用进入动画（400ms / 100ms）；全部在退场 → 跟随退场形变的缩放进度（1 → 0）。
                    val morphDockAway: () -> Float = remember(morphCoordinator, morphEnterHide) {
                        {
                            val sessions = morphCoordinator.sessions
                            var away = 0f
                            var hasEntering = false
                            for (i in sessions.indices) {
                                val session = sessions[i]
                                if (session.exiting) {
                                    val progress = session.morph?.state?.value?.progress ?: 0f
                                    if (progress > away) away = progress
                                } else {
                                    hasEntering = true
                                }
                            }
                            if (hasEntering) {
                                // 读取 Animatable 只在绘制期（dockFadeBlur 的 lambda 内），不会重组
                                val enter = morphEnterHide.value
                                if (enter > away) away = enter
                            }
                            away.coerceIn(0f, 1f)
                        }
                    }
                    val morphDockBlur: () -> Float = remember(morphCoordinator, morphEnterBlur) {
                        {
                            val sessions = morphCoordinator.sessions
                            var away = 0f
                            var hasEntering = false
                            for (i in sessions.indices) {
                                val session = sessions[i]
                                if (session.exiting) {
                                    val progress = session.morph?.state?.value?.progress ?: 0f
                                    if (progress > away) away = progress
                                } else {
                                    hasEntering = true
                                }
                            }
                            if (hasEntering) {
                                val blur = morphEnterBlur.value
                                if (blur > away) away = blur
                            }
                            away.coerceIn(0f, 1f)
                        }
                    }
                    // 进入动画跑完（或全部形变会话都不在退场且进入动画完成）→ 跳过原底栏的放置与绘制，
                    // 但保留组合树与底层的液态玻璃图层（hideWithoutDispose），返回第一帧不再从零重建。
                    val morphDockHiddenState = remember(morphCoordinator, morphEnterHide) {
                        derivedStateOf {
                            val sessions = morphCoordinator.sessions
                            sessions.isNotEmpty() &&
                                sessions.none { it.exiting } &&
                                morphEnterHide.value >= 0.999f
                        }
                    }
                    val homeNavItems = remember(I18n.locale) { HomeTab.entries.map { it.navigationItem() } }
                    // 原底栏 ↔ 编辑底栏 / 筛选弹层 交替联动（MGAide 的 dock 参数）：
                    // 让位时原底栏向底边中心缩小到 0.72 + 50px 模糊 + 淡出（400ms）；
                    // 退出后恢复改成 100ms 快速浮回（同曲线放大 + 同步由糊到清，主人 2026-12-26 要求）。
                    val activeEditBar: EditBarHost? = when (activeTab) {
                        HomeTab.RECOMMEND -> recommendEditBar
                        HomeTab.RANKING -> rankingEditBar
                        HomeTab.FEED -> feedEditBar
                        HomeTab.FAVORITES -> favoritesEditBar
                        else -> null
                    }
                    // 进出编辑态时补录主内容采样层（列表顶距 / 编辑头变了），编辑底栏玻璃采到的才是当前帧
                    com.nexio.pixiv.ui.components.ResampleOnChange(
                        topBarResampleEpoch,
                        { activeEditBar?.visible == true },
                    )
                    val homeDockTarget = activeEditBar?.visible == true || favoritesPickerOpen
                    val homeDockTransition = updateTransition(homeDockTarget, label = "homeDock")
                    val homeDockProgress by homeDockTransition.animateFloat(
                        transitionSpec = {
                            // 让位 400ms 完整 dock 过渡；恢复 100ms 快速浮回
                            tween(durationMillis = if (targetState) 400 else 100, easing = DockMotionEasing)
                        },
                        label = "homeDockProgress",
                    ) { if (it) 1f else 0f }
                    val homeDockBlur by homeDockTransition.animateFloat(
                        transitionSpec = {
                            tween(
                                durationMillis = if (targetState) 150 else 100,
                                // 让位立即起糊；恢复同步由糊到清，不再延迟等落位
                                delayMillis = 0,
                                easing = LinearEasing,
                            )
                        },
                        label = "homeDockBlur",
                    ) { if (it) 1f else 0f }
                    // 编辑底栏的过渡真正跑完才撤下原底栏（之前只透明、不再拦截触摸）
                    val homeDockAway by remember { derivedStateOf { homeDockProgress >= 0.999f } }
                    // 底栏让位进度 / 缩放 / 模糊：编辑底栏走 400ms dock 过渡，一镜到底走进入 400 / 100ms + 退场跟随缩放，取较大值
                    val dockProgress: () -> Float = { maxOf(homeDockProgress, morphDockAway()).coerceIn(0f, 1f) }
                    val dockBlurFactor: () -> Float = { maxOf(homeDockBlur, morphDockBlur()).coerceIn(0f, 1f) }
                    val dockScale: () -> Float = { 1f - (1f - DockExitScale) * dockProgress() }
                    val dockOffscreenState = remember(morphCoordinator, morphEnterHide) {
                        derivedStateOf { homeDockProgress > 0.001f || morphDockAway() > 0.001f }
                    }
                    DetailMorphLayerHost(
                        host = mainMorphHost,
                        isTopLayer = { stack.isEmpty() },
                        onForwardBack = { pop() },
                        screenCornerRadius = morphScreenCorner,
                        detailContent = detailPageContent,
                        onMorphStalled = openStalledDetail,
                        // 底栏槽位（原 Scaffold bottomBar）落在形变浮层的 overlay 槽：
                        // 一镜到底进入时底栏让位（与卡片重叠 400ms 完整 dock 过渡 / 其余 100ms 快速淡出）、
                        // 返回时跟随形变缩放进度浮回，都画在扩张 / 缩回的详情卡片之上，不会被卡片盖住看不见。
                        // 不再在形变期间用 0.5x overlayBackdrop 逐帧录整屏（会拖慢 GPU 并把全屏降成半分辨率）：
                        // 底栏始终沿用主页已录好的 contentBackdrop，完整保留液态/柔光玻璃质感且不触发切层失效。
                        recordOverlayBackdrop = false,
                        overlay = { _, morphActive ->
                            // 平板走侧栏，不再渲染底栏；日期弹层打开期间底栏暂避。
                            // 主页底栏与编辑底栏同处这个槽位、共用 contentBackdrop：
                            // 收藏页编辑态下原底栏播完退场（缩放 + 模糊 + 淡出）才撤下，编辑底栏同时升起；
                            // 一镜到底隐藏时用 hideWithoutDispose 保持挂载（不销毁重造液态底栏），返回首帧零重建开销。
                            if (!isTablet && !dateSheetOpen) {
                                val editBarUp = activeEditBar?.visible == true
                                val editOrPickerGone = homeDockAway && (editBarUp || favoritesPickerOpen)
                                Box(
                                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    if (!editOrPickerGone) {
                                        if (isPhoneLandscape) {
                                            // 手机横屏：左下导航胶囊 + 右下搜索圆钮（参考 MGAide MgLandscapeBottomBar）
                                            PexiovLandscapeBar(
                                                items = homeNavItems,
                                                selectedIndex = tab,
                                                onSelect = ::selectTab,
                                                onSearch = { push(Page.Search) },
                                                backdrop = contentBackdrop,
                                                modifier = Modifier.hideWithoutDispose { morphDockHiddenState.value },
                                                dockProgress = dockProgress,
                                                dockBlurPx = { DockBlurRadiusPx * dockBlurFactor() },
                                                dockScale = dockScale,
                                                dockFreezeContent = { morphActive },
                                                dockBoundsKey = HomeDockBoundsKey,
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .hideWithoutDispose { morphDockHiddenState.value }
                                                    .navigationBarsPadding()
                                                    .padding(bottom = 8.dp)
                                                    .dockFadeBlur(
                                                        progress = dockProgress,
                                                        blurPx = { DockBlurRadiusPx * dockBlurFactor() },
                                                        scale = dockScale,
                                                        originY = 1f,
                                                        freezeContent = { morphActive },
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Box(
                                                    modifier = Modifier.graphicsLayer {
                                                        compositingStrategy = if (dockOffscreenState.value) {
                                                            CompositingStrategy.Offscreen
                                                        } else {
                                                            CompositingStrategy.Auto
                                                        }
                                                    },
                                                ) {
                                                    PexiovBottomBar(
                                                        items = homeNavItems,
                                                        selectedIndex = tab,
                                                        onSelect = ::selectTab,
                                                        backdrop = contentBackdrop,
                                                        dockBoundsKey = HomeDockBoundsKey,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (activeEditBar != null) {
                                        PexiovEditBottomBar(
                                            visible = activeEditBar.visible,
                                            actions = activeEditBar.actions,
                                            onAction = { index -> activeEditBar.onAction(index) },
                                            backdrop = contentBackdrop,
                                            modifier = Modifier.align(Alignment.BottomCenter),
                                        )
                                    }
                                }
                            }
                        },
                    ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Scaffold(
                            modifier = Modifier.fillMaxSize(),
                            containerColor = Color.Transparent,
                            // 内容一直铺到屏幕底边，手势条区域不盖底色，列表可滑到它后面
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            popupHost = {
                                // 平板：侧栏排在 NexioPopupHost 之前，弹窗及蒙层才能盖住它（Nexio 同款）
                                // 手机横屏走底栏，不挂载侧栏（挂载后 TabletNavigation 会按宽窗口自行展开）
                                // 主界面形变期间侧栏同样会让位（形变浮层画在整个主界面之上）
                                if (isTablet && !mainMorphHost.coordinator.hasSessions) {
                                    PexiovNavigationRail(
                                        selectedTab = tab,
                                        onTabSelected = ::selectTab,
                                        backdrop = contentBackdrop,
                                    )
                                }
                                // 下拉菜单 / 弹层的宿主：库内 OptionDropdownMenu 等默认渲染到根 Scaffold 这里
                                com.haooz.nexioui.overlaydialog.NexioPopupHost()
                            },
                            topBar = {
                                key(activeBehavior) {
                                    MainTopBar(
                                        title = title,
                                        isTablet = isTablet,
                                        scrollBehavior = activeBehavior,
                                        topBarMaterial = topBarMaterial,
                                        contentBackdrop = contentBackdrop,
                                        resampleEpoch = topBarResampleEpoch.intValue,
                                        sampleTrack = tabletNavExpandSampleTrack,
                                        onSearch = { push(Page.Search) },
                                        showActions = activeTab != HomeTab.FAVORITES && activeTab != HomeTab.PROFILE,
                                        // 手机横屏：搜索移到右下角圆钮（MGAide 口径：右上角搜索只在平板出现），
                                        // 同时标题区不再按「宽窗口」让位侧栏（避让由 MainTopBar 内部按 isTablet 决定）
                                        hideSearchAction = isPhoneLandscape,
                                    )
                                }
                            },
                        ) { _ ->
                            // 内容层：单份真实内容，录进 contentBackdrop 供顶栏 / 底栏 / 侧栏 / 页内下拉与弹层采样。
                            // 页内卡片走 NexioUI 实色 Card，不自绘玻璃 → 不会采到自己。
                            // 内容铺到屏幕底边（底栏是玻璃，要能透出底下的内容）；最后一项的留白由各页
                            // contentPadding.bottom 按 [bottomBarContentPadding] 给，不再硬编码。
                            // 平板侧栏模式下内容区左侧避让（竖屏恒按折叠轨、横屏随展开态让位）
                            // 侧栏 morph / 折叠切换时内容在位移，纳入录制判据，胶囊栏才不会停在旧帧（错位残影）。
                            val navMustRecord = rememberMainContentMustRecord(
                                scrollBehavior = activeBehavior,
                                listState = activeListState,
                                pageState = pagerState,
                                forceRecordFrames = railForceRecordFrames,
                                resampleEpoch = topBarResampleEpoch,
                            )
                            // 采样层 + 页底色都铺满全屏（含侧栏底下），侧栏玻璃才采得到底色而不是透明（发黑）。
                            // 采样层在页底色之前（Nexio 同款）：layerBackdrop 只录它内层的内容。
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .layerBackdrop(contentBackdrop, mustRecord = navMustRecord),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(NexioTheme.colorScheme.surface),
                                ) {
                                    // 平板侧栏模式下内容区左侧避让（竖屏恒按折叠轨、横屏随展开态让位）。
                                    // 手机横屏 isTablet=false：tabletNavRailStartPadding 内部已按短边 ≥600dp 自行放行，
                                    // 这里仍然调用以保持「竖屏平板也是宽窗口」的分支一致。
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(tabletNavRailStartPadding()),
                                    ) {
                                        CompositionLocalProvider(
                                            // 手机横屏也有底栏（[PexiovLandscapeBar]），列表底部留白按有底栏算
                                            com.nexio.pixiv.ui.components.LocalHasBottomBar provides (!isTablet || isPhoneLandscape),
                                        ) {
                                            MainPagerContent(
                                                pageState = pagerState,
                                                recommendScroll = recommendScroll,
                                                recommendGrid = recommendGrid,
                                                rankingScroll = rankingScroll,
                                                feedViewModel = feedViewModel,
                                                scrollBehaviors = homeBehaviors,
                                                recommendViewModel = recommendViewModel,
                                                rankingViewModel = rankingViewModel,
                                                favorites = favorites,
                                                favoritesSelected = favoritesSelected,
                                                favoritesKind = favoritesKind,
                                                onFavoritesSelectedChange = { favoritesSelected = it },
                                                onFavoritesKindChange = { favoritesKind = it },
                                                contentBackdrop = contentBackdrop,
                                                onPush = { push(it) },
                                                onDateSheetOpen = { dateSheetOpen = it },
                                                onFavoritesPickerOpen = { favoritesPickerOpen = it },
                                                onOpenAiTranslate = { push(Page.AiSettingsPage) },
                                                onOpenTag = { tag ->
                                                    com.nexio.pixiv.ui.screens.SearchSession.pendingQuery =
                                                        com.nexio.pixiv.data.SearchQuery.tagToken(tag)
                                                    com.nexio.pixiv.ui.screens.SearchSession.searchType = 0
                                                    push(Page.Search)
                                                },
                                                onUserDragStart = ::interruptTabSwitchForDrag,
                                                onUserDragEnd = { page ->
                                                    if (page in HomeTab.entries.indices) tab = page
                                                },
                                                favoritesEditBar = favoritesEditBar,
                                                rankingEditBar = rankingEditBar,
                                                recommendEditBar = recommendEditBar,
                                                feedEditBar = feedEditBar,
                                                onLogout = { AuthManager.logout() },
                                                syncing = syncing,
                                                onSyncFavorites = {
                                                    scope.launch {
                                                        if (syncing) return@launch
                                                        syncing = true
                                                        try {
                                                            val message = favorites.syncPublic().fold(
                                                                onSuccess = { "${t(R.string.public_bookmarks_synced)} · $it" },
                                                                onFailure = { t(R.string.sync_kept_bookmarks) },
                                                            )
                                                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                                        } finally {
                                                            syncing = false
                                                        }
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                }

                // 二级页面栈：转场 / 预测性返回都由库接管
                NexioNavStack(
                    routes = stack,
                    current = stack.lastOrNull(),
                    direction = direction,
                    lastPopped = lastPopped,
                    routeKey = { it.key },
                    mainTransition = mainTransition,
                    transitionState = pageTransition,
                    // 屏幕物理圆角传实测值（读不到时 20dp 兜底，§12.2 不要传 Zero）
                    screenCornerRadii = morphScreenCorner,
                    // 路由切换动画用库默认标准（时长 / 曲线 / 视差 / 黑幕都取 NavTransitionConfig.Default）
                    config = NavTransitionConfig.Default,
                    // 预测性返回跟手转场（设置里可关）
                    predictiveBackEnabled = { !AppSettings.disablePredictiveBack },
                    onBack = { pop() },
                ) { layerKey, page ->
                    // 每层页面都是形变宿主：详情形变浮层叠加在本层内容之上，
                    // 从详情继续压栈的页面仍在本栈里，自然盖在浮层之上
                    DetailMorphLayerHost(
                        host = rememberDetailMorphHost(layerKey),
                        isTopLayer = { stack.lastOrNull()?.key == layerKey },
                        onForwardBack = { pop() },
                        screenCornerRadius = morphScreenCorner,
                        detailContent = detailPageContent,
                        onMorphStalled = openStalledDetail,
                    ) {
                    PageViewModelScope(layerKey) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    when {
                                        page is Page.Viewer -> Color.Black
                                        else -> NexioTheme.colorScheme.surface
                                    },
                                ),
                        ) {
                            when (page) {
                                is Page.Detail -> detailPageContent(page, { pop() }, { pageTransition.value >= 1f })
                                Page.FanboxHome -> FanboxHomeScreen(
                                    onBack = { pop() },
                                    onOpenSearch = { push(Page.FanboxSearch()) },
                                    onOpenFollowing = { push(Page.FanboxFollowing) },
                                    onOpenCreator = { push(Page.FanboxCreator(it)) },
                                    onOpenPost = { id, title -> push(Page.FanboxPost(id, title)) },
                                    onOpenLogin = { push(Page.Login) },
                                )
                                Page.FanboxFollowing -> FanboxFollowingScreen(
                                    onBack = { pop() },
                                    onOpenCreator = { push(Page.FanboxCreator(it)) },
                                    onOpenLogin = { push(Page.Login) },
                                )
                                is Page.FanboxSearch -> FanboxSearchScreen(
                                    onBack = { pop() },
                                    onOpenCreator = { push(Page.FanboxCreator(it)) },
                                    onOpenTag = { push(Page.FanboxTag(it)) },
                                    onOpenPost = { id, title -> push(Page.FanboxPost(id, title)) },
                                    initialQuery = page.query,
                                )
                                is Page.FanboxCreator -> FanboxCreatorScreen(
                                    creatorId = page.creatorId,
                                    onBack = { pop() },
                                    onOpenPost = { id, title -> push(Page.FanboxPost(id, title)) },
                                    onOpenTag = { push(Page.FanboxTag(it)) },
                                )
                                is Page.FanboxTag -> FanboxTagScreen(
                                    tag = page.tag,
                                    onBack = { pop() },
                                    onOpenPost = { id, title -> push(Page.FanboxPost(id, title)) },
                                )
                                is Page.FanboxPost -> FanboxPostScreen(
                                    postId = page.postId,
                                    initialTitle = page.title,
                                    onBack = { pop() },
                                    onOpenCreator = { push(Page.FanboxCreator(it)) },
                                    onOpenTag = { push(Page.FanboxTag(it)) },
                                    onOpenPost = { id, title -> push(Page.FanboxPost(id, title)) },
                                )
                                is Page.Comments -> CommentsScreen(
                                    workId = page.id,
                                    novel = page.novel,
                                    title = page.title,
                                    onBack = { pop() },
                                    onOpenUser = { push(Page.User(it)) },
                                    onOpenLogin = { push(Page.Login) },
                                )
                                Page.Search -> SearchScreen(
                                    onBack = { pop() },
                                    onOpenDetail = { push(Page.Detail(it)) },
                                    onOpenNovel = { push(Page.Novel(it)) },
                                    onOpenUser = { push(Page.User(it)) },
                                    favorites = favorites,
                                )
                                is Page.Viewer -> ImageViewerScreen(
                                    urls = page.urls,
                                    startIndex = page.startIndex,
                                    aspectRatio = page.aspectRatio,
                                    thumbs = page.thumbs,
                                    illustId = page.illustId,
                                    title = page.title,
                                    userName = page.userName,
                                    illustType = page.illustType,
                                    mangaTag = page.mangaTag,
                                    startTranslation = page.startTranslation,
                                    onDismiss = { pop() },
                                    onOpenAi = { push(Page.AiSettingsPage) },
                                )
                                Page.Downloads -> DownloadsScreen(onBack = { pop() })
                                Page.Mutes -> MuteScreen(onBack = { pop() })
                                Page.SeriesShelf -> SeriesShelfScreen(
                                    onBack = { pop() },
                                    onOpenSeries = { push(Page.Series(it)) },
                                )
                                is Page.Series -> SeriesScreen(
                                    ref = page.ref,
                                    onBack = { pop() },
                                    onOpenDetail = { push(Page.Detail(it)) },
                                    onOpenNovel = { push(Page.Novel(it)) },
                                )
                                Page.Network -> NetworkScreen(onBack = { pop() })
                                Page.Notify -> NotifyScreen(onBack = { pop() })
                                Page.Following -> FollowingScreen(
                                    onBack = { pop() },
                                    onOpenUser = { push(Page.User(it)) },
                                    onOpenDetail = { push(Page.Detail(it)) },
                                )
                                Page.Account -> AccountScreen(
                                    onBack = { pop() },
                                    onExport = { push(Page.TokenExport) },
                                    onOpenLogin = { push(Page.Login) },
                                )
                                Page.TokenLogin -> TokenScreen(export = false, onBack = { pop() })
                                Page.TokenExport -> TokenScreen(export = true, onBack = { pop() })
                                Page.Login -> LoginScreen(
                                    onDone = { pop() },
                                    onClose = { pop() },
                                    onTokenLogin = {
                                        pop()
                                        push(Page.TokenLogin)
                                    },
                                )
                                is Page.Novel -> Scaffold(
                                    modifier = Modifier.fillMaxSize(),
                                    containerColor = Color.Transparent,
                                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                                    popupHost = { com.haooz.nexioui.overlaydialog.NexioPopupHost() },
                                ) {
                                    NovelScreen(
                                        novel = page.novel,
                                        onOpenSeries = { push(Page.Series(it)) },
                                        onBack = { pop() },
                                        onOpenUser = { push(Page.User(it)) },
                                        onOpenTag = { tag ->
                                            com.nexio.pixiv.ui.screens.SearchSession.pendingQuery =
                                                com.nexio.pixiv.data.SearchQuery.tagToken(tag)
                                            com.nexio.pixiv.ui.screens.SearchSession.searchType = 0
                                            push(Page.Search)
                                        },
                                        onStartReading = { push(Page.NovelReader(page.novel)) },
                                        onOpenComments = {
                                            push(Page.Comments(id = page.novel.id, novel = true, title = page.novel.title))
                                        },
                                        onOpenLogin = { push(Page.Login) },
                                    )
                                }
                                is Page.NovelReader -> Scaffold(
                                    modifier = Modifier.fillMaxSize(),
                                    containerColor = Color.Transparent,
                                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                                    popupHost = { com.haooz.nexioui.overlaydialog.NexioPopupHost() },
                                ) {
                                    NovelReaderScreen(
                                        novel = page.novel,
                                        isTopLayer = { stack.lastOrNull()?.key == layerKey },
                                        onBack = { pop() },
                                        onOpenSeries = { push(Page.Series(it)) },
                                        onOpenEpisode = { push(Page.NovelReader(it)) },
                                        onOpenAi = { push(Page.AiSettingsPage) },
                                    )
                                }
                                Page.AiSettingsPage -> AiScreen(onBack = { pop() })
                                is Page.WidgetSettings -> WidgetSettingsScreen(
                                    onBack = { pop() },
                                    autoPin = page.autoPin,
                                )
                                Page.XiaomiWidgetSettings -> XiaomiWidgetSettingsScreen(onBack = { pop() })
                                Page.Collections -> CollectionsScreen(
                                    onBack = { pop() },
                                    onOpenCollection = { item ->
                                        push(Page.Collection(item.id, item.title, item.coverUrl))
                                    },
                                    onOpenWeb = {
                                        com.nexio.pixiv.data.ExternalOpen.open(
                                            context,
                                            "https://www.pixiv.net/collections",
                                        )
                                    },
                                )
                                is Page.Pixivision -> PixivisionDetailScreen(
                                    item = com.nexio.pixiv.data.PixivisionItem(
                                        id = page.id,
                                        title = page.title,
                                        category = page.category,
                                        coverUrl = page.cover,
                                        url = "https://www.pixivision.net/zh/a/${page.id}",
                                    ),
                                    onBack = { pop() },
                                    onOpenIllust = { push(Page.Detail(previewIllust(it))) },
                                    onOpenTag = { tag ->
                                        com.nexio.pixiv.ui.screens.SearchSession.pendingQuery =
                                            com.nexio.pixiv.data.SearchQuery.tagToken(tag)
                                        com.nexio.pixiv.ui.screens.SearchSession.searchType = 0
                                        push(Page.Search)
                                    },
                                    onOpenLink = { link ->
                                        when (val parsed = com.nexio.pixiv.data.PixivLink.parse(link)) {
                                            is com.nexio.pixiv.data.PixivLink.Artwork ->
                                                push(Page.Detail(previewIllust(parsed.id)))

                                            is com.nexio.pixiv.data.PixivLink.User -> push(Page.User(parsed.id))

                                            is com.nexio.pixiv.data.PixivLink.Pixivision ->
                                                push(Page.Pixivision(parsed.id, "", ""))

                                            else -> com.nexio.pixiv.data.ExternalOpen.open(context, link)
                                        }
                                    },
                                )
                                is Page.Collection -> CollectionDetailScreen(
                                    id = page.id,
                                    title = page.title,
                                    cover = page.cover,
                                    onBack = { pop() },
                                    onOpenIllust = { push(Page.Detail(previewIllust(it))) },
                                    onOpenWeb = {
                                        com.nexio.pixiv.data.ExternalOpen.open(
                                            context,
                                            "https://www.pixiv.net/collections/${page.id}",
                                        )
                                    },
                                )
                                Page.History -> HistoryScreen(
                                    onBack = { pop() },
                                    onOpen = { entry ->
                                        when (entry.kind) {
                                            com.nexio.pixiv.data.HistoryKind.Artwork -> push(
                                                Page.Detail(
                                                    previewIllust(entry.id.toLongOrNull() ?: 0L),
                                                ),
                                            )

                                            com.nexio.pixiv.data.HistoryKind.Novel -> entry.novelPreview()?.let { push(Page.Novel(it)) }
                                            com.nexio.pixiv.data.HistoryKind.User -> push(
                                                Page.User(entry.id.toLongOrNull() ?: 0L),
                                            )

                                            com.nexio.pixiv.data.HistoryKind.Pixivision -> push(
                                                Page.Pixivision(
                                                    entry.id.toLongOrNull() ?: 0L,
                                                    entry.title,
                                                    entry.cover,
                                                ),
                                            )

                                            com.nexio.pixiv.data.HistoryKind.Collection -> push(
                                                Page.Collection(entry.id, entry.title, entry.cover),
                                            )
                                        }
                                    },
                                )
                                Page.Guide -> OnboardingScreen(
                                    onFinish = {
                                        PrivacyConsent.setConsented()
                                        AppSettings.completeGuide()
                                        pop()
                                    },
                                    onExit = { pop() },
                                )
                                Page.Settings -> SettingsPage(
                                    onOpenAppearance = { push(Page.AppearanceSettings) },
                                    onOpenBrowse = { push(Page.BrowseSettings) },
                                    onOpenDynamic = { push(Page.DynamicSettings) },
                                    onOpenStorage = { push(Page.StorageSettings) },
                                    onOpenLinks = { push(Page.LinkSettings) },
                                    onOpenNetwork = { push(Page.Network) },
                                    onOpenNotify = { push(Page.Notify) },
                                    onOpenUpdateSettings = { push(Page.UpdateSettings) },
                                    onBack = { pop() },
                                    onOpenAiTranslate = { push(Page.AiSettingsPage) },
                                    onOpenWidget = { push(Page.WidgetSettings()) },
                                    onOpenXiaomiWidget = { push(Page.XiaomiWidgetSettings) },
                                    onOpenPrivacy = { push(Page.PrivacySettings) },
                                )
                                Page.AppearanceSettings -> AppearanceSettingsScreen(
                                    onBack = { pop() },
                                    onOpenGuide = { push(Page.Guide) },
                                    onOpenMaterial = { push(Page.MaterialSettings) },
                                )
                                Page.MaterialSettings -> MaterialSettingsScreen(onBack = { pop() })
                                Page.BrowseSettings -> BrowseSettingsScreen(onBack = { pop() })
                                Page.DynamicSettings -> DynamicSettingsScreen(onBack = { pop() })
                                Page.StorageSettings -> StorageSettingsScreen(
                                    onBack = { pop() },
                                    onOpenCache = { push(Page.Cache) },
                                )
                                Page.LinkSettings -> LinkSettingsScreen(onBack = { pop() })
                                Page.PrivacySettings -> PrivacySettingsScreen(
                                    onBack = { pop() },
                                    onOpenPolicy = { push(Page.PrivacyPolicy) },
                                )
                                Page.PrivacyPolicy -> PrivacyPolicyScreen(onBack = { pop() })
                                is Page.User -> Scaffold(
                                    modifier = Modifier.fillMaxSize(),
                                    containerColor = Color.Transparent,
                                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                                ) {
                                    UserScreen(
                                        userId = page.userId,
                                        onBack = { pop() },
                                        onOpenDetail = { push(Page.Detail(it)) },
                                        onOpenNovel = { push(Page.Novel(it)) },
                                        onOpenLogin = { push(Page.Login) },
                                        favorites = favorites,
                                    )
                                }
                                Page.Shiro -> ShiroScreen(onBack = { pop() })
                                Page.About -> AboutScreen(
                                    updates = updates,
                                    onBack = { pop() },
                                    onOpenSecret = { push(Page.Shiro) },
                                    onOpenUpdate = { push(Page.Update) },
                                )
                                Page.Donate -> DonateScreen(onBack = { pop() })
                                Page.FeedbackHub -> FeedbackHubScreen(
                                    onBack = { pop() },
                                    onOpenFeedback = { push(Page.FeedbackForm) },
                                    onOpenRoadmap = { push(Page.FeedbackRoadmap) },
                                    onOpenFeatureLog = { push(Page.FeatureLog) },
                                )
                                Page.FeatureLog -> FeatureLogScreen(onBack = { pop() })
                                Page.FeedbackForm -> FeedbackScreen(
                                    onBack = { pop() },
                                    onOpenHistory = { push(Page.FeedbackHistory) },
                                    onOpenRoadmap = { push(Page.FeedbackRoadmap) },
                                )
                                Page.FeedbackHistory -> FeedbackHistoryScreen(
                                    onBack = { pop() },
                                    onWriteFeedback = { push(Page.FeedbackForm) },
                                )
                                Page.FeedbackRoadmap -> FeedbackRoadmapScreen(onBack = { pop() })
                                Page.Update -> UpdateScreen(
                                    updates = updates,
                                    onBack = { pop() },
                                )
                                Page.UpdateSettings -> UpdateSettingsScreen(onBack = { pop() })
                                Page.Cache -> CacheScreen(onBack = { pop() })
                            }
                        }
                    }
                    }
                }
                BookmarkEditorHost(favorites)
                val allowGlobalPrompt = favorites.editor == null && !dateSheetOpen && stack.lastOrNull() !in
                    listOf(Page.Guide, Page.Login, Page.TokenLogin, Page.TokenExport, Page.Update, Page.FeedbackForm)
                UpdateHost(updates, allowPrompt = allowGlobalPrompt)
                AnnouncementHost(allowPrompt = allowGlobalPrompt && !updates.visible)
                }
            }
        }
    }
}
