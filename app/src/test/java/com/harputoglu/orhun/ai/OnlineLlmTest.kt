package com.harputoglu.orhun.ai

import org.json.JSONObject
import org.junit.Assert.assertEquals
import java.io.IOException
import java.net.ConnectException
import java.net.MalformedURLException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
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
    fun modelsUrlHandlesBaseAndFullUrl() {
        assertEquals("https://api.example.com/v1/models", OnlineLlm.modelsUrl("https://api.example.com/v1"))
        assertEquals("https://api.example.com/v1/models", OnlineLlm.modelsUrl("https://api.example.com/v1/chat/completions"))
        assertEquals("", OnlineLlm.modelsUrl("   "))
    }

    @Test
    fun parseModelIdsReadsOpenAiAndListFormats() {
        assertEquals(
            listOf("a", "b"),
            OnlineLlm.parseModelIds("""{"object":"list","data":[{"id":"b"},{"id":"a"},{"id":""}]}""")
        )
        assertEquals(
            listOf("m1", "m2"),
            OnlineLlm.parseModelIds("""{"models":[{"name":"m2"},{"id":"m1"}]}""")
        )
        assertEquals(listOf("x", "y"), OnlineLlm.parseModelIds("""["y","x"]"""))
        assertEquals(emptyList<String>(), OnlineLlm.parseModelIds("pas du json"))
    }

    @Test
    fun httpErrorCodeMapsProviderFailures() {
        assertEquals(GenerateResult.ERROR_ONLINE_KEY, OnlineLlm.httpErrorCode(401))
        assertEquals(GenerateResult.ERROR_ONLINE_KEY, OnlineLlm.httpErrorCode(403, "invalid api key"))
        assertEquals(GenerateResult.ERROR_ONLINE_QUOTA, OnlineLlm.httpErrorCode(403, "insufficient quota"))
        assertEquals(GenerateResult.ERROR_ONLINE_QUOTA, OnlineLlm.httpErrorCode(402))
        assertEquals(GenerateResult.ERROR_ONLINE_QUOTA, OnlineLlm.httpErrorCode(429))
        assertEquals(GenerateResult.ERROR_ONLINE_CONFIG, OnlineLlm.httpErrorCode(404))
        assertEquals(GenerateResult.ERROR_ONLINE_SERVER, OnlineLlm.httpErrorCode(503))
        assertEquals(GenerateResult.ERROR_ONLINE, OnlineLlm.httpErrorCode(418))
    }

    @Test
    fun requestFailureCodeMapsRealCauses() {
        assertEquals(GenerateResult.ERROR_ONLINE_KEY, OnlineLlm.failureCode(OnlineRequestException(OnlineLlm.httpErrorCode(401))))
        assertEquals(
            GenerateResult.ERROR_ONLINE_QUOTA,
            OnlineLlm.failureCode(OnlineRequestException(OnlineLlm.httpErrorCode(403, "insufficient quota")))
        )
        assertEquals(GenerateResult.ERROR_ONLINE_QUOTA, OnlineLlm.failureCode(OnlineRequestException(OnlineLlm.httpErrorCode(429))))
        assertEquals(GenerateResult.ERROR_ONLINE_SERVER, OnlineLlm.failureCode(OnlineRequestException(OnlineLlm.httpErrorCode(503))))
        assertEquals(GenerateResult.ERROR_TIMEOUT, OnlineLlm.failureCode(SocketTimeoutException()))
        assertEquals(GenerateResult.ERROR_ONLINE_NETWORK, OnlineLlm.failureCode(UnknownHostException()))
        assertEquals(GenerateResult.ERROR_ONLINE_NETWORK, OnlineLlm.failureCode(ConnectException()))
        assertEquals(GenerateResult.ERROR_ONLINE_NETWORK, OnlineLlm.failureCode(IOException()))
        assertEquals(GenerateResult.ERROR_ONLINE_CONFIG, OnlineLlm.failureCode(MalformedURLException()))
        assertEquals(GenerateResult.ERROR_MEMORY, OnlineLlm.failureCode(OutOfMemoryError()))
        assertEquals(GenerateResult.ERROR_ONLINE, OnlineLlm.failureCode(IllegalStateException()))
        assertEquals(GenerateResult.ERROR_ONLINE_EMPTY, OnlineLlm.failureCode(OnlineRequestException(GenerateResult.ERROR_ONLINE_EMPTY)))
    }

    @Test
    fun retryAfterReadsHeaderAndBody() {
        assertEquals(45_000L, OnlineLlm.retryAfterMs("", "45"))
        assertEquals(
            13_000L,
            OnlineLlm.retryAfterMs(
                """{"error":{"code":"FREE_LIMIT","message":"Retry after 13s, or get a key"}}"""
            )
        )
        assertEquals(0L, OnlineLlm.retryAfterMs("""{"error":{"message":"quota"}}"""))
    }

    @Test
    fun normalizeServiceFixesWrongEndpointAndKeepsCustomAddress() {
        val wrong = OnlineService("huggingface", "Hugging Face", "https://api.mistral.ai/v1", "mistral-small-latest", "hf_x")
        val fixed = OnlineLlm.normalizeService(wrong)
        assertEquals("Hugging Face", fixed.label)
        assertEquals("https://router.huggingface.co/v1", fixed.endpoint)
        assertEquals(OnlineLlm.preset("huggingface")!!.model, fixed.model)
        assertEquals("hf_x", fixed.apiKey)
        val proxy = OnlineService("mistral", "Mistral", "http://192.168.1.20:11434/v1", "local-model", "k")
        assertEquals("http://192.168.1.20:11434/v1", OnlineLlm.normalizeService(proxy).endpoint)
        assertEquals("local-model", OnlineLlm.normalizeService(proxy).model)
        val custom = OnlineService("custom", "Autre", "https://my.api/v1", "m", "")
        assertEquals(custom, OnlineLlm.normalizeService(custom))
        val noModel = OnlineService("mistral", "Mistral", "https://api.mistral.ai/v1", "", "k")
        assertEquals("mistral-small-latest", OnlineLlm.normalizeService(noModel).model)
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
    fun presetsCoverRequestedServices() {
        listOf("qwen", "qwen_coder", "deepseek", "gemini", "anthropic", "pollinations").forEach { id ->
            val p = OnlineLlm.preset(id)
            assertTrue(id, p != null)
            assertTrue(id, OnlineLlm.endpointUrl(p!!.endpoint).endsWith("/chat/completions"))
            assertTrue(id, p.model.isNotBlank())
        }
        assertNull(OnlineLlm.preset("github"))
        val gemini = OnlineLlm.preset("gemini")!!
        assertEquals("https://generativelanguage.googleapis.com/v1beta/openai/chat/completions", OnlineLlm.endpointUrl(gemini.endpoint))
        assertEquals("gemini-3.5-flash-lite", gemini.model)
        val anthropic = OnlineLlm.preset("anthropic")!!
        assertEquals("https://api.anthropic.com/v1/chat/completions", OnlineLlm.endpointUrl(anthropic.endpoint))
        assertEquals("claude-sonnet-5-6", anthropic.model)
        val pollinations = OnlineLlm.preset("pollinations")!!
        assertEquals("https://text.pollinations.ai/openai/chat/completions", OnlineLlm.endpointUrl(pollinations.endpoint))
        assertEquals("openai-fast", pollinations.model)
        assertFalse(pollinations.requiresKey)
        assertEquals("https://api.deepseek.com/chat/completions", OnlineLlm.endpointUrl(OnlineLlm.preset("deepseek")!!.endpoint))
        assertEquals("https://api.perplexity.ai/orchestrator/v1/chat/completions", OnlineLlm.endpointUrl(OnlineLlm.preset("perplexity")!!.endpoint))
        assertEquals("https://api.together.ai/v1/chat/completions", OnlineLlm.endpointUrl(OnlineLlm.preset("together")!!.endpoint))
    }

    @Test
    fun allPresetsHaveUniqueIdsAndValidEndpoints() {
        val presets = OnlineLlm.PRESETS
        assertEquals(presets.size, presets.map { it.id }.toSet().size)
        assertTrue(presets.size >= 20)
        presets.filter { it.id != "custom" }.forEach { p ->
            assertTrue(p.id, p.label.isNotBlank())
            assertTrue(p.id, p.model.isNotBlank())
            assertTrue(p.id, OnlineLlm.endpointUrl(p.endpoint).endsWith("/chat/completions"))
        }
    }

    @Test
    fun classifiesRequestsForAutomaticChoice() {
        assertEquals(OnlineTask.CODE, OnlineLlm.classifyTask("Corrige ce bug en Kotlin"))
        assertEquals(OnlineTask.CODE, OnlineLlm.classifyTask("problème sur une pull request GitHub"))
        assertEquals(OnlineTask.CODE, OnlineLlm.classifyTask("kod hatası var"))
        assertEquals(OnlineTask.DOCUMENT, OnlineLlm.classifyTask("Écris une lettre de motivation"))
        assertEquals(OnlineTask.DOCUMENT, OnlineLlm.classifyTask("fais un résumé de ce rapport"))
        assertEquals(OnlineTask.DOCUMENT, OnlineLlm.classifyTask("rapor yaz"))
        assertEquals(OnlineTask.GENERAL, OnlineLlm.classifyTask("Quelle est la capitale de la France ?"))
        assertEquals(OnlineTask.GENERAL, OnlineLlm.classifyTask("bonjour"))
    }

    @Test
    fun automaticChoiceUsesRequestedServiceThenFallback() {
        fun svc(id: String) = OnlineService(id, OnlineLlm.preset(id)?.label ?: id, "https://example.invalid/v1", "m", "k")
        val all = listOf(svc("qwen"), svc("qwen_coder"), svc("deepseek"), svc("gemini"))
        assertEquals("qwen_coder", OnlineLlm.autoServiceId(all, "Écris une fonction Python"))
        assertEquals("qwen_coder", OnlineLlm.autoServiceId(all, "Corrige une issue GitHub"))
        assertEquals("gemini", OnlineLlm.autoServiceId(all, "Rédige un document Word"))
        assertEquals("qwen", OnlineLlm.autoServiceId(all, "Raconte une blague"))
        val noGemini = all.filter { it.id != "gemini" }
        assertEquals("qwen", OnlineLlm.autoServiceId(noGemini, "Rédige une lettre"))
        assertEquals("deepseek", OnlineLlm.autoServiceId(listOf(svc("deepseek")), "Écris du code"))
        assertTrue(OnlineLlm.autoServiceId(emptyList(), "bonjour") == null)
    }

    @Test
    fun allowsOnlyLocalHttpWhenOptionIsEnabled() {
        listOf(
            "http://localhost:11434/v1",
            "http://192.168.1.20:11434/v1",
            "http://10.0.0.5:1234/v1",
            "http://172.20.10.2:11434/v1",
            "http://100.64.1.23:11434/v1",
            "http://box.tail1234.ts.net:11434/v1",
            "http://lmstudio.local:1234/v1"
        ).forEach { assertTrue(it, OnlineLlm.isLocalHttpUrl(it)) }
        listOf(
            "http://8.8.8.8/v1",
            "http://example.com/v1",
            "http://172.32.0.1/v1",
            "http://192.168.1.20.evil.com/v1",
            "https://example.com/v1"
        ).forEach { assertFalse(it, OnlineLlm.isLocalHttpUrl(it)) }
        assertFalse(OnlineLlm.isUrlAllowed("http://192.168.1.20:11434/v1", false))
        assertTrue(OnlineLlm.isUrlAllowed("http://192.168.1.20:11434/v1", true))
        assertFalse(OnlineLlm.isUrlAllowed("http://example.com/v1", true))
        assertTrue(OnlineLlm.isUrlAllowed("https://example.com/v1", false))
        assertFalse(OnlineLlm.isUrlAllowed("ftp://192.168.1.20/v1", true))
    }

    @Test
    fun servicesEncodeDecodeRoundTrip() {
        val services = listOf(
            OnlineService("qwen", "Qwen", "https://dashscope-intl.aliyuncs.com/compatible-mode/v1", "qwen-plus", "k1"),
            OnlineService("deepseek", "DeepSeek", "https://api.deepseek.com", "deepseek-flash", "k2")
        )
        assertEquals(services, OnlineLlm.decodeServices(OnlineLlm.encodeServices(services)))
        assertTrue(OnlineLlm.decodeServices("pas du json").isEmpty())
        val retired = OnlineService("github", "GitHub Models", "https://models.github.ai/inference", "openai/gpt-4o-mini", "k")
        assertTrue(OnlineLlm.decodeServices(OnlineLlm.encodeServices(listOf(retired))).isEmpty())
    }

    @Test
    fun onlineFirstPreferenceControlsOrder() {
        assertFalse(OnlineLlm.shouldTryOnlineFirst(onlineAllowed = false, onlineFirst = true, slowLocal = true))
        assertFalse(OnlineLlm.shouldTryOnlineFirst(onlineAllowed = true, onlineFirst = false, slowLocal = false))
        assertTrue(OnlineLlm.shouldTryOnlineFirst(onlineAllowed = true, onlineFirst = true, slowLocal = false))
        assertTrue(OnlineLlm.shouldTryOnlineFirst(onlineAllowed = true, onlineFirst = false, slowLocal = true))
    }

    @Test
    fun accountsKeepProviderAndNameThroughRoundTrip() {
        val accounts = listOf(
            OnlineService("qwen", "Qwen", "https://dashscope-intl.aliyuncs.com/compatible-mode/v1", "qwen-plus", "k1"),
            OnlineService(
                "qwen-2", "Qwen — Travail", "https://dashscope-intl.aliyuncs.com/compatible-mode/v1",
                "qwen-plus", "k2", provider = "qwen", name = "Travail"
            ),
            OnlineService("deepseek", "DeepSeek", "https://api.deepseek.com", "deepseek-flash", "k3")
        )
        val decoded = OnlineLlm.decodeServices(OnlineLlm.encodeServices(accounts))
        assertEquals(accounts, decoded)
        assertEquals("qwen", OnlineLlm.providerOf(decoded[0]))
        assertEquals("qwen", OnlineLlm.providerOf(decoded[1]))
        assertEquals("Travail", decoded[1].name)
    }

    @Test
    fun newAccountIdAndLabelAvoidCollisions() {
        assertEquals("qwen", OnlineLlm.newAccountId("qwen", listOf("deepseek")))
        assertEquals("qwen-2", OnlineLlm.newAccountId("qwen", listOf("qwen")))
        assertEquals("qwen-3", OnlineLlm.newAccountId("qwen", listOf("qwen", "qwen-2")))
        assertEquals("Qwen", OnlineLlm.accountLabel("qwen", ""))
        assertEquals("Qwen", OnlineLlm.accountLabel("qwen", "Qwen"))
        assertEquals("Qwen — Travail", OnlineLlm.accountLabel("qwen", "Travail"))
        assertEquals("Autre — Maison", OnlineLlm.accountLabel("custom", "Maison"))
    }

    @Test
    fun automaticChoiceFindsAccountsByProvider() {
        fun account(id: String, provider: String, name: String) = OnlineService(
            id, OnlineLlm.accountLabel(provider, name), "https://example.invalid/v1", "m", "k",
            provider = provider, name = name
        )
        val services = listOf(
            account("qwen-2", "qwen", "Travail"),
            account("gemini", "gemini", "")
        )
        assertEquals("qwen-2", OnlineLlm.autoServiceId(services, "Raconte une blague"))
        assertEquals("qwen-2", OnlineLlm.autoServiceId(services, "Écris une fonction Python"))
        assertEquals("gemini", OnlineLlm.autoServiceId(services, "Rédige un document Word"))
        val first = account("qwen", "qwen", "")
        assertEquals("qwen", OnlineLlm.autoServiceId(listOf(first, services[0]), "Raconte une blague"))
    }

    @Test
    fun normalizeServiceKeepsAccountIdentity() {
        val account = OnlineService(
            "huggingface-2", "Hugging Face — Perso", "https://api.mistral.ai/v1", "", "hf_x",
            provider = "huggingface", name = "Perso"
        )
        val fixed = OnlineLlm.normalizeService(account)
        assertEquals("huggingface-2", fixed.id)
        assertEquals("huggingface", OnlineLlm.providerOf(fixed))
        assertEquals("Perso", fixed.name)
        assertEquals("Hugging Face — Perso", fixed.label)
        assertEquals("https://router.huggingface.co/v1", fixed.endpoint)
        assertEquals(OnlineLlm.preset("huggingface")!!.model, fixed.model)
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
