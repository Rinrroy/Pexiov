package com.nexio.pixiv.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.BookmarkApi
import com.nexio.pixiv.data.BookmarkSelection
import com.nexio.pixiv.data.BookmarkVisibility
import com.nexio.pixiv.data.DownloadQueue
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.ui.screens.SearchScreen
import com.nexio.pixiv.ui.screens.UserScreen
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 瀑布流长按批量操作的动作。 */
enum class BulkAction(val label: String) {
    FAVORITE("收藏"),
    PRIVATE("私密收藏"),
    DOWNLOAD("下载"),
}

/** 批量动作之间的随机间隔（毫秒）：降低连续请求触发风控的概率。 */
private const val BULK_MIN_GAP_MS = 400L
private const val BULK_MAX_GAP_MS = 1000L

/** 当前组合环境下的批量选择控制器；为 null 表示未开启长按批量或当前不支持。 */
val LocalBulkSelection = staticCompositionLocalOf<BulkSelectionController?> { null }

/** 当前页面是否处于可被全选的作用域（主页多页并排时只让前台页登记可选作品）。 */
val LocalBulkSelectionActive = staticCompositionLocalOf { true }

/**
 * 瀑布流长按批量选择控制器：选中的作品 id -> 作品；执行动作时按随机间隔逐条处理。
 */
@Stable
class BulkSelectionController(
    private val scope: CoroutineScope,
    private val favorites: FavoritesStore?,
    private val appContext: Context,
) {
    val selected = mutableStateMapOf<Long, Illust>()
    var running by mutableStateOf(false)
        private set
    var progress by mutableStateOf<Pair<Int, Int>?>(null)
        private set
    private var selectableItems by mutableStateOf<List<Illust>>(emptyList())
    private var job: Job? = null

    val hasSelection: Boolean get() = selected.isNotEmpty()

    fun isSelected(id: Long): Boolean = id in selected

    fun toggle(illust: Illust) {
        if (running) return
        if (illust.id in selected) {
            selected.remove(illust.id)
        } else {
            selected[illust.id] = illust
        }
    }

    fun clear() {
        if (running) return
        selected.clear()
        progress = null
    }

    /** 退出选择：处理中先取消任务，否则清空已选。 */
    fun exitSelection() {
        if (running) cancelRunning() else clear()
    }

    /** 当前页面可被全选的可见作品列表。 */
    fun setSelectable(items: List<Illust>) {
        selectableItems = items
    }

    /** 全选 / 取消全选：都选中时再点一次清空并退出选择。 */
    fun toggleSelectAll() {
        if (running || selectableItems.isEmpty()) return
        if (selectableItems.all { it.id in selected }) {
            selected.clear()
        } else {
            selectableItems.forEach { selected[it.id] = it }
        }
    }

    fun run(action: BulkAction) {
        if (running || selected.isEmpty()) return
        val items = selected.values.toList()
        running = true
        progress = 0 to items.size
        job = scope.launch {
            var ok = 0
            var failed = 0
            try {
                items.forEachIndexed { index, work ->
                    if (index > 0) {
                        delay(Random.nextLong(BULK_MIN_GAP_MS, BULK_MAX_GAP_MS + 1))
                    }
                    val success = runCatching { perform(action, work) }.getOrDefault(false)
                    if (success) ok++ else failed++
                    progress = (index + 1) to items.size
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } finally {
                running = false
                progress = null
                selected.clear()
                Toast.makeText(
                    appContext,
                    "${I18n.t("已处理")} ${I18n.t(action.label)}：${I18n.t("成功")} $ok，${I18n.t("失败")} $failed",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    fun cancelRunning() {
        job?.cancel()
        job = null
        running = false
        progress = null
    }

    private suspend fun perform(action: BulkAction, work: Illust): Boolean = when (action) {
        BulkAction.FAVORITE -> {
            favorites?.favoriteBatch(listOf(work))
            favorites != null
        }
        BulkAction.PRIVATE -> {
            val owner = BookmarkApi.owner
            if (owner <= 0) return false
            val saved = BookmarkApi.detail(owner, work.id).saved
            if (saved != null) {
                // 已收藏（公开或私密）就不动它，避免把公开收藏改成私密
                true
            } else {
                BookmarkApi.change(
                    owner,
                    work.id,
                    null,
                    BookmarkSelection(BookmarkVisibility.PRIVATE, emptySet()),
                )
                true
            }
        }
        BulkAction.DOWNLOAD -> {
            if (work.isUgoira) {
                DownloadQueue.enqueueUgoiraGif(work)
            } else {
                val indices = if (work.pageUrls.isNotEmpty()) work.pageUrls.indices.toList() else listOf(0)
                DownloadQueue.enqueue(work, indices)
            }
            DownloadQueue.errorMessage.value == null
        }
    }
}

/** 已启用的批量动作列表（设置里勾选）。 */
@Composable
fun enabledBulkActions(): List<BulkAction> = buildList {
    if (AppSettings.bulkActionFavorite) add(BulkAction.FAVORITE)
    if (AppSettings.bulkActionPrivate) add(BulkAction.PRIVATE)
    if (AppSettings.bulkActionDownload) add(BulkAction.DOWNLOAD)
}

/** 登记当前页面上可被「全选」的作品；只有前台页面生效。 */
@Composable
fun BulkSelectable(items: List<Illust>) {
    val bulk = LocalBulkSelection.current ?: return
    if (!LocalBulkSelectionActive.current) return
    SideEffect { bulk.setSelectable(items) }
}

/** 选择态标题：处理中显示进度，平时显示已选数量。 */
fun bulkSelectionTitle(controller: BulkSelectionController): String {
    val progress = controller.progress
    return if (progress != null) {
        "${I18n.t("处理中")} ${progress.first}/${progress.second}"
    } else {
        "${I18n.t("已选")} ${controller.selected.size} ${I18n.t("个作品")}"
    }
}

/** 二级页（搜索 / 画师）在选择态下给底部功能栏留出的列表底部留白。 */
@Composable
fun bulkContentBottomPadding(base: Dp = 24.dp): Dp {
    val selecting = LocalBulkSelection.current?.hasSelection == true
    if (!selecting) return base
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return base + BottomBarHeight + BottomBarBottomGap + navBar
}

/**
 * 批量选择宿主：开启「瀑布流长按批量操作」时向子树提供控制器。
 * 页面切换时通过 [resetKey] 清空已选（不清正在执行的任务）。
 */
@Composable
fun BulkSelectionHost(
    favorites: FavoritesStore?,
    resetKey: Any?,
    content: @Composable () -> Unit,
) {
    val enabled = AppSettings.bulkLongPress
    if (!enabled) {
        CompositionLocalProvider(LocalBulkSelection provides null, content = content)
        return
    }
    val scope = rememberCoroutineScope()
    val appContext = LocalContext.current.applicationContext
    val controller = remember(scope, favorites, appContext) {
        BulkSelectionController(scope, favorites, appContext)
    }
    LaunchedEffect(resetKey) { controller.clear() }
    CompositionLocalProvider(LocalBulkSelection provides controller) { content() }
}

/** 搜索结果页 + 长按批量宿主（NexioPixivApp 以同样缩进调用，避免在既有文件里加深层级）。 */
@Composable
fun BulkSearchPage(
    favorites: FavoritesStore?,
    onBack: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
    onOpenNovel: (Novel) -> Unit = {},
    onOpenUser: (Long) -> Unit = {},
) {
    BulkSelectionHost(favorites = favorites, resetKey = "search") {
        SearchScreen(
            onBack = onBack,
            onOpenDetail = onOpenDetail,
            onOpenNovel = onOpenNovel,
            onOpenUser = onOpenUser,
            favorites = favorites,
        )
    }
}

/** 画师主页 + 长按批量宿主。 */
@Composable
fun BulkUserPage(
    userId: Long,
    favorites: FavoritesStore?,
    onBack: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
    onOpenNovel: (Novel) -> Unit = {},
    onOpenLogin: () -> Unit = {},
) {
    BulkSelectionHost(favorites = favorites, resetKey = userId) {
        UserScreen(
            userId = userId,
            onBack = onBack,
            onOpenDetail = onOpenDetail,
            onOpenNovel = onOpenNovel,
            onOpenLogin = onOpenLogin,
        )
    }
}
