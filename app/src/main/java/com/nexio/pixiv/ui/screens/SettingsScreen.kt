package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.bottomBarContentPadding

/**
 * 我的：账号信息与登录入口；设备偏好都挪到二级页 [SettingsPage]。
 */
@Composable
fun SettingsScreen(
    backdrop: GlassBackdrop,
    scrollBehavior: SharedScrollBehavior,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onSyncFavorites: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    var confirmLogout by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val bottomPadding = bottomBarContentPadding()

    Column(
        modifier = modifier
            .fillMaxSize()
            .scrollEdge(scrollState, scrollBehavior)
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp)
            .padding(top = topBarContentTopPadding(scrollBehavior), bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SettingsGroup(title = "账号") {
            if (AuthManager.isLoggedIn) {
                ArrowPreference(
                    title = AuthManager.userName.ifEmpty { "已登录" },
                    summary = "打开 pixiv 账号主页 · R18 已解锁",
                    onClick = {
                        if (AuthManager.userId != 0L) {
                            uriHandler.openUri("https://www.pixiv.net/users/${AuthManager.userId}")
                        }
                    },
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = "同步账号收藏",
                    summary = "把账号公开收藏合并进本地星标",
                    onClick = onSyncFavorites,
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                )
                ArrowPreference(
                    title = "退出登录",
                    onClick = { confirmLogout = true },
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            } else {
                ArrowPreference(
                    title = "登录 pixiv",
                    summary = "同步收藏 · 解锁 R18 排行",
                    onClick = onLogin,
                    modifier = Modifier.preferenceClip(RowPosition.Single),
                )
            }
        }
        SettingsGroup(title = "设置") {
            ArrowPreference(
                title = "外观 · 数据 · AI · 关于",
                summary = "材质、缓存、翻译设置与版本信息",
                onClick = onOpenSettings,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            ArrowPreference(
                title = "关于 Pexiov",
                summary = "v${com.nexio.pixiv.BuildConfig.VERSION_NAME}",
                onClick = onOpenAbout,
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
    }

    OverlayDialog(
        show = confirmLogout,
        title = "退出登录？",
        summary = "本地星标会保留，账号同步与 R18 排行将不可用",
        liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
        onDismissRequest = { confirmLogout = false },
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlatTextButton(
                text = "取消",
                onClick = { confirmLogout = false },
                modifier = Modifier.weight(1f),
            )
            FlatTextButton(
                text = "退出",
                onClick = {
                    confirmLogout = false
                    onLogout()
                },
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}
