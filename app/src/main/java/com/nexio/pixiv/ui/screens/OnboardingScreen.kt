package com.nexio.pixiv.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.haooz.nexioui.checkbox.Checkbox
import com.haooz.nexioui.checkbox.CheckboxDefaults
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OptionDropdownMenu
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppHttp
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.BookmarkVisibility
import com.nexio.pixiv.data.ExternalOpen
import com.nexio.pixiv.data.HomeTab
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.LangSettings
import com.nexio.pixiv.data.NovelReaderSettings
import com.nexio.pixiv.data.ReaderPageAnimation
import com.nexio.pixiv.data.ThemeMode
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.components.switches.SwitchPreference
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import com.nexio.pixiv.ui.navigationItem
import com.nexio.pixiv.ui.screens.OnboardingText as Words
import com.nexio.pixiv.ui.theme.NexioPixivTheme
import com.nexio.pixiv.ui.theme.PexiovLightColorScheme

private enum class Step { Language, Notice, Privacy, Home, Setup, Gestures, Finish }

private val ink = Color(0xFF1A1A1A)
private val summaryColor = Color(0x80000000)

@Composable
internal fun OnboardingScreen(onFinish: () -> Unit, onExit: () -> Unit, startAtPrivacy: Boolean = false) {
    // 引导页固定浅色，不跟随应用/系统深色模式（同 NexioSchedule 的引导）：
    // 系统栏图标跟着换成深色，退出时按应用当前主题还原。
    val activity = LocalActivity.current
    val night = isSystemInDarkTheme()
    DisposableEffect(activity) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.isAppearanceLightStatusBars = true
        controller?.isAppearanceLightNavigationBars = true
        onDispose {
            val dark = AppSettings.themeMode.isDark(night)
            controller?.isAppearanceLightStatusBars = !dark
            controller?.isAppearanceLightNavigationBars = !dark
        }
    }
    NexioPixivTheme(isDark = false) {
        // 不让壁纸取色将中间步骤的开关和主按钮染成另一套颜色，固定用 Pexiov 暖色语板。
        NexioTheme(isDark = false, colorScheme = PexiovLightColorScheme) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val layout = GuideLayout(maxWidth, maxHeight, WindowInsets.safeDrawing.asPaddingValues())
                OnboardingContent(layout, onFinish, onExit, startAtPrivacy)
            }
        }
    }
}

@Composable
private fun OnboardingContent(layout: GuideLayout, onFinish: () -> Unit, onExit: () -> Unit, startAtPrivacy: Boolean) {
    var opened by rememberSaveable { mutableStateOf(startAtPrivacy) }
    var step by rememberSaveable { mutableStateOf(if (startAtPrivacy) Step.Privacy else Step.Language) }
    var agreed by rememberSaveable { mutableStateOf(startAtPrivacy) }
    var privacyAgreed by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(AppSettings.startTab) }
    var columns by rememberSaveable { mutableIntStateOf(AppSettings.gridColumns) }
    var material by rememberSaveable { mutableStateOf(AppMaterialSettings.level) }
    var themeId by rememberSaveable { mutableStateOf(AppSettings.themeMode.id) }
    var ech by rememberSaveable { mutableStateOf(AppHttp.directEnabled) }
    var feedColumns by rememberSaveable { mutableIntStateOf(AppSettings.feedColumns) }
    var feedShelf by rememberSaveable { mutableStateOf(AppSettings.feedShowShelf) }
    var feedUsers by rememberSaveable { mutableStateOf(AppSettings.feedShowUsers) }
    var feedNew by rememberSaveable { mutableStateOf(AppSettings.feedShowNew) }
    var viewerScroll by rememberSaveable { mutableStateOf(AppSettings.readMode != 0) }
    var novelScroll by rememberSaveable { mutableStateOf(NovelReaderSettings.style.pageAnimation == ReaderPageAnimation.SCROLL) }
    var topBarToTop by rememberSaveable { mutableStateOf(AppSettings.topBarScrollToTop) }
    var showAi by rememberSaveable { mutableStateOf(AppSettings.showAi) }
    var localFeatures by rememberSaveable { mutableStateOf(AppSettings.localFeaturesEnabled) }
    var finished by remember { mutableStateOf(false) }
    val pages = updateTransition(step, label = "onboarding")
    val reduced = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    val motion = rememberActivationMotion(opened, reduced)
    val backdrop = rememberLayerBackdrop()
    val context = LocalContext.current

    fun back() {
        if (finished) return
        when {
            !opened -> onExit()
            // 从隐私同意页直接进入（撤回同意 / 首次同意门槛）：返回即退出，不能跳过同意
            startAtPrivacy && step == Step.Privacy -> onExit()
            step == Step.Language -> opened = false
            else -> step = Step.entries[step.ordinal - 1]
        }
    }

    fun canContinue() = opened && !finished && when (step) {
        Step.Language -> motion.ready
        Step.Notice -> agreed
        else -> agreed && privacyAgreed
    }

    fun advance() {
        if (!canContinue() || pages.currentState != step) return
        // 只从隐私页进入（更新后重新同意 / 撤回同意）：同意完直接完成，不必再把首次引导走一遍
        if (startAtPrivacy && step == Step.Privacy) {
            finished = true
            onFinish()
            return
        }
        if (step != Step.Finish) {
            step = Step.entries[step.ordinal + 1]
            return
        }
        // 直到最后一次明确确认才写设置。升级安装沿用原值，未变动的键不写回。
        finished = true
        if (tab != AppSettings.startTab) AppSettings.updateStartTab(tab)
        if (columns != AppSettings.gridColumns) AppSettings.updateGridColumns(columns)
        val theme = ThemeMode.fromId(themeId)
        if (theme != AppSettings.themeMode) AppSettings.updateThemeMode(theme)
        if (material != AppMaterialSettings.level && AppMaterialSettings.isMaterialSelectable()) {
            AppMaterialSettings.persistAndApply(material)
        }
        if (AppHttp.supported && ech != AppHttp.directEnabled) AppHttp.setDirect(ech)
        if (feedColumns != AppSettings.feedColumns) AppSettings.updateFeedColumns(feedColumns)
        if (feedShelf != AppSettings.feedShowShelf) AppSettings.updateFeedShowShelf(feedShelf)
        if (feedUsers != AppSettings.feedShowUsers) AppSettings.updateFeedShowUsers(feedUsers)
        if (feedNew != AppSettings.feedShowNew) AppSettings.updateFeedShowNew(feedNew)
        if (viewerScroll != (AppSettings.readMode != 0)) AppSettings.updateReadMode(if (viewerScroll) 1 else 0)
        if (novelScroll != (NovelReaderSettings.style.pageAnimation == ReaderPageAnimation.SCROLL)) {
            NovelReaderSettings.update {
                it.copy(pageAnimation = if (novelScroll) ReaderPageAnimation.SCROLL else ReaderPageAnimation.SLIDE)
            }
        }
        if (topBarToTop != AppSettings.topBarScrollToTop) AppSettings.updateTopBarScrollToTop(topBarToTop)
        if (showAi != AppSettings.showAi) AppSettings.updateShowAi(showAi)
        if (localFeatures != AppSettings.localFeaturesEnabled) AppSettings.updateLocalFeaturesEnabled(localFeatures)
        onFinish()
    }

    BackHandler(onBack = ::back)
    // 为下拉选择提供独立的 NexioUI 弹层宿主，首次启动无需先创建主页面。
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { com.haooz.nexioui.overlaydialog.NexioPopupHost() },
        // 顶栏和底栏共享正文的采样层，玻璃按钮不参与换页时的缩放和模糊。
        topBar = {
            if (opened || motion.showPage) {
                GuideBackButton(
                    layout = layout,
                    backdrop = backdrop,
                    onBack = { if (opened) back() },
                    modifier = Modifier.graphicsLayer {
                        alpha = ActivationFade.transform(motion.page.value.segment(100, 200)) * motion.pageAlpha
                    },
                )
            }
        },
        bottomBar = {
            if (opened || motion.showPage) {
                GuideFooter(
                    layout = layout,
                    enabled = canContinue(),
                    onContinue = ::advance,
                    modifier = with(motion) { Modifier.footer(layout.screenHeight) },
                    finishBackdrop = if (step == Step.Finish) backdrop else null,
                ) {
                    pages.AnimatedContent(
                        contentAlignment = Alignment.BottomCenter,
                        transitionSpec = {
                            (fadeIn(tween(140, delayMillis = 130)) togetherWith fadeOut(tween(130)))
                                .using(SizeTransform(clip = false) { _, _ -> tween(270) })
                        },
                    ) { page ->
                        when (page) {
                            Step.Notice -> ConsentRow(agreed, Words.consent) { if (page == step) agreed = it }
                            Step.Privacy -> ConsentRow(privacyAgreed, Words.privacyConsent) { if (page == step) privacyAgreed = it }
                            else -> Unit
                        }
                    }
                }
            }
        },
    ) { padding ->
        pages.AnimatedContent(
            modifier = Modifier.fillMaxSize().layerBackdrop(backdrop, alwaysRecord = true).background(GuideBackground),
            transitionSpec = {
                (fadeIn(tween(270)) + scaleIn(tween(270), initialScale = 0.98f)) togetherWith
                    (fadeOut(tween(270)) + scaleOut(tween(270), targetScale = 0.98f))
            },
        ) { page ->
            if (page == Step.Language) {
                ActivationScreen(
                    layout = layout,
                    motion = motion,
                    reduced = reduced,
                    opened = opened,
                    onOpen = { opened = true },
                    onSelect = { language ->
                        if (opened && step == Step.Language && language != LangSettings.current) {
                            agreed = false
                            privacyAgreed = false
                            LangSettings.select(context.applicationContext, language)
                        }
                    },
                )
                return@AnimatedContent
            }
            val blur by transition.animateFloat(transitionSpec = { tween(270) }, label = "stepBlur") {
                if (it == EnterExitState.Visible) 0f else 8f
            }
            SetupPage(
                page = page,
                layout = layout,
                padding = padding,
                modifier = Modifier.graphicsLayer {
                    val radius = blur.dp.toPx()
                    renderEffect = if (radius > 0.01f) BlurEffect(radius, radius) else null
                }.then(if (page == step) Modifier else Modifier.clearAndSetSemantics { }),
            ) {
                when (page) {
                    Step.Language -> Unit
                    Step.Notice -> Notice()
                    Step.Privacy -> PrivacyPolicy()
                    Step.Home -> StartPageChoices(tab) { if (step == page) tab = it }
                    Step.Gestures -> GestureLesson()
                    Step.Setup -> Setup(
                        columns,
                        material,
                        ech,
                        ThemeMode.fromId(themeId),
                        feedColumns,
                        feedShelf,
                        feedUsers,
                        feedNew,
                        viewerScroll,
                        novelScroll,
                        topBarToTop,
                        showAi,
                        localFeatures,
                        backdrop = backdrop,
                        onColumns = { columns = it },
                        onMaterial = { material = it },
                        onEch = { ech = it },
                        onTheme = { themeId = it.id },
                        onFeedColumns = { feedColumns = it },
                        onFeedShelf = { feedShelf = it },
                        onFeedUsers = { feedUsers = it },
                        onFeedNew = { feedNew = it },
                        onViewerScroll = { viewerScroll = it },
                        onNovelScroll = { novelScroll = it },
                        onTopBarToTop = { topBarToTop = it },
                        onShowAi = { showAi = it },
                        onLocalFeatures = { localFeatures = it },
                    )
                    Step.Finish -> Summary(
                        tab,
                        columns,
                        material,
                        ech,
                        ThemeMode.fromId(themeId),
                        feedColumns,
                        feedShelf,
                        feedUsers,
                        feedNew,
                        viewerScroll,
                        novelScroll,
                        topBarToTop,
                        showAi,
                        localFeatures,
                    )
                }
            }
        }
    }
}

/** 正文向上滚入透明顶栏，底部为操作区留出空间。 */
@Composable
private fun SetupPage(
    page: Step,
    layout: GuideLayout,
    padding: PaddingValues,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val finish = page == Step.Finish
    Box(modifier.fillMaxSize()) {
        if (finish) {
            val reduced = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
            val glow = remember { ActivationMotion(opened = false, reduced = true) }
            ActivationGlow(glow, 0.dp, 0.dp, reduced, Modifier.fillMaxSize())
        }
        Column(
            modifier = Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())
                .guideScroll(rememberScrollState(), layout.contentTop),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (finish) Arrangement.Center else Arrangement.Top,
        ) {
            if (finish) {
                FinishHero(layout, content)
            } else {
                PageHeader(page, layout)
                Column(Modifier.width(layout.width)) { content() }
                Spacer(Modifier.height(34.dp))
            }
        }
    }
}

@Composable
private fun PageHeader(step: Step, layout: GuideLayout) {
    val (title, hint) = when (step) {
        Step.Notice -> Words.notice to Words.rights
        Step.Privacy -> Words.privacy to Words.privacyIntro
        Step.Home -> Words.home to Words.homeHint
        Step.Setup -> Words.setup to Words.setupHint
        Step.Gestures -> Words.gestures to Words.practiceHint
        else -> return
    }
    val icon = Modifier.padding(top = 10.dp, bottom = 6.dp).size(layout.icon)
    when (step) {
        Step.Notice -> GuideAnimation(R.raw.onboarding_terms, icon)
        Step.Setup -> GuideAnimation(R.raw.onboarding_settings, icon)
        else -> {
            val vector = when (step) {
                Step.Privacy -> PexiovIcons.Privacy
                Step.Home -> PexiovIcons.Startup
                else -> PexiovIcons.Heart
            }
            val enter = remember { Animatable(0f) }
            LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 130f)) }
            Icon(
                vector,
                contentDescription = null,
                tint = GuideAccent,
                modifier = icon.graphicsLayer {
                    scaleX = 0.65f + 0.35f * enter.value
                    scaleY = scaleX
                    alpha = enter.value.coerceIn(0f, 1f)
                    if (step == Step.Home) rotationZ = (enter.value - 1f) * 55f
                },
            )
        }
    }
    Column(
        Modifier.width(layout.width + 32.dp).heightIn(min = layout.titleHeight),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GuideTitle(title)
        NexioText(
            hint,
            Modifier.padding(top = 6.dp, start = 16.dp, end = 16.dp),
            color = summaryColor,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
        )
    }
    Spacer(Modifier.height(layout.gap))
}

@Composable
private fun FinishHero(layout: GuideLayout, summary: @Composable () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.width(layout.width).padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        GuideBrand(minOf(layout.icon * 1.4f, layout.width * 0.32f))
        NexioText(
            Words.readyHint,
            Modifier.padding(top = 12.dp),
            color = ink.copy(alpha = 0.64f),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        NexioText(
            if (expanded) Words.collapse else Words.review,
            Modifier.clip(ContinuousCapsule).clickable(role = Role.Button) { expanded = !expanded }
                .padding(horizontal = 20.dp, vertical = 14.dp),
            fontSize = 15.sp,
            color = GuideBrandInk,
            fontWeight = FontWeight.Medium,
        )
        AnimatedVisibility(visible = expanded) {
            Box(Modifier.padding(top = 10.dp)) { summary() }
        }
    }
}

@Composable
private fun GuideCard(
    padding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth().guideGlass().continuousClip(20.dp).padding(padding), content = content)
}

@Composable
private fun Notice() {
    val context = LocalContext.current
    val japanese = I18n.locale.language == "ja"
    val policy = if (japanese) "https://policies.pixiv.net/" else "https://policies.pixiv.net/en.html"
    val privacy = if (japanese) "https://policies.pixiv.net/ja/privacy_policy.html" else "https://policies.pixiv.net/en/privacy_policy.html"
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GuideCard(PaddingValues(horizontal = 18.dp, vertical = 12.dp)) {
            NoticeParagraph(Words.dataTitle, Words.data)
            NoticeParagraph(Words.optionalTitle, Words.optional)
        }
        GuideCard {
            listOf(Words.termsLink to policy, Words.privacyLink to privacy).forEachIndexed { index, (title, url) ->
                if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 18.dp))
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button) {
                        if (!ExternalOpen.open(context, url)) {
                            Toast.makeText(context, Words.linkError, Toast.LENGTH_SHORT).show()
                        }
                    }.padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NexioText(title, Modifier.weight(1f), color = ink, fontSize = 17.sp)
                    Icon(PexiovIcons.Links, null, tint = summaryColor, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun PrivacyPolicy() {
    GuideCard(PaddingValues(horizontal = 18.dp, vertical = 12.dp)) {
        NoticeParagraph(Words.privacyStatsTitle, Words.privacyStats)
        NoticeParagraph(Words.privacyLocalTitle, Words.privacyLocal)
        NoticeParagraph(Words.privacyFeedbackTitle, Words.privacyFeedback)
    }
}

/** 同意勾选行：声明页与隐私政策页共用。 */
@Composable
private fun ConsentRow(agreed: Boolean, label: String, onAgree: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp).heightIn(min = 48.dp).continuousClip(18.dp)
            .toggleable(value = agreed, role = Role.Checkbox, onValueChange = onAgree)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            state = if (agreed) ToggleableState.On else ToggleableState.Off,
            onClick = null,
            colors = CheckboxDefaults.colors(
                checkedBackgroundColor = GuideAccent,
                checkedForegroundColor = Color.White,
                uncheckedBackgroundColor = Color(0xFFEDEDED),
                uncheckedForegroundColor = summaryColor,
            ),
        )
        Spacer(Modifier.width(8.dp))
        NexioText(label, color = ink, fontSize = 14.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun NoticeParagraph(title: String?, text: String) {
    Spacer(Modifier.height(8.dp))
    if (title != null) {
        NexioText(title, color = ink, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(5.dp))
    }
    NexioText(text, color = Color(0xA6000000), fontSize = 14.sp, lineHeight = 21.sp)
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun StartPageChoices(tab: HomeTab, choose: (HomeTab) -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(CardGap)) {
        HomeTab.entries.forEach { page ->
            val item = page.navigationItem()
            GuideChoice(
                text = item.label,
                selected = page == tab,
                icon = item.icon,
                modifier = Modifier.guideGlass(),
                onSelect = { choose(page) },
            )
        }
    }
}

/** 演示只持有临时界面状态，不引用账号、作品或收藏仓库。 */
@Composable
private fun GestureLesson() {
    var starred by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(BookmarkVisibility.PRIVATE) }
    val segmentBackdrop = rememberLayerBackdrop()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GuideCard(PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            Row(
                Modifier.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.size(56.dp).clip(ContinuousCapsule).background(GuideAccent.copy(alpha = 0.12f))
                        .combinedClickable(
                            role = Role.Button,
                            onClick = {
                                starred = !starred
                                expanded = false
                            },
                            onLongClickLabel = Words.holdStarAction,
                            onLongClick = { expanded = !expanded },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (starred) PexiovIcons.HeartFilled else PexiovIcons.Heart,
                        if (starred) I18n.t(R.string.liked) else I18n.t(R.string.like),
                        tint = GuideAccent,
                        modifier = Modifier.size(28.dp),
                    )
                }
                NexioText(
                    text = if (expanded) Words.tryVisibility else if (starred) Words.practiceStarred else Words.tryStar,
                    modifier = Modifier.weight(1f),
                    color = ink,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (expanded) {
                val modes = BookmarkVisibility.entries
                SegmentedControl(
                    options = modes.map { it.label },
                    selectedIndex = modes.indexOf(mode),
                    onSelect = { mode = modes[it] },
                    backdrop = segmentBackdrop,
                    surfaceAlpha = 0f,
                    selectOnPress = true,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                )
            }
            HorizontalDivider()
            GestureTip(Words.tapStarTitle, Words.tapStar)
            HorizontalDivider()
            GestureTip(Words.holdStar, Words.visibilityHint)
        }
        GuideCard(PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            GestureTip(Words.muteTitle, Words.muteTip)
            HorizontalDivider()
            GestureTip(Words.tagGestures, Words.tagHint)
            HorizontalDivider()
            GestureTip(Words.readerGestures, Words.readerHint)
            HorizontalDivider()
            GestureTip(Words.mangaTranslate, Words.mangaTranslateHint)
            HorizontalDivider()
            GestureTip(Words.moreTitle, Words.moreHint)
        }
    }
}

/** 手势页统一的「小标题 + 一行说明」排版。 */
@Composable
private fun GestureTip(title: String, text: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 11.dp)) {
        NexioText(title, color = ink, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(3.dp))
        NexioText(text, color = Color(0xA6000000), fontSize = 14.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun Setup(
    columns: Int,
    material: String,
    ech: Boolean,
    theme: ThemeMode,
    feedColumns: Int,
    feedShelf: Boolean,
    feedUsers: Boolean,
    feedNew: Boolean,
    viewerScroll: Boolean,
    novelScroll: Boolean,
    topBarToTop: Boolean,
    showAi: Boolean,
    localFeatures: Boolean,
    backdrop: GlassBackdrop,
    onColumns: (Int) -> Unit,
    onMaterial: (String) -> Unit,
    onEch: (Boolean) -> Unit,
    onTheme: (ThemeMode) -> Unit,
    onFeedColumns: (Int) -> Unit,
    onFeedShelf: (Boolean) -> Unit,
    onFeedUsers: (Boolean) -> Unit,
    onFeedNew: (Boolean) -> Unit,
    onViewerScroll: (Boolean) -> Unit,
    onNovelScroll: (Boolean) -> Unit,
    onTopBarToTop: (Boolean) -> Unit,
    onShowAi: (Boolean) -> Unit,
    onLocalFeatures: (Boolean) -> Unit,
) {
    val materials = remember {
        if (AppMaterialSettings.isMaterialSelectable()) {
            AppMaterialSettings.entries().map { it.first }.filter(AppMaterialSettings::isLevelCapable)
        } else {
            listOf(AppMaterialSettings.level)
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GuideCard {
            SetupMenu(Words.theme, ThemeMode.entries, theme, Words::themeLabel, backdrop, onTheme)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            SetupMenu(Words.columns, (1..5).toList(), columns, Words::columnLabel, backdrop, onColumns)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            SetupMenu(Words.material, materials, material, Words::materialLabel, backdrop, onMaterial)
        }
        SmallTitle(Words.feed, textColor = summaryColor)
        GuideCard {
            SetupMenu(Words.feedColumns, (1..4).toList(), feedColumns, Words::feedColumnLabel, backdrop, onFeedColumns)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            SwitchPreference(title = Words.feedShelf, checked = feedShelf, onCheckedChange = onFeedShelf)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            SwitchPreference(title = Words.feedUsers, checked = feedUsers, onCheckedChange = onFeedUsers)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            SwitchPreference(title = Words.feedNew, checked = feedNew, onCheckedChange = onFeedNew)
        }
        SmallTitle(Words.viewingReading, textColor = summaryColor)
        GuideCard {
            SetupMenu(Words.viewingMode, listOf(false, true), viewerScroll, Words::pageModeLabel, backdrop, onViewerScroll)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            SetupMenu(Words.novelPageMode, listOf(false, true), novelScroll, Words::pageModeLabel, backdrop, onNovelScroll)
        }
        SmallTitle(Words.browseContent, textColor = summaryColor)
        GuideCard {
            SwitchPreference(title = Words.topBarScrollToTop, checked = topBarToTop, onCheckedChange = onTopBarToTop)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            SwitchPreference(
                title = Words.aiWorks,
                summary = Words.aiWorksHint,
                checked = showAi,
                onCheckedChange = onShowAi,
            )
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            SwitchPreference(
                title = Words.localFeatures,
                summary = Words.localFeaturesHint,
                checked = localFeatures,
                onCheckedChange = onLocalFeatures,
            )
        }
        GuideCard {
            SwitchPreference(
                title = Words.ech,
                summary = if (AppHttp.supported) Words.echHint else Words.echUnsupported,
                checked = ech,
                enabled = AppHttp.supported,
                onCheckedChange = onEch,
            )
        }
    }
}

@Composable
private fun <T> SetupMenu(
    title: String,
    options: List<T>,
    value: T,
    label: (T) -> String,
    backdrop: GlassBackdrop,
    onSelect: (T) -> Unit,
) {
    OptionDropdownMenu(
        title = title,
        enabled = options.size > 1,
        renderInRootScaffold = false,
        liquidGlassBackdrop = backdrop,
        entry = DropdownEntry(
            items = options.map { option ->
                DropdownItem(text = label(option), selected = option == value, onClick = { onSelect(option) })
            },
        ),
    )
}

@Composable
private fun Summary(
    tab: HomeTab,
    columns: Int,
    material: String,
    ech: Boolean,
    theme: ThemeMode,
    feedColumns: Int,
    feedShelf: Boolean,
    feedUsers: Boolean,
    feedNew: Boolean,
    viewerScroll: Boolean,
    novelScroll: Boolean,
    topBarToTop: Boolean,
    showAi: Boolean,
    localFeatures: Boolean,
) {
    GuideCard(PaddingValues(horizontal = 18.dp, vertical = 12.dp)) {
        SummaryRow(Words.home, I18n.t(tab.label))
        SummaryRow(Words.theme, Words.themeLabel(theme))
        SummaryRow(Words.columns, Words.columnLabel(columns))
        SummaryRow(Words.material, Words.materialLabel(material))
        SummaryRow(Words.feedColumns, Words.feedColumnLabel(feedColumns))
        SummaryRow(Words.feedTabs, Words.feedTabsSummary(feedShelf, feedUsers, feedNew))
        SummaryRow(Words.viewingMode, Words.pageModeLabel(viewerScroll))
        SummaryRow(Words.novelPageMode, Words.pageModeLabel(novelScroll))
        SummaryRow(Words.topBarScrollToTop, if (topBarToTop) Words.enabled else Words.disabled)
        SummaryRow(Words.aiWorks, if (showAi) Words.enabled else Words.disabled)
        SummaryRow(Words.localFeatures, if (localFeatures) Words.enabled else Words.disabled)
        if (AppHttp.supported) SummaryRow(Words.ech, if (ech) Words.enabled else Words.disabled)
    }
}

@Composable
private fun SummaryRow(title: String, value: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        NexioText(title, Modifier.weight(1f), color = ink.copy(alpha = 0.75f), fontSize = 15.sp)
        NexioText(value, Modifier.weight(1f), color = ink, fontSize = 15.sp, textAlign = TextAlign.End, fontWeight = FontWeight.Medium)
    }
}
