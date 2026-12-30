package com.nexio.pixiv.data

import android.app.Application
import java.util.Locale
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 使用 aapt2 编译后的应用资源，避免在 JVM 测试中维护第二份翻译。 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
abstract class LocalizedTest {
    @Before
    fun loadStringResources() {
        I18n.init(RuntimeEnvironment.getApplication())
        I18n.applyLocale(Locale.SIMPLIFIED_CHINESE)
    }
}
