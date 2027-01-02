package com.nexio.pixiv.ui

import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toDrawable
import androidx.core.graphics.toColorInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.haooz.nexioui.bottombar.BottomBarItem
import com.haooz.nexioui.navigationback.LocalNexioPredictiveBackEnabled
import com.haooz.nexioui.navstack.LocalContentFrozen
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.navstack.MainLayerTransition
import com.haooz.nexioui.navstack.NavStackDirection
import com.haooz.nexioui.navstack.NavTransitionConfig
import com.haooz.nexioui.navstack.NexioNavStack
import com.haooz.nexioui.navstack.rememberNavTransitionState
import com.haooz.nexioui.overlaydialog.LocalOverlayDialogBackdrop
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.rememberSharedScrollBehavior
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.softglass.backdrop.LocalGlassInTransit
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.DownloadQueue
import com.nexio.pixiv.data.FavoritesStore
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
import com.nexio.pixiv.ui.components.ScrollToTopController
import com.nexio.pixiv.ui.components.TabletNavSideState
import com.nexio.pixiv.ui.components.bottomFloatingPadding
import com.nexio.pixiv.ui.components.dockFadeBlur
import com.nexio.pixiv.ui.components.dockShouldDrawLayer
import com.nexio.pixiv.ui.components.rememberEditBarHost
import com.nexio.pixiv.ui.components.rememberMainContentMustRecord
import com.nexio.pixiv.ui.components.rememberPexiovWindowForm
import com.nexio.pixiv.ui.components.tabletNavExpandSampleTrack
import com.nexio.pixiv.ui.components.tabletNavRailStartPadding
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import com.nexio.pixiv.ui.morph.DetailHeroRegistry
import com.nexio.pixiv.ui.morph.DetailMorphHostState
import com.nexio.pixiv.ui.morph.DetailMorphLayerHost
import com.nexio.pixiv.ui.morph.LocalNovelCoverClick
import com.nexio.pixiv.ui.morph.MAIN_MORPH_LAYER_KEY
import com.nexio.pixiv.ui.morph.NovelCoverLauncher
import com.nexio.pixiv.ui.morph.NovelCoverSessions
import com.nexio.pixiv.ui.morph.NovelCoverStack
import com.nexio.pixiv.ui.morph.NovelDetailLayer
import com.nexio.pixiv.ui.morph.ProvideDetailMorphHosts
import com.nexio.pixiv.ui.morph.rememberDetailMorphHost
import com.nexio.pixiv.ui.morph.rememberMorphDockMotion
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
import com.nexio.pixiv.ui.screens.DevelopersScreen
import com.nexio.pixiv.ui.screens.DonateScreen
import com.nexio.pixiv.ui.screens.DownloadsScreen
import com.nexio.pixiv.ui.screens.DynamicSettingsScreen
import com.nexio.pixiv.ui.screens.FanboxCreatorScreen
import com.nexio.pixiv.ui.screens.FanboxFollowingScreen
import com.nexio.pixiv.ui.screens.FanboxHomeScreen
import com.nexio.pixiv.ui.screens.FanboxPostScreen
import com.nexio.pixiv.ui.screens.FanboxTagScreen
import com.nexio.pixiv.ui.screens.FavoritesScreen
import com.nexio.pixiv.ui.screens.FeatureLogScreen
import com.nexio.pixiv.ui.screens.FeedbackHistoryScreen
import com.nexio.pixiv.ui.screens.FeedbackHubScreen
import com.nexio.pixiv.ui.screens.FeedbackRoadmapScreen
import com.nexio.pixiv.ui.screens.FeedbackScreen
import com.nexio.pixiv.ui.screens.FollowingScreen
import com.nexio.pixiv.ui.screens.HistoryScreen
import com.nexio.pixiv.ui.screens.LinkSettingsScreen
import com.nexio.pixiv.ui.screens.LoginScreen
import com.nexio.pixiv.ui.screens.MaterialSettingsScreen
import com.nexio.pixiv.ui.screens.MuteScreen
import com.nexio.pixiv.ui.screens.NetworkScreen
import com.nexio.pixiv.ui.screens.NotifyScreen
import com.nexio.pixiv.ui.screens.NovelReaderScreen
import com.nexio.pixiv.ui.screens.NovelScreen
import com.nexio.pixiv.ui.screens.OnboardingScreen
import com.nexio.pixiv.ui.screens.PinnedHomeFilters
import com.nexio.pixiv.ui.screens.PixivisionArchiveScreen
import com.nexio.pixiv.ui.screens.PixivisionDetailScreen
import com.nexio.pixiv.ui.screens.PrivacyPolicyScreen
import com.nexio.pixiv.ui.screens.PrivacySettingsScreen
import com.nexio.pixiv.ui.screens.SearchScreen
import com.nexio.pixiv.ui.screens.SeriesScreen
import com.nexio.pixiv.ui.screens.SeriesShelfScreen
import com.nexio.pixiv.ui.screens.SettingsPage
import com.nexio.pixiv.ui.screens.ShiroScreen
import com.nexio.pixiv.ui.screens.StartupSettingsScreen
import com.nexio.pixiv.ui.screens.StorageSettingsScreen
import com.nexio.pixiv.ui.screens.TokenScreen
import com.nexio.pixiv.ui.screens.UpdateScreen
import com.nexio.pixiv.ui.screens.UpdateSettingsScreen
import com.nexio.pixiv.ui.screens.UserRelationsScreen
import com.nexio.pixiv.ui.screens.UserScreen
import com.nexio.pixiv.ui.screens.WidgetSettingsScreen
import com.nexio.pixiv.ui.screens.XiaomiWidgetSettingsScreen
import com.nexio.pixiv.ui.theme.NexioPixivTheme
import com.nexio.pixiv.ui.theme.isAppInDarkTheme
import com.nexio.pixiv.widget.RankingWidget
import com.nexio.pixiv.widget.XiaomiWidgetPinning
import com.nexio.pixiv.widget.widgetConfigLinkId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun HomeTab.navigationItem(): BottomBarItem {
    val icon = when (this) {
        HomeTab.RECOMMEND -> PexiovIcons.Discover
        HomeTab.RANKING -> PexiovIcons.Ranking
        HomeTab.FEED -> PexiovIcons.Feed
        HomeTab.PROFILE -> PexiovIcons.Profile
    }
    return BottomBarItem(icon = icon, label = t(label))
}

/** 主界面底栏在 [com.nexio.pixiv.ui.morph.BottomDockBounds] 里的登记 key（一镜到底检测卡片是否压到底栏）。 */
private const val HomeDockBoundsKey = "home_dock"

/** 只有 id 时的占位作品：进详情页后按 id 重新拉完整数据。 */
private fun previewIllust(
    id: Long,
    thumbUrl: String = "",
    title: String = "",
    userName: String = "",
    width: Int = 0,
    height: Int = 0,
    previewCoverUrl: String = "",
): Illust = Illust(
    rank = 0,
    id = id,
    title = title,
    userName = userName,
    userId = 0,
    tags = emptyList(),
    width = width,
    height = height,
    viewCount = 0,
    thumbUrl = thumbUrl,
    previewCoverUrl = previewCoverUrl,
)

/** 二级页面栈条目。 */
sealed interface Page {
    val key: String

    data object Favorites : Page {
        override val key = "favorites"
    }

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
        /** 入口只有作品 id（历史记录等）：转场期间就提交详情与二屏加载，不等动画结束。 */
        val eagerLoad: Boolean = false,
    ) : Page {
        override val key get() = "detail-${illust.id}"
    }

    /** AI 翻译设置页。 */
    data object AiSettingsPage : Page {
        override val key get() = "ai-settings"
    }

    /**
     * 桌面小组件设置页；[autoPin] 为 true 时进入后自动调起系统添加确认（长按图标快捷方式用）。
     * [widgetId] 为 0 时设置应用级默认主图；大于 0 时只设置该桌面小组件实例的独立主图。
     */
    data class WidgetSettings(val autoPin: Boolean = false, val widgetId: Int = 0) : Page {
        override val key get() = if (widgetId > 0) "widget-settings-$widgetId" else "widget-settings"
    }

    /** 小米小部件设置页（小米手机专属 2×2 / 4×2 / 4×4）；[widgetId] > 0 时只设置该组件实例。 */
    data class XiaomiWidgetSettings(val widgetId: Int = 0) : Page {
        override val key get() = if (widgetId > 0) "xiaomi-widget-settings-$widgetId" else "xiaomi-widget-settings"
    }

    /** pixivision 往期特辑列表。 */
    data object PixivisionArchive : Page {
        override val key get() = "pixivision-archive"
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

    /** 设置 · 外观：主题模式、语言、材质与排列。 */
    data object AppearanceSettings : Page {
        override val key get() = "settings-appearance"
    }

    data object StartupSettings : Page {
        override val key = "settings-startup"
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

    /** 设置 · 保存设置：命名、保存顺序与分类文件夹。 */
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

    /** 画师的关注 / 好P友 / 相关画师列表。 */
    data class UserRelations(
        val userId: Long,
        val userName: String,
        val kind: com.nexio.pixiv.data.UserRelationKind,
    ) : Page {
        override val key get() = "user-relations-$userId-${kind.name.lowercase()}"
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

    /** 开发者页：为 Pexiov 出过力的成员列表。 */
    data object Developers : Page {
        override val key get() = "developers"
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

    /** 首页和外链搜索共用同一页，null 表示从「我的」正常进入。 */
    data class FanboxHome(val initialQuery: String? = null) : Page {
        override val key get() = if (initialQuery == null) "fanbox-home" else "fanbox-home-$initialQuery"
    }

    /** FANBOX「我关注的作者」：pixiv 关注里开了 FANBOX 的创作者。 */
    data object FanboxFollowing : Page {
        override val key get() = "fanbox-following"
    }

    /** FANBOX 创作者主页（官网同款：资料、方案、推荐标签与分页投稿）。 */
    data class FanboxCreator(val creatorId: String) : Page {
        override val key get() = "fanbox-creator-$creatorId"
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
    val uiMode = LocalConfiguration.current.uiMode
    val preInitDark = remember(uiMode, context) {
        val night = uiMode and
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
            (if (darkNow) android.graphics.Color.BLACK else "#F4F4F4".toColorInt()).toDrawable(),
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
                com.nexio.pixiv.data.FollowedArtistsStore.init(app)
                com.nexio.pixiv.data.AppIconManager.ensure(app)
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
        com.nexio.pixiv.data.LikeAutomation.favorites = favoritesStore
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
    // 登录后在后台同步已关注画师快照，供作品卡片给关注画师的作者名旁打 ✓。
    LaunchedEffect(AuthManager.isLoggedIn, AuthManager.userId) {
        if (AuthManager.isLoggedIn && AuthManager.userId > 0L) {
            withContext(Dispatchers.IO) { com.nexio.pixiv.data.FollowedArtistsStore.sync(repository) }
        }
    }
    // 关闭本地功能后爱心状态直接来自 pixiv 云端收藏：登录态 / 开关变化时同步一次，不再写本地点击记录。
    // 插画与小说走两套收藏接口，两边都要拉；冷启动 / 更新后也会重拉，不靠重开关才恢复。
    LaunchedEffect(favorites, AuthManager.isLoggedIn, AuthManager.userId, AppSettings.localFeaturesEnabled) {
        if (AuthManager.isLoggedIn && AuthManager.userId > 0L && !AppSettings.localFeaturesEnabled) {
            launch { favorites.syncCloudLiked() }
            com.nexio.pixiv.data.NovelFavorites.syncCloudLiked()
        }
    }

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
        // 每个主页签一份回顶控制器：顶栏点击只回顶当前页签，预挂的相邻页滚动位置不受影响。
        val homeScrollTops = remember { HomeTab.entries.associateWith { ScrollToTopController() } }
        // 每个主页各有一份顶栏折叠/边缘状态。共用一个实例时，相邻页在 pager 中组合或刷新会互相覆盖。
        val recommendBehavior = rememberSharedScrollBehavior()
        val rankingBehavior = rememberSharedScrollBehavior()
        val feedBehavior = rememberSharedScrollBehavior()
        val profileBehavior = rememberSharedScrollBehavior()
        val homeBehaviors = remember(recommendBehavior, rankingBehavior, feedBehavior, profileBehavior) {
            mapOf(
                HomeTab.RECOMMEND to recommendBehavior,
                HomeTab.RANKING to rankingBehavior,
                HomeTab.FEED to feedBehavior,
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
            // 菜单 / 排行面板状态保持同一实例（切页只重置状态），避免每次 tab 变化都让排行页重组。
            val rankingControls = remember { RankingControlsState() }
            // 退出登录确认弹窗：状态提在这里，弹窗打开时主页底栏与排行弹层走同一套 dock 让位。
            var confirmLogout by remember { mutableStateOf(false) }
            LaunchedEffect(activeTab) {
                if (activeTab == HomeTab.RANKING) {
                    rankingViewModel.ensureLoaded()
                } else {
                    rankingControls.menuOpen = false
                    rankingControls.dateOpen = false
                }
                if (activeTab != HomeTab.PROFILE) confirmLogout = false
            }
            val activeBehavior = homeBehaviors.getValue(activeTab)
            val activeListState = when (activeTab) {
                HomeTab.RECOMMEND -> recommendScroll
                HomeTab.RANKING -> rankingScroll
                HomeTab.FEED -> feedViewModel.scroll
                else -> null
            }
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
            val novelSessions = remember { NovelCoverSessions() }
            val novelLauncher = remember { NovelCoverLauncher() }
            // 二级页面栈各层自己的小说封面会话：从搜索 / 用户页 / 收藏等二级页打开小说时在源页所在层做封面形变。
            val stackNovelSessions = remember { mutableMapOf<String, NovelCoverSessions>() }
            // 二级页转场的实时进度：玻璃降采样和详情页的延迟加载都读它
            val pageTransition = rememberNavTransitionState(initialValue = 1f)
            // 形变详情页的宿主层：主界面（"main"）与每个页面栈层各一份（各层组合时由 rememberDetailMorphHost 创建）
            val morphHosts = remember { mutableMapOf<String, DetailMorphHostState>() }
            // 二级页栈的宿主托管 ViewModel 仓与可保存状态仓：深层埋栈卸载 UI 树时保留业务数据与滚动位置，出栈时统一清理。
            val stackViewModelStores = remember { RetainedViewModelStores() }
            val stackSaveableStateHolder = rememberSaveableStateHolder()
            var stackEpoch by remember { mutableIntStateOf(0) }
            // 按页面实例身份记录 NexioNavStack 分配的 layerKey（同路由重复压栈时也能一一对应）。
            val pageLayerKeys = remember { java.util.IdentityHashMap<Page, String>() }
            DisposableEffect(stackViewModelStores, morphHosts) {
                onDispose {
                    stackViewModelStores.clearAll()
                    morphHosts.values.forEach { it.clear() }
                }
            }
            // 转场落定后按 LRU 裁剪超额埋层 ViewModel 仓（单页永久出栈的清理交由 NexioNavStack 层的
            // DisposableEffect 在退场动画彻底结束时执行，避免 pop 首帧就把退场中的 ViewModel 提前销毁）。
            LaunchedEffect(stack, pageTransition) {
                snapshotFlow {
                    val settled = pageTransition.value >= 1f
                    Triple(settled, stackEpoch, stack.toList())
                }
                    .distinctUntilChanged()
                    .collect { (settled, epoch, currentStack) ->
                        if (!settled || currentStack.size <= RetainedViewModelStores.DefaultMaxRetainedStores) return@collect
                        val pinned = buildSet {
                            currentStack.takeLast(2).forEach { p ->
                                pageLayerKeys[p]?.let { add("$epoch:$it") }
                            }
                            lastPopped?.let { p ->
                                pageLayerKeys[p]?.let { add("$epoch:$it") }
                            }
                        }
                        stackViewModelStores.trimBuried(pinned)
                    }
            }
            // 退场动画真正落稳后再清空 lastPopped：不能在 pop 首帧就清，
            // 否则 NexioNavStack 还没消费到 lastPopped 就收到 null，settleExit 直接返回，
            // 首层出栈时 mainTransition 会永远停在 1f，主界面被推开并停画（表现为返回后黑屏）。
            // 先等转场离开 1f（退场开始/跟手），再等它回到 1f（退场落稳）才释放。
            LaunchedEffect(lastPopped) {
                val popped = lastPopped ?: return@LaunchedEffect
                snapshotFlow { pageTransition.value >= 1f }
                    .distinctUntilChanged()
                    .dropWhile { it }
                    .first { it }
                if (lastPopped === popped) lastPopped = null
            }
            // 重建（旋转 / 深浅切换等）后页面栈是空的：清掉上一轮残留的源卡登记
            LaunchedEffect(Unit) { DetailHeroRegistry.clear() }

            val morphScreenCorner = rememberScreenCornerRadiiPx()

            fun push(page: Page) {
                // 同一个页面已在栈顶时不重复压栈（重复 routeKey 会把导航栈卡住）
                if (stack.lastOrNull()?.key == page.key) return
                direction = NavStackDirection.Push
                com.nexio.pixiv.data.FeatureLog.trace("页面", "push", page.key)
                val cover = novelLauncher.pending
                if (page is Page.Novel && cover != null) {
                    // 主界面只在页面栈为空时接管；二级页由源卡片所在层自己的会话接管。
                    val sessions = if (cover.layerKey == MAIN_MORPH_LAYER_KEY) {
                        novelSessions.takeIf { stack.isEmpty() }
                    } else {
                        val topLayerKey = stack.lastOrNull()?.let { pageLayerKeys[it] ?: it.key }
                        stackNovelSessions[cover.layerKey].takeIf { topLayerKey == cover.layerKey }
                    }
                    if (sessions != null) {
                        sessions.open(page, cover)
                        return
                    }
                }
                if (page is Page.Detail) {
                    // 一镜到底（库的形变浮层）：源卡片点击时登记了根坐标矩形；
                    // 取不到（外链直达、浏览历史、系列章节等）照常压栈走库的滑动转场
                    val source = DetailHeroRegistry.take(page.illust.id)
                    if (source != null) {
                        val host = morphHosts[source.layerKey]
                        if (host != null) {
                            // 有源卡片就交给该层形变宿主：同一作品已在打开 / 形变中，或本层有未退出
                            // 会话挡住时 open 返回 false，表示这次点击应忽略，不能落到下面再压一层
                            // 普通详情页（会与形变浮层叠成两层一样的页面）。
                            host.open(page, source)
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
                            push(Page.FanboxHome(link.query))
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
                if (stack.lastOrNull()?.key == Page.Search.key) {
                    // 从搜索结果里的详情再点标签搜索：返回先恢复上一次搜索。
                    if (com.nexio.pixiv.ui.screens.SearchSession.restoreSnapshot()) return
                    // 可选：有结果时返回先清空搜索回到搜索首页，不直接退出搜索页。
                    val session = com.nexio.pixiv.ui.screens.SearchSession
                    if (AppSettings.searchBackToHome && session.searched) {
                        session.clearSearch()
                        return
                    }
                }
                direction = NavStackDirection.Pop
                val removed = stack.removeAt(stack.lastIndex)
                com.nexio.pixiv.data.FeatureLog.trace("页面", "pop", removed.key)
                // 只清会话、不从表里删宿主：rememberDetailMorphHost 把宿主对象记在记忆里，
                // 表项被删掉后不会重新登记，之后所有详情都只能走滑动转场（一镜到底失效）。
                // 按该实例真实的 layerKey 清理，避免同路由重复压栈时误清下层宿主。
                val removedLayerKey = pageLayerKeys[removed] ?: removed.key
                morphHosts[removedLayerKey]?.clear()
                lastPopped = removed
            }

            fun resetStack() {
                com.nexio.pixiv.ui.screens.SearchSession.clearSnapshots()
                novelSessions.clear()
                stackNovelSessions.values.forEach { it.clear() }
                stackNovelSessions.clear()
                val oldEpoch = stackEpoch
                val oldLayerKeys = pageLayerKeys.values.toList()
                pageLayerKeys.clear()
                stackEpoch++
                stack.clear()
                oldLayerKeys.forEach { stackSaveableStateHolder.removeState("$oldEpoch:$it") }
                stackViewModelStores.clearAll()
                morphHosts.values.forEach { it.clear() }
                direction = NavStackDirection.Push
            }

            /**
             * 打开搜索页：带 [query] 时先记下待搜索词（页面会立刻执行）。
             * 搜索页已在页面栈里（例如从搜索结果点进详情后，详情是叠在搜索层上的形变浮层）
             * 就不再重复压栈（重复 routeKey 会被 `push` 的栈顶去重挡掉，看起来就是「点了没反应」），
             * 而是退回到那一层并收掉它上面的详情浮层，由搜索页自己接住新的待搜索词。
             */
            fun openSearch(query: String? = null) {
                val session = com.nexio.pixiv.ui.screens.SearchSession
                val existing = stack.indexOfFirst { it.key == Page.Search.key }
                if (query != null) {
                    if (existing >= 0) {
                        // 已有搜索页时再点新标签：保存当前搜索状态再换词，返回时能回到上一次搜索。
                        session.pushSnapshot()
                    }
                    session.pendingQuery = query
                    session.searchType = 0
                }
                if (existing < 0) {
                    push(Page.Search)
                    return
                }
                while (stack.size > existing + 1) pop()
                morphHosts[Page.Search.key]?.closeTop()
            }

            val novelPageContent: @Composable (Page.Novel, () -> Unit) -> Unit = { page, back ->
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    popupHost = { com.haooz.nexioui.overlaydialog.NexioPopupHost() },
                ) {
                    NovelScreen(
                        novel = page.novel,
                        onOpenSeries = { push(Page.Series(it)) },
                        onBack = back,
                        onOpenUser = { push(Page.User(it)) },
                        onOpenTag = { tag -> openSearch(com.nexio.pixiv.data.SearchQuery.tagToken(tag)) },
                        onStartReading = { push(Page.NovelReader(page.novel)) },
                        onOpenNovel = { push(Page.Novel(it)) },
                        onOpenComments = {
                            push(Page.Comments(id = page.novel.id, novel = true, title = page.novel.title))
                        },
                        onOpenLogin = { push(Page.Login) },
                    )
                }
            }

            // 详情页内容：常规栈内页与一镜到底形变外壳共用同一份（返回由调用方决定）
            val detailPageContent: @Composable (Page.Detail, () -> Unit, () -> Boolean) -> Unit = { detailPage, detailBack, ready ->
                CompositionLocalProvider(LocalGlassInTransit provides (LocalGlassInTransit.current || LocalContentFrozen.current)) {
                    DetailScreen(
                        isReady = ready,
                        illust = detailPage.illust,
                        recordHistory = detailPage.recordHistory,
                        onOpenSeries = { push(Page.Series(it)) },
                        onOpenDownloads = { push(Page.Downloads) },
                        favorites = favorites,
                        onBack = detailBack,
                        onOpenAi = { push(Page.AiSettingsPage) },
                        onOpenDetail = { push(Page.Detail(it)) },
                        onOpenUser = { push(Page.User(it)) },
                        onOpenSearch = { openSearch() },
                        onOpenComments = { id, title ->
                            push(Page.Comments(id = id, novel = false, title = title))
                        },
                        onOpenLogin = { push(Page.Login) },
                        // 点击详情页标签后直接打开对应的搜索结果
                        onOpenTag = { tag -> openSearch(com.nexio.pixiv.data.SearchQuery.tagToken(tag)) },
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
                        raw.startsWith("pexiov://xiaomi-widgets") || raw.startsWith("pexiov://widgets") -> {
                            // 小组件右上角设置按钮会带 ?widgetId=…；只接受当前仍登记在桌面的本应用组件。
                            // 旧入口/失效的 id 回落到应用级默认设置页（widgetId = 0）。
                            val widgetId = widgetConfigLinkId(raw)?.takeIf { RankingWidget.widgetExists(context, it) }
                            val xiaomi = if (widgetId != null) {
                                RankingWidget.isXiaomiWidget(context, widgetId)
                            } else if (raw.startsWith("pexiov://xiaomi-widgets")) {
                                true
                            } else {
                                XiaomiWidgetPinning.isMiuiLauncher(context)
                            }
                            push(
                                if (xiaomi) {
                                    Page.XiaomiWidgetSettings(widgetId = widgetId ?: 0)
                                } else {
                                    Page.WidgetSettings(
                                        autoPin = raw.contains("add=1"),
                                        widgetId = widgetId ?: 0,
                                    )
                                },
                            )
                        }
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
                        is com.nexio.pixiv.data.FanboxLink.Search -> push(Page.FanboxHome(fanboxLink.query))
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

                    is com.nexio.pixiv.data.PixivLink.Tag -> openSearch(com.nexio.pixiv.data.SearchQuery.tagToken(link.name))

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
            // 顶栏渐进模糊的采样重录指纹：滚动/切页停稳、二级页进出与侧栏形态变化后自增，
            // 强制糊层重建采样（否则停在旧样本，表现为模糊消失）。
            // 切页动画播放中不补录：期间内容层本来就在逐帧录制，逐次跨页就重建糊层反而是动画中段的卡顿源；
            // 等落稳后只补一次。折叠进度在 draw 阶段由库自己跟踪，不要拿它当 key。
            val topBarResampleEpoch = remember { mutableIntStateOf(0) }
            // 侧栏伸缩 / 变顶栏胶囊期间强制续录采样层的帧数（每帧减一，绘制期求值）。
            val railForceRecordFrames = remember { intArrayOf(0) }
            // 读数收进独立快照流：停稳时只让 epoch 变化，不再带动整个根布局重组
            LaunchedEffect(pagerState) {
                snapshotFlow {
                    // 转场中（主层视差未落位或横滑未停）不补录，等主层回到原位（value 回到 0）后只自增一次（issue #66）
                    val settled = !pagerState.isAnimating && mainTransition.value <= 0.001f
                    Triple(tab, activeBehavior, stack.size) to settled
                }
                    .distinctUntilChanged()
                    .collect { (_, settled) ->
                        if (settled) topBarResampleEpoch.intValue++
                    }
            }
            LaunchedEffect(TabletNavSideState.expanded, TabletNavSideState.topBarMode) {
                // 侧栏伸缩形态：前 12 帧补录采样层，等弹簧动画走完再自增指纹让糊层重建
                railForceRecordFrames[0] = 12
                delay(360)
                topBarResampleEpoch.intValue++
            }

            // 交给主页分页的回调保持稳定实例（内部转调最新值）：
            // tab 变化触发根重组时，MainPagerContent 参数不变可整体跳过，四个页面不会被带着重组。
            val pagerPushLatest = rememberUpdatedState(newValue = { page: Page -> push(page) })
            val pagerOnPush: (Page) -> Unit = remember { { page -> pagerPushLatest.value(page) } }
            val pagerDragStartLatest = rememberUpdatedState(newValue = { interruptTabSwitchForDrag() })
            val pagerOnDragStart: () -> Unit = remember { { pagerDragStartLatest.value() } }
            val pagerDragEndLatest = rememberUpdatedState(newValue = { page: Int ->
                if (page in HomeTab.entries.indices) tab = page
            })
            val pagerOnDragEnd: (Int) -> Unit = remember { { page -> pagerDragEndLatest.value(page) } }
            val pagerOnLogout: () -> Unit = remember { { AuthManager.logout() } }
            val pagerSyncLatest = rememberUpdatedState<() -> Unit>(newValue = {
                scope.launch {
                    if (syncing) return@launch
                    syncing = true
                    try {
                        // 插画（含漫画）与小说分开走两套收藏接口：两边都同步，一边失败就提示保留原有收藏。
                        val works = favorites.syncPublic()
                        val novels = com.nexio.pixiv.data.NovelFavorites.syncPublic()
                        val message = if (works.isSuccess && novels.isSuccess) {
                            val total = works.getOrDefault(0) + novels.getOrDefault(0)
                            "${t(R.string.public_bookmarks_synced)} · $total"
                        } else {
                            t(R.string.sync_kept_bookmarks)
                        }
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    } finally {
                        syncing = false
                    }
                }
            })
            val pagerOnSyncFavorites: () -> Unit = remember { { pagerSyncLatest.value() } }

            Box(Modifier.fillMaxSize()) {
                ProvideDetailMorphHosts(morphHosts) {
                    // 主界面：常驻底座，被二级页推开时做视差；同时是详情形变的宿主层
                    MainLayerTransition(state = mainTransition) {
                        CompositionLocalProvider(
                            LocalGlassInTransit provides LocalContentFrozen.current,
                            LocalNovelCoverClick provides novelLauncher.open,
                        ) {
                            val mainMorphHost = rememberDetailMorphHost(MAIN_MORPH_LAYER_KEY)
                            // 排行 / 推荐 / 动态页编辑底栏宿主：各页长按多选上报到这里，按当前页签取用对应的编辑底栏
                            val rankingEditBar = rememberEditBarHost()
                            val recommendEditBar = rememberEditBarHost()
                            val feedEditBar = rememberEditBarHost()
                            // 平板走侧栏，不启动手机底栏的形变动画。
                            val morphDock = if (isTablet) null else rememberMorphDockMotion(mainMorphHost)
                            // 原底栏 ↔ 编辑底栏 交替联动（MGAide 的 dock 参数）：
                            // 让位时原底栏向底边中心缩小到 0.72 + 50px 模糊 + 淡出（560ms）；退出后 260ms 浮回。
                            val activeEditBar: EditBarHost? = when (activeTab) {
                                HomeTab.RECOMMEND -> recommendEditBar
                                HomeTab.RANKING -> rankingEditBar
                                HomeTab.FEED -> feedEditBar
                                else -> null
                            }
                            // 进出编辑态时补录主内容采样层（列表顶距 / 编辑头变了），编辑底栏玻璃采到的才是当前帧
                            com.nexio.pixiv.ui.components.ResampleOnChange(
                                topBarResampleEpoch,
                                { activeEditBar?.visible == true },
                            )
                            val editBarUp = activeEditBar?.visible == true
                            val editOverlayOpen = activeEditBar?.overlayOpen == true
                            // 编辑底栏升起、编辑态弹窗、排行选日期/筛选弹层、退出登录确认弹窗打开时，主页底栏都走同一套 560ms/260ms dock 让位
                            val homeDockTarget = editBarUp || editOverlayOpen || rankingControls.dateOpen || confirmLogout
                            val homeDockTransition = updateTransition(homeDockTarget, label = "homeDock")
                            val homeDockProgress by homeDockTransition.animateFloat(
                                transitionSpec = {
                                    // 让位 560ms 完整 dock 过渡；恢复 260ms 浮回
                                    tween(durationMillis = if (targetState) 560 else 260, easing = DockMotionEasing)
                                },
                                label = "homeDockProgress",
                            ) { if (it) 1f else 0f }
                            val homeDockBlur by homeDockTransition.animateFloat(
                                transitionSpec = {
                                    tween(
                                        durationMillis = if (targetState) 240 else 260,
                                        // 让位立即起糊；恢复同步由糊到清，不再延迟等落位
                                        delayMillis = 0,
                                        easing = LinearEasing,
                                    )
                                },
                                label = "homeDockBlur",
                            ) { if (it) 1f else 0f }
                            // 编辑底栏的过渡真正跑完才撤下原底栏（之前只透明、不再拦截触摸）
                            val homeDockAway by remember { derivedStateOf { homeDockProgress >= 0.999f } }
                            // 底栏让位进度 / 缩放 / 模糊：编辑底栏走 560ms dock 过渡，一镜到底走进入 400ms + 退场跟随缩放，取较大值
                            val dockProgress: () -> Float = {
                                maxOf(homeDockProgress, morphDock?.away ?: 0f, novelSessions.progress).coerceIn(0f, 1f)
                            }
                            val dockBlurFactor: () -> Float = {
                                maxOf(homeDockBlur, morphDock?.blurFactor ?: 0f, novelSessions.progress).coerceIn(0f, 1f)
                            }
                            val dockScale: () -> Float = { 1f - (1f - DockExitScale) * dockProgress() }
                            // 底栏视觉上已完全收起（低于绘制阈值）就不再挂载：它画在小说封面形变浮层之上，
                            // 留在树里会一直拦截底部操作栏与列表底部的点按。用 derivedStateOf 只在跨阈值时重组。
                            val dockProgressLatest = rememberUpdatedState(dockProgress)
                            val homeDockDrawn by remember {
                                derivedStateOf { dockShouldDrawLayer(dockProgressLatest.value()) }
                            }
                            // 底栏导航项只跟语言变；切 tab / 其它状态变化时不再每次新建 List 与回调，减少顶栏底栏无谓重组。
                            val homeNavItems = remember(I18n.locale) { HomeTab.entries.map { it.navigationItem() } }
                            val selectTabLatest = rememberUpdatedState<(Int) -> Unit>({ selectTab(it) })
                            val stableSelectTab: (Int) -> Unit = remember { { selectTabLatest.value(it) } }
                            val openSearchLatest = rememberUpdatedState<() -> Unit>({ openSearch() })
                            val stableOpenSearch: () -> Unit = remember { { openSearchLatest.value() } }
                            val openSettingsLatest = rememberUpdatedState<() -> Unit>({ push(Page.Settings) })
                            val stableOpenSettings: () -> Unit = remember { { openSettingsLatest.value() } }
                            val confirmLogoutLatest = rememberUpdatedState<(Boolean) -> Unit>({ confirmLogout = it })
                            val stableConfirmLogout: (Boolean) -> Unit = remember { { confirmLogoutLatest.value(it) } }
                            MainPageVisibilityGate(visible = { stack.isEmpty() && !novelSessions.covered }) {
                                DetailMorphLayerHost(
                                    host = mainMorphHost,
                                    novelSessions = novelSessions,
                                    isTopLayer = { stack.isEmpty() && novelSessions.active == null },
                                    onForwardBack = { pop() },
                                    screenCornerRadius = morphScreenCorner,
                                    detailContent = detailPageContent,
                                    onMorphStalled = openStalledDetail,
                                    // 只把底栏槽位（原 Scaffold bottomBar）放进形变浮层的 overlay 槽：
                                    // 一镜到底进入时底栏 400ms dock 过渡让位、返回时跟随形变缩放进度浮回，
                                    // 都画在扩张 / 缩回的详情卡片之上，不会被卡片盖住看不见。
                                    // 顶栏等其它层级仍留在 Scaffold 原槽位，不跟着提上来。
                                    // 平板侧栏使用 contentBackdrop，只有手机玻璃底栏需要单独录制浮层。
                                    recordOverlayBackdrop = !isTablet && AppMaterialSettings.glassEffectsEnabled(),
                                    // 原底栏淡出时，仍在显示或退场的编辑底栏也需要实时背景。
                                    overlayRecordWhile = {
                                        editBarUp || dockShouldDrawLayer(dockProgress())
                                    },
                                    overlay = { overlayBackdrop, morphActive ->
                                        // 形变期间（morphActive）底栏改采样 overlayBackdrop（实时背景 + 形变浮层），
                                        // 否则会因主内容采样层停更而丢材质；空闲时仍采样 contentBackdrop。
                                        val dockBackdrop = if (morphActive) overlayBackdrop else contentBackdrop
                                        // 平板走侧栏，不再渲染底栏。
                                        // 主页底栏与编辑底栏同处这个槽位：编辑态下原底栏播完退场（缩放 + 模糊 + 淡出）才撤下，
                                        // 编辑底栏同时升起；主界面有详情形变会话（一镜到底）时原底栏按卡片是否压底栏
                                        // 400ms 让位、返回跟随缩放进度恢复。
                                        if (!isTablet) {
                                            val originalDockGone =
                                                (homeDockAway && homeDockTarget) ||
                                                    morphDock?.hidden == true ||
                                                    !homeDockDrawn
                                            Box(
                                                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                                                contentAlignment = Alignment.BottomCenter,
                                            ) {
                                                if (!originalDockGone) {
                                                    if (isPhoneLandscape) {
                                                        // 手机横屏：左下导航胶囊 + 右下搜索圆钮（参考 MGAide MgLandscapeBottomBar）
                                                        PexiovLandscapeBar(
                                                            items = homeNavItems,
                                                            selectedIndex = tab,
                                                            onSelect = stableSelectTab,
                                                            onSearch = stableOpenSearch,
                                                            backdrop = dockBackdrop,
                                                            dockProgress = dockProgress,
                                                            dockBlurPx = { DockBlurRadiusPx * dockBlurFactor() },
                                                            dockScale = dockScale,
                                                            dockBoundsKey = HomeDockBoundsKey,
                                                        )
                                                    } else {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .dockFadeBlur(
                                                                    progress = dockProgress,
                                                                    blurPx = { DockBlurRadiusPx * dockBlurFactor() },
                                                                    scale = dockScale,
                                                                    originY = 1f,
                                                                )
                                                                // 与课程表首页底栏 / 编辑底栏同一套底部间距算法
                                                                .padding(bottom = bottomFloatingPadding()),
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            PexiovBottomBar(
                                                                items = homeNavItems,
                                                                selectedIndex = tab,
                                                                onSelect = stableSelectTab,
                                                                backdrop = dockBackdrop,
                                                                dockBoundsKey = HomeDockBoundsKey,
                                                            )
                                                        }
                                                    }
                                                }
                                                if (activeEditBar != null) {
                                                    PexiovEditBottomBar(
                                                        visible = activeEditBar.visible,
                                                        actions = activeEditBar.actions,
                                                        onAction = { index -> activeEditBar.onAction(index) },
                                                        backdrop = dockBackdrop,
                                                        modifier = Modifier.align(Alignment.BottomCenter),
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    // 小说详情形变与详情形变同层：画在本层内容之上、底栏之下，底栏才会压在扩张 / 缩回的页面上。
                                    novelOverlay = {
                                        NovelCoverStack(novelSessions, stack.isEmpty(), novelPageContent)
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
                                                if (isTablet) {
                                                    PexiovNavigationRail(
                                                        selectedTab = tab,
                                                        onTabSelected = stableSelectTab,
                                                        backdrop = contentBackdrop,
                                                    )
                                                }
                                                // 下拉菜单 / 弹层的宿主：库内 OptionDropdownMenu 等默认渲染到根 Scaffold 这里
                                                com.haooz.nexioui.overlaydialog.NexioPopupHost()
                                            },
                                            topBar = {
                                                // 不按 activeBehavior 重建：折叠顶栏 / 渐进模糊层随 tab 变化原地切换滚动行为，
                                                // 否则每次滑过页面中线都要销毁重建整条顶栏。
                                                MainTopBar(
                                                    title = title,
                                                    isTablet = isTablet,
                                                    scrollBehavior = activeBehavior,
                                                    topBarMaterial = topBarMaterial,
                                                    contentBackdrop = contentBackdrop,
                                                    resampleEpoch = topBarResampleEpoch.intValue,
                                                    sampleTrack = tabletNavExpandSampleTrack,
                                                    onSearch = stableOpenSearch,
                                                    onScrollToTop = { homeScrollTops.getValue(activeTab).scrollToTop() },
                                                    showActions = activeTab != HomeTab.PROFILE,
                                                    rankingActive = activeTab == HomeTab.RANKING,
                                                    onSettings = if (activeTab == HomeTab.PROFILE) stableOpenSettings else null,
                                                    // 手机横屏：搜索移到右下角圆钮（MGAide 口径：右上角搜索只在平板出现），
                                                    // 同时标题区不再按「宽窗口」让位侧栏（避让由 MainTopBar 内部按 isTablet 决定）
                                                    hideSearchAction = isPhoneLandscape,
                                                    editBar = activeEditBar,
                                                )
                                                if (activeTab == HomeTab.RANKING) {
                                                    RankingDatePicker(rankingViewModel, rankingControls, contentBackdrop)
                                                }
                                                PinnedHomeFilters(
                                                    pager = pagerState,
                                                    behaviors = homeBehaviors,
                                                    ranking = rankingViewModel,
                                                    rankingControls = rankingControls,
                                                    rankingEditing = rankingEditBar.visible,
                                                    feed = feedViewModel,
                                                    backdrop = contentBackdrop,
                                                )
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
                                            // 无材质档不挂采样层（同 NexioSchedule）：玻璃件已退实色，省掉整屏录制开销。
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .then(
                                                        if (AppMaterialSettings.isNoneTier()) {
                                                            Modifier
                                                        } else {
                                                            Modifier.layerBackdrop(contentBackdrop, mustRecord = navMustRecord)
                                                        },
                                                    ),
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
                                                            .tabletNavRailStartPadding(),
                                                    ) {
                                                        CompositionLocalProvider(
                                                            // 手机横屏也有底栏（[PexiovLandscapeBar]），列表底部留白按有底栏算
                                                            com.nexio.pixiv.ui.components.LocalHasBottomBar provides
                                                                (!isTablet || isPhoneLandscape),
                                                        ) {
                                                            MainPagerContent(
                                                                pageState = pagerState,
                                                                recommendScroll = recommendScroll,
                                                                recommendGrid = recommendGrid,
                                                                rankingScroll = rankingScroll,
                                                                feedViewModel = feedViewModel,
                                                                updates = updates,
                                                                scrollBehaviors = homeBehaviors,
                                                                recommendViewModel = recommendViewModel,
                                                                rankingViewModel = rankingViewModel,
                                                                favorites = favorites,
                                                                contentBackdrop = contentBackdrop,
                                                                onPush = pagerOnPush,
                                                                rankingControls = rankingControls,
                                                                onUserDragStart = pagerOnDragStart,
                                                                onUserDragEnd = pagerOnDragEnd,
                                                                scrollTopControllers = homeScrollTops,
                                                                rankingEditBar = rankingEditBar,
                                                                recommendEditBar = recommendEditBar,
                                                                feedEditBar = feedEditBar,
                                                                onLogout = pagerOnLogout,
                                                                syncing = syncing,
                                                                onSyncFavorites = pagerOnSyncFavorites,
                                                                confirmLogout = confirmLogout,
                                                                onConfirmLogoutChange = stableConfirmLogout,
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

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
                        config = NavTransitionConfig.Default,
                        // 预测性返回跟手转场（设置里可关）
                        predictiveBackEnabled = { !AppSettings.disablePredictiveBack },
                        onBack = { pop() },
                    ) { layerKey, page ->
                        val epochAtLayer = stackEpoch
                        val storeKey = "$epochAtLayer:$layerKey"
                        // 挂在 isBuried 分支之外，与 NexioNavStack（routes + exiting 统一 key(layerKey)）同生共死：
                        // - 埋层卸载时不触发 onDispose，保留 ViewModel / SaveableState / morphHost；
                        // - 真正退场动画彻底结束被 NexioNavStack 销毁时精准释放三方资源（含重复路由后缀 key）。
                        DisposableEffect(storeKey) {
                            pageLayerKeys[page] = layerKey
                            onDispose {
                                if (pageLayerKeys[page] == layerKey) pageLayerKeys.remove(page)
                                stackViewModelStores.remove(storeKey)
                                stackSaveableStateHolder.removeState(storeKey)
                                stackNovelSessions.remove(layerKey)?.clear()
                                if (stackEpoch == epochAtLayer &&
                                    layerKey != MAIN_MORPH_LAYER_KEY &&
                                    layerKey !in pageLayerKeys.values
                                ) {
                                    morphHosts.remove(layerKey)?.clear()
                                }
                            }
                        }
                        // 本层的小说封面形变会话：与页面同生共死，埋层卸载时保留（可能正停在详情上）。
                        val layerNovelSessions = stackNovelSessions.getOrPut(layerKey) { NovelCoverSessions() }
                        // 仅挂载栈顶 2 层及正在退场的页：被 2 层以上盖住的深层路由在转场落定后进入埋层态，
                        // 且在后续压栈/退场转场中持续保持埋层（不因 pageTransition < 1f 被全部重新挂载）；
                        // 通过独立 stackSaveableStateHolder.SaveableStateProvider 包裹非埋层子树，
                        // 埋层退出组合时真正触发 performSave 保存滚动位置，返回时无缝恢复。
                        val inActiveWindow by remember(page) {
                            derivedStateOf {
                                val size = stack.size
                                size <= 2 ||
                                    page === stack[size - 1] ||
                                    page === stack[size - 2] ||
                                    page === lastPopped
                            }
                        }
                        var buriedWhenInactive by remember(page) { mutableStateOf(false) }
                        LaunchedEffect(page, inActiveWindow) {
                            if (inActiveWindow) {
                                buriedWhenInactive = false
                            } else if (!buriedWhenInactive) {
                                snapshotFlow { pageTransition.value >= 1f }.first { it }
                                buriedWhenInactive = true
                            }
                        }
                        val isBuried = isRouteBuried(inActiveWindow, buriedWhenInactive)
                        if (isBuried) {
                            Box(Modifier.fillMaxSize())
                            return@NexioNavStack
                        }
                        // 每层页面都是形变宿主：详情形变浮层叠加在本层内容之上，
                        // 从详情继续压栈的页面仍在本栈里，自然盖在浮层之上
                        Box(Modifier.fillMaxSize()) {
                            CompositionLocalProvider(LocalNovelCoverClick provides novelLauncher.open) {
                                SaveableRouteMorphHost(
                                    saveableStateHolder = stackSaveableStateHolder,
                                    storeKey = storeKey,
                                    layerKey = layerKey,
                                    novelSessions = layerNovelSessions,
                                    novelOverlay = {
                                        NovelCoverStack(
                                            sessions = layerNovelSessions,
                                            isTop = stack.lastOrNull() === page,
                                            content = novelPageContent,
                                        )
                                    },
                                    isTopLayer = { stack.lastOrNull()?.key == layerKey },
                                    onForwardBack = { pop() },
                                    screenCornerRadius = morphScreenCorner,
                                    detailContent = detailPageContent,
                                    onMorphStalled = openStalledDetail,
                                ) {
                                    ScopedViewModelStoreProvider(stackViewModelStores, storeKey) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(NexioTheme.colorScheme.surface),
                                        ) {
                                            when (page) {
                                                is Page.Detail -> detailPageContent(
                                                    page,
                                                    { pop() },
                                                    { page.eagerLoad || pageTransition.value >= 1f },
                                                )
                                                is Page.FanboxHome -> FanboxHomeScreen(
                                                    onBack = { pop() },
                                                    initialQuery = page.initialQuery,
                                                    onOpenTag = { push(Page.FanboxTag(it)) },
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
                                                Page.Favorites -> FavoritesScreen(
                                                    favorites = favorites,
                                                    onBack = { pop() },
                                                    onOpenLogin = { push(Page.Login) },
                                                    onOpenDetail = { push(Page.Detail(it)) },
                                                    onOpenPrivate = { push(Page.Detail(it, recordHistory = false)) },
                                                    onOpenNovel = { push(Page.Novel(it)) },
                                                )
                                                Page.Downloads -> DownloadsScreen(
                                                    onBack = { pop() },
                                                    onOpenDetail = { id, title ->
                                                        push(
                                                            Page.Detail(
                                                                previewIllust(id = id, title = title),
                                                                eagerLoad = true,
                                                            ),
                                                        )
                                                    },
                                                )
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
                                                is Page.Novel -> NovelDetailLayer(
                                                    page = page,
                                                    back = { pop() },
                                                    isTop = stack.lastOrNull() === page,
                                                    content = novelPageContent,
                                                )
                                                is Page.NovelReader -> Scaffold(
                                                    modifier = Modifier.fillMaxSize(),
                                                    containerColor = Color.Transparent,
                                                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                                                    popupHost = { com.haooz.nexioui.overlaydialog.NexioPopupHost() },
                                                ) {
                                                    NovelReaderScreen(
                                                        novel = page.novel,
                                                        isTopLayer = { stack.lastOrNull() === page },
                                                        onBack = { pop() },
                                                        onOpenSeries = { push(Page.Series(it)) },
                                                        onOpenEpisode = { push(Page.NovelReader(it)) },
                                                        onOpenAi = { push(Page.AiSettingsPage) },
                                                    )
                                                }
                                                Page.AiSettingsPage -> AiScreen(onBack = { pop() })
                                                is Page.WidgetSettings -> WidgetSettingsScreen(
                                                    onBack = { pop() },
                                                    favorites = favorites,
                                                    onOpenLogin = { push(Page.Login) },
                                                    autoPin = page.autoPin,
                                                    widgetId = page.widgetId,
                                                )
                                                is Page.XiaomiWidgetSettings -> XiaomiWidgetSettingsScreen(
                                                    onBack = { pop() },
                                                    favorites = favorites,
                                                    onOpenLogin = { push(Page.Login) },
                                                    widgetId = page.widgetId,
                                                )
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
                                                Page.PixivisionArchive -> PixivisionArchiveScreen(
                                                    onBack = { pop() },
                                                    onOpen = { item ->
                                                        push(Page.Pixivision(item.id, item.title, item.coverUrl, item.category))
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
                                                    onOpenWork = { id, work, width, height ->
                                                        push(
                                                            Page.Detail(
                                                                previewIllust(
                                                                    id = id,
                                                                    thumbUrl = work.imageUrl,
                                                                    title = work.title,
                                                                    userName = work.author,
                                                                    width = width,
                                                                    height = height,
                                                                    previewCoverUrl = work.imageUrl,
                                                                ),
                                                            ),
                                                        )
                                                    },
                                                    onOpenTag = { tag -> openSearch(com.nexio.pixiv.data.SearchQuery.tagToken(tag)) },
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
                                                                    previewIllust(
                                                                        id = entry.id.toLongOrNull() ?: 0L,
                                                                        thumbUrl = entry.cover,
                                                                        title = entry.title,
                                                                        previewCoverUrl = entry.cover,
                                                                    ),
                                                                    eagerLoad = true,
                                                                ),
                                                            )

                                                            com.nexio.pixiv.data.HistoryKind.Novel -> entry.novelPreview()?.let {
                                                                push(Page.Novel(it))
                                                            }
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
                                                    onOpenStartup = { push(Page.StartupSettings) },
                                                    onBack = { pop() },
                                                    onOpenAiTranslate = { push(Page.AiSettingsPage) },
                                                    onOpenWidget = { push(Page.WidgetSettings()) },
                                                    onOpenXiaomiWidget = { push(Page.XiaomiWidgetSettings()) },
                                                    onOpenPrivacy = { push(Page.PrivacySettings) },
                                                    onOpenAbout = { push(Page.About) },
                                                )
                                                Page.AppearanceSettings -> AppearanceSettingsScreen(
                                                    onBack = { pop() },
                                                    onOpenMaterial = { push(Page.MaterialSettings) },
                                                )
                                                Page.StartupSettings -> StartupSettingsScreen(
                                                    onBack = { pop() },
                                                    onOpenGuide = { push(Page.Guide) },
                                                )
                                                Page.MaterialSettings -> MaterialSettingsScreen(onBack = { pop() })
                                                Page.BrowseSettings -> BrowseSettingsScreen(onBack = { pop() })
                                                Page.DynamicSettings -> DynamicSettingsScreen(onBack = { pop() })
                                                Page.StorageSettings -> StorageSettingsScreen(onBack = { pop() })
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
                                                    popupHost = { NexioPopupHost() },
                                                ) {
                                                    UserScreen(
                                                        userId = page.userId,
                                                        onBack = { pop() },
                                                        onOpenDetail = { push(Page.Detail(it)) },
                                                        onOpenNovel = { push(Page.Novel(it)) },
                                                        onOpenSeries = { push(Page.Series(it)) },
                                                        onOpenUser = { push(Page.User(it)) },
                                                        onOpenUserRelations = { uid, name, kind ->
                                                            push(Page.UserRelations(uid, name, kind))
                                                        },
                                                        onOpenLogin = { push(Page.Login) },
                                                        favorites = favorites,
                                                    )
                                                }
                                                is Page.UserRelations -> UserRelationsScreen(
                                                    userId = page.userId,
                                                    userName = page.userName,
                                                    kind = page.kind,
                                                    onBack = { pop() },
                                                    onOpenUser = { push(Page.User(it)) },
                                                    onOpenLogin = { push(Page.Login) },
                                                )
                                                Page.Shiro -> ShiroScreen(onBack = { pop() })
                                                Page.About -> AboutScreen(
                                                    onBack = { pop() },
                                                    onOpenDevelopers = { push(Page.Developers) },
                                                    onOpenSecret = { push(Page.Shiro) },
                                                )
                                                Page.Developers -> DevelopersScreen(onBack = { pop() })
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
                                                    onOpenSettings = { push(Page.UpdateSettings) },
                                                )
                                                Page.UpdateSettings -> UpdateSettingsScreen(onBack = { pop() })
                                                Page.Cache -> CacheScreen(onBack = { pop() })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    BookmarkEditorHost(favorites)
                    val allowGlobalPrompt =
                        favorites.editor == null && !rankingControls.dateOpen && !rankingControls.menuOpen && stack.lastOrNull() !in
                            listOf(
                                Page.Guide,
                                Page.Login,
                                Page.TokenLogin,
                                Page.TokenExport,
                                Page.Update,
                                Page.UpdateSettings,
                                Page.FeedbackForm,
                            )
                    UpdateHost(
                        updates = updates,
                        allowPrompt = allowGlobalPrompt,
                        onGoToUpdate = { push(Page.Update) },
                    )
                    AnnouncementHost(allowPrompt = allowGlobalPrompt && !updates.visible)
                }
            }
        }
    }
}

/**
 * 路由是否处于埋层卸载态：进入活跃窗口（栈顶 2 层或退场中）时立即同步恢复挂载，
 * 离开活跃窗口且转场落定置位 [buriedWhenInactive] 后持续保持卸载，不随后续转场进度反复重挂。
 */
internal fun isRouteBuried(inActiveWindow: Boolean, buriedWhenInactive: Boolean): Boolean =
    !inActiveWindow && buriedWhenInactive

/**
 * 路由层挂载容器：用独立 [SaveableStateHolder] 包裹非埋层子树与 [DetailMorphLayerHost]，
 * 保证路由进入埋层离开组合时真正触发 `SaveableStateProvider.onDispose` 保存滚动与输入状态。
 */
@Composable
private fun SaveableRouteMorphHost(
    saveableStateHolder: SaveableStateHolder,
    storeKey: String,
    layerKey: String,
    novelSessions: NovelCoverSessions? = null,
    novelOverlay: @Composable () -> Unit = {},
    isTopLayer: () -> Boolean,
    onForwardBack: () -> Unit,
    screenCornerRadius: com.haooz.nexioui.window.ScreenCornerRadiiPx,
    detailContent: @Composable (Page.Detail, () -> Unit, () -> Boolean) -> Unit,
    onMorphStalled: (Page.Detail) -> Unit,
    content: @Composable () -> Unit,
) {
    saveableStateHolder.SaveableStateProvider(storeKey) {
        DetailMorphLayerHost(
            host = rememberDetailMorphHost(layerKey),
            novelSessions = novelSessions,
            novelOverlay = novelOverlay,
            isTopLayer = isTopLayer,
            onForwardBack = onForwardBack,
            screenCornerRadius = screenCornerRadius,
            detailContent = detailContent,
            onMorphStalled = onMorphStalled,
            content = content,
        )
    }
}

/** 主界面被二级页栈完全盖住时同步不可见状态；用派生状态收窄重组范围，避免切换栈时重组整棵主界面。 */
@Composable
private fun MainPageVisibilityGate(
    visible: () -> Boolean,
    content: @Composable () -> Unit,
) {
    val latest = rememberUpdatedState(visible)
    val shown = remember { derivedStateOf { latest.value() } }
    val outer = LocalPageVisible.current
    CompositionLocalProvider(LocalPageVisible provides (outer && shown.value)) {
        content()
    }
}
