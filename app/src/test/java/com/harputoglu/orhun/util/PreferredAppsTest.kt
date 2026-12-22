package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferredAppsTest {

    @Test
    fun normalizationKeepsSupportedAppsAndFallsBack() {
        assertEquals(PreferredApps.WHATSAPP, PreferredApps.normalizeMessageApp(" WhatsApp "))
        assertEquals(PreferredApps.TELEGRAM, PreferredApps.normalizeMessageApp("telegram"))
        assertEquals(PreferredApps.INSTAGRAM, PreferredApps.normalizeMessageApp("INSTAGRAM"))
        assertEquals(PreferredApps.SMS, PreferredApps.normalizeMessageApp("inconnu"))
        assertEquals(PreferredApps.SIGNAL, PreferredApps.normalizeCallApp("signal"))
        assertEquals(PreferredApps.PHONE, PreferredApps.normalizeCallApp("sms"))
        assertEquals(PreferredApps.EMAIL, PreferredApps.normalizeFileApp("email"))
        assertEquals(PreferredApps.TELEGRAM, PreferredApps.normalizeFileApp("telegram"))
        assertEquals(PreferredApps.SYSTEM, PreferredApps.normalizeFileApp("inconnu"))
    }

    @Test
    fun packagesAndLabels() {
        assertEquals("com.whatsapp", PreferredApps.packageFor(PreferredApps.WHATSAPP))
        assertEquals("org.telegram.messenger", PreferredApps.packageFor(PreferredApps.TELEGRAM))
        assertEquals("org.thoughtcrime.securesms", PreferredApps.packageFor(PreferredApps.SIGNAL))
        assertEquals("com.facebook.orca", PreferredApps.packageFor(PreferredApps.MESSENGER))
        assertEquals("com.instagram.android", PreferredApps.packageFor(PreferredApps.INSTAGRAM))
        assertNull(PreferredApps.packageFor(PreferredApps.SMS))
        assertEquals("sms", PreferredApps.permissionKey(PreferredApps.SMS))
        assertEquals("call", PreferredApps.permissionKey(PreferredApps.PHONE))
        assertEquals("SMS", PreferredApps.appLabel(PreferredApps.SMS))
        assertEquals("Partage système", PreferredApps.appLabel(PreferredApps.SYSTEM))
        assertEquals("Téléphone", PreferredApps.appLabel(PreferredApps.PHONE))
    }

    @Test
    fun wordMappingInThreeLanguages() {
        assertEquals(PreferredApps.TELEGRAM, PreferredApps.appFromWord("Télégramme"))
        assertEquals(PreferredApps.WHATSAPP, PreferredApps.appFromWord("WhatsApp"))
        assertEquals(PreferredApps.EMAIL, PreferredApps.appFromWord("courriel", forFile = true))
        assertEquals(PreferredApps.PHONE, PreferredApps.appFromWord("téléphone", forCall = true))
        assertNull(PreferredApps.appFromWord("inconnu"))
    }

    @Test
    fun whatsAppConversationUriPrefillsText() {
        assertEquals(
            "https://wa.me/33612345678?text=bonjour%20%C3%A7a%20va",
            PreferredApps.conversationUri(PreferredApps.WHATSAPP, "+33 6 12 34 56 78", "bonjour ça va")
        )
        assertNull(PreferredApps.conversationUri(PreferredApps.WHATSAPP, "Emre", "salut"))
    }

    @Test
    fun smsUriAndTelegramUris() {
        assertEquals("smsto:06%2012%2034%2056%2078", PreferredApps.conversationUri(PreferredApps.SMS, "06 12 34 56 78", "coucou"))
        assertEquals(
            "tg://resolve?phone=33612345678&text=hello%20world",
            PreferredApps.conversationUri(PreferredApps.TELEGRAM, "+33 6 12 34 56 78", "hello world")
        )
        assertEquals("https://t.me/orhun_ai", PreferredApps.conversationUri(PreferredApps.TELEGRAM, "@orhun_ai", "hello"))
    }

    @Test
    fun signalMessengerInstagramUris() {
        assertEquals(
            "https://signal.me/#p/+33612345678",
            PreferredApps.conversationUri(PreferredApps.SIGNAL, "+33 6 12 34 56 78")
        )
        assertEquals("https://m.me/emre", PreferredApps.conversationUri(PreferredApps.MESSENGER, "@emre", "salut"))
        assertEquals("https://ig.me/m/emre", PreferredApps.conversationUri(PreferredApps.INSTAGRAM, "@emre", "salut"))
        assertNull(PreferredApps.conversationUri(PreferredApps.MESSENGER, "33612345678"))
        assertNull(PreferredApps.conversationUri(PreferredApps.INSTAGRAM, "33612345678"))
    }

    @Test
    fun callUris() {
        assertEquals("tel:%2B33%206%2012", PreferredApps.callUri(PreferredApps.PHONE, "+33 6 12"))
        assertEquals("https://wa.me/33612345678", PreferredApps.callUri(PreferredApps.WHATSAPP, "+33 6 12 34 56 78"))
        assertEquals("tg://resolve?phone=33612345678", PreferredApps.callUri(PreferredApps.TELEGRAM, "+33 6 12 34 56 78"))
        assertEquals("https://signal.me/#p/+33612345678", PreferredApps.callUri(PreferredApps.SIGNAL, "+33 6 12 34 56 78"))
        assertNull(PreferredApps.callUri(PreferredApps.WHATSAPP, "Emre"))
    }

    @Test
    fun autoSendSupport() {
        assertTrue(PreferredApps.supportsAutoSend(PreferredApps.WHATSAPP))
        assertTrue(PreferredApps.supportsAutoSend(PreferredApps.TELEGRAM))
        assertTrue(PreferredApps.supportsAutoSend(PreferredApps.MESSENGER))
        assertTrue(PreferredApps.supportsAutoSend(PreferredApps.SIGNAL))
        assertTrue(PreferredApps.supportsAutoSend(PreferredApps.INSTAGRAM))
        assertFalse(PreferredApps.supportsAutoSend(PreferredApps.SMS))
    }
}
