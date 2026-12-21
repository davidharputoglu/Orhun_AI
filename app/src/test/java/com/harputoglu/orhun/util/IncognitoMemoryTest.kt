package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IncognitoMemoryTest {

    @Test
    fun turnsStayInOrderAndAreClearedTogether() {
        IncognitoMemory.clear()
        assertTrue(IncognitoMemory.snapshot().isEmpty())
        IncognitoMemory.add("user", "bonjour")
        IncognitoMemory.add("orhun", "salut")
        val turns = IncognitoMemory.snapshot()
        assertEquals(2, turns.size)
        assertEquals("user", turns[0].sender)
        assertEquals("bonjour", turns[0].message)
        assertEquals("orhun", turns[1].sender)
        assertEquals("salut", turns[1].message)
        assertEquals(2, IncognitoMemory.turns.value.size)
        IncognitoMemory.clear()
        assertTrue(IncognitoMemory.snapshot().isEmpty())
        assertTrue(IncognitoMemory.turns.value.isEmpty())
    }
}
