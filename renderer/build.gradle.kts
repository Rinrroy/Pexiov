plugins {
    id("org.jetbrains.kotlin.multiplatform") version "2.5.0"
    id("com.android.kotlin.multiplatform.library") version "9.5.3"

    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
}

group = "com.haooz.softglass"
version = providers.gradleProperty("softglass.version").getOrElse("0.1.11")

kotlin {
    compilerOptions {
        // GlassShaderProgram 是 expect/actual class，Kotlin 仍标 Beta；没有别的关法。
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }
    android {
        namespace = "com.haooz.softglass"
        // Compose 1.13 的 AAR 元数据要求 compileSdk ≥ 37.1
        compileSdk {
            version = release(37) {
                minorApiLevel = 2
            }
        }
        minSdk = 26
    }
    sourceSets {
        androidMain.dependencies {
            implementation("androidx.navigationevent:navigationevent:1.1.2")
            implementation("androidx.activity:activity-ktx:1.13.0")
        }
        commonMain.dependencies {
            implementation("org.jetbrains.compose.foundation:foundation:1.13.0")
            implementation("org.jetbrains.compose.ui:ui:1.13.0")
        }
    }
}
