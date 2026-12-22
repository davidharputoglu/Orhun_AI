package com.harputoglu.orhun.ai

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineLlmTest {

    @Test
    fun endpointUrlHandlesBaseAndFullUrl() {
        assertEquals("https://api.example.com/v1/chat/completions", OnlineLlm.endpointUrl("https://api.example.com/v1"))
        assertEquals("https://api.example.com/v1/chat/completions", OnlineLlm.endpointUrl("https://api.example.com/v1/"))
        assertEquals("https://api.example.com/v1/chat/completions", OnlineLlm.endpointUrl("https://api.example.com/v1/chat/completions"))
        assertEquals("", OnlineLlm.endpointUrl("   "))
    }

    @Test
    fun isConfiguredRequiresEndpointAndModel() {
        assertTrue(OnlineLlm.isConfigured(OnlineLlmConfig("https://api.example.com/v1", "model", "", false)))
        assertFalse(OnlineLlm.isConfigured(OnlineLlmConfig("", "model", "", false)))
        assertFalse(OnlineLlm.isConfigured(OnlineLlmConfig("https://api.example.com/v1", "", "", false)))
    }

    @Test
    fun buildRequestBodyContainsSystemAndHistory() {
        val body = OnlineLlm.buildRequestBody(
            model = "mon-modele",
            systemPrompt = "Tu es Orhun.",
            history = listOf(ChatTurn("user", "Bonjour"), ChatTurn("assistant", "Salut")),
            maxTokens = 256,
            temperature = 0.7f
        )
        val json = JSONObject(body)
        assertEquals("mon-modele", json.getString("model"))
        assertEquals(256, json.getInt("max_tokens"))
        assertFalse(json.getBoolean("stream"))
        val messages = json.getJSONArray("messages")
        assertEquals(3, messages.length())
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertEquals("Bonjour", messages.getJSONObject(1).getString("content"))
        assertEquals("assistant", messages.getJSONObject(2).getString("role"))
    }

    @Test
    fun parseResponseExtractsContentAndHandlesErrors() {
        val ok = """{"choices":[{"message":{"role":"assistant","content":"  Bonjour !  "}}]}"""
        assertEquals("Bonjour !", OnlineLlm.parseResponse(ok))
        val legacy = """{"choices":[{"text":"Réponse"}]}"""
        assertEquals("Réponse", OnlineLlm.parseResponse(legacy))
        assertNull(OnlineLlm.parseResponse("{}"))
        assertNull(OnlineLlm.parseResponse("pas du json"))
    }
}
