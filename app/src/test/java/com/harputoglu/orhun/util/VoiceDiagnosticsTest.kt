package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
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
}
