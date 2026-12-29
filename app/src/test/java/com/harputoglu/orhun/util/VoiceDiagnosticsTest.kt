package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceDiagnosticsTest {

    @Test
    fun encodeDecodeKeepsRawTextEngineAndModelLanguage() {
        val original = VoiceDiagnosticRecord(
            rawText = "ouvre WhatsApp s'il te plaît",
            engine = VoiceDiagnostics.ENGINE_VOSK,
            modelLanguage = "fr",
            modelName = "vosk-model-small-fr-0.22",
            source = VoiceDiagnostics.SOURCE_QUICK,
            error = "",
            timestamp = 1_700_000_000_000L
        )

        val decoded = VoiceDiagnostics.decode(VoiceDiagnostics.encode(original))

        assertEquals(original, decoded)
    }

    @Test
    fun encodeDecodeKeepsEmptyTextAndError() {
        val original = VoiceDiagnosticRecord(
            rawText = "",
            engine = VoiceDiagnostics.ENGINE_ANDROID,
            modelLanguage = "fr-FR",
            modelName = "Android",
            source = VoiceDiagnostics.SOURCE_TEST,
            error = "Reconnaissance vocale impossible",
            timestamp = 42L
        )

        val decoded = VoiceDiagnostics.decode(VoiceDiagnostics.encode(original))

        assertEquals(original, decoded)
    }

    @Test
    fun decodeRejectsInvalidJson() {
        assertNull(VoiceDiagnostics.decode("not json"))
    }

    @Test
    fun reportContainsRawTextEngineLanguageAndError() {
        val record = VoiceDiagnosticRecord(
            rawText = "ouvre WhatsApp s'il te plaît",
            engine = VoiceDiagnostics.ENGINE_VOSK,
            modelLanguage = "fr",
            modelName = "vosk-model-small-fr-0.22",
            source = VoiceDiagnostics.SOURCE_QUICK,
            error = "Reconnaissance vocale impossible",
            timestamp = 1_700_000_000_000L
        )
        val report = VoiceDiagnostics.formatReport(
            record = record,
            engineLabel = "Vosk hors ligne (vosk-model-small-fr-0.22)",
            languageLabel = "fr — Français",
            sourceLabel = "Saisie vocale",
            dateLabel = "14/11/2023 22:13:20"
        )
        assertTrue(report.contains("Texte brut reconnu : ouvre WhatsApp s'il te plaît"))
        assertTrue(report.contains("Moteur utilisé : Vosk hors ligne (vosk-model-small-fr-0.22)"))
        assertTrue(report.contains("Langue du modèle : fr — Français"))
        assertTrue(report.contains("Origine : Saisie vocale"))
        assertTrue(report.contains("Date : 14/11/2023 22:13:20"))
        assertTrue(report.contains("Erreur : Reconnaissance vocale impossible"))
    }

    @Test
    fun reportShowsEmptyFieldsAndNoError() {
        val record = VoiceDiagnosticRecord(
            rawText = "",
            engine = VoiceDiagnostics.ENGINE_ANDROID,
            modelLanguage = "fr-FR",
            modelName = "Android",
            source = VoiceDiagnostics.SOURCE_TEST,
            error = "",
            timestamp = 42L
        )
        val report = VoiceDiagnostics.formatReport(record)
        assertTrue(report.contains("Texte brut reconnu : (vide)"))
        assertTrue(report.contains("Erreur : aucune"))
        assertTrue(report.contains("Langue du modèle : fr-FR"))
    }

    @Test
    fun reportIncludesNoiseLevelAndAdaptiveThreshold() {
        val reading = VoiceGateReading(
            level = 45.0,
            noiseFloor = 20.0,
            threshold = 60.0,
            voice = false
        )
        val report = VoiceDiagnostics.formatReport(
            record = null,
            gateSnapshot = VoiceGateSnapshot(reading, VoiceDiagnostics.SOURCE_TEST, 42L),
            gateSourceLabel = "Test du diagnostic"
        )
        assertTrue(report.contains("Niveau mesuré : 45"))
        assertTrue(report.contains("Bruit de fond estimé : 20"))
        assertTrue(report.contains("Seuil adaptatif : 60"))
        assertTrue(report.contains("Voix détectée : non"))
        assertTrue(report.contains("Source : Test du diagnostic"))
        assertTrue(report.contains("Sous le seuil : une voix faible n'est pas détectée."))
    }

    @Test
    fun gateSnapshotEncodingRoundTripAndIncognitoGuard() {
        val snapshot = VoiceGateSnapshot(
            VoiceGateReading(level = 120.0, noiseFloor = 30.0, threshold = 75.0, voice = true),
            VoiceDiagnostics.SOURCE_WAKE,
            1_700_000_000_000L
        )
        assertEquals(snapshot, VoiceDiagnostics.decodeGateSnapshot(VoiceDiagnostics.encodeGateSnapshot(snapshot)))
        assertNull(VoiceDiagnostics.decodeGateSnapshot("not json"))
        var saved = false
        VoiceDiagnostics.saveGateReadingIfAllowed(incognito = true, snapshot = snapshot) { saved = true }
        assertFalse(saved)
        VoiceDiagnostics.saveGateReadingIfAllowed(incognito = false, snapshot = snapshot) { saved = true }
        assertTrue(saved)
    }

    @Test
    fun wakeListenAttemptsAndLastDurationAreCountedAndReported() {
        val first = VoiceDiagnostics.nextWakeListenStats(null, 500L, false, 1L)
        assertEquals(1, first.attempts)
        assertEquals(500L, first.lastDurationMs)
        val second = VoiceDiagnostics.nextWakeListenStats(first, 2_400L, true, 2L)
        assertEquals(2, second.attempts)
        assertEquals(2_400L, second.lastDurationMs)
        assertTrue(second.lastMatched)
        assertEquals(second, VoiceDiagnostics.decodeWakeListenStats(VoiceDiagnostics.encodeWakeListenStats(second)))
        assertNull(VoiceDiagnostics.decodeWakeListenStats("not json"))
        assertEquals("500 ms", VoiceDiagnostics.formatDurationMs(500L))
        assertEquals("2.4 s", VoiceDiagnostics.formatDurationMs(2_400L))
        val report = VoiceDiagnostics.formatReport(record = null, wakeListen = second)
        assertTrue(report.contains("Tentatives d'écoute : 2"))
        assertTrue(report.contains("Dernière durée d'écoute : 2.4 s"))
        var saved = false
        VoiceDiagnostics.saveWakeListenIfAllowed(incognito = true, stats = second) { saved = true }
        assertFalse(saved)
        VoiceDiagnostics.saveWakeListenIfAllowed(incognito = false, stats = second) { saved = true }
        assertTrue(saved)
    }

    @Test
    fun wakePartialsEncodeDecodeRoundTrip() {
        val original = listOf(
            WakePartial("bonjour", matched = false, timestamp = 100L),
            WakePartial("or un", matched = true, timestamp = 200L)
        )
        assertEquals(original, VoiceDiagnostics.decodeWakePartials(VoiceDiagnostics.encodeWakePartials(original)))
        assertTrue(VoiceDiagnostics.decodeWakePartials("not json").isEmpty())
    }

    @Test
    fun appendWakePartialDeduplicatesCapsAndUpdatesMatch() {
        var list = emptyList<WakePartial>()
        list = VoiceDiagnostics.appendWakePartial(list, "bonjour", matched = false, timestamp = 1L, max = 3)
        assertEquals(1, list.size)
        // Même texte non reconnu répété : pas de doublon.
        list = VoiceDiagnostics.appendWakePartial(list, "bonjour", matched = false, timestamp = 2L, max = 3)
        assertEquals(1, list.size)
        assertEquals(1L, list.first().timestamp)
        // Même texte reconnu ensuite : le statut se met à jour.
        list = VoiceDiagnostics.appendWakePartial(list, "bonjour", matched = true, timestamp = 3L, max = 3)
        assertEquals(1, list.size)
        assertTrue(list.first().matched)
        // La liste garde seulement les derniers partiels.
        list = VoiceDiagnostics.appendWakePartial(list, "deux", matched = false, timestamp = 4L, max = 3)
        list = VoiceDiagnostics.appendWakePartial(list, "trois", matched = false, timestamp = 5L, max = 3)
        list = VoiceDiagnostics.appendWakePartial(list, "quatre", matched = false, timestamp = 6L, max = 3)
        assertEquals(listOf("deux", "trois", "quatre"), list.map { it.text })
        list = VoiceDiagnostics.appendWakePartial(list, "   ", matched = false, timestamp = 7L, max = 3)
        assertEquals(3, list.size)
    }

    @Test
    fun reportIncludesWakePartialsEvenWhenNotMatched() {
        val record = VoiceDiagnosticRecord(
            rawText = "",
            engine = VoiceDiagnostics.ENGINE_VOSK,
            modelLanguage = "fr",
            modelName = "vosk-model-small-fr-0.22",
            source = VoiceDiagnostics.SOURCE_WAKE,
            error = "",
            timestamp = 42L
        )
        val report = VoiceDiagnostics.formatReport(
            record = record,
            wakePartials = listOf(
                WakePartial("bonjour orhun", matched = false, timestamp = 1L),
                WakePartial("or un", matched = true, timestamp = 2L)
            )
        )
        assertTrue(report.contains("Partiels du mot d'activation :"))
        assertTrue(report.contains("- bonjour orhun"))
        assertTrue(report.contains("- or un (mot reconnu)"))
    }

    @Test
    fun reportWithoutAnyRecordDoesNotShowFakeEmptyFields() {
        val report = VoiceDiagnostics.formatReport(record = null)
        assertTrue(report.contains("Aucun diagnostic vocal complet enregistré pour le moment."))
        assertFalse(report.contains("Texte brut reconnu"))
        assertFalse(report.contains("Moteur utilisé"))
        assertFalse(report.contains("Langue du modèle"))
        assertFalse(report.contains("Origine"))
        assertFalse(report.contains("Date"))
        assertFalse(report.contains("Erreur :"))
        assertFalse(report.contains("Dernier texte entendu"))
        assertFalse(report.contains("Partiels du mot d'activation"))
        assertFalse(report.contains("(vide)"))
    }

    @Test
    fun reportWorksWithoutLastRecordForWakePartials() {
        val report = VoiceDiagnostics.formatReport(
            record = null,
            wakePartials = listOf(WakePartial("bonjour", matched = false, timestamp = 1L))
        )
        assertTrue(report.contains("Aucun diagnostic vocal complet enregistré pour le moment."))
        assertTrue(report.contains("Dernier texte entendu par le mot d'activation : bonjour (mot non reconnu)"))
        assertTrue(report.contains("Partiels du mot d'activation :\n- bonjour"))
        assertFalse(report.contains("Texte brut reconnu"))
        assertFalse(report.contains("Erreur : aucune"))
    }

    @Test
    fun recordIsReturnedForDisplayButNotSavedInIncognito() {
        val record = VoiceDiagnosticRecord(
            rawText = "secret",
            engine = VoiceDiagnostics.ENGINE_VOSK,
            modelLanguage = "fr",
            modelName = "model",
            source = VoiceDiagnostics.SOURCE_TEST,
            error = "",
            timestamp = 42L
        )
        var saved = false
        val returned = VoiceDiagnostics.saveRecordIfAllowed(incognito = true, record = record) {
            saved = true
        }
        assertFalse(saved)
        assertEquals(record, returned)
        VoiceDiagnostics.saveRecordIfAllowed(incognito = false, record = record) {
            saved = true
        }
        assertTrue(saved)
    }

    @Test
    fun wakePartialsStayInMemoryButAreNotSavedInIncognito() {
        val current = listOf(WakePartial("bonjour", matched = false, timestamp = 1L))
        var saved: List<WakePartial>? = null
        val updated = VoiceDiagnostics.saveWakePartialsIfAllowed(
            incognito = true,
            current = current,
            text = "secret",
            matched = false,
            timestamp = 2L
        ) { saved = it }
        assertNull(saved)
        assertEquals(listOf("bonjour", "secret"), updated.map { it.text })
        VoiceDiagnostics.saveWakePartialsIfAllowed(
            incognito = false,
            current = current,
            text = "secret",
            matched = false,
            timestamp = 2L
        ) { saved = it }
        assertEquals(updated, saved)
    }

    @Test
    fun reportShowsLatestWakeTextEvenWhenNotRecognized() {
        val report = VoiceDiagnostics.formatReport(
            record = null,
            wakePartials = listOf(
                WakePartial("bonjour orhun", matched = false, timestamp = 1L),
                WakePartial("bonjour or une", matched = false, timestamp = 2L)
            )
        )
        assertTrue(
            report.contains(
                "Dernier texte entendu par le mot d'activation : bonjour or une (mot non reconnu)"
            )
        )
        val matched = VoiceDiagnostics.formatReport(
            record = null,
            wakePartials = listOf(WakePartial("orhun", matched = true, timestamp = 3L))
        )
        assertTrue(
            matched.contains(
                "Dernier texte entendu par le mot d'activation : orhun (mot reconnu)"
            )
        )
    }

    @Test
    fun reportShowsNoWakePartialsWhenEmpty() {
        val record = VoiceDiagnosticRecord(
            rawText = "test",
            engine = VoiceDiagnostics.ENGINE_VOSK,
            modelLanguage = "fr",
            modelName = "model",
            source = VoiceDiagnostics.SOURCE_TEST,
            error = "",
            timestamp = 42L
        )
        val report = VoiceDiagnostics.formatReport(record)
        assertTrue(report.contains("Partiels du mot d'activation :\n- aucun"))
    }
}
