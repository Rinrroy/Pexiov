package com.nexio.pixiv.data

import android.app.Application
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.ArrayRes
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** Compose、后台任务和通知共用同一份应用语言资源。 */
object I18n {
    private lateinit var application: Application

    private var localized by mutableStateOf<Resources?>(null)
    private val resources get() = checkNotNull(localized)
    val locale: Locale get() = localized?.configuration?.locales?.get(0) ?: Locale.getDefault()

    internal fun init(app: Application) {
        application = app
        applyLocale(app.resources.configuration.locales[0])
    }

    internal fun applyLocale(value: Locale) {
        // 未支持的系统语言与默认英文资源使用相同的复数规则和数字单位。
        val supported = when (value.language) {
            "en", "zh", "ja" -> value
            else -> Locale.ENGLISH
        }
        localized = resourcesFor(supported)
    }

    internal fun resourcesFor(value: Locale): Resources {
        val config = Configuration().apply { setLocale(value) }
        return application.createConfigurationContext(config).resources
    }

    fun t(@StringRes id: Int): String = resources.getString(id)

    fun t(@StringRes id: Int, vararg args: Any?): String = resources.getString(id, *args)

    fun quantity(@PluralsRes id: Int, count: Int): String = resources.getQuantityString(id, count, count)

    fun array(@ArrayRes id: Int): List<String> = resources.getStringArray(id).asList()
}
