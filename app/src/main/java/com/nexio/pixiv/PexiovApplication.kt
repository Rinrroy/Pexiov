package com.nexio.pixiv

import android.app.Application
import android.app.LocaleManager
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.nexio.pixiv.data.AppHttp
import com.nexio.pixiv.data.FeatureLog
import com.nexio.pixiv.data.LangSettings
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.PremiumBorrowManager
import com.nexio.pixiv.ui.components.clearCoverStripCache
import com.nexio.pixiv.ui.screens.clearReaderImageCache
import com.nexio.pixiv.widget.XiaomiWidgetPinning
import okhttp3.Call
import okhttp3.Request

class PexiovApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        LangSettings.init(this)
        AppHttp.init(this)
        PremiumBorrowManager.init(this)
        FeatureLog.install(this)
        XiaomiWidgetPinning.syncDeviceWidgets(this)
        FeatureLog.trace("应用", "cold_start", "v${BuildConfig.VERSION_NAME}")
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        getSystemService(LocaleManager::class.java)?.let(LangSettings::refresh)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // 仅释放可重新生成的缓存引用，当前页面或转场仍在使用的位图由持有方管理。
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            clearReaderImageCache()
            clearCoverStripCache()
        }
    }

    // Coil 会缓存 Call.Factory，每次真正发起下载时再选择客户端。
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .callFactory(
                object : Call.Factory {
                    override fun newCall(request: Request): Call = AppHttp.imageClient.newCall(
                        request.newBuilder()
                            .header("User-Agent", PixivRepository.UA)
                            // 请求自己带了 Referer（如 FANBOX 图片要 fanbox.cc）就保留它
                            .header("Referer", request.header("Referer") ?: "https://www.pixiv.net/")
                            .build(),
                    )
                },
            )
            .crossfade(true)
            .components { add(com.nexio.pixiv.data.ShaftImg.coilInterceptor) }
            .build()
}
