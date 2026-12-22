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
        google { content { excludeGroupByRegex("com\\.github\\.HaoZai000.*") } }
        mavenCentral()
        // 本地补丁构建的 NexioUI（0.1.11 + 二级菜单对齐修复）优先于 JitPack。
        mavenLocal {
            content { includeGroupByRegex("com\\.github\\.HaoZai000.*") }
        }
        maven("https://jitpack.io") {
            content { includeGroupByRegex("com\\.github\\.HaoZai000.*") }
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
