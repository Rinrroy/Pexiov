package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t

/** 隐私政策的一节：标题 + 若干段正文。 */
internal data class PolicySectionText(val title: String, val paragraphs: List<String>)

/**
 * 隐私政策全文（简体 / 繁體 / English / 日本語）。
 * 与引导页、设置里的隐私页说明保持一致；内容有实质变更时记得同步 PrivacyConsent.CURRENT_VERSION。
 */
internal object PrivacyPolicyText {
    val updated get() = t(R.string.privacy_updated)

    val sections: List<PolicySectionText>
        get() = listOf(
            PolicySectionText(
                t(R.string.privacy_scope_title),
                listOf(
                    t(R.string.privacy_scope_paragraph_1),
                ),
            ),
            PolicySectionText(
                t(R.string.privacy_analytics_title),
                listOf(
                    t(R.string.privacy_analytics_paragraph_1),
                    t(R.string.privacy_analytics_paragraph_2),
                ),
            ),
            PolicySectionText(
                t(R.string.privacy_storage_title),
                listOf(
                    t(R.string.privacy_storage_paragraph_1),
                ),
            ),
            PolicySectionText(
                t(R.string.privacy_in_app_feedback_title),
                listOf(
                    t(R.string.privacy_in_app_feedback_paragraph_1),
                ),
            ),
            PolicySectionText(
                t(R.string.privacy_network_title),
                listOf(
                    t(R.string.privacy_network_paragraph_1),
                ),
            ),
            PolicySectionText(
                t(R.string.privacy_your_choices_title),
                listOf(
                    t(R.string.privacy_your_choices_paragraph_1),
                ),
            ),
            PolicySectionText(
                t(R.string.privacy_contact_title),
                listOf(
                    t(R.string.privacy_contact_paragraph_1),
                ),
            ),
        )
}
