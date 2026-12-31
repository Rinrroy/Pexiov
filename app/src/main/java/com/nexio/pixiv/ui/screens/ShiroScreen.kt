package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.scrollEdge

/** 署名页：白（しろ / Shiro）。 */
private const val ARTWORK_ID = 143296095L

@Composable
fun ShiroScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // 本地兜底图在 IO 线程异步解码，避免进入页面组合帧在主线程同步读 assets + PNG 解码。
    val bundledState = androidx.compose.runtime.produceState<ImageBitmap?>(initialValue = null, context) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                context.assets.open("shiro.png").use { stream ->
                    android.graphics.BitmapFactory.decodeStream(stream)?.asImageBitmap()
                }
            }.getOrNull()
        }
    }
    val bundled: ImageBitmap? = bundledState.value
    // 线上那张图按作品 id 取，取不到才退回本地资源
    var artUrl by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val repository = PixivRepository()
        val illust = runCatching { repository.illustDetail(ARTWORK_ID) }.getOrNull()
        artUrl = illust?.pageUrl(0)?.ifBlank { illust.thumbUrl }.orEmpty()
    }
    val listState = remember { LazyListState() }

    NexioSubPage(
        title = t(R.string.shiro),
        onBack = onBack,
        modifier = modifier,
        recordKey = artUrl.isNotEmpty() || bundled != null,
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
                bottom = SubPageBottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "art") {
                if (artUrl.isNotEmpty()) {
                    AsyncImage(
                        model = artUrl,
                        contentDescription = null,
                        // 按图片自身比例铺满整行，不额外占高
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .continuousClip(18.dp),
                    )
                } else if (bundled != null) {
                    Image(
                        bitmap = bundled,
                        contentDescription = null,
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .continuousClip(18.dp),
                    )
                }
            }
            item(key = "line") {
                NexioText(
                    text = t(R.string.shiro_likes_too),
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
