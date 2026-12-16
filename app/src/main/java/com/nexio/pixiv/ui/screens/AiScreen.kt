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
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.anim.folmeSpring
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.switchpreference.SwitchPreference
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textfield.TextField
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

/** 淡入淡出与展开收起统一走库里的 folme 弹簧（阻尼 1.0、响应 0.3s）。 */
private val FadeSpring = folmeSpring<Float>(damping = 1.0f, response = 0.3f)
private val SizeSpring = folmeSpring<IntSize>(damping = 1.0f, response = 0.3f)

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
    /** Key 默认掩码显示，点「显示」才可编辑（NexioUI TextField 没有 transformation 参数）。 */
    var showKey by remember { mutableStateOf(false) }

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
                            // 用 NexioUI 的 SwitchPreference：COUI 手感（44/48dp 轨道、跟手拖拽、甩动吸附、thumb 拉伸），
                            // 整行可点，与设置页同款。别再拿 Material3 的方轨道开关凑数。
                            SwitchPreference(
                                checked = enabled,
                                onCheckedChange = { enabled = it },
                                title = "启用 AI 翻译",
                                summary = "小说页可整篇翻译；Key 只存本机",
                                insideMargin = PaddingValues(0.dp),
                            )

                            TextField(
                                value = endpoint,
                                onValueChange = { endpoint = it },
                                label = "接口地址",
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            NexioText(
                                text = "填 base（如 http://host:port/v1）即可，会自动补 /chat/completions",
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                            TextField(
                                value = if (showKey) {
                                    apiKey
                                } else {
                                    "•".repeat(apiKey.length.coerceAtMost(24))
                                },
                                onValueChange = { if (showKey) apiKey = it },
                                readOnly = !showKey,
                                label = "API Key",
                                singleLine = true,
                                trailingIcon = {
                                    NexioText(
                                        text = if (showKey) "隐藏" else "显示",
                                        style = NexioTheme.textStyles.footnote1,
                                        color = NexioTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clickable { showKey = !showKey }
                                            .padding(horizontal = 4.dp),
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TextField(
                                    value = model,
                                    onValueChange = { model = it },
                                    label = "模型",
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

                            // 展开/淡入统一用 NexioUI 的 folme 弹簧（阻尼 1.0 / 响应 0.3s），与库内顶栏同一手感
                            AnimatedVisibility(
                                visible = showModels && models.isNotEmpty(),
                                enter = fadeIn(FadeSpring) + expandVertically(SizeSpring),
                                exit = fadeOut(FadeSpring) + shrinkVertically(SizeSpring),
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

                            TextField(
                                value = targetLang,
                                onValueChange = { targetLang = it },
                                label = "目标语言",
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            SwitchPreference(
                                checked = noThinking,
                                onCheckedChange = { noThinking = it },
                                title = "不思考（更快）",
                                summary = "给推理模型带 enable_thinking=false，只输出译文",
                                insideMargin = PaddingValues(0.dp),
                            )
                        }
                    }
                }

                message?.let { text ->
                    item {
                        AnimatedVisibility(visible = true, enter = fadeIn(FadeSpring)) {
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
