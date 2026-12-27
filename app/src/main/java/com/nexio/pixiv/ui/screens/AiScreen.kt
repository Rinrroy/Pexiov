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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.anim.folmeSpring
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OptionDropdownMenu
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.Hide
import com.haooz.nexioui.icon.extended.Show
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.nativetextfield.NativeTextField
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topbarmaterial.LocalTopBarMaterial
import com.haooz.softglass.shape.continuousBackground
import com.haooz.softglass.shape.continuousBorder
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.AiTranslator
import com.nexio.pixiv.data.EngineSlot
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.TranslationRules
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.ResampleOnChange
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import com.nexio.pixiv.ui.components.switches.SwitchPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 淡入淡出与展开收起统一走库里的 folme 弹簧（阻尼 1.0、响应 0.3s）。 */
private val FadeSpring = folmeSpring<Float>(damping = 1.0f, response = 0.3f)
private val SizeSpring = folmeSpring<IntSize>(damping = 1.0f, response = 0.3f)

/** 目标语言候选：翻译大多从日文出发，给几个常用档；首项「跟随系统」按应用语言解析。 */
private val TargetLangs = AiSettings.TARGET_LANGS

/** 连接测试的结果：卡片左侧的状态文字与按钮共用，切换服务商时回到 Idle。 */
private sealed interface TestState {
    data object Idle : TestState
    data object Running : TestState
    data class Ok(val detail: String) : TestState
    data class Failed(val message: String) : TestState
}

/**
 * AI 翻译设置（二级页）：一页滚动，按「翻译引擎 / 连接配置 / 测试 / 模型 / 设置 / 翻译规则」分组。
 *
 * 版式照 NexioSchedule 的「AI 功能」页：分组小标题 + 实色卡片，下拉走 NexioUI 的
 * [OptionDropdownMenu]，连接测试单独一张卡（左侧状态、右侧蓝色胶囊按钮）。
 * 页内下拉与顶栏按钮共用 [DetailPageBackdrop] 透出的同一份顶层采样源。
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
                        ?: error(t(R.string.cannot_read_file))
                }
                rules = draft
                rulesEnabled = false
                t(R.string.prompt_draft_imported)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (invalid: IllegalArgumentException) {
                invalid.message ?: t(R.string.invalid_rule_format)
            } catch (_: Exception) {
                t(R.string.could_not_read_file_choose)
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

    // 切换或修改草稿后，旧请求即使返回也只能写旧状态，不能覆盖当前服务的结果。
    val engine = remember(draft, noThinking) { draft.engine(noThinking) }
    val requestScope = key(engine) { rememberCoroutineScope() }
    var models by remember(engine) { mutableStateOf<List<String>>(emptyList()) }
    var busy by remember(engine) { mutableStateOf(false) }
    var testState by remember(engine) { mutableStateOf<TestState>(TestState.Idle) }
    var modelMessage by remember(engine) { mutableStateOf<String?>(null) }
    val unsaved = draft != AiSettings.profile || enabled != AiSettings.enabled ||
        targetLang != AiSettings.targetLang || noThinking != AiSettings.noThinking

    val listState = rememberLazyListState()
    val resampleEpoch = remember { mutableIntStateOf(0) }
    ResampleOnChange(resampleEpoch, { listState.isScrollInProgress })

    fun persist() {
        AiSettings.update(draft, enabled, targetLang, noThinking)
        drafts[slot] = AiSettings.profile
        val status = when {
            !enabled -> t(R.string.saved_translation_off)
            !AiSettings.isReady() -> t(R.string.engine_saved_incomplete, slot.label)
            else -> t(R.string.saved_enabled, slot.label)
        }
        Toast.makeText(context, status, Toast.LENGTH_SHORT).show()
    }

    fun runTest() {
        busy = true
        testState = TestState.Running
        requestScope.launch {
            val result = AiTranslator.testConnection(engine)
            busy = false
            testState = if (result.isSuccess) {
                TestState.Ok(result.getOrNull()?.joinToString(" ").orEmpty().take(60))
            } else {
                TestState.Failed(result.exceptionOrNull()?.message ?: t(R.string.unknown_error))
            }
        }
    }

    fun fetchModels() {
        busy = true
        models = emptyList()
        modelMessage = t(R.string.fetching_models, slot.label)
        requestScope.launch {
            val result = AiTranslator.fetchModels(engine)
            busy = false
            models = result.getOrDefault(emptyList())
            modelMessage = when {
                result.isFailure -> t(R.string.fetch_failed, result.exceptionOrNull()?.message)
                models.isEmpty() -> t(R.string.service_returned_no_models)
                else -> null
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { NexioPopupHost() },
    ) { _ ->
        DetailPageBackdrop(
            modifier = Modifier.fillMaxSize(),
            recordKey = remember(slot, models.size, testState, modelMessage, rulesEnabled, importing, targetLang) {
                listOf(slot, models.size, testState, modelMessage, rulesEnabled, importing, targetLang)
            },
            content = { scrollBehavior, backdrop ->
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .scrollEdge(listState, scrollBehavior)
                        .collapsibleTopInset(scrollBehavior)
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(
                        top = subPageTopPadding(hasSmallTitle = true),
                        bottom = 32.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        SettingsGroup(title = t(R.string.translation_engine)) {
                            OptionDropdownMenu(
                                entries = listOf(
                                    DropdownEntry(
                                        items = EngineSlot.entries.map { option ->
                                            DropdownItem(
                                                text = option.label,
                                                selected = option == slot,
                                                onClick = {
                                                    if (option !in drafts) drafts[option] = AiSettings.loadProfile(option)
                                                    selected = option
                                                },
                                            )
                                        },
                                    ),
                                ),
                                title = t(R.string.provider),
                                renderInRootScaffold = false,
                                liquidGlassBackdrop = backdrop,
                                modifier = Modifier.preferenceClip(RowPosition.First),
                            )
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            NexioText(
                                text = when {
                                    unsaved -> t(R.string.unsaved_draft_tap_save_below)
                                    !AiSettings.enabled -> t(R.string.saved_disabled, AiSettings.engineLabel)
                                    !AiSettings.isReady() -> t(R.string.saved_setup_incomplete, AiSettings.engineLabel)
                                    else -> t(R.string.active, AiSettings.engineLabel, AiSettings.model)
                                },
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .preferenceClip(RowPosition.Last)
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            )
                        }
                    }
                    item(key = "connection-${slot.id}") {
                        SettingsGroup(title = t(R.string.connection_settings)) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .preferenceClip(RowPosition.Single)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                // 长链接改用多行折行显示：单行 EditText 横向滚动时光标会和文字错位（还看不全地址）。
                                // 换行符不进地址，回车/粘贴里的换行直接剔掉。
                                TextField(
                                    value = draft.endpoint,
                                    onValueChange = { raw ->
                                        val cleaned = raw.replace("\n", "").replace("\r", "")
                                        drafts[slot] = drafts.getValue(slot).editEndpoint(cleaned)
                                    },
                                    label = t(R.string.base_url),
                                    singleLine = false,
                                    maxLines = 4,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                NexioText(
                                    text = engine.chatUrl.takeIf { it.isNotBlank() }?.let { "POST $it" } ?: t(R.string.invalid_url),
                                    style = NexioTheme.textStyles.footnote2,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                    // 和输入框里的文字同一条左基线（输入框自身有 16dp 内边距）
                                    modifier = Modifier.padding(start = 16.dp),
                                )
                                ApiKeyField(
                                    label = if (slot == EngineSlot.OLLAMA) t(R.string.api_key_optional) else t(R.string.api_key),
                                    value = draft.apiKey,
                                    onValueChange = remember(slot) {
                                        { value -> drafts[slot] = drafts.getValue(slot).copy(apiKey = value) }
                                    },
                                    visible = showKey,
                                    onToggleVisible = { showKey = !showKey },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Hint(t(R.string.tests_model_requests_use_these))
                            }
                        }
                    }
                    item {
                        // 连接测试单独一张卡：左侧状态 / 完整报错，右侧蓝色胶囊按钮（NexioSchedule 同款）。
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                NexioText(
                                    text = when (val state = testState) {
                                        TestState.Idle -> t(R.string.not_tested)
                                        TestState.Running -> t(R.string.testing)
                                        is TestState.Ok -> state.detail.takeIf { it.isNotBlank() }
                                            ?.let { t(R.string.test_passed, it) } ?: t(R.string.test_success)
                                        is TestState.Failed -> t(R.string.test_failed, state.message)
                                    },
                                    fontSize = 17.sp,
                                    color = when (testState) {
                                        is TestState.Ok -> NexioTheme.colorScheme.primary
                                        is TestState.Failed -> NexioTheme.colorScheme.error
                                        else -> NexioTheme.colorScheme.onSurfaceVariantSummary
                                    },
                                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                                )
                                FlatTextButton(
                                    text = t(R.string.test),
                                    enabled = !busy,
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                    cornerRadius = 100.dp,
                                    minWidth = 72.dp,
                                    minHeight = 36.dp,
                                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                    onClick = { runTest() },
                                )
                            }
                        }
                    }
                    item(key = "model-${slot.id}") {
                        SettingsGroup(title = t(R.string.model)) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .preferenceClip(RowPosition.Single)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                TextField(
                                    value = draft.model,
                                    onValueChange = { drafts[slot] = drafts.getValue(slot).copy(model = it) },
                                    label = t(R.string.model_id),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    FlatTextButton(
                                        text = t(R.string.fetch_models),
                                        enabled = !busy,
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                        cornerRadius = 100.dp,
                                        minWidth = 72.dp,
                                        minHeight = 36.dp,
                                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                        onClick = { fetchModels() },
                                    )
                                }
                                if (modelMessage != null) Hint(modelMessage!!)
                                AnimatedVisibility(
                                    visible = models.isNotEmpty(),
                                    enter = fadeIn(FadeSpring) + expandVertically(SizeSpring),
                                    exit = fadeOut(FadeSpring) + shrinkVertically(SizeSpring),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        NexioText(
                                            text = t(R.string.tap_select_available, models.size),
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
                    item {
                        SettingsGroup(title = t(R.string.settings)) {
                            SwitchPreference(
                                checked = enabled,
                                onCheckedChange = { enabled = it },
                                title = t(R.string.enable),
                                summary = t(R.string.engine_shared_settings_hint),
                                modifier = Modifier.preferenceClip(RowPosition.First),
                            )
                            SwitchPreference(
                                checked = noThinking,
                                onCheckedChange = { noThinking = it },
                                title = t(R.string.disable_reasoning_faster),
                                summary = t(R.string.disable_reasoning_hint),
                                modifier = Modifier.preferenceClip(RowPosition.Middle),
                            )
                            OptionDropdownMenu(
                                entries = listOf(
                                    DropdownEntry(
                                        items = TargetLangs.map { lang ->
                                            DropdownItem(
                                                text = if (lang == AiSettings.TARGET_FOLLOW_SYSTEM) t(R.string.follow_system) else lang,
                                                selected = lang == targetLang,
                                                onClick = { targetLang = lang },
                                            )
                                        },
                                    ),
                                ),
                                title = t(R.string.target_language),
                                summary = if (targetLang == AiSettings.TARGET_FOLLOW_SYSTEM) {
                                    "${t(R.string.follow_system)} · ${AiSettings.resolveTargetLang(targetLang)}"
                                } else {
                                    targetLang
                                },
                                renderInRootScaffold = false,
                                liquidGlassBackdrop = backdrop,
                                modifier = Modifier.preferenceClip(RowPosition.Last),
                            )
                        }
                    }
                    item {
                        SettingsGroup(title = t(R.string.translation_rules_dsh_purge)) {
                            SwitchPreference(
                                title = t(R.string.use_custom_prompt),
                                summary = t(R.string.once_enabled_saved_these_rules),
                                checked = rulesEnabled,
                                enabled = !importing && rules.isNotBlank(),
                                onCheckedChange = { rulesEnabled = it },
                                modifier = Modifier.preferenceClip(RowPosition.First),
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .preferenceClip(RowPosition.Last)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Hint(t(R.string.prompt_import_hint))
                                TextField(
                                    value = rules,
                                    onValueChange = {
                                        rules = it
                                        if (it.isBlank()) rulesEnabled = false
                                    },
                                    enabled = !importing,
                                    label = t(R.string.translation_prompt),
                                    minLines = 3,
                                    maxLines = 7,
                                    maxLength = TranslationRules.MAX_CHARS,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FlatTextButton(
                                        text = if (importing) t(R.string.reading_file) else t(R.string.import_file),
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
                                        text = if (rules.isBlank()) t(R.string.insert_example) else t(R.string.clear),
                                        onClick = {
                                            if (!importing) {
                                                rules = if (rules.isBlank()) TranslationRules.EXAMPLE else ""
                                                rulesEnabled = false
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                    item {
                        FlatTextButton(
                            text = t(R.string.save),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                persist()
                                saveRules()
                            },
                        )
                    }
                    item {
                        NexioText(
                            text = t(R.string.supports_open_ai_compatible_apis) +
                                if (slot == EngineSlot.OLLAMA) {
                                    t(R.string.start_ollama_then_tap_fetch)
                                } else {
                                    t(R.string.models_use_current_draft_choose)
                                },
                            style = NexioTheme.textStyles.footnote2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                    }
                }
            },
            // 顶栏渐进模糊带（Nexio DocumentPageScaffold 槽位）
            headerBlur = { scrollBehavior, backdrop ->
                val material = checkNotNull(LocalTopBarMaterial.current)
                val baseBlur = documentTopBarBlurHeight()
                ProgressiveBlurTopBar(
                    backdrop = backdrop,
                    height = baseBlur,
                    tintIntensity = 0.12f,
                    resampleKey = resampleEpoch.intValue,
                    sampleTrack = {
                        scrollBehavior.state.heightOffset + scrollBehavior.edge.scrolledPx +
                            scrollBehavior.edge.overScrollPx
                    },
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    CollapsibleTopAppBar(
                        title = t(R.string.ai_translate),
                        largeTitle = t(R.string.ai_translate),
                        showLargeTitle = true,
                        titleModifier = Modifier.padding(horizontal = 56.dp),
                        scrollBehavior = scrollBehavior,
                        materialState = material,
                        startAction = { backdropAlpha, shadowAlpha ->
                            IconButton(
                                onClick = onBack,
                                backdrop = backdrop,
                                icon = NexioIcons.ChevronBackward,
                                contentDescription = t(R.string.back),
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
    label: String = t(R.string.api_key),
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
                contentDescription = if (visible) t(R.string.hide_field, label) else t(R.string.show_field, label),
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
