package com.nexio.pixiv.lint

import com.android.tools.lint.client.api.IssueRegistry
import com.android.tools.lint.client.api.Vendor
import com.android.tools.lint.detector.api.CURRENT_API
import com.android.tools.lint.detector.api.Category
import com.android.tools.lint.detector.api.Implementation
import com.android.tools.lint.detector.api.Issue
import com.android.tools.lint.detector.api.Severity

class PexiovIssueRegistry : IssueRegistry() {
    override val vendor = Vendor(
        vendorName = "Pexiov",
        identifier = ":lint-rules",
        feedbackUrl = "https://github.com/Rinrroy/Pexiov/issues",
    )
    override val api = CURRENT_API
    override val minApi = CURRENT_API
    override val issues = listOf(
        DataAccessDetector.PREFS,
        DataAccessDetector.HTTP,
        DataAccessDetector.JSON,
        RepositoryDetector.FORMATTING,
        ScreenDetector.GLASS,
        ScreenDetector.POPUP,
        RepositoryDetector.CREDENTIALS,
    )
}

internal fun Implementation.rule(
    id: String,
    title: String,
    explanation: String,
    category: Category = Category.CORRECTNESS,
): Issue = Issue.create(id, title, explanation, category, 8, Severity.ERROR, this)
