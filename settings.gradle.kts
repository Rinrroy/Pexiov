pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    // :lint-rules 用 Java 21 toolchain；本机只有 Android Studio 的 JBR 25，靠 foojay 自动下载 JDK 21
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                excludeGroupByRegex("com\\.github\\.HaoZai000.*")
                excludeGroup("com.github.SoxiaLiSA")
            }
        }
        mavenCentral()
        // 修补版 NexioUI（0.2.4-pexiov6）随仓库托管，云端 CI 读不到本机 mavenLocal 时从这里解析。
        maven {
            url = uri(rootDir.resolve("third_party/maven"))
            content { includeGroup("com.github.HaoZai000.NexioUI") }
        }
        // 本地调试时可使用 mavenLocal 里已发布的 NexioUI（如本机构建的 0.2.4-pexiov6）；没有则走 JitPack。
        mavenLocal {
            content { includeGroupByRegex("com\\.github\\.HaoZai000.*") }
        }
        maven("https://jitpack.io") {
            content {
                includeGroupByRegex("com\\.github\\.HaoZai000.*")
                includeGroup("com.github.SoxiaLiSA")
            }
        }
    }
}

rootProject.name = "NexioPixiv"
include(":app")
include(":baselineprofile")
include(":lint-rules")
