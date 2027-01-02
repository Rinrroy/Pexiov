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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.anim.folmeSpring
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatIconButton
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
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topbarmaterial.LocalTopBarMaterial
import com.haooz.softglass.shape.continuousBackground
import com.haooz.softglass.shape.continuousBorder
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AiProviders
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.AiTranslator
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.LocalTranslation
import com.nexio.pixiv.data.ModelDownloads
import com.nexio.pixiv.data.ModelFile
import com.nexio.pixiv.data.ModelSpec
import com.nexio.pixiv.data.TranslationRules
import com.nexio.pixiv.data.modelCatalog
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.LocalScrollToTopController
import com.nexio.pixiv.ui.components.ResampleOnChange
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import com.nexio.pixiv.ui.components.scrollEdge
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
    data class Ok(val elapsedMs: Long) : TestState
    data class Failed(val message: String) : TestState
}

/**
 * AI 翻译设置（二级页）：按 NexioSchedule「AI 功能」页的版式重构，分组小标题 + 实色卡片，
 * 卡片内使用行式输入行，下拉走 NexioUI 的 [OptionDropdownMenu]，连接测试单独一张卡
 * （左侧状态、右侧蓝色胶囊按钮）。Pexiov 不提供免费 AI，因此只保留自带服务商（BYOK）配置。
 * 页内下拉与顶栏按钮共用 [DetailPageBackdrop] 透出的同一份顶层采样源。
 */
@Composable
fun AiScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val local = AiSettings.localModel
    var enabled by remember { mutableStateOf(AiSettings.enabled) }
    var draft by remember { mutableStateOf(AiSettings.profile) }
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

    val provider = draft.provider
    val isCustomProvider = AiProviders.isCustom(provider.id)
    var modelCustom by remember {
        mutableStateOf(
            isCustomProvider || (draft.model.isNotBlank() && draft.model !in provider.models),
        )
    }

    // 切换或修改草稿后，旧请求即使返回也只能写旧状态，不能覆盖当前服务的结果。
    val engine = remember(draft, noThinking) { draft.engine(noThinking) }
    val requestScope = key(engine) { rememberCoroutineScope() }
    var testState by remember(engine) { mutableStateOf<TestState>(TestState.Idle) }

    // 没有保存按钮：连接配置与翻译规则都随修改实时写盘。
    LaunchedEffect(draft, enabled, targetLang, noThinking) {
        AiSettings.update(draft, enabled, targetLang, noThinking)
    }
    LaunchedEffect(rulesEnabled, rules) {
        AiSettings.saveRules(rulesEnabled, rules)
    }

    val listState = rememberLazyListState()
    val resampleEpoch = remember { mutableIntStateOf(0) }
    ResampleOnChange(resampleEpoch, { listState.isScrollInProgress })

    fun runTest() {
        testState = TestState.Running
        requestScope.launch {
            val started = System.nanoTime()
            val result = AiTranslator.testConnection(engine)
            val elapsedMs = ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(0L)
            testState = if (result.isSuccess) {
                TestState.Ok(elapsedMs)
            } else {
                TestState.Failed(result.exceptionOrNull()?.message ?: t(R.string.unknown_error))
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
            recordKey = remember(provider.id, draft, testState, rulesEnabled, importing, targetLang, local) {
                listOf(provider.id, draft, testState, rulesEnabled, importing, targetLang, local)
            },
            content = { scrollBehavior, backdrop ->
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                        .scrollEdge(listState, scrollBehavior)
                        .collapsibleTopInset(scrollBehavior)
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(
                        top = subPageTopPadding(hasSmallTitle = true),
                        bottom = SubPageBottomPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (LocalTranslation.supported) {
                        item { LocalModelSettings() }
                    }
                    if (local != null) return@LazyColumn
                    item {
                        SettingsGroup(title = t(R.string.translation_engine)) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                OptionDropdownMenu(
                                    entry = DropdownEntry(
                                        items = AiProviders.presets.map { preset ->
                                            DropdownItem(
                                                text = AiProviders.label(preset),
                                                selected = preset.id == provider.id,
                                                onClick = {
                                                    draft = if (preset.models.isNotEmpty()) {
                                                        // 预设服务商：地址与模型跟随预设，密钥保留。
                                                        draft.copy(
                                                            providerId = preset.id,
                                                            endpoint = preset.baseUrl,
                                                            model = preset.defaultModel,
                                                        )
                                                    } else {
                                                        draft.copy(providerId = preset.id)
                                                    }
                                                    modelCustom = AiProviders.isCustom(preset.id)
                                                    testState = TestState.Idle
                                                },
                                            )
                                        },
                                    ),
                                    title = t(R.string.provider),
                                    collapseOnSelection = true,
                                    maxHeight = 420.dp,
                                    renderInRootScaffold = false,
                                    liquidGlassBackdrop = backdrop,
                                )
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                if (isCustomProvider) {
                                    SettingInputRow(
                                        label = t(R.string.base_url),
                                        value = draft.endpoint,
                                        onValueChange = { value -> draft = draft.editEndpoint(value) },
                                        hint = t(R.string.base_url_hint),
                                        keyboardType = KeyboardType.Uri,
                                    )
                                    SettingInputRow(
                                        label = t(R.string.model_name),
                                        value = draft.model,
                                        onValueChange = { value -> draft = draft.copy(model = value) },
                                        hint = t(R.string.model_id),
                                        keyboardType = KeyboardType.Text,
                                    )
                                } else {
                                    OptionDropdownMenu(
                                        entry = DropdownEntry(
                                            items = provider.models.map { name ->
                                                DropdownItem(
                                                    text = name,
                                                    selected = !modelCustom && name == draft.model,
                                                    onClick = {
                                                        draft = draft.copy(model = name)
                                                        modelCustom = false
                                                    },
                                                )
                                            } + DropdownItem(
                                                text = t(R.string.model_custom),
                                                selected = modelCustom,
                                                onClick = { modelCustom = true },
                                            ),
                                        ),
                                        title = t(R.string.model_name),
                                        collapseOnSelection = true,
                                        maxHeight = 360.dp,
                                        renderInRootScaffold = false,
                                        liquidGlassBackdrop = backdrop,
                                    )
                                    AnimatedVisibility(
                                        visible = modelCustom,
                                        enter = fadeIn(FadeSpring) + expandVertically(SizeSpring),
                                        exit = fadeOut(FadeSpring) + shrinkVertically(SizeSpring),
                                    ) {
                                        SettingInputRow(
                                            label = t(R.string.model_name),
                                            value = draft.model,
                                            onValueChange = { value -> draft = draft.copy(model = value) },
                                            hint = t(R.string.model_id),
                                            keyboardType = KeyboardType.Text,
                                        )
                                    }
                                }
                                SettingInputRow(
                                    label = t(R.string.api_key),
                                    value = draft.apiKey,
                                    onValueChange = { value -> draft = draft.copy(apiKey = value) },
                                    hint = t(if (isCustomProvider) R.string.api_key_optional_hint else R.string.api_key_hint),
                                    masked = true,
                                )
                                NexioText(
                                    text = t(R.string.privacy_api_key_local),
                                    style = NexioTheme.textStyles.footnote2,
                                    fontSize = 14.sp,
                                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp),
                                )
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
                                        is TestState.Ok -> t(R.string.test_connection_ok, state.elapsedMs)
                                        is TestState.Failed -> t(R.string.test_connection_failed, state.message)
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
                                    enabled = testState != TestState.Running,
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
                    item {
                        SettingsGroup(title = t(R.string.translation_options)) {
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
                                entry = DropdownEntry(
                                    items = TargetLangs.map { lang ->
                                        DropdownItem(
                                            text = if (lang == AiSettings.TARGET_FOLLOW_SYSTEM) t(R.string.follow_system) else lang,
                                            selected = lang == targetLang,
                                            onClick = { targetLang = lang },
                                        )
                                    },
                                ),
                                title = t(R.string.target_language),
                                summary = if (targetLang == AiSettings.TARGET_FOLLOW_SYSTEM) {
                                    AiSettings.resolveTargetLang(targetLang)
                                } else {
                                    null
                                },
                                collapseOnSelection = true,
                                maxHeight = 420.dp,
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
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    TextField(
                                        value = rules,
                                        onValueChange = {
                                            rules = it
                                            if (it.isBlank()) rulesEnabled = false
                                        },
                                        enabled = !importing,
                                        label = t(R.string.translation_prompt),
                                        minLines = 4,
                                        maxLines = 7,
                                        maxLength = TranslationRules.MAX_CHARS,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    FlatIconButton(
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
                                        enabled = !importing,
                                        cornerRadius = 100.dp,
                                        minWidth = 40.dp,
                                        minHeight = 40.dp,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(end = 8.dp, bottom = 8.dp)
                                            .size(40.dp),
                                    ) {
                                        Icon(
                                            imageVector = PexiovIcons.Paperclip,
                                            contentDescription = if (importing) {
                                                t(R.string.reading_file)
                                            } else {
                                                t(R.string.import_file)
                                            },
                                            tint = if (importing) {
                                                NexioTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.38f)
                                            } else {
                                                NexioTheme.colorScheme.primary
                                            },
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                                NexioText(
                                    text = t(R.string.prompt_import_hint),
                                    style = NexioTheme.textStyles.footnote2,
                                    fontSize = 14.sp,
                                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                }
            },
            // 顶栏渐进模糊带（Nexio DocumentPageScaffold 槽位）
            headerBlur = { scrollBehavior, backdrop ->
                val material = checkNotNull(LocalTopBarMaterial.current)
                val scrollToTop = LocalScrollToTopController.current
                val baseBlur = documentTopBarBlurHeight()
                ProgressiveBlurTopBar(
                    backdrop = backdrop,
                    height = baseBlur,
                    tintIntensity = 0.8f,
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
                        barClickEnabled = AppSettings.topBarScrollToTop,
                        onBarClick = { scrollToTop?.scrollToTop() },
                        onBarClickLabel = t(R.string.back_top),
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
 * 设置页行内输入行：左标签、右输入框同行，17sp/Medium，行高与 NexioSchedule「AI 功能」页一致
 * （左右 16dp、上下 14dp）。[masked] 为 true 时聚焦显示明文，失焦恢复掩码。
 */
@Composable
private fun SettingInputRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    hint: String = "",
    enabled: Boolean = true,
    masked: Boolean = false,
    keyboardType: KeyboardType = if (masked) KeyboardType.Password else KeyboardType.Uri,
) {
    val theme = NexioTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NexioText(
            text = label,
            modifier = Modifier.weight(1f),
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            color = theme.onSurface,
        )
        NativeTextField(
            value = value,
            onValueChange = {
                if (it.length <= 4096 && '\n' !in it && '\r' !in it) {
                    onValueChange(it)
                }
            },
            modifier = Modifier.fillMaxWidth(0.65f),
            hint = hint,
            textStyle = TextStyle(
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                color = theme.onSurface,
            ),
            singleLine = true,
            textAlign = TextAlign.End,
            enabled = enabled,
            password = masked && !focused,
            onFocusChanged = { focused = it },
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                autoCorrectEnabled = false,
            ),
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

@Composable
private fun LocalModelSettings() {
    val local = AiSettings.localModel
    var expanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(ModelDownloads.status.busy) }
    SettingsGroup(title = t(R.string.local_translation)) {
        SwitchPreference(
            title = local?.label ?: t(R.string.local_translation_enable),
            summary = t(R.string.local_translation_hint),
            checked = local != null,
            onCheckedChange = {
                val model = if (it) AiSettings.preferredLocal() else null
                if (it && (model == null || ModelDownloads.status.busy)) expanded = true else AiSettings.selectLocal(model)
            },
            modifier = Modifier.preferenceClip(RowPosition.First),
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            ModelButton(if (expanded) t(R.string.collapse) else t(R.string.mt_manage)) { expanded = !expanded }
            if (expanded) {
                NexioText(text = t(R.string.mt_notice), fontSize = 13.sp, color = NexioTheme.colorScheme.onSurfaceVariantSummary)
                for (spec in modelCatalog) {
                    LocalModelRow(spec)
                }
            }
        }
    }
}

@Composable
private fun LocalModelRow(spec: ModelSpec) {
    val context = LocalContext.current
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    val status = ModelDownloads.status
    val current = status.takeIf { it.id == spec.id }
    val installed = AiSettings.localModels.find { it.id == spec.id }
    val active = AiSettings.localModel?.id == spec.id
    var confirm by remember { mutableStateOf(false) }
    val file = remember(spec) { ModelFile(spec, spec.destination(context)) }
    val partial = remember(status.busy, installed) { file.offset }
    val bytes = if (current?.busy == true) current.bytes else partial
    val license = spec.license.ifEmpty { t(R.string.mt_license) }
    val size = android.text.format.Formatter.formatFileSize(context, spec.bytes)
    Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        NexioText(text = "${spec.label} · $size", fontWeight = FontWeight.Medium, fontSize = 16.sp)
        NexioText(text = "${spec.id} · $license", fontSize = 13.sp, color = NexioTheme.colorScheme.onSurfaceVariantSummary)
        if (current?.error == true || current?.full == true) {
            NexioText(text = t(if (current.full) R.string.mt_space else R.string.mt_failed), color = NexioTheme.colorScheme.error)
        }
        if (confirm && !status.busy && !active) {
            NexioText(text = t(R.string.mt_remove, spec.label))
            Row {
                ModelButton(t(R.string.cancel)) { confirm = false }
                ModelButton(t(R.string.delete)) {
                    confirm = false
                    ModelDownloads.start(context, spec, delete = true)
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ModelButton(t(R.string.mt_source)) {
                    runCatching { uri.openUri(spec.source) }.onFailure {
                        Toast.makeText(context, t(R.string.failed), Toast.LENGTH_SHORT).show()
                    }
                }
                when {
                    active -> NexioText(text = t(R.string.mt_active), color = NexioTheme.colorScheme.primary)
                    current?.busy == true && installed == null -> {
                        NexioText(text = if (bytes == spec.bytes) t(R.string.mt_verify) else "${bytes * 100 / spec.bytes}%")
                        ModelButton(t(R.string.pause)) { ModelDownloads.pause() }
                    }
                    installed != null -> ModelButton(t(R.string.enable), !status.busy) { AiSettings.selectLocal(installed) }
                    else -> ModelButton(t(if (bytes > 0) R.string.mt_resume else R.string.download), !status.busy) {
                        ModelDownloads.start(context, spec)
                    }
                }
                if (!active && !status.busy && (installed != null || partial > 0)) {
                    ModelButton(t(R.string.delete)) { confirm = true }
                }
            }
        }
    }
}

@Composable
private fun ModelButton(label: String, enabled: Boolean = true, click: () -> Unit) {
    FlatTextButton(
        text = label,
        enabled = enabled,
        colors = ButtonDefaults.textButtonColorsPrimary(),
        cornerRadius = 100.dp,
        minWidth = 48.dp,
        minHeight = 40.dp,
        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        onClick = click,
    )
}
