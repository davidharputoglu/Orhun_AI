package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AiActionRouterCallNameTest {

    private fun actionText(
        raw: String,
        sensitivity: Float,
        aiName: String = "Orhun",
        wakeWord: String = "Orhun"
    ): String? = AiActionRouter.actionRequestText(
        raw = raw,
        aiName = aiName,
        wakeWord = wakeWord,
        appellations = "",
        sensitivity = sensitivity
    )

    @Test
    fun actionRequestUsesUserWakeSensitivityLikeCommandRouter() {
        // Sensibilité par défaut (0.5) : la petite faute de dictée « orun » est retirée,
        // comme le fait CommandRouter avec prefs.wakeSensitivity.
        assertEquals("ouvre WhatsApp", actionText("orun, ouvre WhatsApp", 0.5f))

        // Sensibilité stricte (0.1) : la faute reste, donc le nom d'appel n'est pas retiré.
        assertEquals("orun, ouvre WhatsApp", actionText("orun, ouvre WhatsApp", 0.1f))
    }

    @Test
    fun longCallNameUsesHighUserSensitivity() {
        // Nom long : « orhmlar » est à distance 2 de « orhunlar ».
        // À 0.9 (sensibilité haute), le nom est retiré ; à 0.5, il reste.
        assertEquals(
            "ouvre Gallery",
            actionText("orhmlar, ouvre Gallery", 0.9f, aiName = "orhunlar", wakeWord = "orhunlar")
        )
        assertEquals(
            "orhmlar, ouvre Gallery",
            actionText("orhmlar, ouvre Gallery", 0.5f, aiName = "orhunlar", wakeWord = "orhunlar")
        )
    }

    @Test
    fun callNameBeforeFreeQuestionIsNotAnActionRequest() {
        // Même avec la sensibilité par défaut, une question libre reste hors action.
        assertNull(actionText("Orhun, pourquoi le ciel est bleu ?", 0.5f))
    }
}
