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
import com.haooz.nexioui.topappbar.rememberSharedScrollBehavior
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
import com.nexio.pixiv.ui.components.LocalCardGlassBackdrop
import com.nexio.pixiv.ui.components.PexiovBottomBar
import com.nexio.pixiv.ui.components.PexiovNavigationRail
import com.nexio.pixiv.ui.components.tabletNavRailStartPadding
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
    whiteBackdrop: GlassBackdrop,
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
                backdrop = whiteBackdrop,
                onOpenDetail = { onPush(Page.Detail(it)) },
                onDateSheetVisibilityChange = onDateSheetOpen,
            )
            2 -> FavoritesScreen(
                favorites = favorites,
                scrollBehavior = scrollBehavior,
                onOpenDetail = { onPush(Page.Detail(it)) },
            )
            else -> SettingsScreen(
                backdrop = whiteBackdrop,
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
          val pageBackdropForDialogs = rememberLayerBackdrop()
          CompositionLocalProvider(LocalOverlayDialogBackdrop provides pageBackdropForDialogs) {
            // 材质档由 AppMaterialSettings 统一持有：init 时已 load + 同步到 NexioMaterial，
            // 主题里由 SoftGlassTheme 下发；这里只保证首帧前若尚未 init 也落到全局
            LaunchedEffect(Unit) {
                AppMaterialSettings.load()
            }
            val rankingViewModel: RankingViewModel = viewModel()
            val listState = rememberLazyListState()
            val scrollBehavior = rememberSharedScrollBehavior()
            val whiteBackdrop = rememberLayerBackdrop()
            val contentBackdrop = rememberLayerBackdrop()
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

            Box(modifier = Modifier.fillMaxSize()) {
                // 白底采样层：内容区玻璃控件（卡片 / 顶栏圆钮 / 分段 / 下拉）都采它，不能采样内容自身。
                // 底下铺一层 NexioUI 动态流光（与 NexioSchedule About 页同源），玻璃才有颜色可采、材质才显形；
                // 无材质档不铺，直接主题底色。
                val noneTier = AppMaterialSettings.isNoneTier()
                // 流光在动，采样层要跟着重录；节流到 ~12fps，玻璃颜色跟得上又不逐帧 blit 整屏
                var bgRecordKey by remember { mutableIntStateOf(0) }
                LaunchedEffect(noneTier) {
                    if (noneTier) return@LaunchedEffect
                    while (true) {
                        kotlinx.coroutines.delay(80)
                        bgRecordKey++
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(whiteBackdrop, recordKey = bgRecordKey)
                        .layerBackdrop(pageBackdropForDialogs, recordKey = bgRecordKey)
                        .background(NexioTheme.colorScheme.background),
                ) {
                    if (!noneTier) {
                        com.haooz.nexioui.background.BgEffectBackground(
                            dynamicBackground = true,
                            isFullSize = true,
                            isDark = isDark,
                            modifier = Modifier.fillMaxSize(),
                        ) {}
                    }
                }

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
                                // 顶栏 = 渐进模糊层包着折叠标题栏（Nexio 同款结构）：模糊高度随状态栏，
                                // 出现/消失与顶栏材质同一条弹簧；无材质档没有模糊层，遮罩是顶栏唯一的材质。
                                val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                                val topBarHeight = if (statusBar > 0.dp) 120.dp + statusBar else 160.dp
                                ProgressiveBlurTopBar(
                                    backdrop = contentBackdrop,
                                    height = topBarHeight,
                                    tintIntensity = 0.2f,
                                    blurAlpha = topBarMaterial.alpha(),
                                    maskAlpha = { topBarMaterial.alpha() },
                                ) {
                                    CollapsibleTopAppBar(
                                        title = title,
                                        largeTitle = title,
                                        scrollBehavior = scrollBehavior,
                                        materialState = topBarMaterial,
                                        endAction = { backdropAlpha, shadowAlpha ->
                                            if (tab == 0 || tab == 1) {
                                                androidx.compose.foundation.layout.Row(
                                                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(20.dp),
                                                ) {
                                                    IconButton(
                                                        onClick = { push(Page.Search) },
                                                        backdrop = whiteBackdrop,
                                                        icon = NexioIcons.Basic.Search,
                                                        contentDescription = "搜索",
                                                        backdropAlpha = backdropAlpha,
                                                        shadowAlpha = shadowAlpha,
                                                    )
                                                    IconButton(
                                                        onClick = { rankingViewModel.refresh() },
                                                        backdrop = whiteBackdrop,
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
                            // 内容层：单份真实内容，录进 contentBackdrop 供顶栏 / 底栏 / 侧栏采样。
                            // 卡片玻璃采的是白底采样层（whiteBackdrop），与内容层互不嵌套 → 不会采到自己。
                            // 内容铺到屏幕底边（底栏是玻璃，要能透出底下的内容）；最后一项的留白由各页
                            // contentPadding.bottom 按 [bottomBarHeight] 给，不再硬编码。
                            // 平板侧栏模式下内容区左侧避让（竖屏恒按折叠轨、横屏随展开态让位）
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(tabletNavRailStartPadding()),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .layerBackdrop(contentBackdrop),
                                ) {
                                    CompositionLocalProvider(
                                        LocalCardGlassBackdrop provides whiteBackdrop,
                                        com.nexio.pixiv.ui.components.LocalHasBottomBar provides !isTablet,
                                    ) {
                                        MainPagerContent(
                                            pagerState = pagerState,
                                            listState = listState,
                                            scrollBehavior = scrollBehavior,
                                            rankingViewModel = rankingViewModel,
                                            favorites = favorites,
                                            whiteBackdrop = whiteBackdrop,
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
                                if (page is Page.Viewer) Color.Black else NexioTheme.colorScheme.background,
                            ),
                    ) {
                        when (page) {
                            is Page.Detail -> DetailScreen(
                                illust = page.illust,
                                favorites = favorites,
                                backdrop = whiteBackdrop,
                                onBack = { pop() },
                                onOpenViewer = { push(Page.Viewer(it)) },
                                onOpenDetail = { push(Page.Detail(it)) },
                            )
                            Page.Search -> SearchScreen(
                                backdrop = whiteBackdrop,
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
                                backdrop = whiteBackdrop,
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
