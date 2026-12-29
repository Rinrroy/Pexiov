package com.nexio.pixiv.lint

import com.android.tools.lint.detector.api.Category
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Implementation
import com.android.tools.lint.detector.api.JavaContext
import com.android.tools.lint.detector.api.Scope
import com.android.tools.lint.detector.api.SourceCodeScanner
import com.intellij.psi.PsiMethod
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.uast.UCallExpression

class DataAccessDetector : Detector(), SourceCodeScanner {
    override fun getApplicableMethodNames() = listOf(
        "getSharedPreferences", "getString", "getBoolean", "getInt", "getLong",
        "putString", "putBoolean", "putInt", "putLong",
    )

    override fun visitMethodCall(context: JavaContext, node: UCallExpression, method: PsiMethod) {
        if (context.isTestSource || context.file.endsWith("data/PrefsKeys.kt")) return
        val key = node.valueArguments.firstOrNull() ?: return
        if (key.sourcePsi is KtStringTemplateExpression) {
            context.report(PREFS, node, context.getLocation(key), "请在 PrefsKeys 中定义偏好文件名或键名")
        }
    }

    override fun getApplicableConstructorTypes() = listOf(
        "okhttp3.OkHttpClient", "okhttp3.OkHttpClient.Builder", "com.google.gson.Gson", "com.google.gson.GsonBuilder",
    )

    override fun visitConstructor(context: JavaContext, node: UCallExpression, constructor: PsiMethod) {
        if (context.isTestSource || context.file.extension != "kt") return
        val http = constructor.containingClass?.qualifiedName?.startsWith("okhttp3.") == true
        val owner = if (http) "AppHttp" else "AppJson"
        if (context.file.endsWith("data/$owner.kt")) return
        val issue = if (http) HTTP else JSON
        val message = if (http) "请复用 AppHttp.client 或 AppHttp.newBuilder()" else "请复用 AppJson.gson"
        context.report(issue, node, context.getNameLocation(node), message)
    }

    companion object {
        private val implementation = Implementation(DataAccessDetector::class.java, Scope.JAVA_FILE_SCOPE)
        val PREFS = implementation.rule("PexiovPrefsKeys", "统一定义偏好键名", "偏好文件名和键名集中在 PrefsKeys 中维护。")
        val HTTP = implementation.rule(
            "PexiovHttpClient", "复用网络客户端", "通过 AppHttp 共享连接池、调度器和 HTTP/2 连接。", Category.PERFORMANCE,
        )
        val JSON = implementation.rule(
            "PexiovGson", "复用 Gson", "通过 AppJson 复用 Gson 和已缓存的类型适配器。", Category.PERFORMANCE,
        )
    }
}
