import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.androidx.baselineprofile)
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

// 本地 / CI 签名：优先读环境变量（CI），本地默认读根目录 keystore.properties（已 gitignore）：
//   PEXIOV_KEYSTORE   keystore 路径（环境变量优先，其次 storeFile）
//   PEXIOV_STOREPASS  store 密码（缺 Key 密码时也用它）
//   KEY_ALIAS         key 别名，缺省 pexiov（CI 对应 GitHub secrets）
//   KEY_PASSWORD      key 密码，缺省同 PEXIOV_STOREPASS
// 没配置 storeFile 时回退到 keystore/pexiov-release.jks；只要密钥存在且拿到密码，
// Debug 与 Release 都默认用这份签名。
val signingProps = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}

fun signingValue(envName: String, propName: String): String? =
    System.getenv(envName)?.trim()?.takeIf { it.isNotEmpty() }
        ?: signingProps.getProperty(propName)?.trim()?.takeIf { it.isNotEmpty() }

val sharedKeystore = signingValue("PEXIOV_KEYSTORE", "storeFile")
    ?.let { rootProject.file(it) }
    ?: rootProject.file("keystore/pexiov-release.jks")
val sharedPass = signingValue("PEXIOV_STOREPASS", "storePassword")
val signingAlias = signingValue("KEY_ALIAS", "keyAlias") ?: "pexiov"
val signingKeyPass = signingValue("KEY_PASSWORD", "keyPassword") ?: sharedPass
val hasSharedKey = sharedKeystore.isFile && !sharedPass.isNullOrBlank()

android {
    namespace = "com.nexio.pixiv"
    ndkVersion = "28.2.13676358"
    externalNativeBuild.cmake {
        version = "3.22.1"
        path = file("src/main/cpp/CMakeLists.txt")
    }
    // Compose 1.13 / Material3 1.5 / SoftGlass 的 AAR 元数据要求 compileSdk >= 37.1
    compileSdk {
        version =
            release(37) {
                minorApiLevel = 2
            }
    }

    defaultConfig {
        applicationId = "com.nexio.pixiv"
        externalNativeBuild.cmake {
            abiFilters += "arm64-v8a"
            targets += "offline_mt"
            arguments += listOf("-DANDROID_STL=c++_static", "-DCMAKE_BUILD_TYPE=Release")
            providers.gradleProperty("llamaArchive").orNull?.let { arguments += "-DLLAMA_ARCHIVE=$it" }
        }
        minSdk = 33
        targetSdk = 37
        versionCode = 318
        versionName = "1.7.2.1"
        // 借号直连 pixshaft.com 用：缺省空串时客户端退回 VPS 中转的占位凭据。
        buildConfigField("String", "PIXSHAFT_CLIENT_ID", buildSecret("PIXSHAFT_CLIENT_ID").asBuildConfigString())
        buildConfigField("String", "PIXSHAFT_CLIENT_SECRET", buildSecret("PIXSHAFT_CLIENT_SECRET").asBuildConfigString())
    }

    signingConfigs {
        if (hasSharedKey) {
            create("shared") {
                storeFile = sharedKeystore
                storePassword = sharedPass
                keyAlias = signingAlias
                keyPassword = signingKeyPass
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

    testOptions.unitTests.isIncludeAndroidResources = true

    // 应用内语言切换需要所有译文随安装包一起提供。
    bundle.language.enableSplit = false

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/DEPENDENCIES"
        }
        jniLibs {
            // Cronet 的 .so 四个 ABI 全带上会多出 25 MB；只留 arm64-v8a 并压缩存储。
            useLegacyPackaging = true
            excludes += listOf(
                "**/armeabi-v7a/libcronet*.so",
                "**/x86/libcronet*.so",
                "**/x86_64/libcronet*.so",
            )
        }
    }
}

ktlint {
    // ktlint CLI 版本（独立于插件版本）
    version.set("1.8.0")
}

// Git 索引和仓库根目录的文件不在 AGP 的输入中。仅重新运行报告阶段，复用源码分析结果。
tasks.matching { it.name.startsWith("lintReport") }.configureEach {
    outputs.upToDateWhen { false }
}

dependencies {
    lintChecks(project(":lint-rules"))
    baselineProfile(project(":baselineprofile"))
    implementation(libs.androidx.profileinstaller)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.collection)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)

    // NexioUI 组件 + SoftGlass 玻璃引擎（底栏拖动滑块来自这里）
    implementation(libs.nexioui)
    implementation(libs.softglass)

    implementation(libs.okhttp)
    implementation(libs.cronet.embedded)
    implementation(libs.gson)
    implementation("com.google.mlkit:text-recognition-japanese:16.0.1")
    implementation(libs.coil.compose)
    implementation(libs.compottie)
    implementation(libs.androidx.palette)
    implementation(libs.kotlinx.datetime)
    // miuix 下拉刷新（PullToRefresh 标准动画）；0.9.5 要求 compileSdk >= 37.2，与 NexioUI 并存
    implementation(libs.miuix.ui)
    // 关于页玻璃卡片文字/卡片纹理模糊（NexioSchedule 同款 textureBlur）
    implementation(libs.miuix.blur)
    // 真·会员热度搜索：PixShaft 借号会话库（缺密钥时自动降级回 popular-preview）
    implementation(libs.pixiv.premium.session)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.config)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
