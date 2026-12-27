package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AvatarCatalogTest {

    @Test
    fun catalogHasTenUniqueAvatars() {
        assertEquals(10, AvatarCatalog.ids.size)
        assertEquals(AvatarCatalog.ids.size, AvatarCatalog.ids.toSet().size)
        assertEquals(AvatarCatalog.DEFAULT_ID, AvatarCatalog.ids.first())
    }

    @Test
    fun normalizeFallsBackToDefaultRobot() {
        assertEquals("robot_default", AvatarCatalog.normalize(null))
        assertEquals("robot_default", AvatarCatalog.normalize(""))
        assertEquals("robot_default", AvatarCatalog.normalize("inconnu"))
        assertEquals("robot_3", AvatarCatalog.normalize("robot_3"))
        assertEquals("mini_4", AvatarCatalog.normalize("mini_4"))
        assertEquals(AvatarCatalog.RUNES_ID, AvatarCatalog.normalize("runes"))
    }

    @Test
    fun suggestForPicksFirstUnusedAvatar() {
        assertEquals("robot_1", AvatarCatalog.suggestFor(listOf("robot_default")))
        assertEquals("mini_1", AvatarCatalog.suggestFor(listOf("robot_default", "robot_1", "robot_2", "robot_3", "robot_4")))
        assertEquals("robot_2", AvatarCatalog.suggestFor(listOf("robot_default", "robot_1")))
        // Tous les avatars sont pris : on revient sur le robot par défaut.
        assertEquals("robot_default", AvatarCatalog.suggestFor(AvatarCatalog.ids))
        assertTrue(AvatarCatalog.suggestFor(emptyList()) in AvatarCatalog.ids)
    }

    @Test
    fun unknownIdIsIgnoredWhenSuggesting() {
        assertEquals("robot_1", AvatarCatalog.suggestFor(listOf("robot_default", "avatar_bizarre")))
    }
}
