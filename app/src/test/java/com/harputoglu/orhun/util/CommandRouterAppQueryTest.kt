package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandRouterAppQueryTest {

    @Test
    fun bareAppNamesAreAccepted() {
        assertTrue(CommandRouter.isBareAppQuery("whatsapp"))
        assertTrue(CommandRouter.isBareAppQuery("WhatsApp ?"))
        assertTrue(CommandRouter.isBareAppQuery(" « WhatsApp » "))
        assertTrue(CommandRouter.isBareAppQuery("what's app"))
        assertTrue(CommandRouter.isBareAppQuery("ouate sape"))
        assertTrue(CommandRouter.isBareAppQuery("google maps"))
    }

    @Test
    fun fullSentencesAreNotBareAppNames() {
        assertFalse(CommandRouter.isBareAppQuery(""))
        assertFalse(CommandRouter.isBareAppQuery("ouvre WhatsApp"))
        assertFalse(CommandRouter.isBareAppQuery("envoie un message whatsapp à Emre"))
        assertFalse(CommandRouter.isBareAppQuery("whatsapp " + "a".repeat(40)))
    }

    @Test
    fun whatsappAliasesResolveToTheAppPackage() {
        assertEquals("com.whatsapp", CommandRouter.aliasPackage("whatsapp"))
        assertEquals("com.whatsapp", CommandRouter.aliasPackage("WhatsApp ?"))
        assertEquals("com.whatsapp", CommandRouter.aliasPackage("what's app"))
        assertEquals("com.whatsapp", CommandRouter.aliasPackage("whats app"))
        assertEquals("com.whatsapp", CommandRouter.aliasPackage("whatapps"))
        assertEquals("com.whatsapp", CommandRouter.aliasPackage("ouate sape"))
        assertEquals("com.whatsapp", CommandRouter.aliasPackage("ouatsape"))
        assertEquals("com.google.android.youtube", CommandRouter.aliasPackage("youtube"))
        assertNull(CommandRouter.aliasPackage("zzzz"))
        assertNull(CommandRouter.aliasPackage(""))
    }
}
