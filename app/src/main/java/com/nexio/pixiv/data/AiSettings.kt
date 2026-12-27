package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t

internal enum class EngineSlot(
    val id: String,
    @StringRes private val labelRes: Int,
    val endpointKey: String,
    val apiKeyKey: String,
    val modelKey: String,
    val defaultEndpoint: String = "",
    val defaultModel: String = "",
) {
    PRIMARY(
        "primary",
        R.string.compatible_service_1,
        PrefsKeys.AI_ENDPOINT,
        PrefsKeys.AI_KEY,
        PrefsKeys.AI_MODEL,
        AiSettings.DEFAULT_ENDPOINT,
        AiSettings.DEFAULT_MODEL,
    ),
    SECONDARY("secondary", R.string.compatible_service_2, PrefsKeys.AI_SECOND_ENDPOINT, PrefsKeys.AI_SECOND_KEY, PrefsKeys.AI_SECOND_MODEL),
    OLLAMA(
        "ollama",
        R.string.local_ollama_server,
        PrefsKeys.AI_OLLAMA_ENDPOINT,
        PrefsKeys.AI_OLLAMA_KEY,
        PrefsKeys.AI_OLLAMA_MODEL,
        "http://127.0.0.1:11434",
    ),
    ;

    val label: String get() = t(labelRes)

    companion object {
        fun fromId(id: String?): EngineSlot = entries.firstOrNull { it.id == id } ?: PRIMARY
    }
}

/** 草稿和已保存的连接都按整组传递，切换时不逐项覆盖地址、密钥和模型。 */
internal data class EngineProfile(
    val slot: EngineSlot,
    val endpoint: String = slot.defaultEndpoint,
    val apiKey: String = "",
    val model: String = slot.defaultModel,
) {
    /** 改地址只改地址：密钥留在草稿里，不因手滑改一下链接就神秘消失。 */
    fun editEndpoint(value: String): EngineProfile = copy(endpoint = value)

    fun engine(noThinking: Boolean) = TranslationEngine(
        endpoint.trim(),
        apiKey.trim(),
        model.trim(),
        noThinking,
        slot == EngineSlot.OLLAMA,
    )

    override fun toString(): String = "EngineProfile($slot)"
}

object AiSettings {
    const val DEFAULT_ENDPOINT = "https://api.openai.com/v1/chat/completions"
    const val DEFAULT_MODEL = "gpt-4o-mini"

    /** 目标语言里表示「跟随系统语言」的占位值（存储用）；实际翻译前由 [resolvedTargetLang] 解析。 */
    const val TARGET_FOLLOW_SYSTEM = "跟随系统"
    val TARGET_LANGS: List<String> = listOf(TARGET_FOLLOW_SYSTEM, "简体中文", "繁體中文", "English", "日本語")

    /** 当前生效的目标语言：选「跟随系统」时按应用当前语言（系统或用户设置）落到具体语言名。 */
    val resolvedTargetLang: String get() = resolveTargetLang(targetLang)

    /** 把存储的目标语言值解析成具体语言名；未知语言按系统语言回落。 */
    fun resolveTargetLang(stored: String, locale: java.util.Locale = I18n.locale): String {
        if (stored != TARGET_FOLLOW_SYSTEM) return stored.ifBlank { "简体中文" }
        return when {
            locale.language == "ja" -> "日本語"
            locale.language == "zh" && locale.country in setOf("TW", "HK", "MO") -> "繁體中文"
            locale.language == "zh" -> "简体中文"
            else -> "English"
        }
    }

    private lateinit var prefs: SharedPreferences
    internal var profile by mutableStateOf(EngineProfile(EngineSlot.PRIMARY))
        private set
    val engineLabel: String get() = profile.slot.label
    val model: String get() = profile.model

    var enabled by mutableStateOf(false)
        private set
    var targetLang by mutableStateOf("简体中文")
        private set
    var noThinking by mutableStateOf(true)
        private set
    var rulesEnabled by mutableStateOf(false)
        private set
    var rules by mutableStateOf("")
        private set

    val activeRules: String get() = if (rulesEnabled) rules else ""

    fun saveRules(enabled: Boolean, text: String) {
        val normalized = TranslationRules.normalize(text)
        require(normalized.length <= TranslationRules.MAX_CHARS)
        rules = normalized
        rulesEnabled = enabled && rules.isNotBlank()
        prefs.edit()
            .putBoolean(PrefsKeys.TRANSLATION_RULES_ENABLED, rulesEnabled)
            .putString(PrefsKeys.TRANSLATION_RULES, rules)
            .apply()
    }

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
        enabled = prefs.getBoolean(PrefsKeys.AI_ENABLED, false)
        profile = loadProfile(EngineSlot.fromId(prefs.getString(PrefsKeys.AI_ENGINE, null)))
        targetLang = prefs.getString(PrefsKeys.AI_TARGET, "简体中文").orEmpty().ifBlank { "简体中文" }
        noThinking = prefs.getBoolean(PrefsKeys.AI_NO_THINKING, true)
        rules = prefs.getString(PrefsKeys.TRANSLATION_RULES, "").orEmpty()
        rulesEnabled = prefs.getBoolean(PrefsKeys.TRANSLATION_RULES_ENABLED, false) && rules.isNotBlank()
    }

    internal fun loadProfile(slot: EngineSlot): EngineProfile {
        val storedKey = prefs.getString(slot.apiKeyKey, "").orEmpty()
        // 旧版明文 Key 仍在原键上迁移，不复制到其他服务。
        if (storedKey.isNotEmpty() && !SecurePrefs.isEncrypted(storedKey)) {
            prefs.edit().putString(slot.apiKeyKey, SecurePrefs.encrypt(storedKey)).apply()
        }
        return EngineProfile(
            slot,
            endpoint = prefs.getString(slot.endpointKey, slot.defaultEndpoint).orEmpty(),
            apiKey = SecurePrefs.decrypt(storedKey),
            model = prefs.getString(slot.modelKey, slot.defaultModel).orEmpty(),
        )
    }

    internal fun snapshot(): TranslationEngine = profile.engine(noThinking)

    fun isReady(): Boolean = enabled && snapshot().ready

    internal fun update(draft: EngineProfile, enabled: Boolean, targetLang: String, noThinking: Boolean) {
        val slot = draft.slot
        profile = draft.copy(endpoint = draft.endpoint.trim(), apiKey = draft.apiKey.trim(), model = draft.model.trim())
        this.enabled = enabled
        this.targetLang = targetLang.ifBlank { "简体中文" }
        this.noThinking = noThinking
        prefs.edit()
            .putString(PrefsKeys.AI_ENGINE, slot.id)
            .putString(slot.endpointKey, profile.endpoint)
            .putString(slot.apiKeyKey, SecurePrefs.encrypt(profile.apiKey))
            .putString(slot.modelKey, profile.model)
            .putBoolean(PrefsKeys.AI_ENABLED, this.enabled)
            .putString(PrefsKeys.AI_TARGET, this.targetLang)
            .putBoolean(PrefsKeys.AI_NO_THINKING, this.noThinking)
            .apply()
    }
}
