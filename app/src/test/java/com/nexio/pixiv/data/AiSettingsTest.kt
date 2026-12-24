package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSettingsTest {
    @Test
    fun legacySettingsUsePrimarySlotAndOriginalKeys() {
        assertEquals(EngineSlot.PRIMARY, EngineSlot.fromId(null))
        assertEquals(EngineSlot.PRIMARY, EngineSlot.fromId("unknown"))
        val primary = EngineSlot.PRIMARY
        assertEquals("ai_translate_endpoint", primary.endpointKey)
        assertEquals("ai_translate_key", primary.apiKeyKey)
        assertEquals("ai_translate_model", primary.modelKey)
        assertEquals("ai_translate_enabled", PrefsKeys.AI_ENABLED)
        assertEquals("ai_translate_target", PrefsKeys.AI_TARGET)
        assertEquals("ai_translate_no_thinking", PrefsKeys.AI_NO_THINKING)
        assertEquals(AiSettings.DEFAULT_MODEL, EngineProfile(primary).model)
        assertEquals(AiSettings.DEFAULT_ENDPOINT, EngineProfile(primary).endpoint)
    }

    @Test
    fun slotsRoundTripWithDistinctPreferences() {
        val keys = EngineSlot.entries.flatMap { slot ->
            assertEquals(slot, EngineSlot.fromId(slot.id))
            listOf(slot.endpointKey, slot.apiKeyKey, slot.modelKey)
        }
        assertEquals(9, keys.toSet().size)
    }

    @Test
    fun changingAnAddressKeepsTheDraftKey() {
        val saved = EngineProfile(EngineSlot.PRIMARY, "https://first.example/v1", "private-key", "original")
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
    fun onlyOllamaCanRunWithoutAKey() {
        val local = EngineProfile(EngineSlot.OLLAMA, model = "local-model").engine(noThinking = true)
        assertEquals("http://127.0.0.1:11434", local.endpoint)
        assertEquals("", local.key)
        assertTrue(local.ollama)
        assertTrue(local.ready)
        assertTrue(local.noThinking)
        val secondary = EngineProfile(EngineSlot.SECONDARY, "https://second.example/v1", model = "other")
        assertFalse(secondary.engine(noThinking = false).ready)
        val custom = secondary.copy(apiKey = "another-key").engine(noThinking = false)
        assertFalse(custom.ollama)
        assertFalse(custom.noThinking)
        assertTrue(custom.ready)
        assertEquals("another-key", custom.key)
        assertEquals("other", custom.model)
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
