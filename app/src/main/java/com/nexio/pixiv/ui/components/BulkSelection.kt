package com.nexio.pixiv.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Close
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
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

/**
 * 批量选择宿主：开启「瀑布流长按批量操作」时向子树提供控制器，并用 NexioUI OverlayDialog 显示批量操作面板。
 * 页面切换时通过 [resetKey] 清空已选（不清正在执行的任务）。
 */
@Composable
fun BulkSelectionHost(
    favorites: FavoritesStore?,
    resetKey: Any?,
    modifier: Modifier = Modifier,
    /** 弹层内底部留白：主页底部有玻璃导航栏，留出它的高度避免按钮被盖住；二级页传 0。 */
    sheetBottomPadding: Dp = 92.dp,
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
    CompositionLocalProvider(LocalBulkSelection provides controller) {
        Box(modifier.fillMaxSize()) {
            content()
            BulkActionDialog(controller, sheetBottomPadding)
        }
    }
}

/** 批量操作弹层：OverlayDialog + 玻璃底；右上角 X 号退出选择，逐条随机间隔执行。 */
@Composable
private fun BulkActionDialog(controller: BulkSelectionController, bottomPadding: Dp) {
    // 独立弹层宿主（与收藏编辑 / 更新弹窗同口径）：二级页与主页都能正常显示玻璃弹窗
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { NexioPopupHost() },
    ) {
        OverlayDialog(
            show = controller.hasSelection,
            onDismissRequest = { if (!controller.running) controller.clear() },
            renderInRootScaffold = false,
            // 宿主在列表采样层内部（主页 / 详情 / 二级页），这里不能采页面 backdrop，否则自己采自己会栈溢出；
            // 用实色 OverlayDialog 面板（与更新弹窗 / 收藏编辑同口径）。
            liquidGlassBackdrop = null,
            enablePredictiveBackGesture = false,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val progress = controller.progress
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    NexioText(
                        text = when {
                            progress != null -> "${I18n.t("处理中")} ${progress.first}/${progress.second}"
                            else -> "${I18n.t("已选")} ${controller.selected.size} ${I18n.t("个作品")}"
                        },
                        style = NexioTheme.textStyles.title4,
                        color = NexioTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.weight(1f),
                    )
                    FlatIconButton(
                        onClick = {
                            if (progress == null) controller.clear() else controller.cancelRunning()
                        },
                        enabled = progress != null || !controller.running,
                    ) {
                        Icon(
                            imageVector = NexioIcons.Close,
                            contentDescription = if (progress != null) I18n.t("取消") else I18n.t("退出选择"),
                            tint = NexioTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                if (progress == null) {
                    val actions = enabledBulkActions()
                    if (actions.isEmpty()) {
                        NexioText(
                            text = I18n.t("先在设置里勾选要用的长按操作喵"),
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        actions.forEach { action ->
                            FlatTextButton(
                                text = I18n.t(action.label),
                                onClick = { controller.run(action) },
                                enabled = !controller.running,
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                minHeight = 46.dp,
                                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                } else {
                    LoadingMoreNote(text = "处理中…")
                    FlatTextButton(
                        text = I18n.t("取消"),
                        onClick = { controller.cancelRunning() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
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
    BulkSelectionHost(favorites = favorites, resetKey = "search", sheetBottomPadding = 0.dp) {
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
    BulkSelectionHost(favorites = favorites, resetKey = userId, sheetBottomPadding = 0.dp) {
        UserScreen(
            userId = userId,
            onBack = onBack,
            onOpenDetail = onOpenDetail,
            onOpenNovel = onOpenNovel,
            onOpenLogin = onOpenLogin,
        )
    }
}
