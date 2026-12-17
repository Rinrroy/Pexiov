package com.nexio.pixiv.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.anim.folmeSpring
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Check
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.Hide
import com.haooz.nexioui.icon.extended.Show
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.nativetextfield.NativeTextField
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
import com.haooz.softglass.shape.continuousBackground
import com.haooz.softglass.shape.continuousBorder
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.AiTranslator
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import kotlinx.coroutines.launch

/** 淡入淡出与展开收起统一走库里的 folme 弹簧（阻尼 1.0、响应 0.3s）。 */
private val FadeSpring = folmeSpring<Float>(damping = 1.0f, response = 0.3f)
private val SizeSpring = folmeSpring<IntSize>(damping = 1.0f, response = 0.3f)

/** 目标语言候选：翻译大多从日文出发，给几个常用档。 */
private val TargetLangs = listOf("简体中文", "繁體中文", "English", "日本語")

/**
 * AI 翻译设置（二级页）：大标题 + 「配置 / 模型」分段，配置项按组落到卡片里。
 *
 * 全部用 NexioUI 控件：分段控件、输入框、开关偏好、下拉；
 * 页内玻璃控件统一采样一个空录 backdrop（采到纯色 = 实色观感），
 * 不能采内容层，否则录制子树里画玻璃会 RenderThread 递归。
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
    /** 0 = 配置，1 = 模型。 */
    var tab by remember { mutableIntStateOf(0) }
    /** 目标语言列表是否展开（行内展开，不走玻璃下拉）。 */
    var langExpanded by remember { mutableStateOf(false) }

    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var fetching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var showModels by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val resampleEpoch = remember { mutableIntStateOf(0) }
    LaunchedEffect(listState.isScrollInProgress) { resampleEpoch.intValue++ }

    fun persist() {
        AiSettings.update(
            enabled = enabled,
            endpoint = endpoint,
            apiKey = apiKey,
            model = model,
            targetLang = targetLang,
            noThinking = noThinking,
        )
    }

    DetailPageBackdrop(
        modifier = modifier,
        recordKey = remember(tab, showModels, models.size, langExpanded) { listOf(tab, showModels, models.size, langExpanded) },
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
                    // 自己画的两档胶囊：不采样任何 backdrop，所以不会在外面浮一层白罩
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 4.dp)
                            .continuousClip(20.dp)
                            .background(NexioTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                            .padding(4.dp),
                    ) {
                        listOf("配置", "模型").forEachIndexed { index, label ->
                            val selected = tab == index
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .continuousClip(16.dp)
                                    .background(
                                        if (selected) {
                                            NexioTheme.colorScheme.surface
                                        } else {
                                            Color.Transparent
                                        },
                                    )
                                    .clickable { tab = index }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                NexioText(
                                    text = label,
                                    style = NexioTheme.textStyles.body2,
                                    color = if (selected) {
                                        NexioTheme.colorScheme.onSurface
                                    } else {
                                        NexioTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    }
                }

                if (tab == 0) {
                    item {
                        SettingsGroup(title = "连接配置") {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                TextField(
                                    value = endpoint,
                                    onValueChange = { endpoint = it },
                                    label = "Base URL",
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                NexioText(
                                    text = "POST ${AiSettings.chatUrl()}",
                                    style = NexioTheme.textStyles.footnote2,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                    // 和输入框里的文字同一条左基线（输入框自身有 16dp 内边距）
                                    modifier = Modifier.padding(start = 16.dp),
                                )
                                // NexioUI TextField 没有密码掩码参数，之前拿 readOnly 硬糊了一串圆点，
                                // 结果整个输入框点不进去、也没法改。改用库里的 NativeTextField：
                                // 原生 EditText 支持 PasswordTransformationMethod，随时可点可编辑，
                                // 小眼睛只切 password 开关。
                                ApiKeyField(
                                    value = apiKey,
                                    onValueChange = { apiKey = it },
                                    visible = showKey,
                                    onToggleVisible = { showKey = !showKey },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    FlatTextButton(
                                        text = "测试连接",
                                        onClick = {
                                            persist()
                                            message = "测试中…"
                                            scope.launch {
                                                val result = AiTranslator.translateNovel("こんにちは、世界。")
                                                message = if (result.isSuccess) {
                                                    "连通正常：${result.getOrNull()?.joinToString(" ").orEmpty().take(60)}"
                                                } else {
                                                    "失败：${result.exceptionOrNull()?.message}"
                                                }
                                            }
                                        },
                                    )
                                    FlatTextButton(
                                        text = "保存",
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                        onClick = {
                                            persist()
                                            message = "已保存"
                                        },
                                    )
                                }
                            }
                        }
                    }

                    item {
                        SettingsGroup(title = "设置") {
                            SwitchPreference(
                                checked = enabled,
                                onCheckedChange = { enabled = it },
                                title = "启用",
                                summary = "小说页可整篇翻译；Key 只存本机",
                                modifier = Modifier.preferenceClip(RowPosition.First),
                            )
                            SwitchPreference(
                                checked = noThinking,
                                onCheckedChange = { noThinking = it },
                                title = "不思考（更快）",
                                summary = "给推理模型带 enable_thinking=false，只输出译文",
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            // 不用 OptionDropdownMenu：它带玻璃、会采 backdrop，放在采样子树里会让
                            // RenderThread 递归到栈溢出（tombstone 12/13 就是这么崩的）。
                            // 改成行内展开的纯实色选项列表，不碰任何采样层。
                            BasicComponent(
                                title = "目标语言",
                                summary = "译文使用的语言",
                                endActions = {
                                    NexioText(
                                        text = targetLang,
                                        style = NexioTheme.textStyles.footnote1,
                                        color = NexioTheme.colorScheme.onSurfaceVariant,
                                    )
                                    // 库里的 ExpandMore 是四个角标、不像箭头，这里把 ChevronForward 转 90° 当展开箭头
                                    Icon(
                                        imageVector = NexioIcons.ChevronForward,
                                        contentDescription = if (langExpanded) "收起" else "展开",
                                        tint = NexioTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .rotate(if (langExpanded) -90f else 90f),
                                    )
                                },
                                onClick = { langExpanded = !langExpanded },
                                bottomAction = {
                                    AnimatedVisibility(
                                        visible = langExpanded,
                                        enter = fadeIn(FadeSpring) + expandVertically(SizeSpring),
                                        exit = fadeOut(FadeSpring) + shrinkVertically(SizeSpring),
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            TargetLangs.forEach { lang ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            targetLang = lang
                                                            langExpanded = false
                                                        }
                                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    NexioText(
                                                        text = lang,
                                                        style = NexioTheme.textStyles.body2,
                                                        color = if (lang == targetLang) {
                                                            NexioTheme.colorScheme.primary
                                                        } else {
                                                            NexioTheme.colorScheme.onSurface
                                                        },
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    if (lang == targetLang) {
                                                        Icon(
                                                            imageVector = NexioIcons.Basic.Check,
                                                            contentDescription = "已选",
                                                            tint = NexioTheme.colorScheme.primary,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.preferenceClip(RowPosition.Last),
                            )
                        }
                    }
                } else {
                    item {
                        SettingsGroup(title = "模型") {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                TextField(
                                    value = model,
                                    onValueChange = { model = it },
                                    label = "模型 ID",
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                    FlatTextButton(
                                        text = "保存",
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                        onClick = {
                                            persist()
                                            message = "已保存"
                                        },
                                    )
                                }

                                AnimatedVisibility(
                                    visible = showModels && models.isNotEmpty(),
                                    enter = fadeIn(FadeSpring) + expandVertically(SizeSpring),
                                    exit = fadeOut(FadeSpring) + shrinkVertically(SizeSpring),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        NexioText(
                                            text = "点一个填进去（共 ${models.size} 个）",
                                            style = NexioTheme.textStyles.footnote2,
                                            color = NexioTheme.colorScheme.onSurfaceVariant,
                                        )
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
                            }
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
                    NexioText(
                        text = "说明：走 OpenAI 兼容的 /chat/completions；Base URL 填到 /v1 即可，" +
                            "自动补 /chat/completions。",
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
                    showLargeTitle = true,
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

/**
 * API Key 输入框：外观照 NexioUI TextField（连续圆角底 + 浮动小标签 + 聚焦主色描边），
 * 内部用 [NativeTextField]——原生 EditText 支持密码掩码，点进去就能输入，
 * 小眼睛只切换掩码开关，不锁输入。
 */
@Composable
private fun ApiKeyField(
    value: String,
    onValueChange: (String) -> Unit,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val border by animateColorAsState(
        if (focused) NexioTheme.colorScheme.primary else Color.Transparent,
    )
    val borderWidth by animateDpAsState(if (focused) 2.dp else 0.dp)
    // 和 TextField 同一套口径：内边距 16、圆角 20、聚焦主色 2dp 描边
    Column(
        modifier = modifier
            .continuousBackground(NexioTheme.colorScheme.secondaryContainer, 20.dp)
            .continuousBorder(width = { borderWidth }, color = { border }, cornerRadius = 20.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        NexioText(
            text = "API Key",
            fontSize = 10.sp,
            color = if (focused) {
                NexioTheme.colorScheme.primary
            } else {
                NexioTheme.colorScheme.onSurfaceVariant
            },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            NativeTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = NexioTheme.textStyles.main,
                singleLine = true,
                password = !visible,
                onFocusChanged = { focused = it },
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (visible) NexioIcons.Show else NexioIcons.Hide,
                contentDescription = if (visible) "隐藏 Key" else "显示 Key",
                tint = NexioTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    // 不要按压高亮：点一下只切明文/掩码
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onToggleVisible,
                    )
                    .padding(6.dp)
                    .size(22.dp),
            )
        }
    }
}
