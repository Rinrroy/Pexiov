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
        // JitPack 缓存的 NexioUI 0.2.5 指向旧提交，固定从源库的 Maven 分支获取该版本。
        exclusiveContent {
            forRepository {
                maven("https://raw.githubusercontent.com/HaoZai000/NexioUI/maven-repo")
            }
            filter { includeVersionByRegex("com\\.github\\.HaoZai000\\.NexioUI", "nexioui(-.*)?", "0\\.2\\.5") }
        }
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
