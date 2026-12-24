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
        // 本地调试时优先用 mavenLocal 里已发布的 NexioUI（如本机构建的 0.1.16）；没有则走 JitPack。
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

includeBuild("renderer") {
    dependencySubstitution {
        substitute(module("com.github.HaoZai000.SoftGlass:softglass")).using(project(":"))
    }
}
