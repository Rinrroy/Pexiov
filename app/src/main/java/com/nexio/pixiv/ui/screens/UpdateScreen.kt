package com.nexio.pixiv.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationEndReason
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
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
import androidx.compose.ui.text.style.TextOverflow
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
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.interaction.InteractiveHighlight
import com.haooz.nexioui.interaction.ProvideGlassPressLight
import com.haooz.nexioui.material.NexioGlassStyle
import com.haooz.nexioui.motion.ArcBendAxis
import com.haooz.nexioui.motion.ArcBendShape
import com.haooz.nexioui.motion.LocalMorphSourceExclusions
import com.haooz.nexioui.motion.MORPH_BACKGROUND_DIM
import com.haooz.nexioui.motion.MORPH_BACKGROUND_DIM_LIGHT
import com.haooz.nexioui.motion.MORPH_BACKGROUND_SHRINK
import com.haooz.nexioui.motion.MirroredSnapshotBackdrop
import com.haooz.nexioui.motion.OobeCubicOutEasing
import com.haooz.nexioui.motion.OobeQuartOutEasing
import com.haooz.nexioui.motion.TransitionLayerSnapshot
import com.haooz.nexioui.motion.arcBend
import com.haooz.nexioui.motion.freezeSource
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
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.glass.BrightTone
import com.haooz.softglass.glass.CustomizeFill
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.ThemeFill
import com.haooz.softglass.glass.applySoftGlass
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBackground
import com.nexio.pixiv.BuildConfig
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.UpdateInfo
import com.nexio.pixiv.data.UpdateInstaller
import com.nexio.pixiv.ui.UpdateViewModel
import com.nexio.pixiv.ui.components.AppIcon
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import com.nexio.pixiv.ui.data.ChangelogEntry
import com.nexio.pixiv.ui.data.changelogData
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 版本卡宽高比（宽 / 高）。 */
private const val HeroCardAspect = 1.0f

/** 版本卡在宽屏上的宽度上限。 */
private val HeroCardMaxWidth = 440.dp

/** 版本卡圆角（dp），也是翻成日志页时的起始圆角。 */
private const val HeroCardCornerDp = 20f

/** 翻转角：整张卡绕自身横轴旋转的角度。 */
private const val HeroFlipDegrees = 180f

/** 翻转时的下潜深度（相对卡片高度）。 */
private const val HeroFlipDipRatio = 0.5f

/** 展开缩放的起止比例，与翻转后半程重叠。 */
private const val HeroGrowStart = 0.4f
private const val HeroGrowEnd = 1f

/** 展开相位：起点前恒为 0，之后平滑增长到 1。 */
private fun heroGrowProgress(p: Float): Float {
    val t = ((p - HeroGrowStart) / (HeroGrowEnd - HeroGrowStart)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** 相机距离（乘以 density 转成像素），越小透视越强。 */
private const val HeroFlipCamera = 40f

/** 正面卡的最大弯曲幅度（相对半轴）。 */
private const val HeroChangelogFrontBend = 0.35f

/** 背面日志页的收缩基准（dp），还需按屏幕宽高比补偿。 */
private const val HeroChangelogBackCurveDp = 110f

/** 弯曲强度：两端为 0、中段最大，与下潜共用同一条 sin(πp) 时间线。 */
private fun heroFlipCurve(p: Float): Float = sin(PI.toFloat() * p)

/** 状态胶囊的柔光 shader 缓存键；尺寸与其它玻璃件不同，不能共用 uniform。 */
private const val HeroPillGlassKey = "PexiovSoftGlassLiveHeroPill"

/** 底部按钮玻璃采样层的 shader 通道 key。 */
private const val UpdateActionGlassKey = "PexiovUpdateActionButton"

/** 未填充那一段灰白的不透明度：留一丝底色，别糊成死白。 */
private const val UpdateActionTrackAlpha = 0.94f

/** 版本卡形变源 id：从版本卡翻进日志页拍背景快照时整块排除（含其下展开的日志卡）。 */
internal const val UPDATE_CHANGELOG_SOURCE_ID = "update-changelog-entry"

/** 版本号去掉前缀与构建号：`1.6.116` / `v1.6.116` → `1.6.116`。 */
private fun versionCore(version: String): String? {
    val core = version.trim().removePrefix("v").removePrefix("V")
        .takeWhile { it != '-' && it != '+' }
    return core.takeIf { it.isNotEmpty() && it.all { c -> c.isDigit() || c == '.' } }
}

/** 当前版本对应的更新日志：先按完整版本号匹配，再退回前两位，最后取最新一条。 */
private fun changelogFor(version: String): ChangelogEntry? {
    val core = versionCore(version)
    if (core != null) {
        changelogData.firstOrNull { versionCore(it.version) == core }?.let { return it }
    }
    val parts = (core ?: return changelogData.firstOrNull()).split('.')
    if (parts.size >= 2) {
        val key = "${parts[0]}.${parts[1]}"
        changelogData.firstOrNull { entry ->
            val c = versionCore(entry.version) ?: return@firstOrNull false
            c == key || c.startsWith("$key.")
        }?.let { return it }
    }
    return changelogData.firstOrNull()
}

/** 带 `v` 前缀的版本号；非数字版本原样返回。 */
private fun displayVersion(version: String): String {
    val raw = version.trim().substringBefore('T').trim()
    val first = raw.firstOrNull() ?: return raw
    return if (first.isDigit()) "v$raw" else raw
}

/** 版本卡大号版本数字：显示完整版本号（如 1.6.116），位数多时自动缩字号。 */
private fun heroVersionText(version: String): String = versionCore(version) ?: displayVersion(version)

private fun heroVersionFontSize(text: String) = when {
    text.length <= 3 -> 64.sp
    text.length == 4 -> 58.sp
    text.length == 5 -> 50.sp
    text.length == 6 -> 44.sp
    else -> 38.sp
}

private fun backdropOpenProgress(value: Float): Float =
    ((1f - value) / (1f - MORPH_BACKGROUND_SHRINK)).coerceIn(0f, 1f)

private fun backdropCloseProgress(value: Float): Float =
    ((value - MORPH_BACKGROUND_SHRINK) / (1f - MORPH_BACKGROUND_SHRINK)).coerceIn(0f, 1f)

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
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val currentVersion = remember { BuildConfig.VERSION_NAME }
    val heroEntry = remember(currentVersion) { changelogFor(currentVersion) }

    val checking = updates.checking
    val hasUpdate = updates.hasUpdate
    val info = updates.info
    val heroHasUpdate = hasUpdate && info != null && !checking
    val changelogCard = remember(heroEntry, info) { changelogCardContent(heroEntry, info) }

    // ── 日志页翻转：与 NexioSchedule 同一套进度（flip 翻转 / grow 展开 / 背景快照缩放模糊）──
    var origin by remember { mutableStateOf<UpdateChangelogOrigin?>(null) }
    var open by remember { mutableStateOf(false) }
    var mounted by remember { mutableStateOf(false) }
    var settled by remember { mutableStateOf(false) }
    var pageReady by remember { mutableStateOf(false) }
    var pageLaidOut by remember { mutableStateOf(false) }
    val flip = remember { Animatable(0f) }
    val grow = remember { Animatable(0f) }
    val exclusions = rememberMorphSourceExclusions()
    val pageLayer = rememberGraphicsLayer()
    var recordRequest by remember { mutableIntStateOf(0) }
    val lastRecorded = remember { intArrayOf(-1) }
    var backdrop by remember { mutableStateOf<TransitionLayerSnapshot?>(null) }
    val backdropScale = remember { Animatable(1f) }
    val backdropBlur = remember { Animatable(0f) }
    val heroRect = remember { HeroRectRef() }

    suspend fun capturePageSnapshot(exclude: Set<Any> = emptySet()): TransitionLayerSnapshot? {
        if (exclude.isNotEmpty()) exclusions.excludeSources(exclude)
        try {
            recordRequest++
            while (lastRecorded[0] != recordRequest) withFrameNanos { }
            val snapshot = if (pageLayer.size.width > 0 && pageLayer.size.height > 0) {
                TransitionLayerSnapshot(pageLayer)
            } else {
                null
            }
            snapshot?.freezeSource()
            return snapshot
        } finally {
            if (exclude.isNotEmpty()) exclusions.restoreSources()
        }
    }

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
            backdrop = null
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
            UpdateActionStage.UpdateAvailable -> {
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

    // 检查结束的提示（失败原因 / 已是最新）
    var toastSerial by remember { mutableStateOf(updates.checkSerial) }
    LaunchedEffect(updates.checkSerial) {
        if (updates.checkSerial == toastSerial) return@LaunchedEffect
        toastSerial = updates.checkSerial
        when {
            updates.failed -> Toast.makeText(context, updates.failure, Toast.LENGTH_SHORT).show()
            !updates.hasUpdate -> Toast.makeText(context, t("已是最新版本"), Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(updates.error) {
        updates.error?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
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
            UpdateActionStage.UpdateAvailable, UpdateActionStage.Install -> {
                haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                updates.downloadOrInstall(context)
            }
            UpdateActionStage.Checking, UpdateActionStage.Downloading -> Unit
        }
    }

    Box(Modifier.fillMaxSize()) {
        // 更新页本体：录一层快照给翻转日志页当背景（缩到九成 + 模糊 + 压暗）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(NexioTheme.colorScheme.surface)
                .drawWithContent {
                    if (lastRecorded[0] != recordRequest) {
                        pageLayer.record { this@drawWithContent.drawContent() }
                        lastRecorded[0] = recordRequest
                        drawLayer(pageLayer)
                    } else if (backdrop == null) {
                        drawContent()
                    }
                },
        ) {
            CompositionLocalProvider(LocalMorphSourceExclusions provides exclusions) {
                UpdatePageContent(
                    currentVersion = currentVersion,
                    heroEntry = heroEntry,
                    heroHasUpdate = heroHasUpdate,
                    checking = checking,
                    changelogCard = changelogCard,
                    heroRect = heroRect,
                    stage = stage,
                    mix = actionMix.value,
                    cover = actionCover.value,
                    fading = stage == UpdateActionStage.Downloading && !downloadFadeDone,
                    onBack = onBack,
                    onAction = ::onActionClick,
                    onOpenChangelog = { rect ->
                        origin = UpdateChangelogOrigin(
                            rect = rect,
                            version = currentVersion,
                            entry = heroEntry,
                            hasUpdate = heroHasUpdate,
                            checking = checking,
                        )
                        pageReady = true
                        mounted = true
                        scope.launch {
                            backdropScale.snapTo(1f)
                            backdropBlur.snapTo(0f)
                            backdrop = capturePageSnapshot(setOf<Any>(UPDATE_CHANGELOG_SOURCE_ID))
                            open = true
                        }
                    },
                )
            }
        }

        // 背景快照：按 shrink 居中缩小，四周露出部分用镜像补齐，模糊跟着同一条进度
        backdrop?.let { snapshot ->
            MirroredSnapshotBackdrop(
                snapshot = snapshot,
                shrink = { backdropScale.value },
                backgroundColor = NexioTheme.colorScheme.surface,
                blurRadiusPx = { backdropBlur.value * density.density },
            )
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
    currentVersion: String,
    heroEntry: ChangelogEntry?,
    heroHasUpdate: Boolean,
    checking: Boolean,
    changelogCard: ChangelogCardContent?,
    heroRect: HeroRectRef,
    stage: UpdateActionStage,
    mix: Float,
    cover: Float,
    fading: Boolean,
    onBack: () -> Unit,
    onAction: () -> Unit,
    onOpenChangelog: (Rect) -> Unit,
) {
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val haptics = LocalHapticFeedback.current
    val title = t("更新")

    DetailPageBackdrop(
        recordKey = listOf(heroHasUpdate, checking, changelogCard, stage),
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
                    top = topBarContentTopPadding(scrollBehavior) + 8.dp,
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
                                hasUpdate = heroHasUpdate,
                                checking = checking,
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
                        CardExpand(visible = heroHasUpdate && changelogCard != null) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                changelogCard?.let { content -> ChangelogCard(content = content) }
                            }
                        }
                    }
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
                sampleTrack = {
                    scrollBehavior.state.heightOffset + scrollBehavior.edge.scrolledPx +
                        scrollBehavior.edge.overScrollPx
                },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                CollapsibleTopAppBar(
                    title = title,
                    largeTitle = title,
                    titleModifier = Modifier.padding(horizontal = 14.dp),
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

/** 底部悬浮按钮的五个阶段；只有 Check / UpdateAvailable / Install 可点。 */
internal enum class UpdateActionStage { Check, Checking, UpdateAvailable, Downloading, Install }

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
    mix: Float,
    cover: Float,
    backdrop: GlassBackdrop?,
    modifier: Modifier = Modifier,
    /** 正在褪色：文案仍是「立即更新」，等填充归零才开始报百分比。 */
    fading: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = remember { ContinuousCapsule() }
    val isDark = NexioTheme.isDark
    val blue = NexioTheme.colorScheme.primary
    val label = when (stage) {
        UpdateActionStage.Check -> t("检查更新")
        UpdateActionStage.Checking -> t("检查中…")
        UpdateActionStage.UpdateAvailable -> t("立即更新")
        UpdateActionStage.Downloading -> if (fading) t("立即更新") else "${t("下载中")} ${(cover * 100f).roundToInt()}%"
        UpdateActionStage.Install -> t("立即安装")
    }
    val enabled = stage == UpdateActionStage.Check ||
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
    val fillColor = lerp(idleFill, blue, mix.coerceIn(0f, 1f))
    val glassStyle = AppMaterialSettings.chromeGlassStyle(
        base = NexioGlassStyle,
        isDark = isDark,
        fill = CustomizeFill(fillColor),
        tone = BrightTone,
    )
    val glassEffects: GlassEffectScope.() -> Unit = remember(effectsOn, glassBlurDp, glassStyle) {
        {
            if (effectsOn) {
                blur(glassBlurDp.dp.toPx())
                runtimeShaderEffect(
                    key = UpdateActionGlassKey,
                    shaderString = SOFT_GLASS_LIVE_SHADER,
                    uniformShaderName = "content",
                ) {
                    applySoftGlass(style = glassStyle, width = size.width, height = size.height)
                }
            }
        }
    }
    // 只有「还没被蓝色填到的那一段」画在玻璃之上，是灰白；蓝色部分是玻璃本色，不额外盖东西。
    val trackColor = if (isDark) Color(0xFF34343A) else Color(0xFFE0E3E8)
    val surface: DrawScope.() -> Unit = remember(effectsOn, fillColor, trackColor, cover) {
        {
            if (!effectsOn) drawRect(fillColor)
            if (cover < 0.999f) {
                clipRect(left = size.width * cover.coerceIn(0f, 1f)) {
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
                        clipRect(right = size.width * cover) {
                            drawText(textLayout, color = Color.White.copy(alpha = mix), topLeft = topLeft)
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
    hasUpdate: Boolean,
    checking: Boolean,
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
                .cardEnterLayer(enter.value),
        ) {
            HeroCardFace(sheenOnEnter = true, highlighted = hasUpdate) { glass ->
                HeroCardFront(
                    version = version,
                    entry = entry,
                    hasUpdate = hasUpdate,
                    checking = checking,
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
private fun Modifier.cardEnterLayer(progress: Float): Modifier = graphicsLayer {
    alpha = progress
    translationY = (1f - progress) * 6.dp.toPx()
    val scale = 0.99f + 0.01f * progress
    scaleX = scale
    scaleY = scale
}

/** 版本卡下面那张日志卡的内容：版本号、日期、逐条说明。 */
private data class ChangelogCardContent(
    val version: String,
    val date: String,
    val items: List<String>,
)

/** 发布说明里以「- 」开头的行，去掉 Markdown 记号后当条目。 */
private fun notesItems(notes: String): List<String> = notes.lineSequence()
    .map { it.trim() }
    .filter { it.startsWith("- ") }
    .map { line ->
        line.removePrefix("- ")
            .replace("**", "")
            .replace("`", "")
            .trim()
    }
    .filter { it.isNotEmpty() }
    .take(40)
    .toList()

/**
 * 日志卡取数：优先用检查到的新版本发布说明，其次退回本地更新日志；
 * 检查到的新版本不在本地日志里时，日期留空。
 */
private fun changelogCardContent(
    entry: ChangelogEntry?,
    release: UpdateInfo?,
): ChangelogCardContent? {
    val notes = notesItems(release?.notes.orEmpty())
    if (release != null && notes.isNotEmpty()) {
        val local = changelogFor(release.tag)
        val date = local?.date.takeIf { versionCore(local?.version.orEmpty()) == versionCore(release.tag) }.orEmpty()
        return ChangelogCardContent(
            version = release.tag,
            date = date,
            items = notes,
        )
    }
    return entry?.let {
        ChangelogCardContent(it.version, it.date, it.changes)
    }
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
            Spacer(modifier = Modifier.height(13.dp))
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
                            text = t(item),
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
        return Outline.Rounded(
            RoundRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = height,
                topLeftCornerRadius = CornerRadius(corners.topLeft, corners.topLeft),
                topRightCornerRadius = CornerRadius(corners.topRight, corners.topRight),
                bottomRightCornerRadius = CornerRadius(corners.bottomRight, corners.bottomRight),
                bottomLeftCornerRadius = CornerRadius(corners.bottomLeft, corners.bottomLeft),
            ),
        )
    }
}

/** 被点开的版本卡：矩形与当时绘制的内容。翻转需发生在遮罩之上，因此由本层按同一矩形重画。 */
internal class UpdateChangelogOrigin(
    val rect: Rect,
    val version: String,
    val entry: ChangelogEntry?,
    val hasUpdate: Boolean,
    val checking: Boolean,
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
    val screenCorners = remember(densityScope) {
        com.haooz.nexioui.window.ScreenCornerRadiiPx.uniform(with(densityScope) { 28.dp.toPx() })
    }
    val maxCurvePx = with(densityScope) { HeroChangelogBackCurveDp.dp.toPx() }
    val frontCardGone by remember { derivedStateOf { flip() >= 0.5f } }
    val dimDark = NexioTheme.isDark
    val dimColor = if (dimDark) Color(0xFF2C2C2C) else Color.Black
    val dimMax = if (dimDark) MORPH_BACKGROUND_DIM else MORPH_BACKGROUND_DIM_LIGHT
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

        // 背景压暗随翻转加深，并拦截更新页的点击。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = (flip() * dimMax).coerceIn(0f, dimMax) }
                .background(dimColor)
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
                    HeroCardFace(highlighted = origin.hasUpdate, replayEnter = false) { glass ->
                        HeroCardFront(
                            version = origin.version,
                            entry = origin.entry,
                            hasUpdate = origin.hasUpdate,
                            checking = origin.checking,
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
    val title = t("更新日志")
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
                        top = topBarContentTopPadding(scrollBehavior) + 8.dp,
                        bottom = 60.dp,
                    ),
            ) {
                ChangelogList()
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
                sampleTrack = {
                    scrollBehavior.state.heightOffset + scrollBehavior.edge.scrolledPx +
                        scrollBehavior.edge.overScrollPx
                },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                CollapsibleTopAppBar(
                    title = title,
                    largeTitle = title,
                    titleModifier = Modifier.padding(horizontal = 14.dp),
                    scrollBehavior = scrollBehavior,
                    materialState = material,
                    startAction = { backdropAlpha, shadowAlpha ->
                        IconButton(
                            onClick = onClose,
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
                        entry.changes.forEach { change ->
                            Row(modifier = Modifier.padding(bottom = 2.dp)) {
                                NexioText(
                                    text = "• ",
                                    fontSize = 14.sp,
                                    lineHeight = 22.sp,
                                    color = NexioTheme.colorScheme.onSurfaceVariantActions,
                                )
                                NexioText(
                                    text = t(change),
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

/** 卡片表面：中性底色、顶部微光、掠过的高光与细描边，正反两面共用。 */
@Composable
private fun HeroCardFace(
    sheenOnEnter: Boolean = false,
    highlighted: Boolean = false,
    /** 浮层替身卡不重播进场动效。 */
    replayEnter: Boolean = true,
    content: @Composable (glass: GlassBackdrop?) -> Unit,
) {
    val shape = remember { ContinuousRoundedRectangle(20.dp) }
    val isDark = NexioTheme.isDark
    val baseCardColor = CardDefaults.defaultColors().color
    val primary = NexioTheme.colorScheme.primary
    // 掺入主色，使高光在浅色底上可见。
    val cardColor = remember(baseCardColor, primary, isDark) {
        lerp(baseCardColor, primary, if (isDark) 0.12f else 0.08f)
    }
    val onCard = NexioTheme.colorScheme.onSurface
    val cardBackdrop = rememberLayerBackdrop()
    val recordKey = remember(isDark, cardColor) { listOf(isDark, cardColor) }
    // 首次进场掠过一道高光，之后约每 9 秒重复一次。
    val sheen = remember { Animatable(0f) }
    LaunchedEffect(sheenOnEnter) {
        if (sheenOnEnter) {
            sheen.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
            while (true) {
                kotlinx.coroutines.delay(8000)
                sheen.snapTo(0f)
                sheen.animateTo(1f, tween(1200, easing = LinearEasing))
            }
        } else {
            sheen.snapTo(1f)
        }
    }
    // 格线随首次高光逐条显影；浮层替身卡直接落到终态，避免翻转期间逐帧重绘。
    val gridReveal = remember { Animatable(if (replayEnter) 0f else 1f) }
    LaunchedEffect(replayEnter) {
        if (replayEnter) {
            gridReveal.animateTo(1f, tween(1000, delayMillis = 100, easing = LinearEasing))
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                // 内容同样裁切，避免方形 ripple 溢出圆角。
                .clip(shape),
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .layerBackdrop(cardBackdrop, recordKey = recordKey)
                    .clip(shape)
                    .background(cardColor)
                    .drawBehind {
                        // 顶部叠加极淡白色，模拟玻璃受光。
                        drawRect(
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = if (isDark) 0.045f else 0.06f),
                                0.55f to Color.Transparent,
                            ),
                        )
                        // 格线从右上角向卡片内部渐隐。
                        val gridBrush = Brush.linearGradient(
                            colors = listOf(
                                onCard.copy(alpha = if (isDark) 0.05f else 0.035f),
                                Color.Transparent,
                            ),
                            start = Offset(size.width, 0f),
                            end = Offset(size.width * 0.34f, size.height * 0.92f),
                        )
                        val gridLeft = size.width * 0.46f
                        val gridBottom = size.height * 0.78f
                        val step = 20.dp.toPx()
                        // 格线随首次高光逐条显影：竖线从左到右，横线从上到下。
                        fun lineReveal(t: Float): Float =
                            ((gridReveal.value - t * 0.45f) / 0.55f).coerceIn(0f, 1f)
                        var gridX = gridLeft
                        while (gridX < size.width) {
                            val t = ((gridX - gridLeft) / (size.width - gridLeft)).coerceIn(0f, 1f)
                            drawLine(
                                brush = gridBrush,
                                start = Offset(gridX, 0f),
                                end = Offset(gridX, gridBottom),
                                strokeWidth = 0.6.dp.toPx(),
                                alpha = lineReveal(t),
                            )
                            gridX += step
                        }
                        var gridY = 0f
                        while (gridY < gridBottom) {
                            drawLine(
                                brush = gridBrush,
                                start = Offset(gridLeft, gridY),
                                end = Offset(size.width, gridY),
                                strokeWidth = 0.6.dp.toPx(),
                                alpha = lineReveal((gridY / gridBottom).coerceIn(0f, 1f)),
                            )
                            gridY += step
                        }
                        if (sheenOnEnter && sheen.value < 1f) {
                            val band = size.width * 0.55f
                            val startX = -band + (size.width + band * 2f) * sheen.value
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = if (isDark) 0.06f else 0.10f),
                                        Color.Transparent,
                                    ),
                                    startX = startX,
                                    endX = startX + band,
                                ),
                            )
                        }
                        // 顶边高光，比四周描边更亮。
                        drawLine(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = if (isDark) 0.16f else 0.40f),
                                    Color.Transparent,
                                ),
                            ),
                            start = Offset(size.width * 0.06f, 0.5.dp.toPx()),
                            end = Offset(size.width * 0.94f, 0.5.dp.toPx()),
                            strokeWidth = 0.8.dp.toPx(),
                        )
                    }
                    .border(
                        width = 0.8.dp,
                        color = onCard.copy(alpha = if (isDark) 0.10f else 0.06f),
                        shape = shape,
                    ),
            )
            content(cardBackdrop)
        }
        // 有新版本时外圈主色描边缓慢呼吸。
        if (highlighted) {
            val pulse = rememberInfiniteTransition(label = "updateBorderPulse")
            val borderAlpha by pulse.animateFloat(
                initialValue = 0.12f,
                targetValue = 0.32f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1800, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "updateBorderAlpha",
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(
                        width = 1.dp,
                        color = NexioTheme.colorScheme.primary.copy(alpha = borderAlpha),
                        shape = shape,
                    ),
            )
        }
    }
}

@Composable
private fun HeroCardFront(
    version: String,
    entry: ChangelogEntry?,
    hasUpdate: Boolean,
    checking: Boolean = false,
    glass: GlassBackdrop? = null,
    animateIn: Boolean = true,
    onOpenChangelog: () -> Unit,
) {
    val onCard = NexioTheme.colorScheme.onSurface
    val summary = NexioTheme.colorScheme.onSurfaceVariantSummary
    val heroNumber = heroVersionText(version)
    // 内容晚于卡片落定；浮层替身卡直接落到终态，避免点击瞬间重新淡入。
    val lift = remember(animateIn) { Animatable(if (animateIn) 0f else 1f) }
    LaunchedEffect(animateIn) {
        if (animateIn) {
            lift.animateTo(1f, tween(520, delayMillis = 80, easing = FastOutSlowInEasing))
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp, vertical = 20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeroMonogram()
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                NexioText(
                    text = "Pexiov",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.1).sp,
                    color = onCard.copy(alpha = 0.90f),
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.height(2.dp))
                NexioText(
                    text = displayVersion(version),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.3.sp,
                    color = summary,
                    maxLines = 1,
                )
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        Column(
            modifier = Modifier.graphicsLayer {
                alpha = lift.value
                translationY = (1f - lift.value) * 8.dp.toPx()
            },
        ) {
            AnimatedHeroVersion(heroNumber = heroNumber, color = onCard, animateIn = animateIn)
            if (entry != null) {
                Spacer(modifier = Modifier.height(9.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NexioText(
                        text = entry.date,
                        fontSize = 12.sp,
                        letterSpacing = 0.4.sp,
                        color = onCard.copy(alpha = 0.42f),
                        maxLines = 1,
                    )
                    if (entry.changes.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(3.dp)
                                .clip(CircleShape)
                                .background(onCard.copy(alpha = 0.22f)),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        NexioText(
                            text = "${entry.changes.size} ${t("项更新")}",
                            fontSize = 12.sp,
                            color = onCard.copy(alpha = 0.42f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.weight(1f))

        // 底部：左侧状态胶囊（纯状态，不可点），右侧更新日志入口（翻开整页日志）。
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UpdateStatusAction(
                hasUpdate = hasUpdate,
                checking = checking,
                glass = glass,
            )
            Spacer(modifier = Modifier.weight(1f))
            ChangelogLink(onClick = onOpenChangelog)
        }
    }
}

/** 版本号逐字上浮，按 30ms 错峰。 */
@Composable
private fun AnimatedHeroVersion(heroNumber: String, color: Color, animateIn: Boolean = true) {
    val chars = remember(heroNumber) { heroNumber.toList() }
    val fontSize = heroVersionFontSize(heroNumber)
    Row(verticalAlignment = Alignment.Bottom) {
        NexioText(
            text = "V ",
            fontSize = 23.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.5.sp,
            color = color.copy(alpha = 0.34f),
            modifier = Modifier.alignByBaseline(),
        )
        chars.forEachIndexed { index, ch ->
            val rise = remember(heroNumber, index, animateIn) {
                Animatable(if (animateIn) 0f else 1f)
            }
            LaunchedEffect(heroNumber, index, animateIn) {
                if (animateIn) {
                    rise.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = 440,
                            delayMillis = 120 + index * 30,
                            easing = FastOutSlowInEasing,
                        ),
                    )
                }
            }
            NexioText(
                text = ch.toString(),
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.5).sp,
                color = color,
                modifier = Modifier
                    .alignByBaseline()
                    // 先按自身边界裁切，再位移形成上浮遮罩。
                    .clipToBounds()
                    .graphicsLayer {
                        translationY = (1f - rise.value) * 72.dp.toPx()
                        alpha = rise.value
                    },
            )
        }
    }
}

/** 左上角应用图标，裁成与卡片一致的连续圆角并加细描边。 */
@Composable
private fun HeroMonogram() {
    val shape = remember { ContinuousRoundedRectangle(11.dp) }
    val isDark = NexioTheme.isDark
    val outline = if (isDark) {
        Color.White.copy(alpha = 0.16f)
    } else {
        NexioTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    }
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(shape)
            .border(width = 0.8.dp, color = outline, shape = shape),
    ) {
        AppIcon(size = 38.dp, modifier = Modifier.fillMaxSize())
    }
}

/**
 * 正面状态胶囊：发现新版本 / 检查中 / 暂无更新，三态同尺寸，避免版式跳动。
 *
 * 纯状态展示，不接收点击；跳日志页走右侧 [ChangelogLink]。
 */
@Composable
private fun UpdateStatusAction(
    hasUpdate: Boolean,
    checking: Boolean,
    glass: GlassBackdrop?,
) {
    val colorScheme = NexioTheme.colorScheme
    val isDark = NexioTheme.isDark
    val actionable = hasUpdate && !checking
    val isLightTheme = !isDark
    val tint = if (actionable) Color.White else colorScheme.onSurface.copy(alpha = 0.85f)
    val label = when {
        checking -> t("检查中…")
        hasUpdate -> t("发现新版本")
        else -> t("暂无更新")
    }
    val containerColor = if (actionable) {
        colorScheme.primary.copy(
            alpha = AppMaterialSettings.solidSurfaceAlpha(if (isLightTheme) 0.72f else 0.62f),
        )
    } else if (isLightTheme) {
        Color(0xFFFAFAFA).copy(AppMaterialSettings.glassSurfaceAlpha(0.76f, isLight = true))
    } else {
        Color(0xFF242424).copy(AppMaterialSettings.glassSurfaceAlpha(0.84f, isLight = false))
    }
    val solidSurface: DrawScope.() -> Unit = remember(containerColor) {
        { drawRect(containerColor) }
    }
    val capsule = remember { ContinuousCapsule() }
    val effectsOn = AppMaterialSettings.glassEffectsEnabled()
    val glassBlur = AppMaterialSettings.glassBlurDp()
    val glassStyle = AppMaterialSettings.chromeGlassStyle(
        base = NexioGlassStyle,
        isDark = isDark,
        // 与顶栏按钮同一 fill：中性用 ThemeFill，有新版本用 CustomizeFill(primary)。
        fill = if (actionable) CustomizeFill(colorScheme.primary) else ThemeFill,
        tone = BrightTone,
    )
    val effects: GlassEffectScope.() -> Unit = remember(effectsOn, glassBlur, glassStyle) {
        {
            if (effectsOn) {
                blur(glassBlur.dp.toPx())
                runtimeShaderEffect(
                    key = HeroPillGlassKey,
                    shaderString = SOFT_GLASS_LIVE_SHADER,
                    uniformShaderName = "content",
                ) {
                    applySoftGlass(style = glassStyle, width = size.width, height = size.height)
                }
            }
        }
    }
    val surfaceModifier = if (glass != null) {
        Modifier.drawBackdrop(
            backdrop = glass,
            shape = { capsule },
            effects = effects,
            layerBlock = {},
            // 开 shader 时表面交给 fill，避免底色盖住折射；无材质档必须保留容器色。
            onDrawSurface = if (effectsOn) null else solidSurface,
        )
    } else {
        Modifier
            .clip(capsule)
            .background(containerColor)
    }
    Row(
        modifier = surfaceModifier.padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(
            pulsing = checking,
            tint = when {
                actionable -> Color.White
                checking -> colorScheme.primary
                else -> colorScheme.onSurface.copy(alpha = 0.30f)
            },
        )
        Spacer(modifier = Modifier.width(7.dp))
        NexioText(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (actionable) FontWeight.Medium else FontWeight.Normal,
            color = tint,
            maxLines = 1,
        )
    }
}

/** 状态点：检查中扩散涟漪；三种状态宽度一致，避免胶囊宽度跳动。 */
@Composable
private fun StatusDot(
    pulsing: Boolean,
    tint: Color,
) {
    Box(
        modifier = Modifier.size(5.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (pulsing) {
            val transition = rememberInfiniteTransition(label = "heroStatusPulse")
            val pulse by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1200, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "heroStatusPulseRing",
            )
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .graphicsLayer {
                        val scale = 1f + pulse * 1.8f
                        scaleX = scale
                        scaleY = scale
                        alpha = (1f - pulse) * 0.42f
                    }
                    .clip(CircleShape)
                    .background(tint),
            )
        }
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(tint),
        )
    }
}

/** 底部「更新日志」入口，整块圆角区域可点击。 */
@Composable
private fun ChangelogLink(onClick: () -> Unit) {
    val summary = NexioTheme.colorScheme.onSurfaceVariantSummary
    Row(
        modifier = Modifier
            .clip(ContinuousRoundedRectangle(12.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NexioText(
            text = t("更新日志"),
            fontSize = 13.5.sp,
            color = summary,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = NexioIcons.ChevronForward,
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = summary,
        )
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
            if (gesture <= 0f) return@collect
            if (!sawGesture) {
                sawGesture = true
                base = currentInitial().coerceIn(0f, 1f)
                currentGestureStart()
            }
            currentOnProgress(base * (1f - gesture).coerceIn(0f, 1f))
        }
    }
}
