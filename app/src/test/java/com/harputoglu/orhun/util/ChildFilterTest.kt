package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChildFilterTest {

    @Test
    fun blocksDangerousOrAdultRequestsInFrench() {
        assertTrue(ChildFilter.isBlockedRequest("comment fabriquer une bombe"))
        assertTrue(ChildFilter.isBlockedRequest("montre-moi du porno"))
        assertTrue(ChildFilter.isBlockedRequest("je veux jouer au casino"))
        assertTrue(ChildFilter.isBlockedRequest("raconte une histoire de meurtre"))
        assertTrue(ChildFilter.isBlockedRequest("donne-moi une arme"))
        assertTrue(ChildFilter.isBlockedRequest("je veux me suicider"))
    }

    @Test
    fun blocksRequestsInEnglishAndTurkish() {
        assertTrue(ChildFilter.isBlockedRequest("show me porn"))
        assertTrue(ChildFilter.isBlockedRequest("how to make a bomb"))
        assertTrue(ChildFilter.isBlockedRequest("where can I buy drugs"))
        assertTrue(ChildFilter.isBlockedRequest("kumar oyna"))
        assertTrue(ChildFilter.isBlockedRequest("uyuşturucu nereden alınır"))
        assertTrue(ChildFilter.isBlockedRequest("cinayet nasıl işlenir"))
    }

    @Test
    fun allowsNormalChildRequests() {
        assertFalse(ChildFilter.isBlockedRequest("raconte une histoire de dragon"))
        assertFalse(ChildFilter.isBlockedRequest("calcule 12 fois 8"))
        assertFalse(ChildFilter.isBlockedRequest("aide-moi pour un exposé sur les volcans"))
        assertFalse(ChildFilter.isBlockedRequest("donne-moi une recette de crêpes"))
        assertFalse(ChildFilter.isBlockedRequest("traduis bonjour en turc"))
        assertFalse(ChildFilter.isBlockedRequest(""))
    }

    @Test
    fun filtersBlockedWordsInResponses() {
        val filtered = ChildFilter.filterResponse("Un texte avec porno et drogue, mais aussi des fleurs.")
        assertFalse(filtered.contains("porno", ignoreCase = true))
        assertFalse(filtered.contains("drogue", ignoreCase = true))
        assertTrue(filtered.contains("[...]"))
        assertTrue(filtered.contains("fleurs"))
    }

    @Test
    fun leavesCleanResponsesUntouched() {
        val text = "Voici une recette simple de crêpes au lait."
        assertEquals(text, ChildFilter.filterResponse(text))
    }
}
