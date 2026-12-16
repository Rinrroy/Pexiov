package com.nexio.pixiv.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.AiTranslator
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import kotlinx.coroutines.launch

/**
 * AI 翻译设置（二级页，结构与小说 / 画师页同构）：
 * 开关 + 接口地址 / API Key / 模型 / 目标语言，填完 Key 可以「获取模型」拉 `/models` 手动选。
 */
@Composable
fun AiScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(AiSettings.enabled) }
    var endpoint by remember { mutableStateOf(AiSettings.endpoint) }
    var apiKey by remember { mutableStateOf(AiSettings.apiKey) }
    var model by remember { mutableStateOf(AiSettings.model) }
    var targetLang by remember { mutableStateOf(AiSettings.targetLang) }
    var noThinking by remember { mutableStateOf(AiSettings.noThinking) }

    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var fetching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var showModels by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val resampleEpoch = remember { mutableIntStateOf(0) }
    LaunchedEffect(listState.isScrollInProgress) { resampleEpoch.intValue++ }

    DetailPageBackdrop(
        modifier = modifier,
        recordKey = remember(showModels, models.size) { listOf(showModels, models.size) },
        content = { scrollBehavior, _ ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdge(listState, scrollBehavior)
                    .collapsibleTopInset(scrollBehavior)
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(
                    top = topBarContentTopPadding(scrollBehavior),
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    NexioText(
                                        text = "启用 AI 翻译",
                                        style = NexioTheme.textStyles.body1,
                                    )
                                    NexioText(
                                        text = "小说页可整篇翻译；Key 只存本机",
                                        style = NexioTheme.textStyles.footnote2,
                                        color = NexioTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = enabled,
                                    onCheckedChange = { enabled = it },
                                    colors = switchColors(),
                                )
                            }

                            OutlinedTextField(
                                value = endpoint,
                                onValueChange = { endpoint = it },
                                label = { Text("接口地址（base 或完整 /chat/completions，支持 http）") },
                                colors = fieldColors(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = apiKey,
                                onValueChange = { apiKey = it },
                                label = { Text("API Key") },
                                colors = fieldColors(),
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedTextField(
                                    value = model,
                                    onValueChange = { model = it },
                                    label = { Text("模型（别把 Key 粘这里）") },
                                    colors = fieldColors(),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                FlatTextButton(
                                    text = if (fetching) "获取中…" else "获取模型",
                                    enabled = !fetching,
                                    onClick = {
                                        if (apiKey.isBlank()) {
                                            message = "先填 API Key"
                                            return@FlatTextButton
                                        }
                                        fetching = true
                                        message = null
                                        // 让接口地址与 Key 立即生效，避免用旧配置去请求
                                        AiSettings.update(endpoint = endpoint, apiKey = apiKey)
                                        scope.launch {
                                            val result = AiTranslator.fetchModels()
                                            fetching = false
                                            if (result.isSuccess) {
                                                models = result.getOrDefault(emptyList())
                                                showModels = models.isNotEmpty()
                                                message = if (models.isEmpty()) "接口没有返回模型" else null
                                            } else {
                                                message = "获取失败：${result.exceptionOrNull()?.message}"
                                            }
                                        }
                                    },
                                )
                            }

                            AnimatedVisibility(
                                visible = showModels && models.isNotEmpty(),
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically(),
                            ) {
                                NexioText(
                                    text = "点一个填进去（共 ${models.size} 个）",
                                    style = NexioTheme.textStyles.footnote2,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                )
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    models.take(40).forEach { name ->
                                        NexioText(
                                            text = name,
                                            style = NexioTheme.textStyles.footnote1,
                                            color = if (name == model) {
                                                NexioTheme.colorScheme.primary
                                            } else {
                                                NexioTheme.colorScheme.onSurface
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    model = name
                                                    showModels = false
                                                }
                                                .padding(vertical = 6.dp),
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = targetLang,
                                onValueChange = { targetLang = it },
                                label = { Text("目标语言") },
                                colors = fieldColors(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    NexioText(
                                        text = "不思考（更快）",
                                        style = NexioTheme.textStyles.body1,
                                    )
                                    NexioText(
                                        text = "给推理模型带 enable_thinking=false，只输出译文",
                                        style = NexioTheme.textStyles.footnote2,
                                        color = NexioTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = noThinking,
                                    onCheckedChange = { noThinking = it },
                                    colors = switchColors(),
                                )
                            }
                        }
                    }
                }

                message?.let { text ->
                    item {
                        AnimatedVisibility(visible = true, enter = fadeIn()) {
                            NexioText(
                                text = text,
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FlatTextButton(
                            text = "保存",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                AiSettings.update(
                                    enabled = enabled,
                                    endpoint = endpoint,
                                    apiKey = apiKey,
                                    model = model,
                                    targetLang = targetLang,
                                    noThinking = noThinking,
                                )
                                message = "已保存"
                            },
                        )
                        FlatTextButton(
                            text = "测试一下",
                            onClick = {
                                AiSettings.update(
                                    enabled = true,
                                    endpoint = endpoint,
                                    apiKey = apiKey,
                                    model = model,
                                    targetLang = targetLang,
                                    noThinking = noThinking,
                                )
                                message = "测试中…"
                                scope.launch {
                                    val result = AiTranslator.translateNovel("こんにちは、世界。")
                                    message = if (result.isSuccess) {
                                        "连通正常：${result.getOrNull()?.take(60)}"
                                    } else {
                                        "失败：${result.exceptionOrNull()?.message}"
                                    }
                                }
                            },
                        )
                    }
                }

                item {
                    NexioText(
                        text = "说明：走 OpenAI 兼容的 /chat/completions；接口地址填 base（如 http://host:port/v1）即可，会自动补全。",
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
            }
        },
        overlay = { scrollBehavior, backdrop ->
            val material = rememberTopBarMaterialState(scrollBehavior)
            val blurAlpha = material.alpha()
            ProgressiveBlurTopBar(
                backdrop = backdrop,
                height = documentTopBarBlurHeight(),
                tintIntensity = 0.12f,
                blurAlpha = blurAlpha,
                maskAlpha = { blurAlpha },
                resampleKey = resampleEpoch.intValue,
                sampleTrack = {
                    scrollBehavior.state.heightOffset + scrollBehavior.edge.scrolledPx +
                        scrollBehavior.edge.overScrollPx
                },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                CollapsibleTopAppBar(
                    title = "AI 翻译",
                    largeTitle = "AI 翻译",
                    showLargeTitle = false,
                    titleModifier = Modifier.padding(horizontal = 56.dp),
                    scrollBehavior = scrollBehavior,
                    materialState = material,
                    startAction = { backdropAlpha, shadowAlpha ->
                        IconButton(
                            onClick = onBack,
                            backdrop = backdrop,
                            icon = NexioIcons.ChevronBackward,
                            contentDescription = "返回",
                            performHapticFeedback = false,
                            iconSize = 25.dp,
                            iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    },
                )
            }
        },
    )
}

/** 开关配色跟随应用主题（Material 默认的紫色和整体不搭）。 */
@Composable
private fun switchColors() = androidx.compose.material3.SwitchDefaults.colors(
    checkedThumbColor = NexioTheme.colorScheme.onPrimary,
    checkedTrackColor = NexioTheme.colorScheme.primary,
    checkedBorderColor = NexioTheme.colorScheme.primary,
)

/** 输入框聚焦态跟着主题走，避免出现 Material 默认色。 */
@Composable
private fun fieldColors() = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
    focusedBorderColor = NexioTheme.colorScheme.primary,
    focusedLabelColor = NexioTheme.colorScheme.primary,
    cursorColor = NexioTheme.colorScheme.primary,
)
