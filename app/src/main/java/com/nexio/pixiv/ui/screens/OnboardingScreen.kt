package com.nexio.pixiv.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.checkbox.Checkbox
import com.haooz.nexioui.checkbox.CheckboxDefaults
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OptionDropdownMenu
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Check
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.Link
import com.haooz.nexioui.icon.extended.Lock
import com.haooz.nexioui.icon.extended.Notes
import com.haooz.nexioui.icon.extended.Promotions
import com.haooz.nexioui.icon.extended.Translate
import com.haooz.nexioui.icon.extended.Tune
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppHttp
import com.nexio.pixiv.data.AppLanguage
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.BookmarkVisibility
import com.nexio.pixiv.data.ExternalOpen
import com.nexio.pixiv.data.HomeTab
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.LangSettings
import com.nexio.pixiv.data.ThemeMode
import com.nexio.pixiv.ui.components.AppIcon
import com.nexio.pixiv.ui.components.switches.SwitchPreference
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import com.nexio.pixiv.ui.navigationItem
import com.nexio.pixiv.ui.theme.NexioPixivTheme
import com.nexio.pixiv.ui.screens.OnboardingText as Words

private enum class Step { Language, Notice, Privacy, Home, Setup, Gestures, Finish }

private val accent: Color
    @Composable get() = if (NexioTheme.isDark) Color(0xFF82E4E2) else Color(0xFF006D77)

private val ink: Color
    @Composable get() = if (NexioTheme.isDark) Color(0xFFF0F7FF) else Color(0xFF142D40)

private val paper: Color
    @Composable get() = if (NexioTheme.isDark) Color(0xDF202E3C) else Color(0xDFFFFFFF)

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
        OnboardingContent(onFinish, onExit, startAtPrivacy)
    }
}

@Composable
private fun OnboardingContent(onFinish: () -> Unit, onExit: () -> Unit, startAtPrivacy: Boolean) {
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
    var finished by remember { mutableStateOf(false) }
    val pages = updateTransition(step, label = "onboarding")
    val context = LocalContext.current
    // 引导页下拉菜单的玻璃采样层：只录背景光场，菜单浮在上面才有磨砂玻璃和投影
    val menuBand = rememberLayerBackdrop()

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

    fun advance() {
        if (!opened || finished || pages.currentState != step) return
        if (step != Step.Language && !agreed) return
        // 离开隐私政策页之前必须先勾选同意
        if (step >= Step.Privacy && !privacyAgreed) return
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
        onFinish()
    }

    BackHandler(onBack = ::back)
    // 为下拉选择提供独立的 NexioUI 弹层宿主，首次启动无需先创建主页面。
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { com.haooz.nexioui.overlaydialog.NexioPopupHost() },
    ) { _ ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            WelcomeGlow(step, Modifier.fillMaxSize().layerBackdrop(menuBand, recordKey = step))
            ActivationScreen(
                opened = opened,
                onOpen = { opened = true },
                firstRowColor = if (LangSettings.current == AppLanguage.System) accent else paper,
            ) { motion ->
                val height = maxHeight
                val interactive = opened && motion.ready
                val wide = maxWidth >= 620.dp && maxWidth > maxHeight
                val compact = maxHeight < 540.dp
                Column(
                    modifier = Modifier.align(Alignment.TopCenter)
                        .then(if (interactive) Modifier else Modifier.clearAndSetSemantics { })
                        .widthIn(max = if (wide) 960.dp else 560.dp)
                        .fillMaxSize()
                        .padding(horizontal = if (maxWidth < 360.dp) 16.dp else 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    StepBar(step, with(motion) { Modifier.chrome(bottom = false) }) { if (opened) back() }
                    pages.AnimatedContent(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        transitionSpec = {
                            val direction = if (targetState > initialState) 1 else -1
                            val enter = fadeIn(tween(260, 60)) + scaleIn(tween(350), initialScale = 0.96f) +
                                slideInHorizontally(tween(350)) { direction * it / 6 }
                            val exit = fadeOut(tween(160)) + scaleOut(tween(200), targetScale = 0.98f) +
                                slideOutHorizontally(tween(200)) { -direction * it / 9 }
                            enter togetherWith exit
                        },
                    ) { page ->
                        PageLayout(page, wide, motion, height, interactive) {
                            when (page) {
                                Step.Language -> LanguageChoices(motion, interactive) { language ->
                                    if (opened && page == step && language != LangSettings.current) {
                                        agreed = false
                                        privacyAgreed = false
                                        LangSettings.select(context.applicationContext, language)
                                    }
                                }
                                Step.Notice -> Notice(agreed) { if (page == step) agreed = it }
                                Step.Privacy -> PrivacyPolicy(privacyAgreed) { if (page == step) privacyAgreed = it }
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
                                    backdrop = menuBand,
                                    onColumns = { columns = it },
                                    onMaterial = { material = it },
                                    onEch = { ech = it },
                                    onTheme = { themeId = it.id },
                                    onFeedColumns = { feedColumns = it },
                                    onFeedShelf = { feedShelf = it },
                                    onFeedUsers = { feedUsers = it },
                                    onFeedNew = { feedNew = it },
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
                                )
                            }
                        }
                    }
                    val enabled = !finished && (
                        step == Step.Language ||
                            (agreed && (step < Step.Privacy || privacyAgreed))
                        )
                    Button(
                        onClick = { if (interactive) advance() },
                        enabled = enabled,
                        modifier = with(motion) { Modifier.chrome(bottom = true) }
                            .padding(vertical = if (compact) 6.dp else 20.dp).widthIn(max = 480.dp).fillMaxWidth(),
                        cornerRadius = 30.dp,
                        minHeight = if (compact) 48.dp else 56.dp,
                        colors = ButtonDefaults.buttonColors(
                            color = accent,
                            contentColor = if (NexioTheme.isDark) Color(0xFF092C34) else Color.White,
                            disabledColor = ink.copy(alpha = 0.09f),
                            disabledContentColor = ink.copy(alpha = 0.5f),
                        ),
                    ) {
                        NexioText(
                            text = if (step == Step.Finish) Words.start else Words.next,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeGlow(step: Step, modifier: Modifier = Modifier) {
    val dark = NexioTheme.isDark
    val position = animateFloatAsState(step.ordinal.toFloat() / Step.entries.lastIndex, tween(650), label = "glow")
    Spacer(
        modifier.drawWithCache {
            val base = if (dark) listOf(Color(0xFF162338), Color(0xFF0C131F)) else listOf(Color(0xFFE5EFFF), Color(0xFFF8FBFF))
            val sky = Brush.verticalGradient(base)
            val x = position.value
            val radius = size.minDimension * 0.95f
            val aqua = Brush.radialGradient(
                listOf(Color(0xFF72E5DD).copy(alpha = if (dark) 0.19f else 0.48f), Color.Transparent),
                center = Offset(size.width * (0.12f + x * 0.76f), size.height * 0.24f),
                radius = radius.coerceAtLeast(1f),
            )
            val iris = Brush.radialGradient(
                listOf(Color(0xFFB098FF).copy(alpha = if (dark) 0.2f else 0.34f), Color.Transparent),
                center = Offset(size.width * (1f - x), size.height * 0.46f),
                radius = (radius * 1.15f).coerceAtLeast(1f),
            )
            onDrawBehind {
                drawRect(sky)
                drawRect(aqua)
                drawRect(iris)
            }
        },
    )
}

@Composable
private fun StepBar(step: Step, modifier: Modifier, onBack: () -> Unit) {
    Box(modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.align(Alignment.CenterStart).size(48.dp).clip(CircleShape)
                .clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(NexioIcons.ChevronBackward, Words.back, tint = ink, modifier = Modifier.size(25.dp))
        }
        Row(
            Modifier.semantics { contentDescription = "${step.ordinal + 1} / ${Step.entries.size}" },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Step.entries.forEach { item ->
                val width by animateDpAsState(if (item == step) 24.dp else 6.dp, tween(280), label = "step")
                Spacer(Modifier.size(width, 6.dp).background(if (item == step) accent else ink.copy(alpha = 0.18f), CircleShape))
            }
        }
    }
}

@Composable
private fun PageLayout(
    step: Step,
    wide: Boolean,
    motion: ActivationMotion,
    height: Dp,
    interactive: Boolean,
    content: @Composable () -> Unit,
) {
    val header = with(motion) { Modifier.header(height) }
    val scroll = rememberScrollState()
    // 先占据视口再允许内容滚动。短页面垂直居中，长页面从顶部开始。
    val body = Modifier.fillMaxSize().verticalScroll(scroll, enabled = interactive).padding(vertical = 12.dp)
    if (wide) {
        Row(body, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Box(Modifier.weight(0.8f)) { PageHeader(step, header) }
            Box(Modifier.weight(1.2f)) { content() }
        }
    } else {
        Column(body, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            PageHeader(step, header)
            Spacer(Modifier.height(24.dp))
            content()
        }
    }
}

@Composable
private fun PageHeader(step: Step, modifier: Modifier) {
    val brand = step == Step.Finish
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (brand) {
            Box(contentAlignment = Alignment.Center) {
                AppIcon(84.dp, Modifier.continuousClip(24.dp))
                Icon(
                    NexioIcons.Basic.Check,
                    null,
                    tint = paper.copy(alpha = 1f),
                    modifier = Modifier.align(Alignment.BottomEnd).size(30.dp)
                        .background(accent, CircleShape).border(2.dp, paper, CircleShape).padding(5.dp),
                )
            }
        } else {
            Icon(
                when (step) {
                    Step.Language -> NexioIcons.Translate
                    Step.Notice -> NexioIcons.Lock
                    Step.Privacy -> NexioIcons.Notes
                    Step.Home -> NexioIcons.Promotions
                    Step.Gestures -> NexioIcons.FavoritesFill
                    else -> NexioIcons.Tune
                },
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(60.dp).background(paper, CircleShape).padding(14.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        if (brand) {
            NexioText(Words.ready, color = ink.copy(alpha = 0.76f), fontSize = 16.sp)
        }
        NexioText(
            text = when (step) {
                Step.Language -> Words.language
                Step.Finish -> "Pexiov"
                Step.Notice -> Words.notice
                Step.Privacy -> Words.privacy
                Step.Home -> Words.home
                Step.Gestures -> Words.gestures
                Step.Setup -> Words.setup
            },
            modifier = Modifier.semantics { heading() },
            color = ink,
            fontSize = if (brand) 40.sp else 28.sp,
            lineHeight = if (brand) 48.sp else 36.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        val hint = when (step) {
            Step.Language, Step.Notice, Step.Privacy -> null
            Step.Home -> Words.homeHint
            Step.Gestures -> Words.practiceHint
            Step.Setup -> Words.setupHint
            Step.Finish -> Words.readyHint
        }
        if (hint != null) {
            NexioText(
                hint,
                Modifier.padding(top = 8.dp),
                color = ink.copy(alpha = 0.76f),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun LanguageChoices(motion: ActivationMotion, interactive: Boolean, onSelect: (AppLanguage) -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppLanguage.entries.forEachIndexed { index, language ->
            val selected = language == LangSettings.current
            Row(
                modifier = with(motion) { Modifier.languageRow(index) }
                    .fillMaxWidth().heightIn(min = 60.dp).continuousClip(20.dp)
                    .background(if (selected) accent else paper)
                    .selectable(selected, enabled = interactive, role = Role.RadioButton, onClick = { onSelect(language) })
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val color = if (selected) {
                    if (NexioTheme.isDark) Color(0xFF092C34) else Color.White
                } else {
                    ink
                }
                NexioText(
                    if (language == AppLanguage.System) Words.system else I18n.t(language.label),
                    modifier = Modifier.weight(1f),
                    color = color,
                    fontSize = 17.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                )
                if (selected) Icon(NexioIcons.Basic.Check, null, tint = color, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun Notice(agreed: Boolean, onAgree: (Boolean) -> Unit) {
    val context = LocalContext.current
    val japanese = I18n.locale.language == "ja"
    val policy = if (japanese) "https://policies.pixiv.net/" else "https://policies.pixiv.net/en.html"
    val privacy = if (japanese) "https://policies.pixiv.net/ja/privacy_policy.html" else "https://policies.pixiv.net/en/privacy_policy.html"
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.defaultColors(color = paper),
            insideMargin = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        ) {
            NoticeParagraph(null, Words.rights)
            NoticeParagraph(Words.dataTitle, Words.data)
            NoticeParagraph(Words.optionalTitle, Words.optional)
            HorizontalDivider(Modifier.padding(top = 12.dp))
            listOf(Words.termsLink to policy, Words.privacyLink to privacy).forEach { (title, url) ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .clickable(role = Role.Button) {
                            if (!ExternalOpen.open(context, url)) {
                                Toast.makeText(context, Words.linkError, Toast.LENGTH_SHORT).show()
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NexioText(title, Modifier.weight(1f), color = accent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Icon(NexioIcons.Link, null, tint = accent, modifier = Modifier.size(20.dp))
                }
            }
        }
        ConsentRow(agreed, Words.consent, onAgree)
    }
}

/** 隐私政策：说明匿名统计、本机数据与联网请求，勾选同意后才能继续。 */
@Composable
private fun PrivacyPolicy(agreed: Boolean, onAgree: (Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.defaultColors(color = paper),
            insideMargin = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        ) {
            NoticeParagraph(null, Words.privacyIntro)
            NoticeParagraph(Words.privacyStatsTitle, Words.privacyStats)
            NoticeParagraph(Words.privacyLocalTitle, Words.privacyLocal)
            NoticeParagraph(Words.privacyFeedbackTitle, Words.privacyFeedback)
        }
        ConsentRow(agreed, Words.privacyConsent, onAgree)
    }
}

/** 同意勾选行：声明页与隐私政策页共用。 */
@Composable
private fun ConsentRow(agreed: Boolean, label: String, onAgree: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).continuousClip(18.dp)
            .toggleable(value = agreed, role = Role.Checkbox, onValueChange = onAgree)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            state = if (agreed) ToggleableState.On else ToggleableState.Off,
            onClick = null,
            colors = CheckboxDefaults.colors(
                checkedBackgroundColor = accent,
                checkedForegroundColor = if (NexioTheme.isDark) Color(0xFF092C34) else Color.White,
                uncheckedBackgroundColor = ink.copy(alpha = 0.24f),
            ),
        )
        Spacer(Modifier.width(10.dp))
        NexioText(label, color = ink, fontSize = 15.sp, lineHeight = 22.sp)
    }
}

@Composable
private fun NoticeParagraph(title: String?, text: String) {
    Spacer(Modifier.height(10.dp))
    if (title != null) {
        NexioText(title, color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
    }
    NexioText(text, color = ink.copy(alpha = 0.82f), fontSize = 15.sp, lineHeight = 22.sp)
}

@Composable
private fun StartPageChoices(tab: HomeTab, choose: (HomeTab) -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HomeTab.entries.forEach { page ->
            val item = page.navigationItem()
            val selected = page == tab
            val color = if (!selected) ink else if (NexioTheme.isDark) Color(0xFF092C34) else Color.White
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).continuousClip(20.dp)
                    .background(if (selected) accent else paper)
                    .selectable(selected, role = Role.RadioButton, onClick = { choose(page) })
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(item.icon, null, tint = color, modifier = Modifier.size(24.dp))
                NexioText(item.label, Modifier.weight(1f), color = color, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                if (selected) Icon(NexioIcons.Basic.Check, null, tint = color, modifier = Modifier.size(22.dp))
            }
        }
    }
}

/** 演示只持有临时界面状态，不引用账号、作品或收藏仓库。 */
@Composable
private fun GestureLesson() {
    var starred by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(BookmarkVisibility.PRIVATE) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.defaultColors(color = paper),
            insideMargin = PaddingValues(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(accent.copy(alpha = 0.12f))
                        .combinedClickable(
                            role = Role.Button,
                            onClick = {
                                starred = !starred
                                expanded = false
                            },
                            onLongClickLabel = Words.holdStar,
                            onLongClick = { expanded = !expanded },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (starred) NexioIcons.FavoritesFill else NexioIcons.Favorites,
                        if (starred) I18n.t(R.string.remove_favorite) else I18n.t(R.string.add_favorite),
                        tint = accent,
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
                BookmarkOptions(modes.map { it.label }, modes.indexOf(mode)) { mode = modes[it] }
            }
            NoticeParagraph(null, Words.tapStar)
            NoticeParagraph(Words.holdStar, Words.visibilityHint)
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.defaultColors(color = paper),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) {
            NoticeParagraph(null, Words.muteTip)
            NoticeParagraph(Words.tagGestures, Words.tagHint)
            NoticeParagraph(Words.readerGestures, Words.readerHint)
            NoticeParagraph(Words.mangaTranslate, Words.mangaTranslateHint)
            NoticeParagraph(Words.moreTitle, Words.moreHint)
            Spacer(Modifier.height(6.dp))
        }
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
    backdrop: GlassBackdrop,
    onColumns: (Int) -> Unit,
    onMaterial: (String) -> Unit,
    onEch: (Boolean) -> Unit,
    onTheme: (ThemeMode) -> Unit,
    onFeedColumns: (Int) -> Unit,
    onFeedShelf: (Boolean) -> Unit,
    onFeedUsers: (Boolean) -> Unit,
    onFeedNew: (Boolean) -> Unit,
) {
    val materials = remember {
        if (AppMaterialSettings.isMaterialSelectable()) {
            AppMaterialSettings.entries().map { it.first }.filter(AppMaterialSettings::isLevelCapable)
        } else {
            listOf(AppMaterialSettings.level)
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.defaultColors(color = paper)) {
            SetupMenu(Words.theme, ThemeMode.entries, theme, Words::themeLabel, backdrop, onTheme)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            SetupMenu(Words.columns, (1..5).toList(), columns, Words::columnLabel, backdrop, onColumns)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            SetupMenu(Words.material, materials, material, Words::materialLabel, backdrop, onMaterial)
        }
        SmallTitle(Words.feed, textColor = ink.copy(alpha = 0.72f))
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.defaultColors(color = paper)) {
            SetupMenu(Words.feedColumns, (1..4).toList(), feedColumns, Words::feedColumnLabel, backdrop, onFeedColumns)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            SwitchPreference(title = Words.feedShelf, checked = feedShelf, onCheckedChange = onFeedShelf)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            SwitchPreference(title = Words.feedUsers, checked = feedUsers, onCheckedChange = onFeedUsers)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            SwitchPreference(title = Words.feedNew, checked = feedNew, onCheckedChange = onFeedNew)
        }
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.defaultColors(color = paper)) {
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
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(color = paper),
        insideMargin = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    ) {
        SummaryRow(Words.home, I18n.t(tab.label))
        SummaryRow(Words.theme, Words.themeLabel(theme))
        SummaryRow(Words.columns, Words.columnLabel(columns))
        SummaryRow(Words.material, Words.materialLabel(material))
        SummaryRow(Words.feedColumns, Words.feedColumnLabel(feedColumns))
        SummaryRow(Words.feedTabs, Words.feedTabsSummary(feedShelf, feedUsers, feedNew))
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
