package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.ThemeMode
import com.nexio.pixiv.ui.glass.AppMaterialSettings

/** 跟随应用当前生效的语言，包括系统语言。导航标签仍共用 I18n 的译文。 */
internal object OnboardingText {
    val back get() = t(R.string.back)
    val next get() = t(R.string.onboarding_next)
    val start get() = t(R.string.onboarding_start)
    val language get() = t(R.string.onboarding_language)
    val system get() = t(R.string.onboarding_system)

    val notice get() = t(R.string.onboarding_notice)
    val rights get() = t(R.string.onboarding_rights)
    val dataTitle get() = t(R.string.onboarding_data_title)
    val data get() = t(R.string.onboarding_data)
    val optionalTitle get() = t(R.string.onboarding_optional_title)
    val optional get() = t(R.string.onboarding_optional)
    val termsLink get() = t(R.string.onboarding_terms_link)
    val privacyLink get() = t(R.string.onboarding_privacy_link)
    val linkError get() = t(R.string.onboarding_link_error)
    val consent get() = t(R.string.onboarding_consent)

    val privacy get() = t(R.string.onboarding_privacy)
    val privacyIntro get() = t(R.string.onboarding_privacy_intro)
    val privacyStatsTitle get() = t(R.string.onboarding_privacy_stats_title)
    val privacyStats get() = t(R.string.onboarding_privacy_stats)
    val privacyLocalTitle get() = t(R.string.onboarding_privacy_local_title)
    val privacyLocal get() = t(R.string.onboarding_privacy_local)
    val privacyFeedbackTitle get() = t(R.string.onboarding_privacy_feedback_title)
    val privacyFeedback get() = t(R.string.onboarding_privacy_feedback)
    val privacyConsent get() = t(R.string.onboarding_privacy_consent)

    val homeHint get() = t(R.string.onboarding_home_hint)
    val gestures get() = t(R.string.onboarding_gestures)
    val practiceHint get() = t(R.string.onboarding_practice_hint)
    val tryStar get() = t(R.string.onboarding_try_star)
    val practiceStarred get() = t(R.string.onboarding_practice_starred)
    val tryVisibility get() = t(R.string.onboarding_try_visibility)
    val tapStar get() = t(R.string.onboarding_tap_star)
    val holdStar get() = t(R.string.onboarding_hold_star)
    val visibilityHint get() = t(R.string.onboarding_visibility_hint)
    val muteTip get() = t(R.string.onboarding_mute_tip)
    val tagGestures get() = t(R.string.onboarding_tag_gestures)
    val tagHint get() = t(R.string.onboarding_tag_hint)
    val readerGestures get() = t(R.string.onboarding_reader_gestures)
    val moreTitle get() = t(R.string.onboarding_more_title)
    val moreHint get() = t(R.string.onboarding_more_hint)
    val readerHint get() = t(R.string.onboarding_reader_hint)

    val mangaTranslate get() = t(R.string.manga_translation)
    val mangaTranslateHint get() = t(R.string.onboarding_manga_translate_hint)

    val setup get() = t(R.string.onboarding_setup)
    val setupHint get() = t(R.string.onboarding_setup_hint)
    val home get() = t(R.string.start_page)
    val columns get() = t(R.string.onboarding_columns)
    fun columnLabel(count: Int) = I18n.quantity(R.plurals.onboarding_columns, count)
    val theme get() = t(R.string.theme_mode)
    fun themeLabel(mode: ThemeMode) = when (mode) {
        ThemeMode.SYSTEM -> system
        ThemeMode.LIGHT -> t(R.string.light)
        ThemeMode.DARK -> t(R.string.dark)
    }
    val feed get() = t(R.string.onboarding_feed)
    val feedColumns get() = t(R.string.feed_columns)
    fun feedColumnLabel(count: Int) = when (count) {
        1 -> t(R.string.feed_column_one)
        2 -> t(R.string.feed_column_two)
        3 -> t(R.string.feed_column_three)
        else -> t(R.string.feed_column_four)
    }
    val feedTabs get() = t(R.string.feed_tabs)
    val feedShelf get() = t(R.string.followed_series_list)
    val feedUsers get() = t(R.string.my_pixiv)
    val feedNew get() = t(R.string.label_new)
    val feedTabsNone get() = t(R.string.onboarding_feed_tabs_none)
    fun feedTabsSummary(shelf: Boolean, users: Boolean, fresh: Boolean): String {
        val on = buildList {
            if (shelf) add(feedShelf)
            if (users) add(feedUsers)
            if (fresh) add(feedNew)
        }
        return on.joinToString(" · ").ifEmpty { feedTabsNone }
    }

    val material get() = t(R.string.onboarding_material)
    fun materialLabel(level: String) = when (level) {
        AppMaterialSettings.BEST -> t(R.string.soft_glass)
        AppMaterialSettings.LIQUID -> t(R.string.liquid_glass)
        AppMaterialSettings.BALANCED -> t(R.string.frosted_glass)
        else -> t(R.string.solid)
    }
    val ech get() = t(R.string.direct_connection_ech)
    val echHint get() = t(R.string.onboarding_ech_hint)
    val echUnsupported get() = t(R.string.requires_android_17_or_later)
    val enabled get() = t(R.string.onboarding_enabled)
    val disabled get() = t(R.string.onboarding_disabled)
    val ready get() = t(R.string.onboarding_ready)
    val readyHint get() = t(R.string.onboarding_ready_hint)
}
