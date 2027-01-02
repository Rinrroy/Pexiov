package com.nexio.pixiv.ui.components

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Check
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBorder
import com.nexio.pixiv.R
import com.nexio.pixiv.data.DownloadQueue
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.screens.MuteDialog
import com.nexio.pixiv.ui.screens.homePadding
import com.nexio.pixiv.ui.screens.muteText

/*
 * 列表多选编辑态（星标 / 排行 / 推荐 / 动态 / 搜索 / 作者主页共用）：
 * - 长按任意作品卡片进入编辑态并选中当前作品；编辑态点按切换选中，不再进详情；
 * - 取消 / 全选按钮放在顶栏左上角和右上角，页面内容与滚动位置完全不变；
 * - 底部浮出玻璃编辑底栏：收藏（本地一次写盘 + 登录后后台同步 pixiv）/ 下载（整页入队）；
 * - 返回键先退出编辑；切换列表数据源（分页 / 模式 / 排序等）时由页面主动 exit()。
 */

/** 多选编辑态：是否在编辑 + 当前选中的作品 id 集。 */
@Stable
class IllustMultiSelectState {
    var editing by mutableStateOf(false)
        private set
    var selectedIds by mutableStateOf(emptySet<Long>())
        private set

    /** 长按：未在编辑态则进入编辑并选中当前作品；已在编辑态则切换选中。 */
    fun onLongPress(work: Illust) {
        if (!editing) {
            editing = true
            selectedIds = setOf(work.id)
        } else {
            toggle(work.id)
        }
    }

    /** 点按：编辑态切换选中；平时放行 [open]（进详情等）。 */
    fun onTap(work: Illust, open: () -> Unit) {
        if (editing) toggle(work.id) else open()
    }

    fun toggle(id: Long) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    fun exit() {
        editing = false
        selectedIds = emptySet()
    }

    /** 当前列表里被选中的作品（列表变化后过期的 id 自动忽略）。 */
    fun selectedFrom(visible: List<Illust>): List<Illust> {
        val ids = selectedIds
        return if (ids.isEmpty()) emptyList() else visible.filter { it.id in ids }
    }

    fun allSelected(visible: List<Illust>): Boolean =
        visible.isNotEmpty() && visible.all { it.id in selectedIds }

    fun toggleAll(visible: List<Illust>) {
        selectedIds = if (allSelected(visible)) {
            emptySet()
        } else {
            visible.mapTo(HashSet()) { it.id }
        }
    }
}

@Composable
fun rememberIllustMultiSelectState(): IllustMultiSelectState = remember { IllustMultiSelectState() }

/** 多选编辑点「屏蔽」时选中的那一张作品；弹窗关闭后清空。 */
@Stable
class IllustEditMuteState {
    var target by mutableStateOf<Illust?>(null)
        private set

    fun open(work: Illust) {
        target = work
    }

    fun close() {
        target = null
    }
}

/** 多选编辑底栏的动作集：动作展示列表 + 点击分发（保持最新选中集闭包）。 */
@Stable
class IllustEditActionSet(
    val actions: List<EditBarAction>,
    val onAction: (Int) -> Unit,
    val muteState: IllustEditMuteState,
)

/**
 * 通用多选编辑动作：收藏 / 下载（排行 / 推荐 / 动态 / 搜索 / 作者主页共用）。
 *
 * @param selectedWorks 当前选中的作品
 * @param favorites 收藏仓库；null 时「收藏」置灰
 * @param onFavorited 收藏完成后的回调（退出编辑态）
 */
@Composable
fun rememberIllustEditActionSet(
    selectedWorks: List<Illust>,
    favorites: FavoritesStore?,
    onFavorited: () -> Unit = {},
): IllustEditActionSet {
    val context = LocalContext.current
    val enabled = selectedWorks.isNotEmpty()
    val single = selectedWorks.size == 1
    val muteState = remember { IllustEditMuteState() }
    val actions = remember(enabled, single, favorites) {
        listOf(
            EditBarAction(t(R.string.like), PexiovIcons.Heart, enabled && favorites != null),
            EditBarAction(t(R.string.download), PexiovIcons.Downloads, enabled),
            EditBarAction(
                muteText("屏蔽", "封鎖", "Mute", "ミュート"),
                PexiovIcons.Mutes,
                single,
            ),
        )
    }
    // 点击分发器每次用最新闭包：EditBarHost.onAction 是普通 var，绝不能缓存进入编辑那一刻的旧选中集
    val latestWorks by rememberUpdatedState(selectedWorks)
    val latestFavorites by rememberUpdatedState(favorites)
    val latestOnFavorited by rememberUpdatedState(onFavorited)
    val onAction: (Int) -> Unit = remember(context) {
        fun favorite(works: List<Illust>, store: FavoritesStore?) {
            if (store == null) return
            store.favoriteBatch(works)
            latestOnFavorited()
        }
        fun download(works: List<Illust>) {
            var added = 0
            works.forEach { work ->
                added += if (work.isUgoira) {
                    DownloadQueue.enqueueUgoiraGif(work)
                } else {
                    DownloadQueue.enqueue(work, (0 until work.pageCount.coerceAtLeast(1)).toList())
                }
            }
            val message = when {
                DownloadQueue.errorMessage.value != null -> t(R.string.download_history_retry)
                added == 0 -> t(R.string.pages_already_queued)
                DownloadQueue.state.value.paused -> I18n.quantity(R.plurals.queue_pages, added) + " · " + t(R.string.paused)
                else -> I18n.quantity(R.plurals.queue_pages, added)
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
        { index ->
            val works = latestWorks
            if (works.isNotEmpty()) {
                when (index) {
                    0 -> favorite(works, latestFavorites)
                    1 -> download(works)
                    2 -> works.singleOrNull()?.let { work ->
                        muteState.open(work)
                        latestOnFavorited()
                    }
                }
            }
        }
    }
    return remember(actions, onAction, muteState) { IllustEditActionSet(actions, onAction, muteState) }
}

/** 多选编辑里的屏蔽弹窗：选中一张作品时可打开，打开时退出编辑态收起底栏。 */
@Composable
private fun IllustEditMuteHost(muteState: IllustEditMuteState) {
    val target = muteState.target ?: return
    MuteDialog(target) { muteState.close() }
}

/**
 * 主页分页用：把编辑态与动作上报到主界面底栏槽位的编辑底栏宿主 [editBar]
 * （由主界面统一绘制玻璃编辑底栏，与星标 / 排行一致）。
 */
@Composable
fun ReportIllustEditBar(
    editBar: EditBarHost?,
    selection: IllustMultiSelectState,
    actionSet: IllustEditActionSet,
    allSelected: Boolean = false,
    onToggleAll: () -> Unit = {},
    busy: Boolean = false,
) {
    // 在组合期读 editing：否则只有 SideEffect 里读，本组件可能被跳过（参数没变时）而漏掉 visible 更新，
    // 退出编辑后原底栏不恢复 / 编辑底栏卡住。读进组合后 editing 一变这里必重组，SideEffect 必重跑。
    val visible = selection.editing
    val overlayOpen = actionSet.muteState.target != null
    DisposableEffect(editBar) {
        onDispose {
            editBar?.visible = false
            editBar?.overlayOpen = false
        }
    }
    SideEffect {
        editBar?.visible = visible
        editBar?.overlayOpen = overlayOpen
        editBar?.actions = actionSet.actions
        editBar?.onAction = actionSet.onAction
        editBar?.allSelected = allSelected
        editBar?.busy = busy
        editBar?.onCancel = { selection.exit() }
        editBar?.onToggleAll = onToggleAll
    }
    IllustEditMuteHost(actionSet.muteState)
}

/**
 * 多选编辑「全选」清单图标：三条对勾 + 三条横线，线条圆头；按参考图标手绘 24dp 矢量。
 */
val EditSelectAllIcon: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
    ImageVector.Builder(
        name = "EditSelectAll",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // 左列三个对勾：行距与留白放宽，避免整体挤在一起
            moveTo(2.9f, 4.9f)
            lineTo(4.9f, 7.0f)
            lineTo(8.4f, 3.2f)
            moveTo(2.9f, 11.9f)
            lineTo(4.9f, 14.0f)
            lineTo(8.4f, 10.2f)
            moveTo(2.9f, 18.9f)
            lineTo(4.9f, 21.0f)
            lineTo(8.4f, 17.2f)
            // 右列三条横线
            moveTo(11.5f, 5.0f)
            lineTo(21.0f, 5.0f)
            moveTo(11.5f, 12f)
            lineTo(21.0f, 12f)
            moveTo(11.5f, 19.0f)
            lineTo(21.0f, 19.0f)
        }
    }.build()
}

/** 顶栏编辑态图标按钮：取消（Close）/ 全选（[EditSelectAllIcon]），放在顶栏左右标准槽位。 */
@Composable
fun TopBarEditIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    backdropAlpha: Float = 1f,
    shadowAlpha: Float = 1f,
) {
    IconButton(
        onClick = onClick,
        backdrop = backdrop,
        icon = icon,
        contentDescription = contentDescription,
        modifier = modifier,
        iconSize = 24.dp,
        backdropAlpha = backdropAlpha,
        shadowAlpha = shadowAlpha,
        contentAlpha = if (enabled) 1f else 0.38f,
        enabled = enabled,
    )
}

/** 顶栏编辑态文字按钮：取消 / 全选（靠左 / 靠右放在 CollapsibleTopAppBar 的 startAction / endAction 槽位）。 */
@Composable
fun TopBarEditTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    FlatTextButton(
        text = text,
        onClick = onClick,
        enabled = enabled,
        minWidth = 0.dp,
        minHeight = 42.dp,
        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        modifier = modifier,
    )
}

/**
 * 二级页用：页内自绘编辑底栏（采样页面内容层 [backdrop]），并接管返回键先退出编辑。
 * 必须常驻组合，显隐交给 [IllustMultiSelectState.editing]（退场动画跑完才撤下）。
 */
@Composable
fun IllustEditBottomBar(
    selection: IllustMultiSelectState,
    actionSet: IllustEditActionSet,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = selection.editing) { selection.exit() }
    PexiovEditBottomBar(
        visible = selection.editing,
        actions = actionSet.actions,
        onAction = actionSet.onAction,
        backdrop = backdrop,
        modifier = modifier,
    )
    IllustEditMuteHost(actionSet.muteState)
}

/** 编辑态头部：取消 / 已选计数 / 全选，与编辑底栏同一套多选交互。 */
@Composable
fun IllustEditHeader(
    count: Int,
    allSelected: Boolean,
    onCancel: () -> Unit,
    onToggleAll: () -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlatTextButton(text = t(R.string.cancel), onClick = onCancel, enabled = !busy)
        NexioText(
            text = I18n.quantity(R.plurals.selected_items, count),
            style = NexioTheme.textStyles.footnote1,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        FlatTextButton(
            text = t(if (allSelected) R.string.deselect_all else R.string.select_all),
            onClick = onToggleAll,
            enabled = !busy,
        )
    }
}

/**
 * 主页分页顶部固定编辑头（排行 / 推荐 / 动态）：按 [homePadding] 口径（状态栏 + 折叠顶栏 + 16dp + [extraTop]）
 * 定位到标题栏下方，与列表顶距同源；编辑态列表 contentPadding 改 `top = 10.dp`，不要再叠一份顶栏高度。
 */
@Composable
fun HomeIllustEditHeader(
    scrollBehavior: SharedScrollBehavior,
    count: Int,
    allSelected: Boolean,
    onCancel: () -> Unit,
    onToggleAll: () -> Unit,
    extraTop: Dp = 0.dp,
    busy: Boolean = false,
) {
    val padding = homePadding(scrollBehavior, 16.dp, bottomBarContentPadding(), extraTop = extraTop)
    val layoutDirection = LocalLayoutDirection.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val left = padding.calculateLeftPadding(layoutDirection).roundToPx()
                val top = padding.calculateTopPadding().roundToPx()
                val width = constraints.maxWidth
                val placeable = measurable.measure(
                    constraints.copy(
                        minWidth = 0,
                        maxWidth = (width - left * 2).coerceAtLeast(0),
                    ),
                )
                layout(width, placeable.height + top) {
                    placeable.place(left, top)
                }
            },
    ) {
        IllustEditHeader(
            count = count,
            allSelected = allSelected,
            onCancel = onCancel,
            onToggleAll = onToggleAll,
            busy = busy,
        )
    }
}

/** 多选编辑态的勾选圈：选中为主色实心 + 对勾，未选中为黑底白边圆（与瀑布流卡片同款）。 */
@Composable
fun IllustSelectionCheck(
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    iconSize: Dp = 14.dp,
) {
    val accent = NexioTheme.colorScheme.primary
    Box(
        modifier = modifier
            .size(size)
            .clip(ContinuousCapsule)
            .background(if (selected) accent else Color.Black.copy(alpha = 0.34f))
            .then(
                if (selected) {
                    Modifier
                } else {
                    Modifier.continuousBorder(1.5.dp, Color.White.copy(alpha = 0.9f), ContinuousCapsule)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = NexioIcons.Basic.Check,
                contentDescription = t(R.string.selection_selected),
                tint = NexioTheme.colorScheme.onPrimary,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/**
 * 多选编辑态选中的主色描边（贴着整卡画，未选中不画）。被选中的卡片不压暗。
 */
@Composable
fun BoxScope.IllustSelectedScrim(selected: Boolean, cornerRadius: Dp = CardDefaults.CornerRadius) {
    if (!selected) return
    val shape = remember(cornerRadius) { ContinuousRoundedRectangle(cornerRadius) }
    Box(
        Modifier
            .matchParentSize()
            .continuousBorder(2.5.dp, NexioTheme.colorScheme.primary, shape),
    )
}
