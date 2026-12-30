package com.nexio.pixiv.ui.components

import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.haooz.nexioui.overlaydialog.LocalOverlayDialogBackdrop
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.screens.openBookmarkEditor

/** 同一个手势识别器处理轻点和长按，长按松手不会再切换本地星标。 */
@Composable
internal fun Modifier.bookmarkGesture(store: FavoritesStore, work: Illust): Modifier {
    // 入口可能在任意页面，带出当前页面的采样层给收藏编辑弹窗做柔光玻璃。
    val backdrop = LocalOverlayDialogBackdrop.current
    return combinedClickable(
        interactionSource = null,
        indication = null,
        role = Role.Button,
        onLongClickLabel = t(R.string.bookmark_edit_hint),
        hapticFeedbackEnabled = AppSettings.haptic,
        onLongClick = { openBookmarkEditor(store, work, backdrop) },
        onClick = { store.quickBookmark(work) },
    )
}
