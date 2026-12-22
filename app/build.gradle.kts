import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ktlint)
}

// 本地签名：用环境变量传入，避免把密钥信息写进仓库
//   PEXIOV_KEYSTORE   keystore 绝对路径
//   PEXIOV_STOREPASS  store 与 key 密码
// PixShaft 开发者平台凭据：只从 local.properties（已在 .gitignore）或环境变量读，缺省为空串，
// 代码会优雅降级回原来的 popular-preview 前 30 条。
// 只有 debug 构建会内嵌凭据（本机调试用）；release APK 会公开上传到 GitHub Releases，
// 一律写空串，绝不把 client secret 打进分发包里。
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}

fun buildSecret(name: String): String =
    (System.getenv(name) ?: localProps.getProperty(name) ?: "").trim()

fun String.asBuildConfigString(): String =
    "\"" + replace("\\", "\\\\").replace("\"", "\\\"") + "\""

val sharedKeystore = System.getenv("PEXIOV_KEYSTORE")?.let { file(it) }
val sharedPass = System.getenv("PEXIOV_STOREPASS")
val hasSharedKey = sharedKeystore?.isFile == true && !sharedPass.isNullOrBlank()

android {
    namespace = "com.nexio.pixiv"
    // Compose 1.13 / Material3 1.5 / SoftGlass 的 AAR 元数据要求 compileSdk >= 37.1
    compileSdk {
        version =
            release(37) {
                minorApiLevel = 2
            }
    }

    defaultConfig {
        applicationId = "com.nexio.pixiv"
        minSdk = 33
        targetSdk = 37
        versionCode = 293
        versionName = "1.6.123"
        // 默认空串；只有 debug buildType 才用 local.properties 里的值覆盖。release 分发包永远不带凭据。
        buildConfigField("String", "PIXSHAFT_CLIENT_ID", "\"\"")
        buildConfigField("String", "PIXSHAFT_CLIENT_SECRET", "\"\"")
    }

    signingConfigs {
        if (hasSharedKey) {
            create("shared") {
                storeFile = sharedKeystore
                storePassword = sharedPass
                keyAlias = "pexiov"
                keyPassword = sharedPass
            }
        }
    }

    buildTypes {
        debug {
            if (hasSharedKey) signingConfig = signingConfigs.getByName("shared")
            buildConfigField("String", "PIXSHAFT_CLIENT_ID", buildSecret("PIXSHAFT_CLIENT_ID").asBuildConfigString())
            buildConfigField("String", "PIXSHAFT_CLIENT_SECRET", buildSecret("PIXSHAFT_CLIENT_SECRET").asBuildConfigString())
        }
        release {
            if (hasSharedKey) signingConfig = signingConfigs.getByName("shared")
            // R8 full mode + 资源裁剪：未用代码/资源在编译期消失，日志按 proguard-rules 剥除
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/DEPENDENCIES"
        }
    }
}

ktlint {
    // ktlint CLI 版本（独立于插件版本）
    version.set("1.8.0")
    // 规则集见 .editorconfig 的 ktlint_code_style = android_studio
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)

    // NexioUI 组件 + SoftGlass 玻璃引擎（底栏拖动滑块来自这里）
    implementation(libs.nexioui)
    implementation(libs.softglass)

    implementation(libs.okhttp)
    implementation(libs.gson)
    implementation(libs.coil.compose)
    implementation(libs.androidx.palette)
    implementation(libs.kotlinx.datetime)
    // miuix 下拉刷新（PullToRefresh 标准动画）；0.9.5 要求 compileSdk >= 37.2，与 NexioUI 并存
    implementation(libs.miuix.ui)
    // 真·会员热度搜索：PixShaft 借号会话库（缺密钥时自动降级回 popular-preview）
    implementation(libs.pixiv.premium.session)

    testImplementation(libs.junit)
}
