package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.MangaPlan
import com.nexio.pixiv.data.TranslationProgress

@Composable
internal fun MangaToolbar(
    current: Int,
    progress: TranslationProgress,
    ready: Boolean,
    available: Boolean,
    translating: Boolean,
    saved: Boolean,
    plan: MangaPlan?,
    rendering: Boolean,
    onRepair: () -> Unit,
    onTranslate: (Int?) -> Unit,
    onCancel: () -> Unit,
    onOriginal: () -> Unit,
    onOpenAi: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val line = progress.lines.getOrNull(current)
    val issue = progress.issues[current]
    val status = when {
        !ready -> t("读取译文中…")
        !available -> t("译文缓存没读出来，还能接着看原文喵")
        translating -> "${t("翻译中")} ${progress.done}/${progress.lines.size}"
        issue != null -> t(issue.label)
        line != null && rendering -> t("读取译文中…")
        line != null && plan == null -> t("嵌字失败，已保留原图")
        line != null && plan?.incomplete == true -> t("部分文字保留原图")
        line == "[]" -> t("未检测到对白")
        line != null -> t("已嵌字")
        !AiSettings.isReady() -> t("未配置")
        else -> t("待译")
    }
    Column(
        modifier = modifier.navigationBarsPadding().padding(12.dp).fillMaxWidth()
            .background(Color.Black.copy(alpha = .8f), RoundedCornerShape(18.dp))
            .padding(start = 12.dp, end = 12.dp, top = 10.dp),
    ) {
        Text("${current + 1}/${progress.lines.size}   ·   $status", color = Color.White, fontSize = 13.sp)
        if (!saved) Text(t("本次进度写入失败，离开后可能需要重译"), color = Color.LightGray, fontSize = 12.sp)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            MangaAction(t("看原图"), onOriginal)
            if (translating) {
                MangaAction(t("取消翻译"), onCancel)
            } else {
                if (available && AiSettings.isReady()) {
                    if (line != null && plan?.incomplete == true) MangaAction(t("补译漏字"), onRepair)
                    val button = when {
                        issue != null -> "重试此页"
                        line != null -> "重译此页"
                        else -> "翻译此页"
                    }
                    MangaAction(t(button)) { onTranslate(current) }
                    if (!progress.complete && progress.lines.size > 1) MangaAction(t("翻译全部页")) { onTranslate(null) }
                }
                MangaAction(t("切换引擎"), onOpenAi)
            }
        }
    }
}

@Composable
private fun MangaAction(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = Color(0xFFA8D2FF),
        fontSize = 13.sp,
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 13.dp),
    )
}
