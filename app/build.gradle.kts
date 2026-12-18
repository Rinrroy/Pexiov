plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ktlint)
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
        versionCode = 221
        versionName = "1.6.52"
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

    // 液态玻璃（Kyant0 Backdrop）：折射、透镜、高光
    implementation(libs.backdrop)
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

    testImplementation(libs.junit)
}
