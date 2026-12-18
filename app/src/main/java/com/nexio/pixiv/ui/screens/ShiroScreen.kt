package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.ui.components.NexioSubPage

/** 隐藏页：白（しろ / Shiro）。 */
private const val ARTWORK_ID = 143296095L

@Composable
fun ShiroScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val bundled: ImageBitmap? = remember {
        runCatching {
            context.assets.open("shiro.png").use { stream ->
                android.graphics.BitmapFactory.decodeStream(stream)?.asImageBitmap()
            }
        }.getOrNull()
    }
    // 线上那张图按作品 id 取，取不到才退回本地资源
    var artUrl by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val repository = PixivRepository()
        val illust = runCatching { repository.illustDetail(ARTWORK_ID) }.getOrNull()
        artUrl = illust?.pageUrl(0)?.ifBlank { illust.thumbUrl }.orEmpty()
    }
    val listState = remember { LazyListState() }

    NexioSubPage(
        title = "白",
        onBack = onBack,
        modifier = modifier,
        recordKey = artUrl.isNotEmpty() || bundled != null,
    ) { scrollBehavior, _ ->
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
                top = topBarContentTopPadding(scrollBehavior),
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "art") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 1400.dp)
                        .continuousClip(18.dp)
                        .background(Color(0xFFFFF3FB)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (artUrl.isNotEmpty()) {
                        AsyncImage(
                            model = artUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (bundled != null) {
                        Image(
                            bitmap = bundled,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            NexioText(text = "白", style = NexioTheme.textStyles.headline1)
                            NexioText(
                                text = "しろ / Shiro",
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item(key = "name") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    NexioText(text = "白", style = NexioTheme.textStyles.headline1)
                    NexioText(
                        text = "しろ / Shiro",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item(key = "line") {
                NexioText(
                    text = I18n.t("白也喜欢你哟！"),
                    style = NexioTheme.textStyles.body1,
                    textAlign = TextAlign.Start,
                    modifier = Modifier
                        .fillMaxWidth()
                        .continuousClip(12.dp)
                        .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .padding(14.dp),
                )
            }
        }
    }
}
