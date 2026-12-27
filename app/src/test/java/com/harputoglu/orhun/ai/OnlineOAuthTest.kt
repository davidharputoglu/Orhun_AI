package com.harputoglu.orhun.ai

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineOAuthTest {

    @Test
    fun codeChallengeMatchesRfc7636Vector() {
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", OnlineOAuth.codeChallenge(verifier))
    }

    @Test
    fun generatedPkceValuesFollowBase64UrlRules() {
        val verifier = OnlineOAuth.newCodeVerifier()
        val state = OnlineOAuth.newState()
        assertTrue(verifier.matches(Regex("[A-Za-z0-9_-]{43}")))
        assertTrue(state.matches(Regex("[A-Za-z0-9_-]{22}")))
        assertTrue(OnlineOAuth.codeChallenge(verifier).matches(Regex("[A-Za-z0-9_-]{43}")))
        assertFalse(verifier == OnlineOAuth.newCodeVerifier())
    }

    @Test
    fun authUrlContainsEncodedCallbackChallengeAndState() {
        val callback = OnlineOAuth.callbackUrl(51234)
        assertEquals("http://127.0.0.1:51234/callback", callback)
        val challenge = OnlineOAuth.codeChallenge("verificateur-de-test")
        val url = OnlineOAuth.authUrl(callback, challenge, "etat-test")
        assertTrue(url.startsWith("https://openrouter.ai/auth?"))
        val query = url.substringAfter('?').split('&').associate {
            it.substringBefore('=') to it.substringAfter('=')
        }
        assertEquals("http%3A%2F%2F127.0.0.1%3A51234%2Fcallback", query["callback_url"])
        assertEquals(challenge, query["code_challenge"])
        assertEquals("S256", query["code_challenge_method"])
        assertEquals("etat-test", query["state"])
        assertEquals("Orhun", query["key_label"])
    }

    @Test
    fun callbackRequestLineReadsCodeStateAndError() {
        val ok = OnlineOAuth.parseCallbackRequestLine(
            "GET /callback?code=abc123&state=xyz%2D1 HTTP/1.1"
        )
        assertNotNull(ok)
        assertEquals("abc123", ok!!.code)
        assertEquals("xyz-1", ok.state)
        assertEquals("", ok.error)

        val denied = OnlineOAuth.parseCallbackRequestLine(
            "GET /callback?error=access_denied&state=xyz HTTP/1.1"
        )
        assertEquals("access_denied", denied!!.error)
        assertEquals("", denied.code)

        assertNull(OnlineOAuth.parseCallbackRequestLine("GET /favicon.ico HTTP/1.1"))
        assertNull(OnlineOAuth.parseCallbackRequestLine("GET /callback-other?code=a HTTP/1.1"))
        assertNull(OnlineOAuth.parseCallbackRequestLine(""))
    }

    @Test
    fun exchangeBodyAndKeyParsing() {
        val body = OnlineOAuth.exchangeRequestBody("code-1", "verifier-1")
        val json = JSONObject(body)
        assertEquals("code-1", json.getString("code"))
        assertEquals("verifier-1", json.getString("code_verifier"))
        assertEquals("S256", json.getString("code_challenge_method"))
        assertEquals("sk-or-v1-abc", OnlineOAuth.parseExchangeKey("""{"key":" sk-or-v1-abc "}"""))
        assertNull(OnlineOAuth.parseExchangeKey("""{"key":""}"""))
        assertNull(OnlineOAuth.parseExchangeKey("pas du json"))
    }

    @Test
    fun htmlPageDoesNotContainSecrets() {
        val page = OnlineOAuth.callbackHtml(true)
        assertTrue(page.contains("Connexion réussie"))
        assertFalse(page.contains("sk-or-"))
        assertTrue(OnlineOAuth.callbackHtml(false).contains("Connexion impossible"))
    }

    @Test
    fun onlyOAuthProvidersShowTheSignInButton() {
        assertTrue(OnlineLlm.preset("openrouter")?.oauth == true)
        assertFalse(OnlineLlm.preset("qwen")?.oauth == true)
        assertFalse(OnlineLlm.preset("gemini")?.oauth == true)
        assertFalse(OnlineLlm.preset("custom")?.oauth == true)
    }
}
