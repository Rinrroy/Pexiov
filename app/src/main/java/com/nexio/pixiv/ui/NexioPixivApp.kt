package com.nexio.pixiv.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.haooz.nexioui.bottombar.BottomBarItem
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Search
import com.haooz.nexioui.icon.extended.Community
import com.haooz.nexioui.icon.extended.ContactsCircle
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.Promotions
import com.haooz.nexioui.icon.extended.Settings
import com.haooz.nexioui.icon.extended.Sort
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.navigationback.LocalNexioPredictiveBackEnabled
import com.haooz.nexioui.navstack.LocalContentFrozen
import com.haooz.nexioui.navstack.MainLayerTransition
import com.haooz.nexioui.navstack.NavStackDirection
import com.haooz.nexioui.navstack.NavTransitionConfig
import com.haooz.nexioui.navstack.NexioNavStack
import com.haooz.nexioui.navstack.rememberNavTransitionState
import com.haooz.nexioui.overlaydialog.LocalOverlayDialogBackdrop
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.rememberSharedScrollBehavior
import com.haooz.nexioui.topbarmaterial.TopBarMaterialState
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.nexioui.window.ScreenCornerRadiiPx
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.LocalGlassInTransit
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.DownloadQueue
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.GuideState
import com.nexio.pixiv.data.HomeTab
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.PrivacyConsent
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.data.SeriesStore
import com.nexio.pixiv.data.themeModeFromPrefs
import com.nexio.pixiv.ui.components.PexiovBottomBar
import com.nexio.pixiv.ui.components.PexiovLandscapeBar
import com.nexio.pixiv.ui.components.PexiovNavigationRail
import com.nexio.pixiv.ui.components.TabletNavSideState
import com.nexio.pixiv.ui.components.rememberMainContentMustRecord
import com.nexio.pixiv.ui.components.rememberPexiovWindowForm
import com.nexio.pixiv.ui.components.tabletNavExpandSampleTrack
import com.nexio.pixiv.ui.components.tabletNavRailStartPadding
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import com.nexio.pixiv.ui.morph.DetailHeroRegistry
import com.nexio.pixiv.ui.morph.DetailMorphSession
import com.nexio.pixiv.ui.morph.LocalMorphPageStarted
import com.nexio.pixiv.ui.morph.MorphPageShell
import com.nexio.pixiv.ui.screens.AboutScreen
import com.nexio.pixiv.ui.screens.AccountScreen
import com.nexio.pixiv.ui.screens.AiScreen
import com.nexio.pixiv.ui.screens.AppearanceSettingsScreen
import com.nexio.pixiv.ui.screens.BookmarkEditorHost
import com.nexio.pixiv.ui.screens.BrowseSettingsScreen
import com.nexio.pixiv.ui.screens.CacheScreen
import com.nexio.pixiv.ui.screens.CollectionDetailScreen
import com.nexio.pixiv.ui.screens.CollectionsScreen
import com.nexio.pixiv.ui.screens.DetailScreen
import com.nexio.pixiv.ui.screens.DonateScreen
import com.nexio.pixiv.ui.screens.DownloadsScreen
import com.nexio.pixiv.ui.screens.DynamicSettingsScreen
import com.nexio.pixiv.ui.screens.FavoritesScreen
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
import com.nexio.pixiv.ui.screens.RankingScreen
import com.nexio.pixiv.ui.screens.RecommendScreen
import com.nexio.pixiv.ui.screens.SearchScreen
import com.nexio.pixiv.ui.screens.SeriesScreen
import com.nexio.pixiv.ui.screens.SeriesShelfScreen
import com.nexio.pixiv.ui.screens.SettingsPage
import com.nexio.pixiv.ui.screens.SettingsScreen
import com.nexio.pixiv.ui.screens.ShiroScreen
import com.nexio.pixiv.ui.screens.StorageSettingsScreen
import com.nexio.pixiv.ui.screens.TokenScreen
import com.nexio.pixiv.ui.screens.UpdateScreen
import com.nexio.pixiv.ui.screens.UpdateSettingsScreen
import com.nexio.pixiv.ui.screens.UserScreen
import com.nexio.pixiv.ui.theme.NexioPixivTheme
import com.nexio.pixiv.ui.theme.isAppInDarkTheme
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
        /** 从源卡片一镜到底进入（push 时取到源卡片矩形才置 true）；否则照常走库的转场。 */
        val morph: Boolean = false,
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

    data object Search : Page {
        override val key get() = "search"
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
        withContext(Dispatchers.IO) {
            AuthManager.init(context.applicationContext)
            com.nexio.pixiv.data.AppSettings.init(context.applicationContext)
            com.nexio.pixiv.data.NotifySettings.load(context.applicationContext)
            com.nexio.pixiv.data.HistoryStore.init(context.applicationContext)
            com.nexio.pixiv.data.NovelBookmarks.init(context.applicationContext)
            com.nexio.pixiv.data.LangSettings.init(context.applicationContext)
            MuteStore.init(context.applicationContext)
            SeriesStore.init(context.applicationContext)
            // 星标和导入副本可能很大，和其他存档一起在后台解码，不占主线程
            loadedFavorites = FavoritesStore(context.applicationContext, scope)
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
    LaunchedEffect(Unit) { DownloadQueue.init(context.applicationContext) }
    var syncing by remember { mutableStateOf(false) }
    val repository = remember { PixivRepository() }

    NexioPixivTheme(isDark = isDark) {
        // 关闭预测性返回时的根兜底：普通返回回调接管「栈空时 Activity 默认退出」，
        // 避免系统仍对根页面做预测动画；栈内有页面/弹层时它们的返回回调后注册、优先级更高。
        BackHandler(enabled = AppSettings.disablePredictiveBack) {
            activity?.finish()
        }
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
            val pagerState = rememberPagerState(initialPage = initialTab) { HomeTab.entries.size }
            var tab by remember { mutableIntStateOf(pagerState.currentPage) }
            val activeTab = HomeTab.entries[tab.coerceIn(0, HomeTab.entries.lastIndex)]
            val activeBehavior = homeBehaviors.getValue(activeTab)
            val activeListState = when (activeTab) {
                HomeTab.RECOMMEND -> recommendScroll
                HomeTab.RANKING -> rankingScroll
                HomeTab.FEED -> feedViewModel.scroll
                else -> null
            }
            var dateSheetOpen by remember { mutableStateOf(false) }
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
                if (index == tab && !pagerState.isScrollInProgress) return
                requestedTab = index
                tab = index
                tabJob?.cancel()
                tabJob = scope.launch {
                    pagerState.animateScrollToPage(index)
                    if (requestedTab == index && pagerState.settledPage == index) requestedTab = null
                }
            }

            // 页面栈（NexioUI 契约：稳定 routeKey + 方向 + lastPopped）
            val stack = remember { mutableStateListOf<Page>() }
            var direction by remember { mutableStateOf(NavStackDirection.Push) }
            var lastPopped by remember { mutableStateOf<Page?>(null) }
            val mainTransition = rememberNavTransitionState()
            // 二级页转场的实时进度：玻璃降采样和详情页的延迟加载都读它
            val pageTransition = rememberNavTransitionState(initialValue = 1f)
            val cornerRadii = with(LocalDensity.current) {
                ScreenCornerRadiiPx.uniform(28.dp.toPx())
            }
            // ── 一镜到底（卡片 → 图片详情页）会话状态 ──────────────────────────────
            val detailDensity = LocalDensity.current
            val detailConfig = LocalConfiguration.current
            val detailScreenWidthPx = with(detailDensity) { detailConfig.screenWidthDp.dp.toPx() }
            val detailScreenHeightPx = with(detailDensity) { detailConfig.screenHeightDp.dp.toPx() }
            // 每个走形变的详情页一份会话（按路由 key）。页面离开栈时清理。
            val detailMorphs = remember { mutableStateMapOf<String, DetailMorphSession>() }
            // 重建（旋转 / 深浅切换等）后页面栈是空的：清掉上一轮残留的源卡登记与隐藏标记，
            // 否则某个作品的源卡片会一直是 alpha 0（页面栈已不在形变态）
            LaunchedEffect(Unit) { DetailHeroRegistry.clear() }
            // 背景（主界面 / 下层页面）的形变进度 0..1：0 = 原位原样，1 = 缩到 0.9 + 模糊 5dp
            val detailBackdrop = remember { Animatable(0f) }
            // 主内容层按需录一帧（写 token 才录），用于裁出源卡片快照
            val contentCaptureLayer = rememberGraphicsLayer()
            val cardCaptureLayer = rememberGraphicsLayer()
            var captureToken by remember { mutableIntStateOf(0) }
            var recordedToken by remember { mutableIntStateOf(0) }
            // 主内容层在窗口中的原点（卡片矩形是窗口坐标，裁快照时要减掉它）
            var captureOrigin by remember { mutableStateOf(Offset.Zero) }

            /** 把主内容层里 [bounds]（窗口坐标）那块裁成位图（源卡片快照）。 */
            suspend fun captureDetailSnapshot(bounds: Rect): android.graphics.Bitmap? = try {
                captureToken++
                withFrameNanos { }
                withFrameNanos { }
                val layerW = contentCaptureLayer.size.width
                val layerH = contentCaptureLayer.size.height
                val x = (bounds.left - captureOrigin.x).toInt().coerceAtLeast(0)
                val y = (bounds.top - captureOrigin.y).toInt().coerceAtLeast(0)
                val w = bounds.width.toInt().coerceAtLeast(1)
                    .coerceAtMost((layerW - x).coerceAtLeast(1))
                val h = bounds.height.toInt().coerceAtLeast(1)
                    .coerceAtMost((layerH - y).coerceAtLeast(1))
                cardCaptureLayer.record(detailDensity, LayoutDirection.Ltr, IntSize(w, h)) {
                    translate(-x.toFloat(), -y.toFloat()) { drawLayer(contentCaptureLayer) }
                }
                // record 只是入队，层下一帧才光栅化到位
                withFrameNanos { }
                cardCaptureLayer.toImageBitmap().asAndroidBitmap()
            } catch (e: Exception) {
                android.util.Log.w("Pexiov", "captureDetailSnapshot failed", e)
                null
            }

            // 屏幕硬件圆角（px）：对齐 VibeMus HomeScreen 的识别方式 —— API 31+ 从
            // WindowMetrics.windowInsets.getRoundedCorner(0) 读真实物理圆角（此前写死 28dp，
            // 和机器实际圆角对不上，形变过渡态四角会露/被多裁）；拿不到时为 0（不裁）。
            // 键里带上当前 Display：窗口被挪到别的屏（虚拟屏等）后重新读一次，别沿用旧值。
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

            /**
             * 一镜到底「原位不显示源控件本体」：按栈里最上面一个已放行（started）且收起未落位
             * （!closeSettled）的形变会话，把它的源作品 id 交给 [DetailHeroRegistry]；
             * 源卡片读到后 alpha 0 占位。收起落位（onCloseSettled）后若下层还有形变页则切到它，
             * 否则恢复显示。与 VibeMus `mineMorphWidgetId` 口径一致。
             */
            fun syncHiddenSource() {
                val active = stack.asReversed().firstOrNull { p ->
                    p is Page.Detail && detailMorphs[morphKeyOf(p)]?.let { it.started && !it.closeSettled } == true
                } as? Page.Detail
                if (active != null) DetailHeroRegistry.hideSource(active.illust.id) else DetailHeroRegistry.showSource()
            }

            fun push(page: Page) {
                direction = NavStackDirection.Push
                if (page is Page.Detail) {
                    // 一镜到底：源卡片矩形由卡片点击时登记；取不到（外链直达、浏览历史、系列章节等）走普通转场
                    val source = DetailHeroRegistry.take(page.illust.id)
                    if (source != null) {
                        val morphPage = if (page.morph) page else page.copy(morph = true)
                        val bounds = source.rect
                        val session = DetailMorphSession(morphPage.key, morphPage.illust.id, bounds, source.cornerRadiusDp)
                        detailMorphs[morphKeyOf(morphPage)] = session
                        scope.launch(start = CoroutineStart.UNDISPATCHED) { detailBackdrop.snapTo(0f) }
                        if (stack.isEmpty()) {
                            // 从主界面（tab 内容层）进入：录一帧主内容层，裁出源卡片快照
                            scope.launch {
                                session.snapshot = captureDetailSnapshot(bounds)
                                session.started = true
                                // 快照就绪后再隐藏源卡本体（先藏会录出空位），与 VibeMus 同序
                                syncHiddenSource()
                            }
                        } else {
                            // 从二级页 / 另一个详情页进入：列表层不在主内容层里，不做快照直接放行
                            session.started = true
                            syncHiddenSource()
                        }
                        stack.add(morphPage)
                        return
                    }
                }
                stack.add(page)
            }

            fun pop() {
                if (stack.isEmpty()) return
                direction = NavStackDirection.Pop
                val removed = stack.removeAt(stack.lastIndex)
                if (removed is Page.Detail) {
                    detailMorphs.remove(morphKeyOf(removed))
                    syncHiddenSource()
                }
                lastPopped = removed
            }

            // 详情页内容：常规栈内页与一镜到底形变外壳共用同一份（返回由调用方决定）
            val detailPageContent: @Composable (Page.Detail, () -> Unit) -> Unit = { detailPage, detailBack ->
                CompositionLocalProvider(LocalGlassInTransit provides LocalContentFrozen.current) {
                    DetailScreen(
                        transition = pageTransition,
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
            LaunchedEffect(pendingLink) {
                val raw = pendingLink ?: return@LaunchedEffect
                onPendingLinkHandled()
                // 浏览器登录回调：pixiv://account/login?code=… 换令牌，成功后关掉登录页
                val loginCode = com.nexio.pixiv.data.AuthManager.loginCodeFromCallback(raw)
                if (loginCode != null) {
                    // 换令牌是挂起操作，必须放到页面级 scope：上面 onPendingLinkHandled() 清空 pendingLink
                    // 会让这个 LaunchedEffect 被取消，之前放在这里导致回调后一直卡在「已跳到浏览器」。
                    scope.launch {
                        val result = com.nexio.pixiv.data.AuthManager.exchangeCode(loginCode)
                        if (result.isSuccess) {
                            Toast.makeText(context, t("登录成功喵"), Toast.LENGTH_SHORT).show()
                            if (stack.lastOrNull() == Page.Login) pop()
                        } else {
                            Toast.makeText(context, t("登录失败，请重试"), Toast.LENGTH_SHORT).show()
                        }
                    }
                    return@LaunchedEffect
                }
                // 应用内通知用的自定义链接：pexiov://series/… 与 pexiov://downloads
                if (raw.startsWith("pexiov://")) {
                    stack.clear()
                    detailMorphs.clear()
                    DetailHeroRegistry.showSource()
                    direction = NavStackDirection.Push
                    when {
                        raw == "pexiov://downloads" -> push(Page.Downloads)
                        else -> com.nexio.pixiv.data.seriesRefFromLink(raw)?.let { push(Page.Series(it)) }
                    }
                    return@LaunchedEffect
                }
                val link = com.nexio.pixiv.data.PixivLink.parse(raw)
                if (link is com.nexio.pixiv.data.PixivLink.Unknown) {
                    // 认不出来的路径留在浏览器里，别在应用内开个空页
                    com.nexio.pixiv.data.ExternalOpen.open(context, raw)
                    return@LaunchedEffect
                }
                stack.clear()
                detailMorphs.clear()
                DetailHeroRegistry.showSource()
                direction = NavStackDirection.Push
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
                        val userId = runCatching { repository.resolvePixivMe(link.name) }.getOrNull()
                        if (userId != null && userId > 0) {
                            push(Page.User(userId))
                        } else {
                            com.nexio.pixiv.data.ExternalOpen.open(context, raw)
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
                { pagerState.isScrollInProgress },
                { stack.size },
            )
            LaunchedEffect(TabletNavSideState.expanded, TabletNavSideState.topBarMode) {
                // 侧栏伸缩形态：前 12 帧补录采样层，等弹簧动画走完再自增指纹让糊层重建
                railForceRecordFrames[0] = 12
                delay(360)
                topBarResampleEpoch.intValue++
            }

            // 滚动 / 切页 / 转场期间把玻璃采样降到 1/3 分辨率，停下恢复（设置里的「滑动时优化玻璃渲染」）
            MotionAwareContent(pagerState, stack.size, pageTransition) {
                // 主界面：常驻底座，被二级页推开时做视差
                MainLayerTransition(
                    state = mainTransition,
                    // 形变页在顶时主界面是它的缩放/模糊背景
                    morphBackdropProgress = {
                        val top = stack.lastOrNull()
                        if (top is Page.Detail && detailMorphs[morphKeyOf(top)] != null) detailBackdrop.value else 0f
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
                            bottomBar = {
                                // 平板走侧栏，不再渲染底栏；日期弹层打开期间底栏暂避
                                if (!isTablet && !dateSheetOpen) {
                                    if (isPhoneLandscape) {
                                        // 手机横屏：左下导航胶囊 + 右下搜索圆钮（参考 MGAide MgLandscapeBottomBar）
                                        PexiovLandscapeBar(
                                            items = HomeTab.entries.map { it.navigationItem() },
                                            selectedIndex = tab,
                                            onSelect = ::selectTab,
                                            onSearch = { push(Page.Search) },
                                            backdrop = contentBackdrop,
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .navigationBarsPadding()
                                                .padding(bottom = 8.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            PexiovBottomBar(
                                                items = HomeTab.entries.map { it.navigationItem() },
                                                selectedIndex = tab,
                                                onSelect = ::selectTab,
                                                backdrop = contentBackdrop,
                                            )
                                        }
                                    }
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
                                pagerState = pagerState,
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
                                        .onGloballyPositioned { captureOrigin = it.positionInWindow() }
                                        .background(NexioTheme.colorScheme.surface)
                                        // 一镜到底卡片快照：平时一帧都不录，写 token 才录一帧主内容层
                                        // （不含顶栏 / 底栏 / 侧栏，快照里不会带上悬浮层重影）
                                        .drawWithContent {
                                            val scopeDraw = this
                                            if (captureToken != recordedToken) {
                                                contentCaptureLayer.record { scopeDraw.drawContent() }
                                                recordedToken = captureToken
                                            }
                                            drawContent()
                                        },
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
                                                pagerState = pagerState,
                                                recommendScroll = recommendScroll,
                                                rankingScroll = rankingScroll,
                                                feedViewModel = feedViewModel,
                                                scrollBehaviors = homeBehaviors,
                                                recommendViewModel = recommendViewModel,
                                                rankingViewModel = rankingViewModel,
                                                favorites = favorites,
                                                contentBackdrop = contentBackdrop,
                                                onPush = { push(it) },
                                                onDateSheetOpen = { dateSheetOpen = it },
                                                onOpenAiTranslate = { push(Page.AiSettingsPage) },
                                                onOpenTag = { tag ->
                                                    com.nexio.pixiv.ui.screens.SearchSession.pendingQuery =
                                                        com.nexio.pixiv.data.SearchQuery.tagToken(tag)
                                                    com.nexio.pixiv.ui.screens.SearchSession.searchType = 0
                                                    push(Page.Search)
                                                },
                                                onLogout = { AuthManager.logout() },
                                                syncing = syncing,
                                                onSyncFavorites = {
                                                    scope.launch {
                                                        if (syncing) return@launch
                                                        syncing = true
                                                        try {
                                                            val message = favorites.syncPublic().fold(
                                                                onSuccess = { "${t("已同步公开收藏")} · $it" },
                                                                onFailure = { t("同步失败，已保留原有收藏") },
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

                // 二级页面栈：转场 / 预测性返回都由库接管
                NexioNavStack(
                    routes = stack,
                    current = stack.lastOrNull(),
                    direction = direction,
                    lastPopped = lastPopped,
                    routeKey = { it.key },
                    mainTransition = mainTransition,
                    transitionState = pageTransition,
                    screenCornerRadii = cornerRadii,
                    // 不叠入场暗幕：白底登录页和正文页不会在转场结束时突然亮一下。
                    config = NavTransitionConfig(scrimAlpha = 0f),
                    // 详情页走自绘一镜到底形变（MorphPageShell）：进出场不播库的滑动转场
                    instantRoute = { it is Page.Detail && it.morph },
                    morphBackdropProgress = {
                        val top = stack.lastOrNull()
                        if (top is Page.Detail && detailMorphs[morphKeyOf(top)] != null) detailBackdrop.value else 0f
                    },
                    // 形变详情页在顶时把返回交给 MorphPageShell（预测性返回跟手收回到卡片）
                    onBack = if ((stack.lastOrNull() as? Page.Detail)?.let { detailMorphs[morphKeyOf(it)] } != null) {
                        null
                    } else {
                        { pop() }
                    },
                ) { layerKey, page ->
                    PageViewModelScope(layerKey) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    when {
                                        page is Page.Viewer -> Color.Black
                                        // 形变详情页的外层底透明，背景由 MorphPageShell 自己铺（否则会盖住主界面形变背景）
                                        page is Page.Detail && detailMorphs[morphKeyOf(page)] != null -> Color.Transparent
                                        else -> NexioTheme.colorScheme.surface
                                    },
                                ),
                        ) {
                            when (page) {
                                is Page.Detail -> {
                                    val detailMorph = detailMorphs[morphKeyOf(page)]
                                    if (detailMorph != null) {
                                        val isTopPage = stack.lastOrNull() === page
                                        CompositionLocalProvider(LocalMorphPageStarted provides detailMorph.started) {
                                            MorphPageShell(
                                                cardBounds = detailMorph.bounds,
                                                cardSnapshot = detailMorph.snapshot,
                                                screenWidth = detailScreenWidthPx,
                                                screenHeight = detailScreenHeightPx,
                                                screenCornerRadius = hardwareScreenCornerPx,
                                                // 对齐 VibeMus：onBackground × 0.32（MorphPageShell 内再乘 bgAlpha≤0.5），
                                                // 深色模式是浅色纱（压亮），浅色模式才压暗
                                                scrimColor = NexioTheme.colorScheme.onBackground.copy(alpha = 0.32f),
                                                pageBackground = NexioTheme.colorScheme.surface,
                                                sourceCornerRadiusDp = detailMorph.cornerRadiusDp,
                                                sourceCornerSquircle = false,
                                                backEnabled = isTopPage,
                                                gestureEnabled = true,
                                                onBackStart = {
                                                    detailMorph.closing = true
                                                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                                        detailBackdrop.snapTo(1f)
                                                        detailBackdrop.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
                                                    }
                                                    if (mainTransition.value != 0f) mainTransition.snapTo(0f)
                                                },
                                                onCloseSettled = {
                                                    // 收起形变落位：源卡本体重新现身，浮层在它上面 160ms 淡出（交叉过渡）
                                                    detailMorph.closeSettled = true
                                                    syncHiddenSource()
                                                },
                                                onBack = {
                                                    detailMorphs.remove(morphKeyOf(page))
                                                    scope.launch(start = CoroutineStart.UNDISPATCHED) { detailBackdrop.snapTo(0f) }
                                                    pop()
                                                },
                                                modifier = Modifier.fillMaxSize(),
                                            ) { state, _, onPageBack ->
                                                // 背景（主界面 / 下层页面）缩放 + 模糊：与浮层展开同步 0→1
                                                // （0.9 + 5dp，560ms FastOutSlowIn），对齐 VibeMus startMorph；
                                                // 详情页打开期间一直保形，关闭由 onBackStart 用 320ms 归位。
                                                // 这里的状态全在协程里读：不在组合期读 state.progress/gesture，
                                                // 否则形变每帧都会重组整页详情。
                                                LaunchedEffect(detailMorph.started) {
                                                    // 快照就绪（session.started）前不动背景：否则裁快照时会录到已经模糊/缩小的画
                                                    if (!detailMorph.started || detailMorph.closing) return@LaunchedEffect
                                                    if (state.value.gesture > 0.001f) {
                                                        detailBackdrop.snapTo(1f)
                                                    } else if (detailBackdrop.value < 1f) {
                                                        // 完整播到 1f（不做中途 key 变更打断，避免停在 0.94 少一档模糊/缩放）
                                                        detailBackdrop.animateTo(1f, tween(560, easing = FastOutSlowInEasing))
                                                    }
                                                    // 预测性返回手势一开始：背景立刻拉满（VibeMus 同款），随后由 onBackStart 回收
                                                    snapshotFlow { state.value.gesture > 0.001f }.collect { started ->
                                                        if (started && !detailMorph.closing && detailBackdrop.value < 1f) {
                                                            detailBackdrop.snapTo(1f)
                                                        }
                                                    }
                                                }
                                                detailPageContent(page, { onPageBack() })
                                            }
                                        }
                                    } else {
                                        detailPageContent(page) { pop() }
                                    }
                                }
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
                                        onBack = { pop() },
                                        onOpenSeries = { push(Page.Series(it)) },
                                        onOpenEpisode = { push(Page.NovelReader(it)) },
                                        onOpenAi = { push(Page.AiSettingsPage) },
                                    )
                                }
                                Page.AiSettingsPage -> AiScreen(onBack = { pop() })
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
                                )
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
                BookmarkEditorHost(favorites)
                UpdateHost(
                    updates,
                    allowPrompt = favorites.editor == null && !dateSheetOpen && stack.lastOrNull() !in
                        listOf(Page.Guide, Page.Login, Page.TokenLogin, Page.TokenExport, Page.Update, Page.FeedbackForm),
                )
            }
        }
    }
}

/** 形变会话的键：路由 key 加实例身份，栈里同时存在两个同作品详情页时互不覆盖。 */
private fun morphKeyOf(page: Page.Detail): String = "${page.key}@${System.identityHashCode(page)}"
