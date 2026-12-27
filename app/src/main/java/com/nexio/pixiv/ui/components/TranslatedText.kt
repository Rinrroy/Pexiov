package com.nexio.pixiv.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.TagAbstractTranslation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 简介类短文本的翻译状态（插画简介、小说简介、画师留言共用）。
 *
 * 译文来源：[official] 官方译文优先，其次谷歌翻译（见 TextTranslate）；缓存复用
 * [TagAbstractTranslation]（按「语言 + 原文」摘要存），原文变了自然失效，失败不缓存。
 */
@Stable
class TranslatedText internal constructor(
    internal val original: String,
    initial: String?,
    internal val official: String = "",
) {
    var translated by mutableStateOf(initial)
        private set
    var loading by mutableStateOf(false)
        private set
    var showingTranslation by mutableStateOf(false)
        private set

    val hasTranslation: Boolean get() = !translated.isNullOrBlank()

    /** 当前该显示的文字：看译文时给译文，否则原文。 */
    val text: String get() = if (showingTranslation) translated ?: original else original

    internal fun apply(result: String) {
        translated = result
        showingTranslation = true
    }

    internal fun setLoading(value: Boolean) {
        loading = value
    }

    internal fun toggle() {
        showingTranslation = !showingTranslation
    }
}

/**
 * 给一段简介建一个翻译状态：已缓存的直接可用，有官方译文（[official]）也直接备好，
 * 不自动发起网络请求。
 */
@Composable
fun rememberTranslatedText(text: String, official: String = ""): TranslatedText {
    val context = LocalContext.current
    val language = AiSettings.resolvedTargetLang
    val ready = official.trim().takeIf { it.isNotEmpty() && it != text }.orEmpty()
    return remember(text, official, language) {
        TranslatedText(text, TagAbstractTranslation.cached(context, text, language) ?: ready.takeIf { it.isNotEmpty() }, ready)
    }
}

/**
 * 翻译小胶囊：未翻显示「翻译」，翻好显示「看译文 / 看原文」，翻译中显示「翻译中…」。
 * 点了先看官方译文，没有就谷歌翻译；不需要先配置 AI 引擎。
 */
@Composable
fun TranslatePill(
    state: TranslatedText,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = NexioTheme.colorScheme
    val language = AiSettings.resolvedTargetLang
    val label = when {
        state.loading -> t(R.string.translating) + "…"
        state.hasTranslation -> if (state.showingTranslation) t(R.string.view_original_text) else t(R.string.translation)
        else -> t(R.string.translate)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(scheme.primary.copy(alpha = 0.10f))
            .clickable {
                when {
                    state.loading -> Unit
                    state.hasTranslation -> state.toggle()
                    else -> scope.launch {
                        state.setLoading(true)
                        try {
                            val result = TagAbstractTranslation.translate(
                                context,
                                state.original,
                                language,
                                state.official,
                            )
                            if (result.isNullOrBlank()) {
                                Toast.makeText(
                                    context,
                                    t(R.string.translation_failed),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            } else {
                                state.apply(result)
                            }
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (_: Exception) {
                            Toast.makeText(
                                context,
                                t(R.string.translation_failed),
                                Toast.LENGTH_SHORT,
                            ).show()
                        } finally {
                            state.setLoading(false)
                        }
                    }
                }
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        NexioText(
            text = label,
            style = NexioTheme.textStyles.footnote1,
            color = scheme.primary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}
