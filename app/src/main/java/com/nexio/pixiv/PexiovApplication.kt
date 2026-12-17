package com.nexio.pixiv

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.nexio.pixiv.data.AppHttp
import com.nexio.pixiv.data.PixivRepository

/**
 * 应用入口：给 Coil 装一份全局 ImageLoader。
 *
 * pixiv 的图片要带 `Referer: https://www.pixiv.net/`，否则 403；
 * 以前是在 Compose 里用 `LocalImageLoader provides` 局部注入，Coil 2.7 起该 API 已废弃，
 * 改成在这里实现 [ImageLoaderFactory]，全进程共用单例，不会重复建 ImageLoader。
 */
class PexiovApplication : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient {
                AppHttp.newBuilder()
                    .addInterceptor { chain ->
                        chain.proceed(
                            chain.request().newBuilder()
                                .header("User-Agent", PixivRepository.UA)
                                .header("Referer", "https://www.pixiv.net/")
                                .build(),
                        )
                    }
                    .build()
            }
            .crossfade(true)
            .build()
}
