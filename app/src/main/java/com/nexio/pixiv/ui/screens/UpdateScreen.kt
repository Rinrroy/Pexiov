package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationEndReason
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.cardexpand.CardExpand
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.dropdown.MorphDropdownMenu
import com.haooz.nexioui.dropdown.MorphDropdownMenuItem
import com.haooz.nexioui.dropdown.MorphDropdownShadowPadding
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.More
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.interaction.InteractiveHighlight
import com.haooz.nexioui.interaction.ProvideGlassPressLight
import com.haooz.nexioui.material.NexioGlassStyle
import com.haooz.nexioui.motion.ArcBendAxis
import com.haooz.nexioui.motion.LiveMirroredMorphBackdrop
import com.haooz.nexioui.motion.ArcBendShape
import com.haooz.nexioui.motion.LocalMorphSourceExclusions
import com.haooz.nexioui.motion.MORPH_BACKGROUND_DIM
import com.haooz.nexioui.motion.MORPH_BACKGROUND_DIM_LIGHT
import com.haooz.nexioui.motion.MORPH_BACKGROUND_SHRINK
import com.haooz.nexioui.motion.OobeCubicOutEasing
import com.haooz.nexioui.motion.OobeQuartOutEasing
import com.haooz.nexioui.motion.arcBend
import com.haooz.nexioui.motion.morphSourceExclusion
import com.haooz.nexioui.motion.rememberMorphSourceExclusions
import com.haooz.nexioui.motion.resumeTween
import com.haooz.nexioui.motion.resumeTweenBack
import com.haooz.nexioui.navigationback.rememberNavigationBack
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.CollapsibleTopAppBarDefaults
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topbarmaterial.LocalTopBarMaterial
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.glass.BrightTone
import com.haooz.softglass.glass.CustomizeFill
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.applySoftGlass
import com.haooz.softglass.shape.Continuity
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBackground
import com.nexio.pixiv.BuildConfig
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.ExternalOpen
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.UpdateInfo
import com.nexio.pixiv.data.UpdateInstaller
import com.nexio.pixiv.ui.UpdateViewModel
import com.nexio.pixiv.ui.releaseNotes
import java.time.LocalDate
import com.nexio.pixiv.ui.rememberScreenCornerRadiiPx
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import com.nexio.pixiv.ui.data.ChangelogEntry
import com.nexio.pixiv.ui.data.changelogData
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 更新页（照 NexioSchedule 的更新页）：版本卡 + 更新日志 + 底部玻璃主按钮。
 *
 * - 版本卡进场淡入上抬、逐字上浮的版本号、掠过的高光与格线；
 * - 点「更新日志」时同一张卡翻转并长成整页日志（[UpdateChangelogMorphLayer]）；
 * - 底部按钮按「检查更新 → 立即更新 → 下载中 → 立即安装」走，进度直接长在按钮填充上。
 */
@Composable
internal fun UpdateScreen(
    updates: UpdateViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val currentVersion = remember { BuildConfig.VERSION_NAME }
    val heroEntry = remember(currentVersion) { changelogFor(currentVersion) }
    // 进入更新页也走一次每日自动检查（同 NexioSchedule 更新页的 LaunchedEffect(Unit)）
    LaunchedEffect(Unit) { updates.checkIfDue(prompt = false) }

    val checking = updates.checking
    val info = updates.info
    val lastCheck = remember(updates.checkSerial) { AppSettings.updateLastCheckDate() }
    val status = updateStatus(
        checking = checking,
        available = updates.hasUpdate,
        failed = updates.failed,
        checkedToday = lastCheck == LocalDate.now().toString(),
    )
    val checkDetail = when {
        updates.failed -> t(updates.failure)
        status == UpdateStatus.Unchecked && !AppSettings.autoUpdateCheck -> t(R.string.auto_update_check_off)
        status == UpdateStatus.Current -> t(R.string.local_ui_0010).format(lastCheck)
        else -> null
    }
    val changelogCard = remember(info) { info?.let(::changelogCardContent) }

    // ── 日志页翻转：与 NexioSchedule 同一套进度（flip 翻转 / grow 展开 / 实时背景缩放模糊）──
    var origin by remember { mutableStateOf<UpdateChangelogOrigin?>(null) }
    var open by remember { mutableStateOf(false) }
    var mounted by remember { mutableStateOf(false) }
    var settled by remember { mutableStateOf(false) }
    var pageReady by remember { mutableStateOf(false) }
    var pageLaidOut by remember { mutableStateOf(false) }
    val flip = remember { Animatable(0f) }
    val grow = remember { Animatable(0f) }
    val exclusions = rememberMorphSourceExclusions()
    val backdropScale = remember { Animatable(1f) }
    val backdropBlur = remember { Animatable(0f) }
    val heroRect = remember { HeroRectRef() }

    LaunchedEffect(open) {
        if (open) {
            pageReady = true
            snapshotFlow { pageLaidOut }.first { it }
            coroutineScope {
                launch { flip.animateTo(1f, resumeTween(flip.value, 600, OobeQuartOutEasing)) }
                launch {
                    val result = grow.animateTo(1f, resumeTween(grow.value, 720, OobeQuartOutEasing))
                    if (result.endReason == AnimationEndReason.Finished) settled = true
                }
                launch {
                    backdropScale.animateTo(
                        MORPH_BACKGROUND_SHRINK,
                        resumeTween(backdropOpenProgress(backdropScale.value), 600, OobeQuartOutEasing),
                    )
                }
                launch {
                    backdropBlur.animateTo(
                        12f,
                        resumeTween(backdropBlur.value / 12f, 600, OobeQuartOutEasing),
                    )
                }
            }
        } else if (mounted) {
            // 开始退场即撤销落定态：clip 与全量列表退回动画态，避免退场首帧结构突变
            settled = false
            coroutineScope {
                launch { flip.animateTo(0f, resumeTweenBack(flip.value, 460, OobeCubicOutEasing)) }
                launch { grow.animateTo(0f, resumeTweenBack(grow.value, 540, OobeCubicOutEasing)) }
                launch {
                    backdropScale.animateTo(
                        1f,
                        resumeTween(backdropCloseProgress(backdropScale.value), 460, OobeCubicOutEasing),
                    )
                }
                launch {
                    backdropBlur.animateTo(
                        0f,
                        resumeTween(1f - backdropBlur.value / 12f, 460, OobeCubicOutEasing),
                    )
                }
            }
            mounted = false
            pageReady = false
            pageLaidOut = false
        }
    }

    val gestureBase = remember { floatArrayOf(1f, 1f, MORPH_BACKGROUND_SHRINK, 12f) }
    PredictiveBackAnimation(
        enabled = mounted && open,
        initialProgress = { flip.value },
        onGestureStart = {
            settled = false
            gestureBase[0] = flip.value.coerceIn(0f, 1f)
            gestureBase[1] = grow.value.coerceIn(0f, 1f)
            gestureBase[2] = backdropScale.value
            gestureBase[3] = backdropBlur.value
        },
        onProgress = { value ->
            val remain = if (gestureBase[0] > 0f) (value / gestureBase[0]).coerceIn(0f, 1f) else 0f
            flip.snapTo(value)
            grow.snapTo(gestureBase[1] * remain)
            backdropScale.snapTo(1f + (gestureBase[2] - 1f) * remain)
            backdropBlur.snapTo(gestureBase[3] * remain)
        },
        onDismissed = { open = false },
        onCancelled = {
            scope.launch {
                coroutineScope {
                    launch { flip.animateTo(1f, resumeTween(flip.value, 600, OobeQuartOutEasing)) }
                    launch {
                        val result = grow.animateTo(1f, resumeTween(grow.value, 720, OobeQuartOutEasing))
                        if (result.endReason == AnimationEndReason.Finished) settled = true
                    }
                    launch {
                        backdropScale.animateTo(
                            MORPH_BACKGROUND_SHRINK,
                            resumeTween(backdropOpenProgress(backdropScale.value), 600, OobeQuartOutEasing),
                        )
                    }
                    launch {
                        backdropBlur.animateTo(12f, resumeTween(backdropBlur.value / 12f, 600, OobeQuartOutEasing))
                    }
                }
            }
        },
    )

    // ── 底部主按钮的阶段与进度填充 ──
    val progress by updates.progress.collectAsStateWithLifecycle()
    val stage = when {
        checking -> UpdateActionStage.Checking
        updates.hasUpdate && info != null -> when {
            info.asset == null -> UpdateActionStage.ReleasePage
            updates.downloading -> UpdateActionStage.Downloading
            updates.apk != null -> UpdateActionStage.Install
            else -> UpdateActionStage.UpdateAvailable
        }
        else -> UpdateActionStage.Check
    }
    val actionMix = remember { Animatable(0f) }
    val actionCover = remember { Animatable(1f) }
    var downloadFadeDone by remember { mutableStateOf(false) }
    LaunchedEffect(stage) {
        when (stage) {
            UpdateActionStage.Check,
            UpdateActionStage.Checking,
            -> actionMix.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
            UpdateActionStage.ReleasePage, UpdateActionStage.UpdateAvailable -> {
                actionMix.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
                actionCover.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
                downloadFadeDone = false
            }
            UpdateActionStage.Install -> {
                actionMix.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
                actionCover.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
            }
            UpdateActionStage.Downloading -> {
                launch { actionMix.animateTo(1f, tween(180, easing = LinearEasing)) }
                actionCover.animateTo(0f, tween(460, easing = FastOutSlowInEasing))
                downloadFadeDone = true
            }
        }
    }
    LaunchedEffect(progress, stage, downloadFadeDone) {
        if (stage == UpdateActionStage.Downloading && downloadFadeDone) {
            actionCover.animateTo((progress / 100f).coerceIn(0f, 1f), tween(200, easing = LinearEasing))
        }
    }

    // 失败原因保留在版本卡下，成功且没有更新时给出即时反馈。
    var toastSerial by remember { mutableStateOf(updates.checkSerial) }
    LaunchedEffect(updates.checkSerial) {
        if (updates.checkSerial == toastSerial) return@LaunchedEffect
        toastSerial = updates.checkSerial
        if (!updates.failed && !updates.hasUpdate) {
            Toast.makeText(context, t(R.string.already_up_to_date), Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(updates.error) {
        updates.error?.let { Toast.makeText(context, t(it), Toast.LENGTH_LONG).show() }
    }

    // ── 安装交接：权限申请 + 拉起系统安装器（与 UpdateHost 同一套流程，页面内直接走）──
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    val foreground = lifecycleState == Lifecycle.State.RESUMED
    fun canInstall() = runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        updates.permissionResult(canInstall())
    }
    LaunchedEffect(updates.installRequested, foreground) {
        if (!foreground || !updates.installRequested) return@LaunchedEffect
        try {
            val file = checkNotNull(updates.apk)
            if (canInstall()) {
                updates.handOff(permission = false)
                context.startActivity(UpdateInstaller.intent(context, file))
            } else {
                updates.handOff(permission = true)
                permission.launch(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
                )
            }
        } catch (_: Exception) {
            updates.installerFailed()
        }
    }

    val haptics = LocalHapticFeedback.current
    fun onActionClick() {
        when (stage) {
            UpdateActionStage.Check -> {
                haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                updates.check(manual = true, prompt = false)
            }
            UpdateActionStage.ReleasePage -> {
                if (info != null && !ExternalOpen.open(context, info.pageUrl)) {
                    Toast.makeText(context, t(R.string.local_ui_0049), Toast.LENGTH_SHORT).show()
                }
            }
            UpdateActionStage.UpdateAvailable, UpdateActionStage.Install -> {
                haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                updates.downloadOrInstall(context)
            }
            UpdateActionStage.Checking, UpdateActionStage.Downloading -> Unit
        }
    }

    val dimDark = NexioTheme.isDark
    Box(Modifier.fillMaxSize()) {
        // 翻日志页背景：实时页面缩放 + 四周镜像 + 整屏模糊 + 压暗，进度只在绘制期读
        CompositionLocalProvider(LocalMorphSourceExclusions provides exclusions) {
            LiveMirroredMorphBackdrop(
                shrink = { backdropScale.value },
                blurRadiusPx = { backdropBlur.value * density.density },
                backgroundColor = NexioTheme.colorScheme.surface,
                dimAlpha = {
                    val max = if (dimDark) MORPH_BACKGROUND_DIM else MORPH_BACKGROUND_DIM_LIGHT
                    (flip.value * max).coerceIn(0f, max)
                },
                dimColor = if (dimDark) Color(0xFF2C2C2C) else Color.Black,
                sourceIds = setOf(UPDATE_CHANGELOG_SOURCE_ID),
                hideSources = { mounted },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(NexioTheme.colorScheme.surface),
                ) {
                    UpdatePageContent(
                        onOpenSettings = onOpenSettings,
                        currentVersion = currentVersion,
                        heroEntry = heroEntry,
                        status = status,
                        checkDetail = checkDetail,
                        changelogCard = changelogCard,
                        heroRect = heroRect,
                        stage = stage,
                        mix = { actionMix.value },
                        cover = { actionCover.value },
                        fading = stage == UpdateActionStage.Downloading && !downloadFadeDone,
                        onBack = onBack,
                        onAction = ::onActionClick,
                        onOpenChangelog = { rect ->
                            origin = UpdateChangelogOrigin(
                                rect = rect,
                                version = currentVersion,
                                entry = heroEntry,
                                status = status,
                            )
                            pageReady = true
                            mounted = true
                            scope.launch {
                                backdropScale.snapTo(1f)
                                backdropBlur.snapTo(0f)
                                open = true
                            }
                        },
                    )
                }
            }
        }

        // 同一张卡翻出来的日志页：盖在更新页（含顶栏）之上，长满即页面本身
        val cardOrigin = origin
        if (mounted && cardOrigin != null) {
            UpdateChangelogMorphLayer(
                origin = cardOrigin,
                flip = { flip.value },
                grow = { grow.value },
                settled = settled,
                pageReady = pageReady,
                onPageLaidOut = { pageLaidOut = true },
                onClose = { open = false },
            )
        }
    }
}

/** 更新页主体：采样层 + 渐进模糊顶栏 + 列表 + 底部玻璃按钮。 */
@Composable
private fun UpdatePageContent(
    onOpenSettings: () -> Unit,
    currentVersion: String,
    heroEntry: ChangelogEntry?,
    status: UpdateStatus,
    checkDetail: String?,
    changelogCard: ChangelogCardContent?,
    heroRect: HeroRectRef,
    stage: UpdateActionStage,
    mix: () -> Float,
    cover: () -> Float,
    fading: Boolean,
    onBack: () -> Unit,
    onAction: () -> Unit,
    onOpenChangelog: (Rect) -> Unit,
) {
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val haptics = LocalHapticFeedback.current
    val title = t(R.string.app_updates)
    // 右上角「更多」：顶栏只放 42dp 占位槽用于量位置和同步材质透明度，触发器由 MorphDropdownMenu 自己绘制
    var moreOpen by remember { mutableStateOf(false) }
    val moreFraction = remember { Animatable(0f) }
    val moreSlotTopPx = remember { mutableFloatStateOf(0f) }
    val moreSlotRightPx = remember { mutableFloatStateOf(0f) }
    val overlayLeftPx = remember { mutableFloatStateOf(0f) }
    val overlayTopPx = remember { mutableFloatStateOf(0f) }
    val overlayWidthPx = remember { mutableFloatStateOf(0f) }
    val moreMaterialAlpha = remember { mutableFloatStateOf(1f) }
    val shadowPaddingPx = with(LocalDensity.current) { MorphDropdownShadowPadding.toPx() }

    DetailPageBackdrop(
        recordKey = listOf(status, checkDetail, changelogCard, stage),
        content = { scrollBehavior, _ ->
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdge(listState, scrollBehavior)
                    .scrollEndHaptic(hapticFeedbackType = HapticFeedbackType.TextHandleMove)
                    .collapsibleTopInset(scrollBehavior)
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = subPageTopPadding(hasSmallTitle = false),
                    // 给悬浮按钮（50dp + 30dp 底距 + 导航栏）留出高度，滚到底不被压住。
                    bottom = 60.dp + 50.dp + 20.dp + navBarBottom,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "hero") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .morphSourceExclusion(UPDATE_CHANGELOG_SOURCE_ID),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            HeroCardPlaceholder(
                                version = currentVersion,
                                entry = heroEntry,
                                status = status,
                                onBoundsChanged = { heroRect.rect = it },
                                onOpenChangelog = {
                                    val rect = heroRect.rect
                                    if (rect != null) {
                                        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                        onOpenChangelog(rect)
                                    }
                                },
                            )
                        }
                        // 检查到新版本后，更新日志紧跟在版本卡下面展开（CardExpand：高度 spring + 模糊散尽）
                        CardExpand(visible = status == UpdateStatus.Available && changelogCard != null) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                changelogCard?.let { content -> ChangelogCard(content = content) }
                            }
                        }
                    }
                }
                if (checkDetail != null) {
                    item(key = "checkDetail") {
                        NexioText(
                            text = checkDetail,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            textAlign = TextAlign.Center,
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        overlay = { scrollBehavior, backdrop ->
            val material = checkNotNull(LocalTopBarMaterial.current)
            ProgressiveBlurTopBar(
                backdrop = backdrop,
                height = documentTopBarBlurHeight(),
                tintIntensity = 0.12f,
                sampleTrack = {
                    scrollBehavior.state.heightOffset + scrollBehavior.edge.scrolledPx +
                        scrollBehavior.edge.overScrollPx
                },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                CollapsibleTopAppBar(
                    title = title,
                    largeTitle = title,
                    showLargeTitle = true,
                    titleModifier = Modifier.padding(horizontal = 14.dp),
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
                    endAction = { backdropAlpha, _ ->
                        SideEffect { moreMaterialAlpha.floatValue = backdropAlpha }
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .onGloballyPositioned {
                                    val pos = it.positionInRoot()
                                    moreSlotTopPx.floatValue = pos.y
                                    moreSlotRightPx.floatValue = pos.x + it.size.width
                                },
                        )
                    },
                )
            }
            // 右上角「更多」→ 更新设置（同 NexioSchedule 更新页：占位槽量位置，浮层内定位玻璃下拉）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned {
                        val pos = it.positionInRoot()
                        overlayLeftPx.floatValue = pos.x
                        overlayTopPx.floatValue = pos.y
                        overlayWidthPx.floatValue = it.size.width.toFloat()
                    }
                    .graphicsLayer {
                        clip = false
                        // 占位槽顶边减掉阴影外扩，才是菜单内容顶边（相对浮层，去掉页面平移）
                        val measured = moreSlotTopPx.floatValue - overlayTopPx.floatValue - shadowPaddingPx
                        translationY = if (measured > 0f) measured else 0f
                    }
                    .offset {
                        IntOffset(
                            x = (
                                moreSlotRightPx.floatValue -
                                    (overlayLeftPx.floatValue + overlayWidthPx.floatValue)
                                ).roundToInt() + MorphDropdownShadowPadding.roundToPx(),
                            y = 0,
                        )
                    },
                contentAlignment = Alignment.TopEnd,
            ) {
                if (moreOpen) {
                    // 点空白收起
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { moreOpen = false },
                    )
                }
                MorphDropdownMenu(
                    show = moreOpen,
                    backdrop = backdrop,
                    fraction = moreFraction,
                    onDismiss = { moreOpen = false },
                    onExpand = { moreOpen = true },
                    triggerIcon = NexioIcons.More,
                    triggerContentDescription = t(R.string.more),
                    materialAlpha = moreMaterialAlpha.floatValue,
                    baseStyle = NexioGlassStyle,
                ) {
                    MorphDropdownMenuItem(
                        text = t(R.string.update_settings),
                        onClick = {
                            moreOpen = false
                            onOpenSettings()
                        },
                    )
                }
            }
            // 底部悬浮按钮：在列表之外，不参与内容层模糊
            UpdateActionButton(
                stage = stage,
                mix = mix,
                cover = cover,
                backdrop = backdrop,
                fading = fading,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 32.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp),
                onClick = onAction,
            )
        },
    )
}

/** 底部悬浮按钮的状态。检查和下载过程中不可重复触发。 */
internal enum class UpdateActionStage { Check, Checking, UpdateAvailable, ReleasePage, Downloading, Install }

/**
 * 更新页底部悬浮主按钮：胶囊 50dp，单层柔光玻璃，投影由玻璃自绘。
 *
 * [mix] 蓝色浓度：0 白 → 1 蓝，整块渐变（[UpdateActionStage.Checking] → 立即更新）。
 * [cover] 蓝色从左铺开的比例：点「立即更新」先 1→0 褪成灰白，再 0→1 长满作下载进度。
 * 未覆盖段在玻璃上补灰白；文字画两遍，白字按 [cover] 裁切、透明度跟 [mix]。
 */
@Composable
private fun UpdateActionButton(
    stage: UpdateActionStage,
    mix: () -> Float,
    cover: () -> Float,
    backdrop: GlassBackdrop?,
    modifier: Modifier = Modifier,
    /** 正在褪色：文案仍是「立即更新」，等填充归零才开始报百分比。 */
    fading: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = remember { ContinuousCapsule() }
    val isDark = NexioTheme.isDark
    val blue = NexioTheme.colorScheme.primary
    val currentMix = rememberUpdatedState(mix)
    val currentCover = rememberUpdatedState(cover)
    // 百分比只在整数变化时重组，不跟着 fill 动画每帧重组
    val percent by remember {
        derivedStateOf { (currentCover.value() * 100f).roundToInt() }
    }
    val label = when (stage) {
        UpdateActionStage.Check -> t(R.string.check_updates)
        UpdateActionStage.Checking -> t(R.string.checking)
        UpdateActionStage.ReleasePage -> t(R.string.view_release)
        UpdateActionStage.UpdateAvailable -> t(R.string.update_now)
        UpdateActionStage.Downloading -> if (fading) t(R.string.update_now) else "${t(R.string.download_percent)} $percent%"
        UpdateActionStage.Install -> t(R.string.install_now)
    }
    val enabled = stage == UpdateActionStage.Check ||
        stage == UpdateActionStage.ReleasePage ||
        stage == UpdateActionStage.UpdateAvailable ||
        stage == UpdateActionStage.Install
    val interactionSource = remember { MutableInteractionSource() }
    val animationScope = rememberCoroutineScope()
    val effectsOn = AppMaterialSettings.glassEffectsEnabled()
    val highlight = remember(animationScope, backdrop) {
        InteractiveHighlight(
            animationScope = animationScope,
            isDark = { isDark },
            useGlassLight = { AppMaterialSettings.glassEffectsEnabled() && backdrop != null },
        )
    }
    val glassBlurDp = AppMaterialSettings.glassBlurDp()
    // 深浅色各配一套：浅色是白玻璃，深色不能还压白玻璃（会糊成脏灰），走深面 + 白字。
    val idleFill = if (isDark) Color(0xFF2E2E32) else Color.White
    // 蓝色走玻璃填充色：整块渐变时颜色本身经过玻璃着色，边上那圈材质光不会丢。
    // 填充色在绘制阶段按进度求值：颜色渐变不触发重组，只重建这一件的着色效果
    val glassEffects: GlassEffectScope.() -> Unit = remember(effectsOn, glassBlurDp, isDark, idleFill, blue) {
        {
            if (effectsOn) {
                blur(glassBlurDp.dp.toPx())
                runtimeShaderEffect(
                    key = UpdateActionGlassKey,
                    shaderString = SOFT_GLASS_LIVE_SHADER,
                    uniformShaderName = "content",
                ) {
                    val fillColor = lerp(idleFill, blue, currentMix.value().coerceIn(0f, 1f))
                    val glassStyle = AppMaterialSettings.chromeGlassStyle(
                        base = NexioGlassStyle,
                        isDark = isDark,
                        fill = CustomizeFill(fillColor),
                        tone = BrightTone,
                    )
                    applySoftGlass(style = glassStyle, width = size.width, height = size.height)
                }
            }
        }
    }
    // 只有「还没被蓝色填到的那一段」画在玻璃之上，是灰白；蓝色部分是玻璃本色，不额外盖东西。
    val trackColor = if (isDark) Color(0xFF34343A) else Color(0xFFE0E3E8)
    val surface: DrawScope.() -> Unit = remember(effectsOn, idleFill, blue, trackColor) {
        {
            if (!effectsOn) drawRect(lerp(idleFill, blue, currentMix.value().coerceIn(0f, 1f)))
            val c = currentCover.value()
            if (c < 0.999f) {
                clipRect(left = size.width * c.coerceIn(0f, 1f)) {
                    drawRect(trackColor, alpha = UpdateActionTrackAlpha)
                }
            }
        }
    }
    val glassModifier = if (backdrop != null) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = glassEffects,
            layerBlock = {},
            onDrawSurface = surface,
            melt = effectsOn,
        )
    } else {
        Modifier.clip(shape).drawBehind { surface() }
    }
    val measurer = rememberTextMeasurer()
    val textStyle = remember { TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium) }
    val textLayout = remember(label, textStyle) {
        measurer.measure(AnnotatedString(label), textStyle, maxLines = 1)
    }
    ProvideGlassPressLight(highlight) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(50.dp)
                .graphicsLayer {
                    // 按压跟手：按下微微放大（与其它玻璃按钮同一套手感）
                    val press = highlight.pressProgress.coerceIn(0f, 1f)
                    val scale = 1f + 0.02f * press
                    scaleX = scale
                    scaleY = scale
                }
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
                // 文案是画出来的，没有 Text 节点，读屏要靠这里补。
                .semantics {
                    contentDescription = label
                    role = Role.Button
                },
        ) {
            Box(
                Modifier
                    .matchParentSize()
                    .then(glassModifier)
                    // 光斑画在玻璃之上，手势只观察不消费，点击仍归外层 clickable。
                    .then(highlight.modifier)
                    .then(if (enabled) highlight.gestureModifier else Modifier),
            )
            Box(
                Modifier
                    .matchParentSize()
                    .drawBehind {
                        val topLeft = Offset(
                            x = (size.width - textLayout.size.width) / 2f,
                            y = (size.height - textLayout.size.height) / 2f,
                        )
                        drawText(textLayout, color = if (isDark) Color.White else Color(0xFF000000), topLeft = topLeft)
                        clipRect(right = size.width * currentCover.value()) {
                            drawText(
                                textLayout,
                                color = Color.White.copy(alpha = currentMix.value().coerceIn(0f, 1f)),
                                topLeft = topLeft,
                            )
                        }
                    },
            )
        }
    }
}

/** 列表中的版本卡：只画正面并接收点击。 */
@Composable
private fun HeroCardPlaceholder(
    version: String,
    entry: ChangelogEntry?,
    status: UpdateStatus,
    onBoundsChanged: (Rect) -> Unit,
    onOpenChangelog: () -> Unit,
) {
    // 首帧轻微抬起，仅动内层，外层矩形保持稳定。
    val enter = rememberCardEnter()
    Box(
        modifier = Modifier
            .widthIn(max = HeroCardMaxWidth)
            .fillMaxWidth()
            .aspectRatio(HeroCardAspect)
            .onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) },
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .cardEnterLayer { enter.value },
        ) {
            HeroCardFace(sheenOnEnter = true, highlighted = status == UpdateStatus.Available) { glass ->
                HeroCardFront(
                    version = version,
                    entry = entry,
                    status = status,
                    glass = glass,
                    onOpenChangelog = onOpenChangelog,
                )
            }
        }
    }
}

/** 版本卡进场：520ms 淡入，同时上抬 6dp、0.99→1 回正。 */
@Composable
private fun rememberCardEnter(animateIn: Boolean = true): Animatable<Float, AnimationVector1D> {
    val enter = remember { Animatable(if (animateIn) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (animateIn) enter.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
    }
    return enter
}

/** 把 [rememberCardEnter] 的进度落到图层上；日志卡的展开由 `CardExpand` 负责。 */
private fun Modifier.cardEnterLayer(progress: () -> Float): Modifier = graphicsLayer {
    val p = progress()
    alpha = p
    translationY = (1f - p) * 6.dp.toPx()
    val scale = 0.99f + 0.01f * p
    scaleX = scale
    scaleY = scale
}

/** 版本卡下面那张日志卡的内容：版本号、日期、逐条说明。 */
private data class ChangelogCardContent(
    val version: String,
    val date: String,
    val items: List<String>,
)

private fun changelogCardContent(release: UpdateInfo): ChangelogCardContent {
    val entry = changelogFor(release.tag)
    val changes = releaseNotes(release.notes).take(40).ifEmpty { entry?.let { I18n.array(it.changes) }.orEmpty() }
    return ChangelogCardContent(
        version = release.tag,
        date = entry?.date.orEmpty(),
        items = if (release.asset == null) changes + "找不到匹配的安装包，请查看发布页" else changes,
    )
}

/** 版本卡下面那张更新日志卡。 */
@Composable
private fun ChangelogCard(content: ChangelogCardContent) {
    val onCard = NexioTheme.colorScheme.onSurface
    val summary = NexioTheme.colorScheme.onSurfaceVariantSummary
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NexioText(
                    text = displayVersion(content.version),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.1).sp,
                    color = onCard,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.weight(1f))
                if (content.date.isNotEmpty()) {
                    NexioText(
                        text = content.date,
                        fontSize = 12.sp,
                        letterSpacing = 0.3.sp,
                        color = summary,
                        maxLines = 1,
                    )
                }
            }
            if (content.items.isNotEmpty()) Spacer(modifier = Modifier.height(13.dp))
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                content.items.forEach { item ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .padding(top = 7.dp)
                                .size(3.dp)
                                .clip(CircleShape)
                                .background(summary.copy(alpha = 0.5f)),
                        )
                        Spacer(modifier = Modifier.width(9.dp))
                        NexioText(
                            text = item,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            color = onCard.copy(alpha = 0.88f),
                        )
                    }
                }
            }
        }
    }
}

/** 占位卡矩形，仅在点击时读取，避免滚动期间写入快照状态。 */
private class HeroRectRef {
    var rect: Rect? = null
}

/**
 * 展开中的日志页可见区域：从卡片尺寸长到整屏，圆角同步过渡到屏幕圆角。
 *
 * 页面按整屏布局并由外层整体缩放，因此可见高度与圆角都需先除以当前缩放。
 */
private class ChangelogRevealShape(
    private val grow: () -> Float,
    private val cardWidth: Float,
    private val cardHeight: Float,
    private val screenWidth: Float,
    private val screenCorners: com.haooz.nexioui.window.ScreenCornerRadiiPx,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val grown = heroGrowProgress(grow())
        val scale = (cardWidth + (screenWidth - cardWidth) * grown) / screenWidth
        val height = (cardHeight + (size.height - cardHeight) * grown) / scale
        val cardRadius = with(density) { HeroCardCornerDp.dp.toPx() }
        // 收尾取屏幕圆角；缩放后过小时以卡片圆角兜底。
        val corners = screenCorners
            .coerceAtLeast(cardRadius)
            .interpolateFrom(cardRadius, grown)
            .scaled(1f / scale)
        return Continuity.Default.createRoundedRectangleOutline(
            Size(size.width, height),
            corners.topLeft,
            corners.topRight,
            corners.bottomRight,
            corners.bottomLeft,
        )
    }
}

/** 被点开的版本卡：矩形与当时绘制的内容。翻转需发生在遮罩之上，因此由本层按同一矩形重画。 */
internal class UpdateChangelogOrigin(
    val rect: Rect,
    val version: String,
    val entry: ChangelogEntry?,
    val status: UpdateStatus,
)

/**
 * 更新页 → 更新日志页的形变层：同一张卡翻转并扩展为整页（照 NexioSchedule）。
 *
 * 正面按 [UpdateChangelogOrigin] 的矩形重画，背面为按整屏布局后再缩放的日志页；
 * 压暗、模糊与翻转共用同一进度。
 */
@Composable
internal fun UpdateChangelogMorphLayer(
    origin: UpdateChangelogOrigin,
    flip: () -> Float,
    grow: () -> Float,
    /** 展开动画播完才置位，由驱动层 animateTo 的完成回调给出。 */
    settled: Boolean,
    pageReady: Boolean = true,
    onPageLaidOut: () -> Unit = {},
    onClose: () -> Unit,
) {
    val cardRect = origin.rect
    val densityScope = LocalDensity.current
    // 屏幕圆角与页面栈转场同一份口径（28dp 连续圆角）
    val screenCorners = rememberScreenCornerRadiiPx()
    val maxCurvePx = with(densityScope) { HeroChangelogBackCurveDp.dp.toPx() }
    val frontCardGone by remember { derivedStateOf { flip() >= 0.5f } }
    var originInRoot by remember { mutableStateOf<Offset?>(null) }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { originInRoot = it.positionInRoot() },
    ) {
        val layerOrigin = originInRoot ?: Offset.Zero
        val screenWidth = constraints.maxWidth.toFloat()
        val screenHeight = constraints.maxHeight.toFloat()
        val screenWidthDp = with(densityScope) { screenWidth.toDp() }
        val screenHeightDp = with(densityScope) { screenHeight.toDp() }
        val cardWidth = cardRect.width
        val cardHeight = cardRect.height
        val cardHeightDp = with(densityScope) { cardHeight.toDp() }
        val revealShape = remember(cardWidth, cardHeight, screenWidth, screenCorners) {
            ChangelogRevealShape(grow, cardWidth, cardHeight, screenWidth, screenCorners)
        }

        // 压暗由 NexioUI LiveMirroredMorphBackdrop 全屏绘制；这里只拦截更新页的点击。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose,
                ),
        ) {}
        val startLeft = cardRect.left - layerOrigin.x
        val startTop = cardRect.top - layerOrigin.y
        val cardCenterX = startLeft + cardWidth / 2f
        val cardCenterY = startTop + cardHeight / 2f

        // 页面按整屏布局且只量一次，每帧只改图层变换；pageReady 之前只画卡与遮罩。
        if (pageReady) {
            Box(
                modifier = Modifier
                    .requiredSize(screenWidthDp, screenHeightDp)
                    .onGloballyPositioned { onPageLaidOut() }
                    .graphicsLayer {
                        val p = flip()
                        // 0.5~1 为侧立区间：arcBend 的 RuntimeShader 在倾斜画布上会使裁切框发散，
                        // 需先离屏绘制；p = 1 时已落定，无需离屏。
                        compositingStrategy = if (p > 0.5f && p < 1f) {
                            CompositingStrategy.Offscreen
                        } else {
                            CompositingStrategy.Auto
                        }
                        val grown = heroGrowProgress(grow())
                        val scale = (cardWidth + (screenWidth - cardWidth) * grown) / screenWidth
                        val visibleHeight = (cardHeight + (screenHeight - cardHeight) * grown) / scale
                        val centerX = cardCenterX + (screenWidth / 2f - cardCenterX) * grown
                        val dip = cardHeight * HeroFlipDipRatio * heroFlipCurve(p)
                        val centerY = cardCenterY + (screenHeight / 2f - cardCenterY) * grown + dip
                        cameraDistance = HeroFlipCamera * density
                        // 翻转轴心为可见区域中心，而非整屏中心。
                        transformOrigin = TransformOrigin(0.5f, visibleHeight / 2f / screenHeight)
                        scaleX = scale
                        scaleY = scale
                        translationX = centerX - screenWidth / 2f
                        translationY = centerY - visibleHeight / 2f
                        // 与正面同一时间线：背面从 180° 转到 360°。
                        rotationX = HeroFlipDegrees * (1f + p)
                        alpha = if (p > 0.5f) 1f else 0f
                    }
                    // 第二段弯曲：日志页末段收缩。
                    .arcBend(
                        shape = ArcBendShape.RightShrink,
                        amplitude = { maxCurvePx * heroFlipCurve(flip()) },
                        axis = ArcBendAxis.Vertical,
                        visible = { flip() > 0.5f },
                    )
                    // 圆角裁切仅用于翻转 / 展开过程，落定后撤掉。
                    .then(if (settled) Modifier else Modifier.clip(revealShape))
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                ChangelogPage(onClose = onClose)
            }
        }
        val flipBleedPx = minOf(
            startLeft,
            screenWidth - (startLeft + cardWidth),
        ).coerceAtLeast(0f).coerceAtMost(with(densityScope) { 24.dp.toPx() })
        val flipBleedDp = with(densityScope) { flipBleedPx.toDp() }
        val flipLayerWidthDp = with(densityScope) { (cardWidth + flipBleedPx * 2).toDp() }

        // 正面：压在遮罩与日志页之上，避免下潜时被遮挡。
        if (!frontCardGone) {
            Box(
                modifier = Modifier
                    .offset { IntOffset((startLeft - flipBleedPx).roundToInt(), startTop.roundToInt()) }
                    .size(flipLayerWidthDp, cardHeightDp)
                    .graphicsLayer {
                        val p = flip()
                        compositingStrategy = if (p > 0f && p < 0.5f) {
                            CompositingStrategy.Offscreen
                        } else {
                            CompositingStrategy.Auto
                        }
                        cameraDistance = HeroFlipCamera * density
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                        rotationX = HeroFlipDegrees * p
                        translationY = cardHeight * HeroFlipDipRatio * heroFlipCurve(p)
                        alpha = if (p < 0.5f) 1f else 0f
                    }
                    .arcBend(
                        shape = ArcBendShape.InwardOutward,
                        amplitude = { HeroChangelogFrontBend * heroFlipCurve(flip()) },
                        axis = ArcBendAxis.Vertical,
                        visible = { flip() <= 0.5f },
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClose,
                    ),
            ) {
                // 内层按原卡片宽度排版，外层多出来的横向余量只供弯曲绘制。
                Box(modifier = Modifier.padding(horizontal = flipBleedDp).fillMaxSize()) {
                    HeroCardFace(highlighted = origin.status == UpdateStatus.Available, replayEnter = false) { glass ->
                        HeroCardFront(
                            version = origin.version,
                            entry = origin.entry,
                            status = origin.status,
                            glass = glass,
                            animateIn = false,
                            onOpenChangelog = onClose,
                        )
                    }
                }
            }
        }
    }
}

/** 更新日志整页（翻转层的背面）：顶栏 + 可展开的日志列表。 */
@Composable
private fun ChangelogPage(onClose: () -> Unit) {
    val title = t(R.string.changelog)
    DetailPageBackdrop(
        recordKey = Unit,
        content = { scrollBehavior, _ ->
            val contentScroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdge(contentScroll, scrollBehavior)
                    .scrollEndHaptic(hapticFeedbackType = HapticFeedbackType.TextHandleMove)
                    .collapsibleTopInset(scrollBehavior)
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .verticalScroll(contentScroll)
                    .padding(horizontal = 16.dp)
                    .padding(
                        top = subPageTopPadding(hasSmallTitle = false),
                        bottom = 60.dp,
                    ),
            ) {
                ChangelogList()
            }
        },
        overlay = { scrollBehavior, backdrop ->
            val material = checkNotNull(LocalTopBarMaterial.current)
            ProgressiveBlurTopBar(
                backdrop = backdrop,
                height = documentTopBarBlurHeight(),
                tintIntensity = 0.12f,
                sampleTrack = {
                    scrollBehavior.state.heightOffset + scrollBehavior.edge.scrolledPx +
                        scrollBehavior.edge.overScrollPx
                },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                CollapsibleTopAppBar(
                    title = title,
                    largeTitle = title,
                    showLargeTitle = true,
                    titleModifier = Modifier.padding(horizontal = 14.dp),
                    scrollBehavior = scrollBehavior,
                    materialState = material,
                    startAction = { backdropAlpha, shadowAlpha ->
                        IconButton(
                            onClick = onClose,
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
    )
}

/** 更新日志列表：一条一张可展开的行（版本 + 日期 + 旋转箭头 + CardExpand 条目）。 */
@Composable
private fun ChangelogList() {
    val entries = changelogData
    val expandedStates = remember {
        mutableStateListOf<Boolean>().apply {
            repeat(entries.size) { index -> add(index < 3) }
        }
    }
    val cardRadius = CardDefaults.CornerRadius
    val topRowShape = remember(cardRadius) {
        ContinuousRoundedRectangle(
            topStart = cardRadius,
            topEnd = cardRadius,
            bottomEnd = 0.dp,
            bottomStart = 0.dp,
        )
    }
    val bottomRowShape = remember(cardRadius) {
        ContinuousRoundedRectangle(
            topStart = 0.dp,
            topEnd = 0.dp,
            bottomEnd = cardRadius,
            bottomStart = cardRadius,
        )
    }
    // 整页日志叠成一张卡片会超过 layer 高度上限导致下方触摸失效，这里只画圆角底色、不裁剪子节点。
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .continuousBackground(CardDefaults.defaultColors().color, cardRadius),
    ) {
        entries.forEachIndexed { index, entry ->
            val rotation by animateFloatAsState(
                targetValue = if (expandedStates[index]) 90f else -90f,
                animationSpec = tween(durationMillis = 200),
                label = "changelogRotation$index",
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        when (index) {
                            0 -> Modifier.clip(topRowShape)
                            entries.lastIndex -> Modifier.clip(bottomRowShape)
                            else -> Modifier
                        },
                    )
                    .clickable { expandedStates[index] = !expandedStates[index] },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 20.dp,
                            end = 18.dp,
                            top = if (index == 0) 20.dp else 17.dp,
                            bottom = if (index == entries.lastIndex) 20.dp else 17.dp,
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NexioText(
                        text = entry.version,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        color = NexioTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    NexioText(
                        text = entry.date,
                        fontSize = 14.sp,
                        color = NexioTheme.colorScheme.onSurfaceVariantActions,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = NexioIcons.ChevronForward,
                        contentDescription = null,
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer { rotationZ = rotation },
                        tint = NexioTheme.colorScheme.onSurfaceVariantActions,
                    )
                }
                CardExpand(visible = expandedStates[index]) {
                    Column(
                        modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 14.dp),
                    ) {
                        I18n.array(entry.changes).forEach { change ->
                            Row(modifier = Modifier.padding(bottom = 2.dp)) {
                                NexioText(
                                    text = "• ",
                                    fontSize = 14.sp,
                                    lineHeight = 22.sp,
                                    color = NexioTheme.colorScheme.onSurfaceVariantActions,
                                )
                                NexioText(
                                    text = change,
                                    fontSize = 14.sp,
                                    lineHeight = 22.sp,
                                    color = NexioTheme.colorScheme.onSurfaceVariantActions,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
            if (index < entries.lastIndex) {
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
            }
        }
    }
}

/**
 * 把系统返回手势接到 0..1 动画进度（1 全开，0 收起）：handler 与 backProgress 须取同一份 state；
 * 首帧记当前进度为基准以续接入场（与 NexioSchedule 的 PredictiveBackAnimation 同一套）。
 */
@Composable
private fun PredictiveBackAnimation(
    enabled: Boolean,
    initialProgress: () -> Float,
    onGestureStart: () -> Unit = {},
    onProgress: suspend (Float) -> Unit,
    onDismissed: () -> Unit,
    onCancelled: () -> Unit,
) {
    val back = rememberNavigationBack()
    val currentInitial by rememberUpdatedState(initialProgress)
    val currentGestureStart by rememberUpdatedState(onGestureStart)
    val currentOnProgress by rememberUpdatedState(onProgress)

    back.handler(
        enabled = enabled,
        onBackCompleted = onDismissed,
        onBackCancelled = onCancelled,
    )

    LaunchedEffect(Unit) {
        var sawGesture = false
        var base = 1f
        snapshotFlow { back.backProgressSmoothed() }.collect { gesture ->
            if (gesture == null) {
                sawGesture = false
                return@collect
            }
            // 0 是松手后的收尾推送，不能 snap 掉进行中的关闭 / 回弹动画
            if (gesture <= 0f || AppSettings.disablePredictiveBack) return@collect
            if (!sawGesture) {
                sawGesture = true
                base = currentInitial().coerceIn(0f, 1f)
                currentGestureStart()
            }
            currentOnProgress(base * (1f - gesture).coerceIn(0f, 1f))
        }
    }
}
