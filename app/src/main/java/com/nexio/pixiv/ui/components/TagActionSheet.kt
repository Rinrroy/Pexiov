package com.nexio.pixiv.ui.components

import android.content.ClipData
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.overlaydialog.LocalOverlayDialogBackdrop
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.MuteEntry
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.TagFavorites
import com.nexio.pixiv.ui.PexiovIcons
import kotlinx.coroutines.launch

/**
 * 标签长按二级菜单：屏蔽标签 / 收藏标签 / 复制标签。
 *
 * 屏蔽和收藏都是本地开关，点一下立即生效并关闭面板；复制把 `#标签` 写进剪贴板并提示。
 */
@Composable
fun TagActionSheet(tag: String, onDismiss: () -> Unit) {
    val entry = MuteEntry.tag(tag) ?: return
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val favorites = remember(context) { TagFavorites.get(context) }
    val scope = rememberCoroutineScope()
    val colors = NexioTheme.colorScheme
    var showing by remember(tag) { mutableStateOf(true) }
    // 读一下版本号：在屏蔽管理里改过之后这里要跟着刷新
    val muteVersion = MuteStore.version
    val muted = remember(entry, muteVersion) { MuteStore.contains(entry) }
    val favorited = favorites.contains(tag)
    OverlayDialog(
        show = showing,
        title = "#$tag",
        renderInRootScaffold = false,
        liquidGlassBackdrop = LocalOverlayDialogBackdrop.current,
        onDismissRequest = { showing = false },
        onDismissFinished = onDismiss,
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TagMenuRow(
                icon = PexiovIcons.Mutes,
                label = t(if (muted) R.string.tag_unmute else R.string.tag_mute),
            ) {
                MuteStore.setMuted(entry, !muted)
                showing = false
            }
            TagMenuRow(
                icon = if (favorited) PexiovIcons.HeartFilled else PexiovIcons.Heart,
                label = t(if (favorited) R.string.tag_unfavorite else R.string.bookmark_tags),
                tint = if (favorited) Color(0xFFE5484D) else null,
            ) {
                favorites.toggle(tag)
                showing = false
            }
            TagMenuRow(icon = PexiovIcons.Write, label = t(R.string.copy)) {
                scope.launch {
                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("tag", "#$tag")))
                    Toast.makeText(context.applicationContext, t(R.string.tag_copied), Toast.LENGTH_SHORT).show()
                }
                showing = false
            }
            val hint = colors.onSurfaceVariant
            NexioText(
                text = t(R.string.tag_mute_local_hint),
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp),
                style = NexioTheme.textStyles.footnote2,
                color = hint,
            )
        }
    }
}

@Composable
private fun TagMenuRow(
    icon: ImageVector,
    label: String,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    val colors = NexioTheme.colorScheme
    val iconTint = tint ?: colors.onSurfaceVariant
    Row(
        modifier = Modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, Modifier.size(19.dp), tint = iconTint)
        NexioText(text = label, style = NexioTheme.textStyles.body2, color = colors.onSurface)
    }
}
