package com.nexio.pixiv.lint

import com.android.tools.lint.detector.api.Context
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Implementation
import com.android.tools.lint.detector.api.JavaContext
import com.android.tools.lint.detector.api.Scope
import com.android.tools.lint.detector.api.SourceCodeScanner
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.psiUtil.collectDescendantsOfType
import org.jetbrains.kotlin.psi.psiUtil.parents

class ScreenDetector : Detector(), SourceCodeScanner {
    override fun beforeCheckFile(context: Context) {
        if (context !is JavaContext || context.isTestSource) return
        val file = context.psiFile as? KtFile ?: return
        if (!file.packageFqName.asString().endsWith(".ui.screens")) return
        val calls = file.collectDescendantsOfType<KtCallExpression>()
        if (calls.any { it.callName == "NexioSubPage" } && calls.none { it.argument("popupHost") != null }) {
            for (dialog in calls.filter { it.callName == "OverlayDialog" }) {
                context.report(POPUP, dialog, context.getNameLocation(dialog), "请为二级页的 Scaffold 配置 popupHost = { NexioPopupHost() }")
            }
        }
        for (page in calls.filter { it.callName == "DetailPageBackdrop" }) {
            val content = page.argument("content") as? KtLambdaExpression ?: continue
            val hasHost = page.parents.filterIsInstance<KtCallExpression>().any { it.argument("popupHost") != null }
            checkContent(context, content, hasHost)
        }
    }

    private fun checkContent(context: JavaContext, content: KtLambdaExpression, hasHost: Boolean) {
        val sampledLayer = content.valueParameters.getOrNull(1)?.name ?: "backdrop"
        val controls = content.collectDescendantsOfType<KtCallExpression> { it.callName in glassControls }
        for (control in controls) {
            // 使用页面外层 popupHost 的下拉菜单在采样层外绘制。
            if (hasHost && control.callName in menus && control.argument("renderInRootScaffold")?.text == "false") continue
            val layer = control.argument("liquidGlassBackdrop") ?: control.argument("backdrop")
            if (layer != null && layer.text != sampledLayer && layer.text != "backdrop") continue
            context.report(GLASS, control, context.getNameLocation(control), GLASS_MESSAGE)
        }
        for (ref in content.collectDescendantsOfType<KtNameReferenceExpression> { it.text == "IconButtonDefaults" }) {
            if (ref.parents.none { it in controls }) {
                context.report(GLASS, ref, context.getLocation(ref), GLASS_MESSAGE)
            }
        }
    }

    private val KtCallExpression.callName get() = calleeExpression?.text

    private fun KtCallExpression.argument(name: String): KtExpression? =
        valueArguments.firstOrNull { it.getArgumentName()?.asName?.asString() == name }?.getArgumentExpression()

    companion object {
        private val menus = setOf("MorphDropdownMenu", "OptionDropdownMenu")
        private val glassControls = menus + setOf("IconButton", "SegmentedControl", "GlassBackdrop")
        private const val GLASS_MESSAGE = "请将玻璃控件移到 overlay、headerOverlay 或使用独立的采样层"
        private val implementation = Implementation(ScreenDetector::class.java, Scope.JAVA_FILE_SCOPE)
        val GLASS = implementation.rule(
            "PexiovGlassInBackdrop", "避免玻璃控件采样自身", "DetailPageBackdrop 的 content 会被录制，采样自身会导致渲染线程递归崩溃。",
        )
        val POPUP = implementation.rule(
            "PexiovPopupHost", "二级页弹窗需要页面级宿主", "为 NexioSubPage 提供 popupHost，避免 OverlayDialog 在采样层内绘制。",
        )
    }
}
