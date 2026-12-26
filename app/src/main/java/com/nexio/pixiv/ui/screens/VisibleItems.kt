package com.nexio.pixiv.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.Novel

@Composable
internal fun rememberVisibleWorks(works: List<Illust>): List<Illust> =
    remember(works, MuteStore.version, AppSettings.r18Enabled, AppSettings.r18gEnabled, AppSettings.showAi) {
        ContentFilter.visible(works)
    }

/** 推荐、动态、作者页的小说只按本地屏蔽过滤。作者页按主页 ID 判断，搜索仍走完整的内容过滤。 */
@Composable
internal fun rememberUnmutedNovels(novels: List<Novel>, authorId: Long? = null): List<Novel> =
    remember(novels, MuteStore.version, authorId) {
        val rules = MuteStore.activeRules ?: return@remember novels
        novels.filterNot {
            rules.hidden(it.id, authorId ?: it.userId, it.tags, novel = true)
        }
    }
