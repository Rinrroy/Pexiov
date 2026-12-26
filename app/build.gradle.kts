import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.google.services) apply false
}

// Firebase 配置只在本地放（app/google-services.json 已 gitignore）：有它才启用插件，没有也能正常构建。
if (file("google-services.json").isFile) {
    apply(plugin = "com.google.gms.google-services")
}

// PixShaft 借号凭据：与作者确认过可以打包进客户端（泄露也没关系），构建时从 local.properties / 环境变量注入；
// 凭据本身只在被 .gitignore 的 local.properties 里，不入库。数据接口仍走 VPS 中转（见 data/PixShaftRelay.kt）。
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}

fun buildSecret(name: String): String =
    (System.getenv(name) ?: localProps.getProperty(name) ?: "").trim()

fun String.asBuildConfigString(): String =
    "\"" + replace("\\", "\\\\").replace("\"", "\\\"") + "\""

// 谷歌云盘 OAuth 客户端 ID（Android 类型，登记包名 + 签名 SHA-1；client id 本身不是密钥）。
// 来自 local.properties / 环境变量 GOOGLE_DRIVE_CLIENT_ID；没配时功能在设置里显示为未配置。
val googleDriveClientId = buildSecret("GOOGLE_DRIVE_CLIENT_ID")

// Google 的 Android 客户端回调 scheme 固定是 client id 前缀倒过来：com.googleusercontent.apps.<PREFIX>
fun googleRedirectScheme(clientId: String): String {
    if (clientId.isBlank()) return "pexiov.googledrive"
    val prefix = clientId.substringBefore(".apps.googleusercontent.com").trim()
    return if (prefix.isBlank() || prefix == clientId.trim()) "pexiov.googledrive" else "com.googleusercontent.apps.$prefix"
}

// 本地签名：用环境变量传入，避免把密钥信息写进仓库
//   PEXIOV_KEYSTORE   keystore 绝对路径
//   PEXIOV_STOREPASS  store 与 key 密码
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
        versionCode = 303
        versionName = "1.6.133"
        // 借号直连 pixshaft.com 用：缺省空串时客户端退回 VPS 中转的占位凭据。
        buildConfigField("String", "PIXSHAFT_CLIENT_ID", buildSecret("PIXSHAFT_CLIENT_ID").asBuildConfigString())
        buildConfigField("String", "PIXSHAFT_CLIENT_SECRET", buildSecret("PIXSHAFT_CLIENT_SECRET").asBuildConfigString())
        // 谷歌云盘上传：client id 是公开标识符，不走密钥；回调 scheme 由此派生给 Manifest 的 intent-filter。
        buildConfigField("String", "GOOGLE_DRIVE_CLIENT_ID", googleDriveClientId.asBuildConfigString())
        manifestPlaceholders["googleDriveRedirectScheme"] = googleRedirectScheme(googleDriveClientId)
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
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.config)

    testImplementation(libs.junit)
}
