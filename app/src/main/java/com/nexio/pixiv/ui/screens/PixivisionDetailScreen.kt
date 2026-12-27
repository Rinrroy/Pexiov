package com.nexio.pixiv.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.Share
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.ArticleContent
import com.nexio.pixiv.data.ArticleHtml
import com.nexio.pixiv.data.ArticleNode
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.MangaTags
import com.nexio.pixiv.data.PixivisionItem
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds

/**
 * 特辑正文：抓原文 HTML，转成原生节点渲染（标题 / 段落 / 引用 / 图片 / 链接）。
 *
 * 不套 WebView：没有站点导航、公告弹层，也不会闪；站点改版只影响排版语义，
 * 文字与图片照样能取到。实在解析不出内容时，退回浏览器打开原文。
 *
 * 顶栏可分享原文链接；「本文标签」里漫画相关的标签会高亮并标出「漫画特辑」。
 * 漫画本身的逐页翻译在全屏阅读页（漫画翻译），不在特辑正文里做。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PixivisionDetailScreen(
    item: PixivisionItem,
    onBack: () -> Unit,
    onOpenIllust: (Long) -> Unit,
    onOpenLink: (String) -> Unit = {},
    onOpenTag: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val url = item.url.ifBlank { "https://www.pixivision.net/zh/a/${item.id}" }
    val context = LocalContext.current
    var content by remember(item.id) { mutableStateOf<ArticleContent?>(null) }
    var loading by remember(item.id) { mutableStateOf(true) }
    val listState = remember { LazyListState() }

    LaunchedEffect(url) {
        content = ArticleHtml.fetch(url)
        loading = false
    }

    val nodes = content?.nodes.orEmpty()
    val tags = content?.tags.orEmpty()
    val mangaFeature = remember(item.category, tags) {
        MangaTags.isManga(item.category) || MangaTags.anyManga(tags)
    }

    fun share() {
        val title = content?.title?.ifBlank { item.title } ?: item.title
        try {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "$title\n$url")
            }
            context.startActivity(Intent.createChooser(send, t(R.string.share_feature)))
        } catch (_: ActivityNotFoundException) {
        }
    }

    NexioSubPage(
        title = content?.title?.ifBlank { item.title } ?: item.title,
        onBack = onBack,
        modifier = modifier,
        recordKey = listOf(nodes.size, tags.size),
        endAction = { backdrop, backdropAlpha, shadowAlpha ->
            IconButton(
                onClick = ::share,
                backdrop = backdrop,
                icon = NexioIcons.Share,
                contentDescription = t(R.string.share_feature),
                backdropAlpha = backdropAlpha,
                shadowAlpha = shadowAlpha,
            )
        },
    ) { scrollBehavior, _, _ ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .scrollEdge(listState, scrollBehavior)
                .collapsibleTopInset(scrollBehavior)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = subPageTopPadding(hasSmallTitle = false),
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "cover") {
                AsyncImage(
                    model = item.coverUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .continuousClip(18.dp),
                )
            }
            item(key = "title") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NexioText(
                        text = content?.title?.ifBlank { item.title } ?: item.title,
                        style = NexioTheme.textStyles.headline2,
                        modifier = Modifier.weight(1f),
                    )
                    if (mangaFeature) {
                        NexioText(
                            text = t(R.string.manga_feature),
                            style = NexioTheme.textStyles.footnote2,
                            color = NexioTheme.colorScheme.primary,
                            maxLines = 1,
                            modifier = Modifier
                                .continuousClip(8.dp)
                                .background(NexioTheme.colorScheme.tertiaryContainer)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            if (tags.isNotEmpty()) {
                item(key = "tags") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        NexioText(
                            text = t(R.string.article_tags),
                            style = NexioTheme.textStyles.footnote2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            tags.forEach { tag ->
                                val manga = MangaTags.isManga(tag)
                                NexioText(
                                    text = "#$tag",
                                    style = NexioTheme.textStyles.footnote1,
                                    color = if (manga) {
                                        NexioTheme.colorScheme.primary
                                    } else {
                                        NexioTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    modifier = Modifier
                                        .continuousClip(10.dp)
                                        .background(
                                            if (manga) {
                                                NexioTheme.colorScheme.tertiaryContainer
                                            } else {
                                                NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                            },
                                        )
                                        .clickable { onOpenTag(tag) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
            if (!loading && nodes.isEmpty()) {
                item(key = "failed") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        NexioText(
                            text = t(R.string.couldnt_load_article_try_again),
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                        NexioText(
                            text = t(R.string.open_in_browser),
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.primary,
                            modifier = Modifier
                                .continuousClip(10.dp)
                                .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .clickable { com.nexio.pixiv.data.ExternalOpen.open(context, url) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            itemsIndexed(nodes, key = { index, node -> "$index-${nodeKey(node)}" }) { _, node ->
                when (node) {
                    is ArticleNode.Heading -> NexioText(
                        text = node.text,
                        style = if (node.level <= 2) {
                            NexioTheme.textStyles.headline2
                        } else {
                            NexioTheme.textStyles.body1
                        },
                        modifier = Modifier.padding(top = 8.dp),
                    )

                    is ArticleNode.Text -> NexioText(
                        text = node.text,
                        style = NexioTheme.textStyles.body2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )

                    is ArticleNode.Quote -> Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .continuousClip(10.dp)
                            .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .padding(12.dp),
                    ) {
                        NexioText(
                            text = node.text,
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    is ArticleNode.Bullet -> Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        NexioText(
                            text = "·",
                            style = NexioTheme.textStyles.body2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                        NexioText(
                            text = node.text,
                            style = NexioTheme.textStyles.body2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    is ArticleNode.Image -> AsyncImage(
                        model = node.url,
                        contentDescription = null,
                        // 按图片自身比例铺满整行，太高就封顶，不裁画面
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 560.dp)
                            .continuousClip(14.dp),
                    )

                    is ArticleNode.Link -> {
                        val isIllust = com.nexio.pixiv.data.PixivLink.parse(node.url)
                        val morphBounds = rememberMorphSourceBounds(12f)
                        val morphIllustId = (isIllust as? com.nexio.pixiv.data.PixivLink.Artwork)?.id ?: 0L
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .hiddenWhileMorphSource(morphIllustId)
                                .morphSourceBounds(morphBounds)
                                .continuousClip(12.dp)
                                .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                .clickable {
                                    if (isIllust is com.nexio.pixiv.data.PixivLink.Artwork) {
                                        morphBounds.register(isIllust.id)
                                        onOpenIllust(isIllust.id)
                                    } else {
                                        onOpenLink(node.url)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            NexioText(
                                text = node.text,
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = NexioIcons.ChevronForward,
                                contentDescription = null,
                                tint = NexioTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
            if (nodes.isNotEmpty()) {
                item(key = "source") {
                    Box(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        NexioText(
                            text = t(R.string.source_pixivision),
                            style = NexioTheme.textStyles.footnote2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable {
                                com.nexio.pixiv.data.ExternalOpen.open(context.applicationContext, url)
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun nodeKey(node: ArticleNode): String = when (node) {
    is ArticleNode.Heading -> "h-${node.level}-${node.text.take(12)}"
    is ArticleNode.Text -> "t-${node.text.take(12)}"
    is ArticleNode.Quote -> "q-${node.text.take(12)}"
    is ArticleNode.Bullet -> "b-${node.text.take(12)}"
    is ArticleNode.Image -> "i-${node.url.takeLast(24)}"
    is ArticleNode.Link -> "l-${node.url}"
}
