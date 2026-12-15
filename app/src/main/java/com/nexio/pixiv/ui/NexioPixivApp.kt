package com.nexio.pixiv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import coil.ImageLoader
import coil.compose.LocalImageLoader
import com.haooz.nexioui.bottombar.BottomBarItem
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Search
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.icon.extended.Promotions
import com.haooz.nexioui.icon.extended.Settings
import com.haooz.nexioui.icon.extended.Sort
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.navstack.MainLayerTransition
import com.haooz.nexioui.navstack.NavStackDirection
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
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.ui.components.PexiovBottomBar
import com.nexio.pixiv.ui.components.PexiovNavigationRail
import com.nexio.pixiv.ui.components.tabletNavRailStartPadding
import com.nexio.pixiv.ui.components.rememberTabletNavMustRecord
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import com.nexio.pixiv.ui.screens.AboutScreen
import com.nexio.pixiv.ui.screens.DetailScreen
import com.nexio.pixiv.ui.screens.FavoritesScreen
import com.nexio.pixiv.ui.screens.ImageViewerScreen
import com.nexio.pixiv.ui.screens.LoginScreen
import com.nexio.pixiv.ui.screens.RankingScreen
import com.nexio.pixiv.ui.screens.RecommendScreen
import com.nexio.pixiv.ui.screens.SearchScreen
import com.nexio.pixiv.ui.screens.SettingsScreen
import com.nexio.pixiv.ui.theme.NexioPixivTheme
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

private val Tabs = listOf(
    BottomBarItem(icon = NexioIcons.Promotions, label = "推荐"),
    BottomBarItem(icon = NexioIcons.Sort, label = "排行"),
    BottomBarItem(icon = NexioIcons.FavoritesFill, label = "星标"),
    BottomBarItem(icon = NexioIcons.Settings, label = "设置"),
)

/** 二级页面栈条目。 */
sealed interface Page {
    val key: String

    data class Detail(val illust: Illust) : Page {
        override val key get() = "detail-${illust.id}"
    }

    data class Viewer(val url: String) : Page {
        override val key get() = "viewer-${url.hashCode()}"
    }

    data object Login : Page {
        override val key get() = "login"
    }

    data object About : Page {
        override val key get() = "about"
    }

    data object Search : Page {
        override val key get() = "search"
    }
}

@Composable
private fun MainPagerContent(
    pagerState: PagerState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    scrollBehavior: com.haooz.nexioui.topappbar.SharedScrollBehavior,
    rankingViewModel: RankingViewModel,
    favorites: FavoritesStore,
    /** 主页内容采样层：页内下拉 / 弹层采它，与顶栏 / 底栏 / 侧栏同源（Nexio 同构，三层分离）。 */
    contentBackdrop: GlassBackdrop,
    onPush: (Page) -> Unit,
    onDateSheetOpen: (Boolean) -> Unit,
    onLogout: () -> Unit,
    onSyncFavorites: () -> Unit,
) {
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 0,
    ) { current ->
        when (current) {
            0 -> RecommendScreen(
                listState = listState,
                scrollBehavior = scrollBehavior,
                onOpenDetail = { onPush(Page.Detail(it)) },
                onOpenLogin = { onPush(Page.Login) },
            )
            1 -> RankingScreen(
                viewModel = rankingViewModel,
                listState = listState,
                scrollBehavior = scrollBehavior,
                onOpenDetail = { onPush(Page.Detail(it)) },
                onDateSheetVisibilityChange = onDateSheetOpen,
            )
            2 -> FavoritesScreen(
                favorites = favorites,
                scrollBehavior = scrollBehavior,
                onOpenDetail = { onPush(Page.Detail(it)) },
            )
            else -> SettingsScreen(
                backdrop = contentBackdrop,
                scrollBehavior = scrollBehavior,
                onOpenAbout = { onPush(Page.About) },
                onLogin = { onPush(Page.Login) },
                onLogout = onLogout,
                onSyncFavorites = onSyncFavorites,
            )
        }
    }
}

@Composable
fun NexioPixivApp() {
    val isDark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
                AuthManager.init(context.applicationContext)
                com.nexio.pixiv.data.AppSettings.init(context.applicationContext)
            }
    val favorites = remember { FavoritesStore(context.applicationContext) }
    val repository = remember { PixivRepository() }

    val imageLoader = remember {
        ImageLoader.Builder(context)
            .okHttpClient {
                OkHttpClient.Builder()
                    .addInterceptor { chain ->
                        chain.proceed(
                            chain.request().newBuilder()
                                .header("User-Agent", PixivRepository.UA)
                                .header("Referer", "https://www.pixiv.net/")
                                .build(),
                        )
                    }
                    .build()
            }
            .crossfade(true)
            .build()
    }

    NexioPixivTheme(isDark = isDark) {
        CompositionLocalProvider(LocalImageLoader provides imageLoader) {
            // 材质档由 AppMaterialSettings 统一持有：init 时已 load + 同步到 NexioMaterial，
            // 主题里由 SoftGlassTheme 下发；这里只保证首帧前若尚未 init 也落到全局
            LaunchedEffect(Unit) {
                AppMaterialSettings.load()
            }
            val rankingViewModel: RankingViewModel = viewModel()
            val listState = rememberLazyListState()
            val scrollBehavior = rememberSharedScrollBehavior()
            // 主页唯一采样层：四个 tab 的内容都录进去；顶栏 / 底栏 / 侧栏 / 页内下拉与弹层
            // 一律画在它之外并采它（Nexio 三层分离：内容 → 采样 → 玻璃控件）。
            val contentBackdrop = rememberLayerBackdrop()
            // 弹窗（OverlayDialog 等）采主页内容：没有它弹窗会采到空底
            CompositionLocalProvider(LocalOverlayDialogBackdrop provides contentBackdrop) {
            val isTablet = isTabletWidth()
            var tab by remember { mutableIntStateOf(0) }
            var dateSheetOpen by remember { mutableStateOf(false) }
            // 左右滑动切页：点底栏和滑动手势共用同一个 tab
            val pagerState = rememberPagerState(initialPage = tab) { 4 }
            LaunchedEffect(tab) {
                if (pagerState.currentPage != tab) pagerState.animateScrollToPage(tab)
            }
            // 只认「停稳后的页」：滑动途中 currentPage 会在两页之间跳，回写 tab 会打断动画、把页面卡在半路
            LaunchedEffect(pagerState) {
                snapshotFlow { pagerState.settledPage }.collect { page ->
                    if (page != tab) tab = page
                }
            }

            // 页面栈（NexioUI 契约：稳定 routeKey + 方向 + lastPopped）
            val stack = remember { mutableStateListOf<Page>() }
            var direction by remember { mutableStateOf(NavStackDirection.Push) }
            var lastPopped by remember { mutableStateOf<Page?>(null) }
            val mainTransition = rememberNavTransitionState()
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

            LaunchedEffect(AuthManager.isLoggedIn) {
                if (AuthManager.isLoggedIn) {
                    val remote = runCatching { repository.bookmarks() }.getOrDefault(emptyList())
                    if (remote.isNotEmpty()) favorites.mergeFromAccount(remote)
                }
            }

            val title = when (tab) {
                0 -> "推荐"
                1 -> "排行"
                2 -> "星标"
                else -> "设置"
            }

            val topBarMaterial = rememberTopBarMaterialState(scrollBehavior)
            LaunchedEffect(tab) { scrollBehavior.state.heightOffset = 0f }
            // 顶栏渐进模糊的采样重录指纹：只在「滚动开始/结束」与「切页」时变化；
            // 折叠进度在 draw 阶段由库自己跟踪，不要拿它当 key，否则动画每一帧都重组整棵树。
            val topBarResampleEpoch = remember { mutableIntStateOf(0) }
            LaunchedEffect(listState.isScrollInProgress, tab) { topBarResampleEpoch.intValue++ }

            Box(modifier = Modifier.fillMaxSize()) {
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
                                        onTabSelected = { tab = it },
                                        backdrop = contentBackdrop,
                                    )
                                }
                                // 下拉菜单 / 弹层的宿主：库内 OptionDropdownMenu 等默认渲染到根 Scaffold 这里
                                com.haooz.nexioui.overlaydialog.NexioPopupHost()
                            },
                            topBar = {
                                MainTopBar(
                                    title = title,
                                    isTablet = isTablet,
                                    scrollBehavior = scrollBehavior,
                                    topBarMaterial = topBarMaterial,
                                    contentBackdrop = contentBackdrop,
                                    resampleEpoch = topBarResampleEpoch.intValue,
                                    onSearch = { push(Page.Search) },
                                    onRefresh = { rankingViewModel.refresh() },
                                    showActions = tab == 0 || tab == 1,
                                )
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
                                            items = Tabs,
                                            selectedIndex = tab,
                                            onSelect = { tab = it },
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
                            val navMustRecord = rememberTabletNavMustRecord()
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
                                            listState = listState,
                                            scrollBehavior = scrollBehavior,
                                            rankingViewModel = rankingViewModel,
                                            favorites = favorites,
                                            contentBackdrop = contentBackdrop,
                                            onPush = { push(it) },
                                            onDateSheetOpen = { dateSheetOpen = it },
                                            onLogout = { AuthManager.logout() },
                                            onSyncFavorites = {
                                                scope.launch {
                                                    val remote = runCatching { repository.bookmarks() }
                                                        .getOrDefault(emptyList())
                                                    favorites.mergeFromAccount(remote)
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
                    screenCornerRadii = cornerRadii,
                    onBack = { pop() },
                ) { _, page ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                if (page is Page.Viewer) Color.Black else NexioTheme.colorScheme.surface,
                            ),
                    ) {
                        when (page) {
                            is Page.Detail -> DetailScreen(
                                illust = page.illust,
                                favorites = favorites,
                                onBack = { pop() },
                                onOpenViewer = { push(Page.Viewer(it)) },
                                onOpenDetail = { push(Page.Detail(it)) },
                            )
                            Page.Search -> SearchScreen(
                                onBack = { pop() },
                                onOpenDetail = { push(Page.Detail(it)) },
                            )
                            is Page.Viewer -> ImageViewerScreen(
                                url = page.url,
                                onDismiss = { pop() },
                            )
                            Page.Login -> LoginScreen(
                                onDone = { pop() },
                                onClose = { pop() },
                            )
                            Page.About -> AboutScreen(
                                onBack = { pop() },
                            )
                        }
                    }
                }
            }
          }
        }
    }
}


/**
 * 主页顶栏：渐进模糊层包着折叠标题栏（Nexio 同款结构）。
 * 模糊层与遮罩共用同一材质 alpha（rememberTopBarMaterialState）：
 * 列表在顶部时 alpha=0，不出现模糊；滚动过阈值后材质弹簧才把它带出来。
 * 单独抽成 composable：读 alpha 的重组只发生在顶栏这一层，不波及整页。
 */
@Composable
private fun MainTopBar(
    title: String,
    isTablet: Boolean,
    scrollBehavior: SharedScrollBehavior,
    topBarMaterial: TopBarMaterialState,
    contentBackdrop: GlassBackdrop,
    resampleEpoch: Int,
    onSearch: () -> Unit,
    onRefresh: () -> Unit,
    showActions: Boolean,
) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topBarHeight = if (statusBar > 0.dp) 120.dp + statusBar else 160.dp
    // 真机走 RenderEffect 分支，模糊层透明度只认 blurAlpha（maskAlpha 只管渐变遮罩）。
    val blurAlpha = topBarMaterial.alpha()
    ProgressiveBlurTopBar(
        backdrop = contentBackdrop,
        height = topBarHeight,
        tintIntensity = 0.2f,
        blurAlpha = blurAlpha,
        maskAlpha = { blurAlpha },
        // 顶栏折叠/展开过程中采样内容在变，按滚动状态补录，模糊才不会停在旧帧
        resampleKey = resampleEpoch,
    ) {
        CollapsibleTopAppBar(
            title = title,
            largeTitle = title,
            // 大屏横屏：标题区避让左侧栏，中轴线跟随右侧内容区（展开/收缩/折叠上顶自动过渡）
            modifier = if (isTablet) {
                Modifier.fillMaxWidth().then(tabletNavRailStartPadding())
            } else {
                Modifier
            },
            scrollBehavior = scrollBehavior,
            materialState = topBarMaterial,
            endAction = { backdropAlpha, shadowAlpha ->
                if (showActions) {
                    androidx.compose.foundation.layout.Row(
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(20.dp),
                    ) {
                        IconButton(
                            onClick = onSearch,
                            backdrop = contentBackdrop,
                            icon = NexioIcons.Basic.Search,
                            contentDescription = "搜索",
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                        IconButton(
                            onClick = onRefresh,
                            backdrop = contentBackdrop,
                            icon = NexioIcons.Refresh,
                            contentDescription = "刷新",
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    }
                }
            },
        )
    }
}
