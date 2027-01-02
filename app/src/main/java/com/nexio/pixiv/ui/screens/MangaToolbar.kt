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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.nexio.pixiv.R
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
        !ready -> t(R.string.loading_translation)
        !available -> t(R.string.translation_cache_error)
        translating -> "${t(R.string.translating)} ${progress.done}/${progress.lines.size}"
        issue != null -> issue.label
        line != null && rendering -> t(R.string.loading_translation)
        line != null && plan == null -> t(R.string.could_not_place_text_showing)
        line != null && plan?.incomplete == true -> t(R.string.some_text_left_unchanged)
        line == "[]" -> t(R.string.no_dialogue_found)
        line != null -> t(R.string.typeset)
        !AiSettings.isReady() -> t(R.string.not_set_up)
        else -> t(R.string.pending_translation)
    }
    Column(
        modifier = modifier.navigationBarsPadding().padding(12.dp).fillMaxWidth()
            .background(Color.Black.copy(alpha = .8f), ContinuousRoundedRectangle(18.dp))
            .padding(start = 12.dp, end = 12.dp, top = 10.dp),
    ) {
        val engine = AiSettings.localModel?.let { " · ${it.label}" }.orEmpty()
        Text("${current + 1}/${progress.lines.size}$engine   ·   $status", color = Color.White, fontSize = 13.sp)
        if (!saved) Text(t(R.string.couldnt_save_progress_may_need), color = Color.LightGray, fontSize = 12.sp)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            MangaAction(t(R.string.view_original_image), onOriginal)
            if (translating) {
                MangaAction(t(R.string.cancel_translation), onCancel)
            } else {
                if (available && AiSettings.isReady()) {
                    if (line != null && plan?.incomplete == true) MangaAction(t(R.string.fill_gaps), onRepair)
                    val button = when {
                        issue != null -> R.string.retry_this_page
                        line != null -> R.string.retranslate_page
                        else -> R.string.translate_this_page
                    }
                    MangaAction(t(button)) { onTranslate(current) }
                    if (!progress.complete && progress.lines.size > 1) MangaAction(t(R.string.translate_all_pages)) { onTranslate(null) }
                }
                MangaAction(t(R.string.switch_engine), onOpenAi)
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
