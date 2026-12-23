package com.nexio.pixiv.ui

import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import com.haooz.nexioui.window.isTabletWidth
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
import com.nexio.pixiv.ui.components.PexiovNavigationRail
import com.nexio.pixiv.ui.components.TabletNavSideState
import com.nexio.pixiv.ui.components.rememberMainContentMustRecord
import com.nexio.pixiv.ui.components.tabletNavExpandSampleTrack
import com.nexio.pixiv.ui.components.tabletNavRailStartPadding
import com.nexio.pixiv.ui.glass.AppMaterialSettings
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

    data class Detail(val illust: Illust, val recordHistory: Boolean = true) : Page {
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
    ) : Page {
        override val key = "viewer-$illustId-${urls.firstOrNull()?.hashCode()}-${urls.size}-$startIndex"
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
            val isTablet = isTabletWidth()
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

            fun push(page: Page) {
                direction = NavStackDirection.Push
                stack.add(page)
            }

            fun pop() {
                if (stack.isEmpty()) return
                direction = NavStackDirection.Pop
                lastPopped = stack.removeAt(stack.lastIndex)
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
                MainLayerTransition(state = mainTransition) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Scaffold(
                            modifier = Modifier.fillMaxSize(),
                            containerColor = Color.Transparent,
                            // 内容一直铺到屏幕底边，手势条区域不盖底色，列表可滑到它后面
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            popupHost = {
                                // 平板：侧栏排在 NexioPopupHost 之前，弹窗及蒙层才能盖住它（Nexio 同款）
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
                                    )
                                }
                            },
                            bottomBar = {
                                // 平板走侧栏，不再渲染底栏；日期弹层打开期间底栏暂避
                                if (!isTablet && !dateSheetOpen) {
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
                                Box(modifier = Modifier.fillMaxSize().background(NexioTheme.colorScheme.surface)) {
                                    // 平板侧栏模式下内容区左侧避让（竖屏恒按折叠轨、横屏随展开态让位）
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(tabletNavRailStartPadding()),
                                    ) {
                                        CompositionLocalProvider(
                                            com.nexio.pixiv.ui.components.LocalHasBottomBar provides !isTablet,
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
                    onBack = { pop() },
                ) { layerKey, page ->
                    PageViewModelScope(layerKey) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    if (page is Page.Viewer) Color.Black else NexioTheme.colorScheme.surface,
                                ),
                        ) {
                            when (page) {
                                is Page.Detail -> CompositionLocalProvider(LocalGlassInTransit provides LocalContentFrozen.current) {
                                    DetailScreen(
                                        transition = pageTransition,
                                        illust = page.illust,
                                        recordHistory = page.recordHistory,
                                        onOpenSeries = { push(Page.Series(it)) },
                                        onOpenDownloads = { push(Page.Downloads) },
                                        favorites = favorites,
                                        onBack = { pop() },
                                        onOpenViewer = { art, index ->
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
                                )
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
