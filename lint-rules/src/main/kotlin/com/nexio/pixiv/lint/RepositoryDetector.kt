package com.nexio.pixiv.lint

import com.android.tools.lint.detector.api.Category
import com.android.tools.lint.detector.api.Context
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.GradleScanner
import com.android.tools.lint.detector.api.Implementation
import com.android.tools.lint.detector.api.Location
import com.android.tools.lint.detector.api.Scope
import java.io.File
import java.io.IOException
import java.util.Properties

class RepositoryDetector : Detector(), GradleScanner {
    override fun checkMergedProject(context: Context) {
        val app = context.project.dir
        val root = app.parentFile
        val build = app.resolve("build.gradle.kts")
        val editor = root.resolve(".editorconfig")
        val attributes = root.resolve(".gitattributes")
        val ignore = root.resolve(".gitignore")
        if (!editor.hasLine { it.startsWith("ktlint_code_style") && '=' in it }) {
            context.report(FORMATTING, Location.create(editor), "请在 .editorconfig 中设置 ktlint_code_style")
        }
        if (!attributes.hasLine { it.isNotEmpty() }) {
            context.report(FORMATTING, Location.create(attributes), "请提供非空的 .gitattributes")
        }
        if (!build.hasLine { it.startsWith("alias(libs.plugins.ktlint)") && !it.contains("apply false") }) {
            context.report(FORMATTING, Location.create(build), "请在 app 模块启用 ktlint 插件")
        }
        if (!ignore.hasLine { it == "local.properties" }) {
            context.report(CREDENTIALS, Location.create(ignore), "请将 local.properties 加入 .gitignore")
        }
        if (root.resolve(".git").exists()) {
            try {
                checkGit(context, root, ignore)
            } catch (_: IOException) {
                context.report(CREDENTIALS, Location.create(ignore), "无法检查 Git 受控文件，请检查 Git 环境和文件权限")
            }
        }
    }

    private fun File.hasLine(predicate: (String) -> Boolean): Boolean =
        isFile && useLines { lines -> lines.any { predicate(it.trim()) } }

    private fun checkGit(context: Context, root: File, ignore: File) {
        if (root.git("ls-files", "--error-unmatch", "--", "local.properties")) {
            context.report(CREDENTIALS, Location.create(ignore), "local.properties 已被 Git 跟踪，请移出索引并轮换凭据")
        }
        val local = root.resolve("local.properties")
        if (!local.isFile) return
        val properties = Properties().apply { local.inputStream().use { load(it) } }
        for (key in listOf("PIXSHAFT_CLIENT_ID", "PIXSHAFT_CLIENT_SECRET")) {
            val value = properties.getProperty(key)?.trim().orEmpty()
            if (value.isEmpty()) continue
            // 只通过标准输入传入匹配值，避免凭据出现在命令行、源码摘录或报告中。
            if (root.git("grep", "-qF", "-f", "-", "--", ".", ":!local.properties", input = value)) {
                context.report(CREDENTIALS, Location.create(ignore), "Git 受控文件中包含 $key 的值，请移除并轮换凭据")
            }
        }
    }

    private fun File.git(vararg args: String, input: String = ""): Boolean {
        val process = ProcessBuilder("git", *args)
            .directory(this)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        process.outputStream.bufferedWriter().use { it.write(input) }
        return when (process.waitFor()) {
            0 -> true
            1 -> false
            else -> throw IOException("Git 检查失败")
        }
    }

    companion object {
        private val implementation = Implementation(RepositoryDetector::class.java, Scope.GRADLE_SCOPE)
        val FORMATTING = implementation.rule(
            "PexiovFormatting", "维护工程格式约定", "保留 .editorconfig、.gitattributes 和 app 模块的 ktlint 插件。",
        )
        val CREDENTIALS = implementation.rule(
            "PexiovCredentials", "避免提交本地凭据", "local.properties 和 PixShaft 凭据值必须放在版本控制之外。", Category.SECURITY,
        )
    }
}
