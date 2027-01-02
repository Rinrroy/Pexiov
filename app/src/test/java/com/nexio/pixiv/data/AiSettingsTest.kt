package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSettingsTest {
    @Test
    fun defaultProfileUsesPrefilledPreset() {
        val profile = defaultEngineProfile()
        assertEquals(AiProviders.DEFAULT_ID, profile.providerId)
        assertEquals(AiSettings.DEFAULT_ENDPOINT, profile.endpoint)
        assertEquals(AiSettings.DEFAULT_MODEL, profile.model)
        assertEquals(profile.provider.baseUrl, profile.endpoint)
        assertEquals(profile.provider.defaultModel, profile.model)
        assertEquals("ai_translate_enabled", PrefsKeys.AI_ENABLED)
        assertEquals("ai_translate_target", PrefsKeys.AI_TARGET)
        assertEquals("ai_translate_no_thinking", PrefsKeys.AI_NO_THINKING)
    }

    @Test
    fun presetsProvideAddressAndModels() {
        val presetProviders = AiProviders.presets.filterNot { AiProviders.isCustom(it.id) }
        assertTrue(presetProviders.isNotEmpty())
        presetProviders.forEach { preset ->
            assertTrue(preset.baseUrl.startsWith("https://"))
            assertTrue(preset.models.isNotEmpty())
            assertTrue(preset.defaultModel.isNotBlank())
            assertEquals(preset, AiProviders.byId(preset.id))
        }
        assertTrue(AiProviders.isCustom(AiProviders.byId(AiProviders.CUSTOM).id))
        assertFalse(AiProviders.presets.any { it.label.contains("Ollama", ignoreCase = true) })
    }

    @Test
    fun changingAnAddressKeepsTheDraftKey() {
        val saved = EngineProfile(AiProviders.CUSTOM, "https://first.example/v1", "private-key", "original")
        val draft = saved.editEndpoint("https://second.example/v1")
        assertEquals("private-key", draft.engine(noThinking = false).key)
        assertEquals("https://second.example/v1", draft.endpoint)
        assertTrue(draft.engine(noThinking = false).ready)
        assertEquals("private-key", saved.engine(noThinking = true).key)
        assertEquals("private-key", draft.editEndpoint(saved.endpoint).apiKey)
        assertEquals("private-key", saved.editEndpoint(" ${saved.endpoint} ").apiKey)
        assertFalse(saved.toString().contains(saved.apiKey))
    }

    @Test
    fun presetsNeedKeyAndModelToBeReady() {
        val profile = defaultEngineProfile()
        assertFalse(profile.engine(noThinking = true).ready)
        val keyed = profile.copy(apiKey = "another-key").engine(noThinking = false)
        assertFalse(keyed.ollama)
        assertFalse(keyed.noThinking)
        assertTrue(keyed.ready)
        assertEquals("another-key", keyed.key)
        assertEquals(profile.model, keyed.model)
    }

    @Test
    fun customProfileWithoutKeyIsReady() {
        val custom = EngineProfile(AiProviders.CUSTOM, "https://free.example/v1", "", "free-model")
        val engine = custom.engine(noThinking = false)
        assertTrue(engine.ready)
        assertTrue(engine.keyOptional)
        assertTrue(engine.request().build().header("Authorization").isNullOrEmpty())
        assertFalse(custom.copy(model = "").engine(noThinking = false).ready)
    }

    @Test
    fun followSystemTargetLanguageResolvesFromLocale() {
        val follow = AiSettings.TARGET_FOLLOW_SYSTEM
        assertEquals("简体中文", AiSettings.resolveTargetLang(follow, java.util.Locale.forLanguageTag("zh-CN")))
        assertEquals("繁體中文", AiSettings.resolveTargetLang(follow, java.util.Locale.forLanguageTag("zh-TW")))
        assertEquals("繁體中文", AiSettings.resolveTargetLang(follow, java.util.Locale.forLanguageTag("zh-HK")))
        assertEquals("日本語", AiSettings.resolveTargetLang(follow, java.util.Locale.forLanguageTag("ja-JP")))
        assertEquals("English", AiSettings.resolveTargetLang(follow, java.util.Locale.forLanguageTag("en-US")))
        assertEquals("English", AiSettings.resolveTargetLang(follow, java.util.Locale.forLanguageTag("fr-FR")))
        assertEquals("日本語", AiSettings.resolveTargetLang("日本語", java.util.Locale.forLanguageTag("en-US")))
        assertEquals("简体中文", AiSettings.resolveTargetLang("", java.util.Locale.US))
        assertTrue(AiSettings.TARGET_LANGS.first() == follow)
    }
}
