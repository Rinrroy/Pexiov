package com.nexio.pixiv.data

import androidx.annotation.StringRes
import com.nexio.pixiv.R
import java.util.Locale

// 下载队列历史上保存简体中文错误和目录名。维持磁盘格式，在展示时按当前语言解析。
private val downloadResources by lazy { I18n.resourcesFor(Locale.SIMPLIFIED_CHINESE) }

internal fun downloadKey(@StringRes id: Int): String = downloadResources.getString(id)

private val downloadLabels by lazy {
    listOf(
        R.string.couldnt_connect_image_server,
        R.string.connection_timed_out,
        R.string.download_interrupted,
        R.string.couldnt_save_image,
        R.string.gallery_create_failed,
        R.string.ugoira_has_no_usable_frames,
        R.string.ugoira_frame_size,
        R.string.ugoira_encoding_empty,
        R.string.couldnt_write_gallery,
        R.string.gallery_write_incomplete,
        R.string.gallery_publish_failed,
        R.string.no_original_image_url_available,
        R.string.empty_response,
        R.string.paused,
        R.string.couldnt_read_gallery,
        R.string.couldnt_remove_partial_image,
        R.string.incomplete_image,
        R.string.server_didnt_return_image,
        R.string.illustration,
        R.string.manga,
        R.string.ugoira,
        R.string.novel,
    ).associateBy(::downloadKey)
}

internal fun downloadLabel(stored: String): String = downloadLabels[stored]?.let { I18n.t(it) } ?: stored
