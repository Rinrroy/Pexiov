package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.DonationItem
import com.nexio.pixiv.data.DonationsClient
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.rememberLoadingNote
import kotlinx.coroutines.launch

/** 名单的加载状态：区分「加载中 / 成功 / 失败」，失败时给重试入口。 */
private enum class DonateLoadState { Loading, Ready, Failed }

/** 捐赠页主色：暖金，只用于名次与点缀，不铺大面积背景。 */
private val WarmGold = Color(0xFFE8C26A)

/** 名次金属色（浅色主题下压暗，保证在浅底上的可读性）。 */
private fun rankAccent(rank: Int, isDark: Boolean): Color = when (rank) {
    1 -> if (isDark) Color(0xFFE8C26A) else Color(0xFFB07C11)
    2 -> if (isDark) Color(0xFFC5CDD8) else Color(0xFF6C7683)
    else -> if (isDark) Color(0xFFD4A574) else Color(0xFFA46A32)
}

/**
 * 捐赠支持页：感谢卡片 + 微信 / 支付宝收款码 + 累计赞助前三 + 最近支持。
 *
 * 照 NexioSchedule 的「捐赠支持」页搬过来；名单来自 VPS 的 `/api/donations`（与反馈同一服务），
 * 收款码与官网 / 博客同源：微信、支付宝两张，金额随意，不影响任何功能。
 */
@Composable
internal fun DonateScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var donations by remember { mutableStateOf<List<DonationItem>>(emptyList()) }
    var podium by remember { mutableStateOf<List<DonationItem>>(emptyList()) }
    var hasMore by remember { mutableStateOf(false) }
    var loadState by remember { mutableStateOf(DonateLoadState.Loading) }
    var loadingMore by remember { mutableStateOf(false) }
    var loadMoreFailed by remember { mutableStateOf(false) }

    suspend fun loadFirstPage() {
        loadState = DonateLoadState.Loading
        loadMoreFailed = false
        val page = DonationsClient.fetch(offset = 0)
        donations = page.records
        hasMore = page.hasMore
        loadState = if (page.failed) DonateLoadState.Failed else DonateLoadState.Ready
    }

    suspend fun loadMore() {
        if (loadingMore || !hasMore || loadMoreFailed || loadState != DonateLoadState.Ready) return
        loadingMore = true
        val page = DonationsClient.fetch(offset = donations.size)
        if (page.failed) {
            loadMoreFailed = true
        } else {
            donations = donations + page.records
            hasMore = page.hasMore
        }
        loadingMore = false
    }

    LaunchedEffect(Unit) {
        podium = DonationsClient.fetchTop(3)
        loadFirstPage()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        NexioSubPage(
            title = t(R.string.donate),
            onBack = onBack,
            modifier = Modifier.fillMaxSize(),
            recordKey = listOf(donations, podium, loadState, loadingMore, loadMoreFailed, hasMore),
        ) { behavior, _, _ ->
            val listState = rememberLazyListState()
            LaunchedEffect(listState, hasMore, loadMoreFailed) {
                snapshotFlow { listState.canScrollForward }.collect { canScroll ->
                    if (!canScroll && donations.isNotEmpty()) loadMore()
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .collapsibleTopInset(behavior),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = subPageTopPadding(hasSmallTitle = false),
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "hero") { DonateHeroCard() }
                if (podium.isNotEmpty()) {
                    item(key = "podium") { SponsorBoard(entries = podium) }
                }
                item(key = "recent-title") { RecentSupportHeader() }
                item(key = "recent") {
                    RecentSupportCard(
                        donations = donations,
                        loadState = loadState,
                        onRetry = { scope.launch { loadFirstPage() } },
                    )
                }
                if (donations.isNotEmpty()) {
                    item(key = "tail") {
                        DonateListTail(
                            loadingMore = loadingMore,
                            loadMoreFailed = loadMoreFailed,
                            hasMore = hasMore,
                            onLoadMore = { scope.launch { loadMore() } },
                        )
                    }
                }
            }
        }
    }
}

// ── 顶部感谢卡片：文案 + 两张收款码 ──

@Composable
private fun DonateHeroCard() {
    val isDark = NexioTheme.isDark
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 20.dp, vertical = 22.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            NexioText(
                text = t(R.string.leave_name_this_page),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 25.sp,
                color = NexioTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            NexioText(
                text = t(R.string.donate_description),
                fontSize = 14.sp,
                lineHeight = 21.sp,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                DonateQrBlock(
                    imageRes = R.drawable.donate_wechat,
                    label = t(R.string.we_chat_pay),
                    modifier = Modifier.weight(1f),
                )
                DonateQrBlock(
                    imageRes = R.drawable.donate_alipay,
                    label = t(R.string.alipay),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(WarmGold.copy(alpha = if (isDark) 0.14f else 0.18f))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                NexioText(
                    text = t(R.string.scan_any_amount),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isDark) WarmGold else Color(0xFF8A5A0B),
                )
            }
            Spacer(Modifier.height(8.dp))
            NexioText(
                text = t(R.string.donor_name_hint),
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun DonateQrBlock(
    imageRes: Int,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .continuousClip(18.dp)
                .background(Color.White)
                .border(1.dp, Color.Black.copy(alpha = 0.06f), com.haooz.softglass.shape.ContinuousRoundedRectangle(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(imageRes),
                contentDescription = label,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
                    .continuousClip(12.dp),
                contentScale = ContentScale.Fit,
            )
        }
        Spacer(Modifier.height(8.dp))
        NexioText(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = NexioTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

// ── 累计赞助前三 ──

@Composable
private fun SponsorBoard(entries: List<DonationItem>) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SmallTitle(text = t(R.string.top_supporters))
        Spacer(Modifier.height(8.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(0.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                PodiumSlot(item = entries.getOrNull(1), rank = 2, height = 88.dp, modifier = Modifier.weight(1f))
                PodiumSlot(item = entries.getOrNull(0), rank = 1, height = 112.dp, modifier = Modifier.weight(1f))
                PodiumSlot(item = entries.getOrNull(2), rank = 3, height = 76.dp, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PodiumSlot(
    item: DonationItem?,
    rank: Int,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val isDark = NexioTheme.isDark
    val accent = rankAccent(rank, isDark)
    val champion = rank == 1
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(if (champion) 58.dp else 48.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = if (isDark) 0.16f else 0.12f))
                .border(
                    width = if (champion) 2.dp else 1.5.dp,
                    color = accent,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (item != null) {
                DonorAvatar(item = item, size = if (champion) 54.dp else 44.dp, tint = accent)
            }
        }
        Spacer(Modifier.height(8.dp))
        NexioText(
            text = item?.let { donorName(it.nickname) } ?: t(R.string.open_spot),
            fontSize = if (champion) 13.5.sp else 12.5.sp,
            fontWeight = if (champion) FontWeight.SemiBold else FontWeight.Medium,
            color = NexioTheme.colorScheme.onSurface.copy(alpha = if (item == null) 0.35f else 1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        Spacer(Modifier.height(2.dp))
        NexioText(
            text = item?.amount.orEmpty(),
            fontSize = if (champion) 12.5.sp else 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .background(accent.copy(alpha = if (isDark) 0.10f else 0.07f)),
            contentAlignment = Alignment.Center,
        ) {
            NexioText(
                text = rank.toString(),
                fontSize = when (rank) {
                    1 -> 26.sp
                    2 -> 21.sp
                    else -> 19.sp
                },
                fontWeight = FontWeight.Medium,
                color = accent.copy(alpha = 0.9f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

// ── 最近支持 ──

@Composable
private fun RecentSupportHeader() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmallTitle(text = t(R.string.recent_support), modifier = Modifier.weight(1f))
        NexioText(
            text = t(R.string.updated_regularly),
            fontSize = 12.sp,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp),
        )
    }
}

@Composable
private fun RecentSupportCard(
    donations: List<DonationItem>,
    loadState: DonateLoadState,
    onRetry: () -> Unit,
) {
    when {
        loadState == DonateLoadState.Loading && donations.isEmpty() -> FeedbackPlaceholder(text = rememberLoadingNote())
        loadState == DonateLoadState.Failed && donations.isEmpty() -> FeedbackPlaceholder(
            text = t(R.string.couldnt_load_list),
            actionText = t(R.string.retry),
            onAction = onRetry,
        )
        donations.isEmpty() -> FeedbackPlaceholder(text = t(R.string.no_public_donations_yet))
        else -> Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(0.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                donations.forEachIndexed { index, item ->
                    SupporterRow(item = item)
                    if (index < donations.lastIndex) {
                        HorizontalDivider(modifier = Modifier.padding(start = 68.dp, end = 16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SupporterRow(item: DonationItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val anonymous = isAnonymousName(item.nickname)
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(NexioTheme.colorScheme.primary.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center,
        ) {
            if (anonymous) {
                Icon(
                    imageVector = NexioIcons.Favorites,
                    contentDescription = t(R.string.anonymous),
                    tint = NexioTheme.colorScheme.primary.copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp),
                )
            } else {
                NexioText(
                    text = donorInitial(item.nickname),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = NexioTheme.colorScheme.primary,
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        ) {
            NexioText(
                text = donorName(item.nickname),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = NexioTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.remark.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                NexioText(
                    text = item.remark,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(
            modifier = Modifier.padding(start = 10.dp),
            horizontalAlignment = Alignment.End,
        ) {
            NexioText(
                text = item.amount,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = NexioTheme.colorScheme.primary,
                maxLines = 1,
                textAlign = TextAlign.End,
            )
            if (item.time.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                NexioText(
                    text = item.time,
                    fontSize = 11.5.sp,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

@Composable
private fun DonateListTail(
    loadingMore: Boolean,
    loadMoreFailed: Boolean,
    hasMore: Boolean,
    onLoadMore: () -> Unit,
) {
    when {
        loadingMore -> NexioText(
            text = rememberLoadingNote(),
            fontSize = 12.5.sp,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        )
        loadMoreFailed -> FlatTextButton(
            text = t(R.string.retry_loading_more),
            onClick = onLoadMore,
            modifier = Modifier.fillMaxWidth(),
        )
        hasMore -> FlatTextButton(
            text = t(R.string.load_more),
            onClick = onLoadMore,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DonorAvatar(item: DonationItem, size: Dp, tint: Color) {
    if (isAnonymousName(item.nickname)) {
        Icon(
            imageVector = NexioIcons.Favorites,
            contentDescription = t(R.string.anonymous),
            tint = tint,
            modifier = Modifier.size(size * 0.45f),
        )
    } else {
        NexioText(
            text = donorInitial(item.nickname),
            fontSize = (size.value * 0.36f).sp,
            fontWeight = FontWeight.Medium,
            color = tint,
        )
    }
}

private fun isAnonymousName(name: String): Boolean =
    name.isBlank() || name == "匿名" || name == "Anonymous" || name == "匿名さん"

private fun donorName(name: String): String = if (isAnonymousName(name)) t(R.string.anonymous) else name

/** 取昵称第一个字（按码点，不会把 emoji 或代理对截坏）。 */
private fun donorInitial(name: String): String {
    val cleaned = name.trim()
    if (cleaned.isEmpty()) return t(R.string.anonymous_short)
    return String(Character.toChars(cleaned.codePointAt(0))).uppercase()
}
