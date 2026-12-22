package com.nexio.pixiv.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.nexio.pixiv.ui.components.switches.SwitchPreference
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.softglass.shape.continuousBackground
import com.haooz.softglass.shape.continuousBorder
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.AiTranslator
import com.nexio.pixiv.data.EngineSlot
import com.nexio.pixiv.data.TranslationRules
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.ResampleOnChange
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    var selected by remember { mutableStateOf(AiSettings.profile.slot) }
    val drafts = remember { mutableStateMapOf(selected to AiSettings.profile) }
    val slot = selected
    val draft = drafts.getValue(slot)
    var targetLang by remember { mutableStateOf(AiSettings.targetLang) }
    var noThinking by remember { mutableStateOf(AiSettings.noThinking) }
    val context = LocalContext.current
    var rules by remember { mutableStateOf(AiSettings.rules) }
    var rulesEnabled by remember { mutableStateOf(AiSettings.rulesEnabled) }
    var importing by remember { mutableStateOf(false) }
    val importRules = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            val result = try {
                val draft = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { TranslationRules.read(it) }
                        ?: error("无法读取文件")
                }
                rules = draft
                rulesEnabled = false
                "已导入草稿，确认后再启用并保存喵"
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (invalid: IllegalArgumentException) {
                invalid.message ?: "规则格式不正确"
            } catch (_: Exception) {
                "读取失败，请选择 UTF-8 的 Markdown、TXT 或规则 JSON"
            } finally {
                importing = false
            }
            Toast.makeText(context, result, Toast.LENGTH_SHORT).show()
        }
    }

    fun saveRules() {
        AiSettings.saveRules(rulesEnabled, rules)
        rulesEnabled = AiSettings.rulesEnabled
        rules = AiSettings.rules
    }

    var showKey by remember(slot, draft.endpoint) { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var langExpanded by remember { mutableStateOf(false) }
    var engineExpanded by remember { mutableStateOf(false) }

    // 切换或修改草稿后，旧请求即使返回也只能写旧状态，不能覆盖当前服务的结果。
    val engine = remember(draft, noThinking) { draft.engine(noThinking) }
    val requestScope = key(engine) { rememberCoroutineScope() }
    var models by remember(engine) { mutableStateOf<List<String>>(emptyList()) }
    var busy by remember(engine) { mutableStateOf(false) }
    var message by remember(engine) { mutableStateOf<String?>(null) }
    val unsaved = draft != AiSettings.profile || enabled != AiSettings.enabled ||
        targetLang != AiSettings.targetLang || noThinking != AiSettings.noThinking

    val listState = rememberLazyListState()
    val resampleEpoch = remember { mutableIntStateOf(0) }
    ResampleOnChange(resampleEpoch, { listState.isScrollInProgress })

    fun persist() {
        AiSettings.update(draft, enabled, targetLang, noThinking)
        drafts[slot] = AiSettings.profile
        val status = when {
            !enabled -> "已保存，翻译未启用"
            !AiSettings.isReady() -> "已保存，${slot.label} 配置未完成"
            else -> "已保存并启用${slot.label}"
        }
        Toast.makeText(context, status, Toast.LENGTH_SHORT).show()
    }

    var headerHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current

    DetailPageBackdrop(
        modifier = modifier,
        recordKey = remember(tab, slot, engineExpanded, models.size, langExpanded) {
            listOf(tab, slot, engineExpanded, models.size, langExpanded)
        },
        // 分段控件是玻璃控件，不能写进采样子树（规则 5）：挂在 headerOverlay，采内容层
        headerOverlay = { _, backdrop ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { headerHeightPx = it.height },
            ) {
                SegmentedControl(
                    options = listOf("配置", "模型"),
                    selectedIndex = tab,
                    selectOnPress = true,
                    onSelect = { tab = it },
                    backdrop = backdrop,
                    surfaceAlpha = AppMaterialSettings.segmentedGlassAlpha(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        },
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
                    top = topBarContentTopPadding(scrollBehavior) + with(density) { headerHeightPx.toDp() },
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    SettingsGroup(title = "翻译引擎") {
                        val saved = when {
                            !AiSettings.enabled -> "已保存 ${AiSettings.engineLabel} · 未启用"
                            !AiSettings.isReady() -> "已保存 ${AiSettings.engineLabel} · 配置未完成"
                            else -> "使用中 ${AiSettings.engineLabel} · ${AiSettings.model}"
                        }
                        InlineChoice(
                            title = if (unsaved) "草稿 · 未保存" else "当前服务",
                            summary = saved,
                            selected = slot,
                            options = EngineSlot.entries,
                            label = { it.label },
                            expanded = engineExpanded,
                            onExpand = { engineExpanded = it },
                            onSelect = {
                                if (it !in drafts) drafts[it] = AiSettings.loadProfile(it)
                                selected = it
                            },
                            modifier = Modifier.preferenceClip(RowPosition.Single),
                        )
                    }
                }
                if (tab == 0) {
                    item(key = "connection-${slot.id}") {
                        SettingsGroup(title = "连接配置") {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                TextField(
                                    value = draft.endpoint,
                                    onValueChange = { drafts[slot] = drafts.getValue(slot).editEndpoint(it) },
                                    label = "Base URL",
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                NexioText(
                                    text = engine.chatUrl.takeIf { it.isNotBlank() }?.let { "POST $it" } ?: "请填写有效的服务地址",
                                    style = NexioTheme.textStyles.footnote2,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                    // 和输入框里的文字同一条左基线（输入框自身有 16dp 内边距）
                                    modifier = Modifier.padding(start = 16.dp),
                                )
                                ApiKeyField(
                                    label = if (slot == EngineSlot.OLLAMA) "API Key（可选）" else "API Key",
                                    value = draft.apiKey,
                                    onValueChange = remember(slot) {
                                        { value -> drafts[slot] = drafts.getValue(slot).copy(apiKey = value) }
                                    },
                                    visible = showKey,
                                    onToggleVisible = { showKey = !showKey },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Hint("修改地址会清空草稿中的密钥。测试与获取模型使用当前输入，保存后才切换服务。")
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    FlatTextButton(
                                        text = "测试连接",
                                        enabled = !busy,
                                        onClick = {
                                            busy = true
                                            message = "正在测试 ${slot.label}…"
                                            requestScope.launch {
                                                val result = AiTranslator.testConnection(engine)
                                                busy = false
                                                message = if (result.isSuccess) {
                                                    "${slot.label} 测试成功 · ${result.getOrNull()?.joinToString(" ").orEmpty().take(60)}"
                                                } else {
                                                    "测试失败 · ${result.exceptionOrNull()?.message}"
                                                }
                                            }
                                        },
                                    )
                                    FlatTextButton(
                                        text = "保存",
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                        onClick = {
                                            persist()
                                            saveRules()
                                        },
                                    )
                                }
                                RequestMessage(message)
                            }
                        }
                    }

                    item {
                        SettingsGroup(title = "设置") {
                            SwitchPreference(
                                checked = enabled,
                                onCheckedChange = { enabled = it },
                                title = "启用",
                                summary = "语言和翻译规则各引擎共用，密钥分开保存喵",
                                modifier = Modifier.preferenceClip(RowPosition.First),
                            )
                            SwitchPreference(
                                checked = noThinking,
                                onCheckedChange = { noThinking = it },
                                title = "不思考（更快）",
                                summary = "请求服务关闭思考，具体效果取决于所选模型喵",
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            InlineChoice(
                                title = "目标语言",
                                summary = "译文使用的语言",
                                selected = targetLang,
                                options = TargetLangs,
                                label = { it },
                                expanded = langExpanded,
                                onExpand = { langExpanded = it },
                                onSelect = { targetLang = it },
                                modifier = Modifier.preferenceClip(RowPosition.Last),
                            )
                        }
                    }
                    item {
                        SettingsGroup(title = "翻译规则 · dsh-purge") {
                            SwitchPreference(
                                title = "使用自定义提示词",
                                summary = "开启并保存后，每批原文都会带上规则发给翻译服务，别写入密钥喵",
                                checked = rulesEnabled,
                                enabled = !importing && rules.isNotBlank(),
                                onCheckedChange = { rulesEnabled = it },
                                modifier = Modifier.preferenceClip(RowPosition.First),
                            )
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Hint("导入 prompt-inject.md 或 dsh-purge 的 /override JSON，也能直接写人名译法和语气偏好喵")
                                TextField(
                                    value = rules,
                                    onValueChange = {
                                        rules = it
                                        if (it.isBlank()) rulesEnabled = false
                                    },
                                    enabled = !importing,
                                    label = "翻译提示词",
                                    minLines = 3,
                                    maxLines = 7,
                                    maxLength = TranslationRules.MAX_CHARS,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FlatTextButton(
                                        text = if (importing) "读取中…" else "导入文件",
                                        onClick = {
                                            if (!importing) {
                                                importRules.launch(
                                                    arrayOf(
                                                        "text/*",
                                                        "application/octet-stream",
                                                        "application/markdown",
                                                        "application/json",
                                                    ),
                                                )
                                            }
                                        },
                                    )
                                    FlatTextButton(
                                        text = if (rules.isBlank()) "填入示例" else "清空",
                                        onClick = {
                                            if (!importing) {
                                                rules = if (rules.isBlank()) TranslationRules.EXAMPLE else ""
                                                rulesEnabled = false
                                            }
                                        },
                                    )
                                }
                                FlatTextButton(
                                    text = "保存规则",
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        if (!importing) {
                                            saveRules()
                                            val status = if (rulesEnabled) "已保存并启用翻译规则" else "已保存，翻译规则已关闭"
                                            Toast.makeText(context, status, Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                )
                            }
                        }
                    }
                } else {
                    item(key = "model-${slot.id}") {
                        SettingsGroup(title = "模型") {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                TextField(
                                    value = draft.model,
                                    onValueChange = { drafts[slot] = drafts.getValue(slot).copy(model = it) },
                                    label = "模型 ID",
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    FlatTextButton(
                                        text = "获取模型",
                                        enabled = !busy,
                                        onClick = {
                                            busy = true
                                            models = emptyList()
                                            message = "正在获取 ${slot.label} 的模型…"
                                            requestScope.launch {
                                                val result = AiTranslator.fetchModels(engine)
                                                busy = false
                                                models = result.getOrDefault(emptyList())
                                                message = when {
                                                    result.isFailure -> "获取失败 · ${result.exceptionOrNull()?.message}"
                                                    models.isEmpty() -> "接口没有返回模型"
                                                    else -> null
                                                }
                                            }
                                        },
                                    )
                                    FlatTextButton(
                                        text = "保存",
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                        onClick = { persist() },
                                    )
                                }
                                RequestMessage(message)
                                AnimatedVisibility(
                                    visible = models.isNotEmpty(),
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
                                                color = if (name == draft.model) {
                                                    NexioTheme.colorScheme.primary
                                                } else {
                                                    NexioTheme.colorScheme.onSurface
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        drafts[slot] = draft.copy(model = name)
                                                        models = emptyList()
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

                item {
                    NexioText(
                        text = when {
                            tab == 1 -> "获取模型使用当前服务的草稿。选择或填写模型 ID 后，点保存生效。"
                            slot == EngineSlot.OLLAMA -> "先启动 Ollama 服务，再到模型页选择已安装的模型喵"
                            else -> "支持 OpenAI 兼容接口，Base URL 填到 /v1 即可。"
                        },
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
            }
        },
        // 顶栏与固定分段头部共用一条渐进模糊带（Nexio DocumentPageScaffold 槽位）：
        // headerBlur 画在 headerOverlay 之下，模糊带才盖得住下方内容而不盖住分段控件
        headerBlur = { scrollBehavior, backdrop ->
            val material = rememberTopBarMaterialState(scrollBehavior)
            val blurAlpha = material.alpha()
            val baseBlur = documentTopBarBlurHeight()
            val headerDp = with(density) { headerHeightPx.toDp() }
            ProgressiveBlurTopBar(
                backdrop = backdrop,
                height = if (baseBlur == androidx.compose.ui.unit.Dp.Unspecified) baseBlur else baseBlur + headerDp,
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
        overlay = { _, _ -> },
    )
}

@Composable
private fun RequestMessage(message: String?) {
    if (message != null) {
        AnimatedVisibility(visible = true, enter = fadeIn(FadeSpring)) {
            Hint(message)
        }
    }
}

/** 在采样子树里只展开实色列表，避免玻璃下拉菜单递归采样。 */
@Composable
private fun <T> InlineChoice(
    title: String,
    summary: String,
    selected: T,
    options: List<T>,
    label: (T) -> String,
    expanded: Boolean,
    onExpand: (Boolean) -> Unit,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    BasicComponent(
        title = title,
        summary = summary,
        endActions = {
            NexioText(
                text = label(selected),
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            Icon(
                imageVector = NexioIcons.ChevronForward,
                contentDescription = if (expanded) "收起" else "展开",
                tint = NexioTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp).rotate(if (expanded) -90f else 90f),
            )
        },
        onClick = { onExpand(!expanded) },
        bottomAction = {
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(FadeSpring) + expandVertically(SizeSpring),
                exit = fadeOut(FadeSpring) + shrinkVertically(SizeSpring),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    options.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelect(option)
                                    onExpand(false)
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            NexioText(
                                text = label(option),
                                style = NexioTheme.textStyles.body2,
                                color = if (option == selected) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            if (option == selected) {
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
        modifier = modifier,
    )
}

/**
 * API Key 输入框：外观照 NexioUI TextField（连续圆角底 + 浮动小标签 + 聚焦主色描边），
 * 内部用 [NativeTextField]——原生 EditText 支持密码掩码，点进去就能输入，
 * 小眼睛只切换掩码开关，不锁输入。
 */
@Composable
internal fun ApiKeyField(
    value: String,
    onValueChange: (String) -> Unit,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "API Key",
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
            text = label,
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
                contentDescription = if (visible) "隐藏 $label" else "显示 $label",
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
