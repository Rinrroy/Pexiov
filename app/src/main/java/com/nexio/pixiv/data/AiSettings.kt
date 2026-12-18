package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal enum class EngineSlot(
    val id: String,
    val label: String,
    val endpointKey: String,
    val apiKeyKey: String,
    val modelKey: String,
    val defaultEndpoint: String = "",
    val defaultModel: String = "",
) {
    PRIMARY(
        "primary",
        "兼容服务 1",
        PrefsKeys.AI_ENDPOINT,
        PrefsKeys.AI_KEY,
        PrefsKeys.AI_MODEL,
        AiSettings.DEFAULT_ENDPOINT,
        AiSettings.DEFAULT_MODEL,
    ),
    SECONDARY("secondary", "兼容服务 2", PrefsKeys.AI_SECOND_ENDPOINT, PrefsKeys.AI_SECOND_KEY, PrefsKeys.AI_SECOND_MODEL),
    OLLAMA(
        "ollama",
        "Ollama 本地服务",
        PrefsKeys.AI_OLLAMA_ENDPOINT,
        PrefsKeys.AI_OLLAMA_KEY,
        PrefsKeys.AI_OLLAMA_MODEL,
        "http://127.0.0.1:11434",
    ),
    ;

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
    fun editEndpoint(value: String): EngineProfile = copy(
        endpoint = value,
        apiKey = if (endpoint.trim() == value.trim()) apiKey else "",
    )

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
