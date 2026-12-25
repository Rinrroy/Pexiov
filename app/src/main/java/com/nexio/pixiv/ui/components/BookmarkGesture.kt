package com.nexio.pixiv.ui.components

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust

/** 同一个手势识别器处理轻点和长按，长按松手不会再切换本地星标。 */
@Composable
internal fun Modifier.bookmarkGesture(store: FavoritesStore, work: Illust): Modifier = combinedClickable(
    interactionSource = remember { MutableInteractionSource() },
    indication = null,
    role = Role.Button,
    onLongClickLabel = t("选择公开或私密，编辑收藏标签"),
    hapticFeedbackEnabled = AppSettings.haptic,
    onLongClick = { store.edit(work) },
    onClick = { store.quickBookmark(work) },
)
