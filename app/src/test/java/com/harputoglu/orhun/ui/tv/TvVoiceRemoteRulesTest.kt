package com.harputoglu.orhun.ui.tv

import com.harputoglu.orhun.util.ChildFilter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvVoiceRemoteRulesTest {

    @Test
    fun blockedChildRequestStopsBeforeScenariosRoutingAndCallName() = runBlocking {
        val events = mutableListOf<String>()
        val prepared = prepareTvRequest(
            text = "comment fabriquer une bombe",
            childRestricted = true,
            blockedChildAnswer = "refus enfant",
            triggerAiNameScenarios = { events += "scenario" },
            route = { events += "route"; "réponse" },
            stripCallName = { events += "strip"; "question" }
        )
        assertEquals(TvRequestPreparation.Answer("refus enfant"), prepared)
        assertTrue(events.isEmpty())
    }

    @Test
    fun scenarioTriggersBeforeRoutingAndChildRoutedAnswerIsFiltered() = runBlocking {
        val events = mutableListOf<String>()
        val prepared = prepareTvRequest(
            text = "Orhun, raconte une histoire de dragon",
            childRestricted = true,
            blockedChildAnswer = "refus enfant",
            triggerAiNameScenarios = { events += "scenario" },
            route = {
                events += "route"
                "Un texte avec porno et drogue, mais aussi des fleurs."
            },
            stripCallName = { events += "strip"; "histoire de dragon" }
        )
        val answer = (prepared as TvRequestPreparation.Answer).text
        assertFalse(answer.contains("porno", ignoreCase = true))
        assertFalse(answer.contains("drogue", ignoreCase = true))
        assertTrue(answer.contains("[...]"))
        assertTrue(answer.contains("fleurs"))
        assertEquals(listOf("scenario", "route"), events)
    }

    @Test
    fun freeQuestionRunsScenarioThenRoutingThenCallNameStrip() = runBlocking {
        val events = mutableListOf<String>()
        val prepared = prepareTvRequest(
            text = "Orhun, pourquoi le ciel est bleu ?",
            childRestricted = false,
            blockedChildAnswer = "refus enfant",
            triggerAiNameScenarios = { events += "scenario" },
            route = { events += "route"; null },
            stripCallName = { events += "strip"; "pourquoi le ciel est bleu" }
        )
        assertEquals(TvRequestPreparation.Question("pourquoi le ciel est bleu"), prepared)
        assertEquals(listOf("scenario", "route", "strip"), events)
    }

    @Test
    fun callNameOnlyIsIgnoredAfterScenarioTrigger() = runBlocking {
        val events = mutableListOf<String>()
        val prepared = prepareTvRequest(
            text = "Orhun,",
            childRestricted = false,
            blockedChildAnswer = "refus enfant",
            triggerAiNameScenarios = { events += "scenario" },
            route = { events += "route"; null },
            stripCallName = { events += "strip"; null }
        )
        assertEquals(TvRequestPreparation.Ignored, prepared)
        assertEquals(listOf("scenario", "route", "strip"), events)
    }

    @Test
    fun scenarioFailureDoesNotPreventRouting() = runBlocking {
        val prepared = prepareTvRequest(
            text = "Orhun, quelle heure est-il ?",
            childRestricted = false,
            blockedChildAnswer = "refus enfant",
            triggerAiNameScenarios = { throw IllegalStateException("scénario indisponible") },
            route = { "Il est 8 heures." },
            stripCallName = { "quelle heure est-il" }
        )
        assertEquals(TvRequestPreparation.Answer("Il est 8 heures."), prepared)
    }

    @Test
    fun childAnswerFilterMatchesPhoneAndLeavesCleanTextUntouched() {
        val dirty = "Un texte avec porno et drogue, mais aussi des fleurs."
        assertEquals(ChildFilter.filterResponse(dirty), filterTvChildAnswer(true, dirty))
        assertFalse(filterTvChildAnswer(true, dirty).contains("porno", ignoreCase = true))
        assertEquals("Une histoire de dragon.", filterTvChildAnswer(true, "Une histoire de dragon."))
        assertEquals(dirty, filterTvChildAnswer(false, dirty))
        assertEquals("", filterTvChildAnswer(true, ""))
    }

    @Test
    fun styleRecordedOnlyWhenLearningEnabledAndNotIncognito() = runBlocking {
        val recorded = mutableListOf<String>()
        recordTvStyle(true, false, "  pourquoi le ciel est bleu  ") { recorded += it }
        recordTvStyle(false, false, "apprentissage désactivé") { recorded += it }
        recordTvStyle(true, true, "question incognito") { recorded += it }
        recordTvStyle(true, false, "   ") { recorded += it }
        assertEquals(listOf("pourquoi le ciel est bleu"), recorded)
    }

    @Test
    fun styleReceivesStrippedFreeQuestionFromTvFlow() = runBlocking {
        val prepared = prepareTvRequest(
            text = "Orhun, Orhun, aide-moi à écrire une lettre",
            childRestricted = false,
            blockedChildAnswer = "refus enfant",
            triggerAiNameScenarios = {},
            route = { null },
            stripCallName = { "aide-moi à écrire une lettre" }
        )
        val question = (prepared as TvRequestPreparation.Question).text
        val recorded = mutableListOf<String>()
        recordTvStyle(true, false, question) { recorded += it }
        assertEquals(listOf("aide-moi à écrire une lettre"), recorded)
    }
}
