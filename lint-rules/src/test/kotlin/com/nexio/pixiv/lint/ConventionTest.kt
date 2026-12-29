package com.nexio.pixiv.lint

import com.android.tools.lint.checks.infrastructure.TestFiles.kotlin
import com.android.tools.lint.checks.infrastructure.TestFiles.source
import com.android.tools.lint.checks.infrastructure.TestLintTask.lint
import com.android.tools.lint.checks.infrastructure.TestMode
import com.android.tools.lint.client.api.LintListener.EventType
import org.junit.Test

class ConventionTest {
    @Test
    fun dataAccess() {
        lint().issues(DataAccessDetector.PREFS, DataAccessDetector.HTTP, DataAccessDetector.JSON)
            .testModes(TestMode.DEFAULT)
            .files(
                kotlin("package okhttp3\nclass OkHttpClient { class Builder }").to("src/okhttp3/OkHttpClient.kt"),
                kotlin("package com.google.gson\nclass Gson\nclass GsonBuilder").to("src/com/google/gson/Gson.kt"),
                kotlin(
                    """
                    package example
                    import okhttp3.OkHttpClient
                    import com.google.gson.Gson
                    import com.google.gson.GsonBuilder

                    fun run(prefs: android.content.SharedPreferences, key: String) {
                        prefs.getBoolean("literal", false)
                        prefs.getBoolean(key, false)
                        OkHttpClient()
                        OkHttpClient.Builder()
                        Gson()
                        GsonBuilder()
                    }
                    """,
                ).indented(),
                kotlin("package example.data\nval gson = com.google.gson.Gson()").to("src/example/data/AppJson.kt"),
            ).run().expectErrorCount(5)
            .expectContains("[PexiovPrefsKeys]")
            .expectContains("[PexiovHttpClient]")
            .expectContains("[PexiovGson]")
    }

    @Test
    fun screenLayers() {
        lint().issues(ScreenDetector.GLASS, ScreenDetector.POPUP)
            .testModes(TestMode.DEFAULT)
            .allowCompilationErrors()
            .files(
                kotlin(
                    """
                    package example.ui.screens
                    fun page() {
                        NexioSubPage { OverlayDialog() }
                        DetailPageBackdrop(
                            content = { _, layer ->
                                IconButton(backdrop = layer)
                                SegmentedControl(backdrop = tabsBackdrop)
                            },
                            overlay = { _, layer -> IconButton(backdrop = layer) },
                        )
                        DetailPageBackdrop(content = { _, _ -> GlassBackdrop() })
                    }
                    """,
                ).indented().to("src/example/ui/screens/Page.kt"),
            ).run().expectErrorCount(3)
            .expectContains("[PexiovGlassInBackdrop]")
            .expectContains("[PexiovPopupHost]")
    }

    @Test
    fun missingRepositoryConfiguration() {
        lint().issues(RepositoryDetector.FORMATTING, RepositoryDetector.CREDENTIALS)
            .testModes(TestMode.DEFAULT)
            .files(source("build.gradle.kts", "plugins {}"))
            .run().expectErrorCount(4)
            .expectContains("[PexiovFormatting]")
            .expectContains("[PexiovCredentials]")
    }

    @Test
    fun trackedLocalPropertiesAndCopiedValue() {
        lint().issues(RepositoryDetector.CREDENTIALS)
            .testModes(TestMode.DEFAULT)
            .files(source("build.gradle.kts", "plugins {}"))
            .listener { _, event, project, _ ->
                if (event != EventType.SCANNING_PROJECT) return@listener
                val root = requireNotNull(project).dir.parentFile
                fun git(vararg args: String) {
                    val process = ProcessBuilder("git", *args).directory(root).start()
                    check(process.waitFor() == 0)
                }
                git("init", "-q")
                root.resolve(".gitignore").writeText("local.properties")
                root.resolve("local.properties").writeText("PIXSHAFT_CLIENT_ID=lint-fixture-123")
                root.resolve("sample.txt").writeText("copy: lint-fixture-123")
                git("add", "-f", "local.properties", "sample.txt")
            }
            .run().expectErrorCount(2)
            .expectContains("local.properties 已被 Git 跟踪")
            .expectContains("Git 受控文件中包含 PIXSHAFT_CLIENT_ID 的值")
    }
}
