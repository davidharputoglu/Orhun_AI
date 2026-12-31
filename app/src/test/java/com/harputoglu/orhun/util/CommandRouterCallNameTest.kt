package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandRouterCallNameTest {

    private fun commandText(
        raw: String,
        sensitivity: Float,
        aiName: String = "Orhun",
        wakeWord: String = "Orhun"
    ): String? = CommandRouter.commandText(
        raw = raw,
        aiName = aiName,
        wakeWord = wakeWord,
        appellations = "",
        sensitivity = sensitivity
    )

    @Test
    fun commandUsesUserWakeSensitivityLikeAiActionRouter() {
        // Sensibilité par défaut (0.5) : la petite faute de dictée « orun » est retirée.
        assertEquals("calcule 2+2", commandText("orun, calcule 2+2", 0.5f))

        // Sensibilité stricte (0.1) : la faute reste, donc le nom d'appel n'est pas retiré.
        assertEquals("orun, calcule 2+2", commandText("orun, calcule 2+2", 0.1f))
    }

    @Test
    fun longCallNameUsesHighUserSensitivity() {
        // Nom long : « orhmlar » est à distance 2 de « orhunlar ».
        // À 0.9 (sensibilité haute), le nom est retiré ; à 0.5, il reste.
        assertEquals(
            "calcule 2+2",
            commandText("orhmlar, calcule 2+2", 0.9f, aiName = "orhunlar", wakeWord = "orhunlar")
        )
        assertEquals(
            "orhmlar, calcule 2+2",
            commandText("orhmlar, calcule 2+2", 0.5f, aiName = "orhunlar", wakeWord = "orhunlar")
        )
    }

    @Test
    fun emptyTextGivesNoCommand() {
        assertNull(commandText("   ", 0.5f))
        assertNull(commandText("Orhun,", 0.5f))
        assertNull(commandText("Orhun, Orhun,", 0.5f))
    }
}
