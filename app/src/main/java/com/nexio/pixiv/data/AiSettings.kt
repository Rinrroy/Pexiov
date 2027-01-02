package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/** 草稿和已保存的连接都按整组传递，切换服务商时地址、模型随预设走，密钥保留在本机。 */
internal data class EngineProfile(
    val providerId: String = AiProviders.DEFAULT_ID,
    val endpoint: String = "",
    val apiKey: String = "",
    val model: String = "",
) {
    val provider: AiProviderPreset get() = AiProviders.byId(providerId)
    val providerLabel: String get() = AiProviders.label(provider)

    /** 改地址只改地址：密钥留在草稿里，不因手滑改一下链接就神秘消失。 */
    fun editEndpoint(value: String): EngineProfile = copy(endpoint = value)

    fun engine(noThinking: Boolean) = TranslationEngine(
        endpoint.trim(),
        apiKey.trim(),
        model.trim(),
        noThinking,
        false,
        keyOptional = AiProviders.isCustom(providerId),
    )

    override fun toString(): String = "EngineProfile($providerId)"
}

internal fun defaultEngineProfile(): EngineProfile {
    val preset = AiProviders.defaultPreset
    return EngineProfile(
        providerId = preset.id,
        endpoint = preset.baseUrl,
        model = preset.defaultModel,
    )
}

object AiSettings {
    val DEFAULT_ENDPOINT: String get() = AiProviders.defaultPreset.baseUrl
    val DEFAULT_MODEL: String get() = AiProviders.defaultPreset.defaultModel

    /** 目标语言里表示「跟随系统语言」的占位值（存储用）；实际翻译前由 [resolvedTargetLang] 解析。 */
    const val TARGET_FOLLOW_SYSTEM = "跟随系统"
    val TARGET_LANGS: List<String> = listOf(TARGET_FOLLOW_SYSTEM, "简体中文", "繁體中文", "English", "日本語")

    /** 当前生效的目标语言：选「跟随系统」时按应用当前语言（系统或用户设置）落到具体语言名。 */
    val resolvedTargetLang: String get() = if (localModel != null) "简体中文" else resolveTargetLang(targetLang)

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
    internal var profile by mutableStateOf(defaultEngineProfile())
        private set
    internal var localModels: List<LocalModel> by mutableStateOf(emptyList())
        private set
    internal var localModel: LocalModel? by mutableStateOf(null)
        private set

    internal fun refreshModels(context: Context) {
        localModels = LocalTranslation.installed(context)
    }

    internal fun preferredLocal(): LocalModel? {
        val previous = prefs.getString(PrefsKeys.AI_LAST_LOCAL_MODEL, null)
        return localModels.find { it.id == previous } ?: localModels.firstOrNull()
    }

    internal fun selectLocal(model: LocalModel?) {
        localModel = model
        prefs.edit {
            putString(PrefsKeys.AI_LOCAL_MODEL, model?.id.orEmpty())
            if (model != null) putString(PrefsKeys.AI_LAST_LOCAL_MODEL, model.id)
        }
    }

    val engineLabel: String get() = localModel?.label ?: profile.providerLabel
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

    val activeRules: String get() = localModel?.let { "offline-v1:${it.id}" } ?: if (rulesEnabled) rules else ""

    fun saveRules(enabled: Boolean, text: String) {
        val normalized = TranslationRules.normalize(text)
        require(normalized.length <= TranslationRules.MAX_CHARS)
        rules = normalized
        rulesEnabled = enabled && rules.isNotBlank()
        prefs.edit {
            putBoolean(PrefsKeys.TRANSLATION_RULES_ENABLED, rulesEnabled)
            putString(PrefsKeys.TRANSLATION_RULES, rules)
        }
    }

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
        localModels = LocalTranslation.installed(context)
        val selected = prefs.getString(PrefsKeys.AI_LOCAL_MODEL, null)
        if (selected == null) selectLocal(localModels.firstOrNull()) else localModel = localModels.find { it.id == selected }
        enabled = prefs.getBoolean(PrefsKeys.AI_ENABLED, false)
        profile = loadProfile()
        targetLang = prefs.getString(PrefsKeys.AI_TARGET, "简体中文").orEmpty().ifBlank { "简体中文" }
        noThinking = prefs.getBoolean(PrefsKeys.AI_NO_THINKING, true)
        rules = prefs.getString(PrefsKeys.TRANSLATION_RULES, "").orEmpty()
        rulesEnabled = prefs.getBoolean(PrefsKeys.TRANSLATION_RULES_ENABLED, false) && rules.isNotBlank()
    }

    private fun readSecret(key: String): String {
        val stored = prefs.getString(key, "").orEmpty()
        // 旧版明文 Key 仍在原键上迁移，不复制到其他服务。
        if (stored.isNotEmpty() && !SecurePrefs.isEncrypted(stored)) {
            prefs.edit { putString(key, SecurePrefs.encrypt(stored)) }
        }
        return SecurePrefs.decrypt(stored)
    }

    private fun readLegacyProfile(endpointKey: String, apiKeyKey: String, modelKey: String): EngineProfile? {
        if (!prefs.contains(endpointKey) && !prefs.contains(apiKeyKey) && !prefs.contains(modelKey)) return null
        val endpoint = prefs.getString(endpointKey, "").orEmpty().trim()
        val model = prefs.getString(modelKey, "").orEmpty().trim()
        val apiKey = readSecret(apiKeyKey)
        val matched = AiProviders.matchEndpoint(endpoint)
        return if (matched != null) {
            EngineProfile(
                providerId = matched.id,
                endpoint = matched.baseUrl,
                apiKey = apiKey,
                model = model.ifBlank { matched.defaultModel },
            )
        } else {
            EngineProfile(
                providerId = AiProviders.CUSTOM,
                endpoint = endpoint,
                apiKey = apiKey,
                model = model,
            )
        }
    }

    private fun loadProfile(): EngineProfile {
        if (prefs.contains(PrefsKeys.AI_PROVIDER)) {
            val preset = AiProviders.byId(prefs.getString(PrefsKeys.AI_PROVIDER, null))
            return EngineProfile(
                providerId = preset.id,
                endpoint = prefs.getString(PrefsKeys.AI_ENDPOINT, preset.baseUrl).orEmpty()
                    .ifBlank { preset.baseUrl },
                apiKey = readSecret(PrefsKeys.AI_KEY),
                model = prefs.getString(PrefsKeys.AI_MODEL, preset.defaultModel).orEmpty()
                    .ifBlank { preset.defaultModel },
            )
        }
        val legacyEngine = prefs.getString(PrefsKeys.AI_ENGINE, "primary")
        val legacy = when (legacyEngine) {
            "secondary" -> readLegacyProfile(
                PrefsKeys.AI_SECOND_ENDPOINT,
                PrefsKeys.AI_SECOND_KEY,
                PrefsKeys.AI_SECOND_MODEL,
            )
            "primary" -> readLegacyProfile(PrefsKeys.AI_ENDPOINT, PrefsKeys.AI_KEY, PrefsKeys.AI_MODEL)
            // 本地 Ollama 选项已移除，不再沿用旧本地配置。
            else -> null
        }
        return legacy ?: defaultEngineProfile()
    }

    internal fun snapshot(): TranslationEngine = localModel?.let {
        TranslationEngine("", "", it.label, noThinking = true, ollama = false, local = it)
    } ?: profile.engine(noThinking)

    fun isReady(): Boolean = localModel != null || (enabled && snapshot().ready)

    internal fun update(draft: EngineProfile, enabled: Boolean, targetLang: String, noThinking: Boolean) {
        val preset = AiProviders.byId(draft.providerId)
        profile = draft.copy(
            providerId = preset.id,
            endpoint = draft.endpoint.trim().ifBlank { preset.baseUrl },
            apiKey = draft.apiKey.trim(),
            model = draft.model.trim().ifBlank { preset.defaultModel },
        )
        this.enabled = enabled
        this.targetLang = targetLang.ifBlank { "简体中文" }
        this.noThinking = noThinking
        prefs.edit {
            putString(PrefsKeys.AI_PROVIDER, profile.providerId)
            putString(PrefsKeys.AI_ENDPOINT, profile.endpoint)
            putString(PrefsKeys.AI_KEY, SecurePrefs.encrypt(profile.apiKey))
            putString(PrefsKeys.AI_MODEL, profile.model)
            putBoolean(PrefsKeys.AI_ENABLED, this@AiSettings.enabled)
            putString(PrefsKeys.AI_TARGET, this@AiSettings.targetLang)
            putBoolean(PrefsKeys.AI_NO_THINKING, this@AiSettings.noThinking)
        }
    }
}
